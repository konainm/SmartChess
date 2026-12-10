#include <jni.h>
#include <android/log.h>
#include <unistd.h>

#include <algorithm>
#include <array>
#include <atomic>
#include <chrono>
#include <cmath>
#include <condition_variable>
#include <filesystem>
#include <memory>
#include <mutex>
#include <random>
#include <sstream>
#include <string>
#include <string_view>
#include <unordered_map>
#include <utility>
#include <vector>

#include "attacks.h"
#include "bitboard.h"
#include "engine.h"
#include "misc.h"
#include "numa.h"
#include "position.h"
#include "search.h"
#include "tune.h"

#define LOG_TAG "StockfishJNI"
#ifdef STOCKFISH_DEBUG_LOGS
#define LOGD(...) __android_log_print(ANDROID_LOG_DEBUG, LOG_TAG, __VA_ARGS__)
#else
#define LOGD(...) ((void)0)
#endif
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace {

constexpr size_t kMaxFenLength = 160;

struct WeakCandidate {
    std::string move;
    int samplingScore = 0;
    bool isMateInOne = false;
    int depth = 0;
    bool exact = false;
};

struct LivePvEntry {
    bool valid = false;
    bool isMate = false;
    int scoreValue = 0;
    int depth = 0;
    bool exact = false;
    std::string pvCsv;
};

struct EvalSlotState {
    static constexpr int kMaxLiveMultiPv = 3;

    std::mutex mutex;
    std::condition_variable liveCv;
    std::string bestMove;
    std::string exactBestMove;
    int lastDepth = 0;
    int lastSelDepth = 0;
    uint64_t lastNodes = 0;
    uint64_t lastNps = 0;
    uint64_t lastTimeMs = 0;

    bool hasLastScore = false;
    bool hasExactLastScore = false;
    bool lastScoreIsMate = false;
    int lastScoreValue = 0;
    std::string lastWdl;
    std::string lastPv;

    bool hasSecondScore = false;
    bool hasExactSecondScore = false;
    bool secondScoreIsMate = false;
    int secondScoreValue = 0;
    std::string secondWdl;

    bool collectWeakCandidates = false;
    int weakBestDepth = 0;
    std::unordered_map<std::string, WeakCandidate> weakCandidates;

    bool liveMultiPvEnabled = false;
    int liveTargetMultiPv = kMaxLiveMultiPv;
    bool liveSearchFinished = false;
    uint64_t liveSeq = 0;
    std::array<LivePvEntry, kMaxLiveMultiPv> liveLines{};

    void reset() {
        std::lock_guard<std::mutex> lock(mutex);
        bestMove.clear();
        exactBestMove.clear();
        lastDepth = 0;
        lastSelDepth = 0;
        lastNodes = 0;
        lastNps = 0;
        lastTimeMs = 0;
        hasLastScore = false;
        hasExactLastScore = false;
        lastScoreIsMate = false;
        lastScoreValue = 0;
        lastWdl.clear();
        lastPv.clear();
        hasSecondScore = false;
        hasExactSecondScore = false;
        secondScoreIsMate = false;
        secondScoreValue = 0;
        secondWdl.clear();
        collectWeakCandidates = false;
        weakBestDepth = 0;
        weakCandidates.clear();
        liveMultiPvEnabled = false;
        liveTargetMultiPv = kMaxLiveMultiPv;
        liveSearchFinished = false;
        liveSeq = 0;
        liveLines = {};
    }

    void enableWeakCandidateCollection() {
        std::lock_guard<std::mutex> lock(mutex);
        collectWeakCandidates = true;
        weakBestDepth = 0;
        weakCandidates.clear();
    }

    void enableLiveMultiPv(int count) {
        std::lock_guard<std::mutex> lock(mutex);
        liveMultiPvEnabled = true;
        liveTargetMultiPv = std::clamp(count, 1, kMaxLiveMultiPv);
        liveSearchFinished = false;
        liveSeq = 0;
        liveLines = {};
    }

    void notifyLiveStopped() {
        {
            std::lock_guard<std::mutex> lock(mutex);
            liveSearchFinished = true;
            ++liveSeq;
        }
        liveCv.notify_all();
    }

    std::string encodeLiveMultiPvLocked(bool isFinal) const {
        int maxDepth = 0;
        for (int i = 0; i < liveTargetMultiPv; ++i) {
            if (liveLines[i].valid && liveLines[i].depth > maxDepth) {
                maxDepth = liveLines[i].depth;
            }
        }
        if (maxDepth <= 0) {
            return {};
        }
        std::string out = isFinal ? "1|" : "0|";
        bool any = false;
        for (int i = 0; i < liveTargetMultiPv; ++i) {
            const auto& entry = liveLines[i];
            if (!entry.valid || entry.pvCsv.empty()) continue;
            if (entry.depth + 2 < maxDepth) continue;
            if (any) out += ';';
            any = true;
            out += std::to_string(i + 1);
            out += ':';
            out += entry.isMate ? "mate:" : "cp:";
            out += std::to_string(entry.scoreValue);
            out += ':';
            out += std::to_string(entry.depth);
            out += ':';
            out += entry.pvCsv;
        }
        return any ? out : std::string{};
    }

    std::string encodeResult() {
        std::lock_guard<std::mutex> lock(mutex);
        if (!hasLastScore) {
            return {};
        }
        std::string encoded = lastScoreIsMate
            ? ("mate:" + std::to_string(lastScoreValue))
            : ("cp:" + std::to_string(lastScoreValue));
        encoded += "|";
        const std::string& resolvedBest =
            (!bestMove.empty() && bestMove != "(none)") ? bestMove : exactBestMove;
        if (!resolvedBest.empty() && resolvedBest != "(none)") {
            encoded += resolvedBest;
        }
        encoded += "|";
        if (hasSecondScore) {
            encoded += secondScoreIsMate
                ? ("mate:" + std::to_string(secondScoreValue))
                : ("cp:" + std::to_string(secondScoreValue));
        }
        encoded += "|";
        encoded += lastWdl;
        encoded += "|";
        encoded += secondWdl;
        encoded += "|";
        encoded += lastPv;
        return encoded;
    }
};

struct AnalysisWorker {
    std::mutex runMutex;
    std::shared_ptr<Stockfish::Engine> engine;
    std::shared_ptr<EvalSlotState> state;
};

// Lock hierarchy (strict, deadlock-free):
//   1. g_engineMutex / worker->runMutex
//   2. g_ptrMutex (only briefly for shared_ptr copies)
//   3. g_poolMutex (only briefly for extra-worker vector snapshot/swap)
//   4. g_searchClearMutex (only briefly around engine->search_clear())
//   5. EvalSlotState::mutex (leaf lock, never acquires another lock)
std::mutex g_engineMutex;
std::mutex g_ptrMutex;
std::mutex g_poolMutex;
std::mutex g_searchClearMutex;

std::shared_ptr<Stockfish::Engine> g_engine;
std::shared_ptr<EvalSlotState> g_primaryState = std::make_shared<EvalSlotState>();
std::vector<std::shared_ptr<AnalysisWorker>> g_extraWorkers;
std::atomic<int64_t> g_activePoolId{0};
std::atomic<uint64_t> g_singleEvalGeneration{0};

int64_t g_engineOwnerId = 0;
std::string g_filesDir;
bool g_staticInitDone = false;

// Cached UCI options for primary g_engine (guarded by g_engineMutex)
int g_defaultThreads = 1;
int g_defaultHashMB = 64;
int g_cachedLimitStrength = -1;  // -1 unset, 0 false, 1 true
int g_cachedSkillLevel = -1;
int g_cachedUciElo = -1;
int g_cachedMultiPV = -1;
int g_cachedShowWdl = -1;        // -1 unset, 0 false, 1 true
int g_cachedThreads = -1;
int g_cachedHashMB = -1;

bool readJString(JNIEnv* env, jstring jstr, std::string& out) {
    if (jstr == nullptr) {
        return false;
    }
    const char* raw = env->GetStringUTFChars(jstr, nullptr);
    if (raw == nullptr) {
        return false;
    }
    out.assign(raw);
    env->ReleaseStringUTFChars(jstr, raw);
    return true;
}

std::string formatWdlCsv(std::string_view wdlView) {
    if (wdlView.empty()) return {};
    int w = 0, d = 0, l = 0;
    std::istringstream iss{std::string(wdlView)};
    if (!(iss >> w >> d >> l)) return {};
    return std::to_string(w) + "," + std::to_string(d) + "," + std::to_string(l);
}

std::string extractLeadingPvCsv(std::string_view pvView, size_t maxMoves = 4) {
    if (pvView.empty() || maxMoves == 0) return {};
    std::istringstream iss{std::string(pvView)};
    std::string token;
    std::string out;
    size_t count = 0;
    while (count < maxMoves && (iss >> token)) {
        if (token.size() >= 4 && token.size() <= 5) {
            if (!out.empty()) out += ",";
            out += token;
            ++count;
        }
    }
    return out;
}

int scoreRank(bool isMate, int value) {
    if (!isMate) return value;
    if (value > 0) return 1000000 - value;
    if (value < 0) return -1000000 - value;
    return -1000000;
}

int weakSamplingScore(bool isMate, int value) {
    if (isMate) {
        if (value > 0) {
            return 2000 + std::max(0, 400 - value * 40);
        }
        if (value < 0) {
            return -2000 + std::min(400, (-value) * 40);
        }
        return -2000;
    }
    return std::clamp(value, -1500, 1500);
}

std::string pickWeakMove(
    const std::unordered_map<std::string, WeakCandidate>& candidateMap,
    int bestDepth,
    int clampedElo,
    const std::string& fallbackBestMove) {
    if (candidateMap.empty()) {
        return fallbackBestMove;
    }

    std::vector<WeakCandidate> candidates;
    candidates.reserve(candidateMap.size());
    for (const auto& [_, cand] : candidateMap) {
        if (cand.depth == bestDepth) {
            candidates.push_back(cand);
        }
    }
    if (candidates.size() < 2 && candidateMap.size() > candidates.size()) {
        candidates.clear();
        for (const auto& [_, cand] : candidateMap) {
            candidates.push_back(cand);
        }
    }
    if (candidates.empty()) {
        return fallbackBestMove;
    }
    if (candidates.size() == 1) {
        return candidates[0].move;
    }

    std::sort(candidates.begin(), candidates.end(), [](const WeakCandidate& a, const WeakCandidate& b) {
        return a.samplingScore > b.samplingScore;
    });

    // Normalized progress from 200 (lowest Beginner) to 1319 (top of Novice, right below Stockfish 1320).
    constexpr int kWeakMinElo = 200;
    constexpr int kWeakMaxElo = 1319;
    const double t = std::clamp(
        static_cast<double>(clampedElo - kWeakMinElo) / static_cast<double>(kWeakMaxElo - kWeakMinElo),
        0.0,
        1.0);

    thread_local std::mt19937_64 rng([]() {
        std::random_device rd;
        uint64_t seed = (static_cast<uint64_t>(rd()) << 32) ^ static_cast<uint64_t>(rd());
        seed ^= static_cast<uint64_t>(
            std::chrono::steady_clock::now().time_since_epoch().count());
        return std::mt19937_64(seed);
    }());
    std::uniform_real_distribution<double> uni01(0.0, 1.0);

    // Beginners occasionally miss mate-in-1; Novices spot it almost every time.
    if (candidates[0].isMateInOne) {
        const double spotMateProb = 0.45 + 0.53 * t;
        if (uni01(rng) < spotMateProb) {
            return candidates[0].move;
        }
    }

    // Exponential Boltzmann temperature from 460 cp (200) down to ~40 cp (1319).
    const double temperature = 460.0 * std::exp(-2.45 * t);
    const int bestScore = candidates[0].samplingScore;

    std::vector<double> weights;
    weights.reserve(candidates.size());
    double totalWeight = 0.0;
    for (const auto& cand : candidates) {
        const int delta = std::max(0, bestScore - cand.samplingScore);
        const double w = std::exp(-static_cast<double>(delta) / temperature);
        weights.push_back(w);
        totalWeight += w;
    }
    if (totalWeight <= 0.0 || !std::isfinite(totalWeight)) {
        return candidates[0].move;
    }

    const double pick = uni01(rng) * totalWeight;
    double accum = 0.0;
    for (size_t i = 0; i < candidates.size(); ++i) {
        accum += weights[i];
        if (pick <= accum) {
            LOGD("pickWeakMove elo=%d T=%.1f candidates=%zu top=%s(%d) picked=%s(%d)",
                 clampedElo,
                 temperature,
                 candidates.size(),
                 candidates[0].move.c_str(),
                 candidates[0].samplingScore,
                 candidates[i].move.c_str(),
                 candidates[i].samplingScore);
            return candidates[i].move;
        }
    }
    return candidates.back().move;
}

std::pair<bool, int> extractScorePair(const Stockfish::Score& score) {
    bool isMate = false;
    int value = 0;
    score.visit([&isMate, &value](const auto& s) {
        using T = std::decay_t<decltype(s)>;
        if constexpr (std::is_same_v<T, Stockfish::Score::InternalUnits>) {
            isMate = false;
            value = s.value;
        } else if constexpr (std::is_same_v<T, Stockfish::Score::Mate>) {
            isMate = true;
            value = (s.plies > 0) ? (s.plies + 1) / 2 : (s.plies - 1) / 2;
        } else if constexpr (std::is_same_v<T, Stockfish::Score::Tablebase>) {
            isMate = false;
            value = s.win ? 2000 : -2000;
        }
    });
    return {isMate, value};
}

void recordPrimaryScoreLocked(EvalSlotState& state, const Stockfish::Score& score) {
    score.visit([&state](const auto& s) {
        using T = std::decay_t<decltype(s)>;
        if constexpr (std::is_same_v<T, Stockfish::Score::InternalUnits>) {
            state.hasLastScore = true;
            state.lastScoreIsMate = false;
            state.lastScoreValue = s.value;
        } else if constexpr (std::is_same_v<T, Stockfish::Score::Mate>) {
            state.hasLastScore = true;
            state.lastScoreIsMate = true;
            state.lastScoreValue = (s.plies > 0) ? (s.plies + 1) / 2 : (s.plies - 1) / 2;
        } else if constexpr (std::is_same_v<T, Stockfish::Score::Tablebase>) {
            state.hasLastScore = true;
            state.lastScoreIsMate = false;
            state.lastScoreValue = s.win ? 2000 : -2000;
        }
    });
}

void recordSecondScoreLocked(EvalSlotState& state, const Stockfish::Score& score) {
    score.visit([&state](const auto& s) {
        using T = std::decay_t<decltype(s)>;
        if constexpr (std::is_same_v<T, Stockfish::Score::InternalUnits>) {
            state.hasSecondScore = true;
            state.secondScoreIsMate = false;
            state.secondScoreValue = s.value;
        } else if constexpr (std::is_same_v<T, Stockfish::Score::Mate>) {
            state.hasSecondScore = true;
            state.secondScoreIsMate = true;
            state.secondScoreValue = (s.plies > 0) ? (s.plies + 1) / 2 : (s.plies - 1) / 2;
        } else if constexpr (std::is_same_v<T, Stockfish::Score::Tablebase>) {
            state.hasSecondScore = true;
            state.secondScoreIsMate = false;
            state.secondScoreValue = s.win ? 2000 : -2000;
        }
    });
}

void attachCallbacks(Stockfish::Engine& engine, std::shared_ptr<EvalSlotState> state) {
    engine.set_on_bestmove([state](std::string_view bestmove, std::string_view /* ponder */) {
        bool notifyLive = false;
        {
            std::lock_guard<std::mutex> lock(state->mutex);
            state->bestMove = std::string(bestmove);
            if (state->liveMultiPvEnabled) {
                state->liveSearchFinished = true;
                ++state->liveSeq;
                notifyLive = true;
            }
            LOGD("on_bestmove: %s (depth=%d/%d nodes=%llu nps=%llu time=%llums)",
                 state->bestMove.c_str(),
                 state->lastDepth,
                 state->lastSelDepth,
                 static_cast<unsigned long long>(state->lastNodes),
                 static_cast<unsigned long long>(state->lastNps),
                 static_cast<unsigned long long>(state->lastTimeMs));
        }
        if (notifyLive) {
            state->liveCv.notify_all();
        }
    });
    engine.set_on_verify_network([](std::string_view msg) {
        LOGD("verify_network: %.*s", static_cast<int>(msg.size()), msg.data());
    });
    engine.set_on_iter([](const Stockfish::Engine::InfoIter&) {});
    engine.set_on_update_no_moves([state](const Stockfish::Engine::InfoShort& info) {
        std::lock_guard<std::mutex> lock(state->mutex);
        recordPrimaryScoreLocked(*state, info.score);
    });
    engine.set_on_update_full([state](const Stockfish::Engine::InfoFull& info) {
        bool notifyLive = false;
        {
            std::lock_guard<std::mutex> lock(state->mutex);
            state->lastDepth = info.depth;
            state->lastSelDepth = info.selDepth;
            state->lastNodes = info.nodes;
            state->lastNps = info.nps;
            state->lastTimeMs = info.timeMs;
            const bool isExact = info.bound.empty();
            const bool isLowerBound = (info.bound == "lowerbound");
            if (state->liveMultiPvEnabled &&
                info.multiPV >= 1 &&
                info.multiPV <= EvalSlotState::kMaxLiveMultiPv &&
                !info.pv.empty()) {
                const int idx = static_cast<int>(info.multiPV) - 1;
                std::string pvCsv = extractLeadingPvCsv(info.pv, 8);
                if (!pvCsv.empty()) {
                    auto [isMate, scoreVal] = extractScorePair(info.score);
                    auto& slot = state->liveLines[idx];
                    if (!slot.valid ||
                        info.depth > slot.depth ||
                        (info.depth == slot.depth && (isExact || !slot.exact))) {
                        slot.valid = true;
                        slot.isMate = isMate;
                        slot.scoreValue = scoreVal;
                        slot.depth = info.depth;
                        slot.exact = isExact;
                        slot.pvCsv = std::move(pvCsv);
                        if (isExact && (info.multiPV == 1 || info.multiPV >= state->liveTargetMultiPv)) {
                            ++state->liveSeq;
                            notifyLive = true;
                        }
                    }
                }
            }
            if (state->collectWeakCandidates && !info.pv.empty()) {
                const auto spacePos = info.pv.find(' ');
                std::string uciMove(spacePos == std::string_view::npos
                                        ? info.pv
                                        : info.pv.substr(0, spacePos));
                if (uciMove.size() >= 4 && uciMove.size() <= 5) {
                    auto [isMate, scoreVal] = extractScorePair(info.score);
                    const int sampling = weakSamplingScore(isMate, scoreVal);
                    const bool mateInOne = isMate && scoreVal == 1;
                    auto it = state->weakCandidates.find(uciMove);
                    if (it == state->weakCandidates.end() ||
                        info.depth > it->second.depth ||
                        (info.depth == it->second.depth && (isExact || !it->second.exact))) {
                        WeakCandidate cand;
                        cand.move = uciMove;
                        cand.samplingScore = sampling;
                        cand.isMateInOne = mateInOne;
                        cand.depth = info.depth;
                        cand.exact = isExact;
                        state->weakCandidates.insert_or_assign(uciMove, std::move(cand));
                    }
                    if (info.depth > state->weakBestDepth) {
                        state->weakBestDepth = info.depth;
                    }
                }
            }

            if (info.multiPV <= 1) {
                bool improvingLowerBound = false;
                if (isLowerBound && state->hasLastScore) {
                    auto [newIsMate, newVal] = extractScorePair(info.score);
                    improvingLowerBound =
                        scoreRank(newIsMate, newVal) > scoreRank(state->lastScoreIsMate, state->lastScoreValue);
                }
                if (isExact || !state->hasExactLastScore || improvingLowerBound) {
                    recordPrimaryScoreLocked(*state, info.score);
                    if (isExact) {
                        state->hasExactLastScore = true;
                    }
                    if (!info.wdl.empty()) {
                        state->lastWdl = formatWdlCsv(info.wdl);
                    }
                    if (!info.pv.empty()) {
                        state->lastPv = extractLeadingPvCsv(info.pv, 4);
                        auto commaPos = state->lastPv.find(',');
                        std::string firstPvMove = (commaPos == std::string::npos)
                            ? state->lastPv
                            : state->lastPv.substr(0, commaPos);
                        if (firstPvMove.size() >= 4 && firstPvMove.size() <= 5) {
                            state->exactBestMove = std::move(firstPvMove);
                        }
                    }
                }
            } else if (info.multiPV == 2) {
                if (isExact || !state->hasExactSecondScore) {
                    recordSecondScoreLocked(*state, info.score);
                    if (isExact) {
                        state->hasExactSecondScore = true;
                    }
                    if (!info.wdl.empty()) {
                        state->secondWdl = formatWdlCsv(info.wdl);
                    }
                }
            }
        }
        if (notifyLive) {
            state->liveCv.notify_one();
        }
    });
    engine.set_on_start([]() {});
}

void setEngineOption(Stockfish::Engine& engine, const std::string& name, const std::string& value) {
    std::istringstream iss("name " + name + " value " + value);
    engine.get_options().setoption(iss);
}

void applyMultiPV(Stockfish::Engine& engine, int multiPV) {
    if (g_cachedMultiPV != multiPV) {
        setEngineOption(engine, "MultiPV", std::to_string(multiPV));
        g_cachedMultiPV = multiPV;
    }
}

void applyShowWdl(Stockfish::Engine& engine, bool showWdl) {
    int flag = showWdl ? 1 : 0;
    if (g_cachedShowWdl != flag) {
        setEngineOption(engine, "UCI_ShowWDL", showWdl ? "true" : "false");
        g_cachedShowWdl = flag;
    }
}

void applyThreads(Stockfish::Engine& engine, int threads) {
    int clamped = std::max(1, threads);
    if (g_cachedThreads != clamped) {
        setEngineOption(engine, "Threads", std::to_string(clamped));
        g_cachedThreads = clamped;
    }
}

void applyHashMB(Stockfish::Engine& engine, int hashMB) {
    int clamped = std::clamp(hashMB, 16, 256);
    if (g_cachedHashMB != clamped) {
        setEngineOption(engine, "Hash", std::to_string(clamped));
        g_cachedHashMB = clamped;
    }
}

void applyStrengthOptions(Stockfish::Engine& engine, bool limitStrength, int skillLevel, int uciElo) {
    int limitFlag = limitStrength ? 1 : 0;
    if (g_cachedLimitStrength != limitFlag) {
        setEngineOption(engine, "UCI_LimitStrength", limitStrength ? "true" : "false");
        g_cachedLimitStrength = limitFlag;
    }
    if (limitStrength) {
        if (g_cachedUciElo != uciElo) {
            setEngineOption(engine, "UCI_Elo", std::to_string(uciElo));
            g_cachedUciElo = uciElo;
        }
    } else {
        if (g_cachedSkillLevel != skillLevel) {
            setEngineOption(engine, "Skill Level", std::to_string(skillLevel));
            g_cachedSkillLevel = skillLevel;
        }
    }
}

void safeSearchClear(Stockfish::Engine& engine) {
    // Serialize search_clear() across workers because Stockfish's Engine::search_clear()
    // calls Tablebases::init() on a process-global vector.
    std::lock_guard<std::mutex> clearLock(g_searchClearMutex);
    engine.search_clear();
}

std::vector<std::string> parseMovesSpaceSeparated(const std::string& raw) {
    std::vector<std::string> moves;
    if (raw.empty()) return moves;
    std::istringstream iss(raw);
    std::string token;
    while (moves.size() < 600 && (iss >> token)) {
        if (token.size() >= 4 && token.size() <= 5) {
            moves.push_back(token);
        }
    }
    return moves;
}

uint64_t getTotalMemoryMB() {
    long pages = sysconf(_SC_PHYS_PAGES);
    long pageSize = sysconf(_SC_PAGE_SIZE);
    if (pages <= 0 || pageSize <= 0) return 4096;
    return (static_cast<uint64_t>(pages) * static_cast<uint64_t>(pageSize)) / (1024ULL * 1024ULL);
}

int computeOptimalHashMB() {
    uint64_t totalMB = getTotalMemoryMB();
    if (totalMB >= 10000) return 256;  // 12GB - 16GB+ devices
    if (totalMB >= 7000) return 128;   // 8GB devices
    if (totalMB >= 3500) return 64;    // 4-6GB devices
    return 32;
}

int computeOptimalAnalysisWorkers() {
    uint64_t totalMB = getTotalMemoryMB();
    int cores = std::max(1, static_cast<int>(Stockfish::get_hardware_concurrency()));
    if (totalMB >= 10000 && cores >= 6) return 4;
    if (totalMB >= 6000 && cores >= 4) return 2;
    return 1;
}

std::string runDeterministicSearch(
    Stockfish::Engine& engine,
    EvalSlotState& state,
    const std::string& startFen,
    const std::vector<std::string>& moves,
    int maxDepth,
    jlong maxNodes,
    bool clearHashBefore) {
    if (clearHashBefore) {
        safeSearchClear(engine);
    }
    state.reset();

    auto posErr = engine.set_position(startFen, moves);
    if (posErr.has_value()) {
        LOGE("Invalid position rejected by runDeterministicSearch");
        return {};
    }

    // 100% deterministic stop conditions: strictly depth and/or node counters (no wall-clock movetime)
    Stockfish::Search::LimitsType limits;
    limits.startTime = Stockfish::now();
    limits.movetime = 0;
    if (maxDepth > 0) {
        limits.depth = std::clamp(maxDepth, 1, 30);
    }
    if (maxNodes > 0) {
        limits.nodes = static_cast<uint64_t>(std::clamp<jlong>(maxNodes, 10000, 5000000));
    }
    if (limits.depth == 0 && limits.nodes == 0) {
        limits.depth = 16;
        limits.nodes = 500000;
    }

    engine.go(limits);
    engine.wait_for_search_finished();
    return state.encodeResult();
}

void teardownExtraWorkers() {
    std::vector<std::shared_ptr<AnalysisWorker>> toDestroy;
    {
        std::lock_guard<std::mutex> poolLock(g_poolMutex);
        for (const auto& w : g_extraWorkers) {
            if (w && w->engine) {
                w->engine->stop();
            }
        }
        toDestroy.swap(g_extraWorkers);
    }
    for (auto& w : toDestroy) {
        if (!w) continue;
        std::lock_guard<std::mutex> runLock(w->runMutex);
        if (w->engine) {
            w->engine->wait_for_search_finished();
            w->engine.reset();
        }
    }
}

}  // namespace

extern "C" {

JNIEXPORT jboolean JNICALL
Java_com_example_stockfishchess_engine_StockfishEngine_nativeInit(
    JNIEnv* env, jobject /* thiz */, jstring filesDirPath, jlong ownerId) {
    std::string dirStr;
    if (!readJString(env, filesDirPath, dirStr) || dirStr.empty()) {
        LOGE("Invalid filesDirPath in nativeInit");
        return JNI_FALSE;
    }

    std::lock_guard<std::mutex> lock(g_engineMutex);

    if (!g_staticInitDone) {
        Stockfish::Attacks::init();
        Stockfish::Position::init();
        g_staticInitDone = true;
    }
    g_filesDir = dirStr;

    // If a live engine already exists, transfer ownership cleanly without tearing down NNUE/threads
    {
        std::lock_guard<std::mutex> ptrLock(g_ptrMutex);
        if (g_engine != nullptr) {
            g_engineOwnerId = static_cast<int64_t>(ownerId);
            LOGD("Stockfish 19 reused existing native engine (owner=%lld)", static_cast<long long>(ownerId));
            return JNI_TRUE;
        }
    }

    std::filesystem::path fakeBinary = std::filesystem::path(dirStr) / "stockfish";
    auto newEngine = std::make_shared<Stockfish::Engine>(fakeBinary);
    Stockfish::Tune::init(newEngine->get_options());
    attachCallbacks(*newEngine, g_primaryState);

    g_defaultThreads = std::max(1, static_cast<int>(Stockfish::get_hardware_concurrency()));
    g_defaultHashMB = computeOptimalHashMB();
    g_cachedLimitStrength = -1;
    g_cachedSkillLevel = -1;
    g_cachedUciElo = -1;
    g_cachedMultiPV = -1;
    g_cachedShowWdl = -1;
    g_cachedThreads = -1;
    g_cachedHashMB = -1;
    applyThreads(*newEngine, g_defaultThreads);
    applyHashMB(*newEngine, g_defaultHashMB);

    {
        std::lock_guard<std::mutex> ptrLock(g_ptrMutex);
        g_engine = std::move(newEngine);
        g_engineOwnerId = static_cast<int64_t>(ownerId);
    }

    LOGD("Stockfish 19 initialized: threads=%d hash=%dMB owner=%lld",
         g_defaultThreads, g_defaultHashMB, static_cast<long long>(ownerId));
    return JNI_TRUE;
}

JNIEXPORT jboolean JNICALL
Java_com_example_stockfishchess_engine_StockfishEngine_nativeIsReady(
    JNIEnv* /* env */, jobject /* thiz */) {
    std::lock_guard<std::mutex> ptrLock(g_ptrMutex);
    return (g_engine != nullptr) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jstring JNICALL
Java_com_example_stockfishchess_engine_StockfishEngine_nativeGetBestMove(
    JNIEnv* env,
    jobject /* thiz */,
    jstring fenStr,
    jint elo,
    jlong whiteTimeMs,
    jlong blackTimeMs,
    jboolean isUnlimited,
    jlong maxThinkTimeMs) {
    std::string fen;
    if (!readJString(env, fenStr, fen) || fen.empty() || fen.size() > kMaxFenLength) {
        LOGE("Invalid FEN parameter in nativeGetBestMove");
        return nullptr;
    }

    std::lock_guard<std::mutex> lock(g_engineMutex);
    std::shared_ptr<Stockfish::Engine> engine;
    {
        std::lock_guard<std::mutex> ptrLock(g_ptrMutex);
        engine = g_engine;
    }
    if (!engine) {
        LOGE("Engine not initialized in nativeGetBestMove");
        return nullptr;
    }

    g_primaryState->reset();

    const int clampedElo = std::clamp(static_cast<int>(elo), 200, 3650);
    const bool useCustomWeakSearch = (clampedElo < Stockfish::Search::Skill::LowestElo);

    // Restore full multi-core strength and optimal hash for live gameplay
    applyThreads(*engine, g_defaultThreads);
    applyHashMB(*engine, g_defaultHashMB);
    if (useCustomWeakSearch) {
        // Clear TT before shallow weak-level sampling so prior deep Hints never leak tactics
        // into Beginner/Novice moves.
        const int weakMultiPV = (clampedElo < 760) ? 25 : (clampedElo <= 1050 ? 16 : 12);
        applyMultiPV(*engine, weakMultiPV);
        applyStrengthOptions(*engine, false, 20, -1);
        applyShowWdl(*engine, false);
        safeSearchClear(*engine);
        g_primaryState->enableWeakCandidateCollection();
    } else {
        applyMultiPV(*engine, 1);
    }

    auto posErr = engine->set_position(fen, {});
    if (posErr.has_value()) {
        LOGE("Invalid FEN rejected by set_position");
        return nullptr;
    }

    Stockfish::Search::LimitsType limits;
    limits.startTime = Stockfish::now();

    if (useCustomWeakSearch) {
        // Depth-capped MultiPV evaluation for Beginner (200..759) & Novice (760..1319).
        // Sampling happens over all ranked legal candidates after the shallow search completes.
        limits.time[Stockfish::WHITE] = 0;
        limits.time[Stockfish::BLACK] = 0;
        limits.inc[Stockfish::WHITE] = 0;
        limits.inc[Stockfish::BLACK] = 0;
        limits.movetime = 0;
        limits.depth = (clampedElo <= 1050) ? 1 : 2;
    } else {
        if (isUnlimited) {
            if (clampedElo > Stockfish::Search::Skill::HighestElo) {
                limits.time[Stockfish::WHITE] = 120000;
                limits.time[Stockfish::BLACK] = 120000;
                limits.inc[Stockfish::WHITE] = 2000;
                limits.inc[Stockfish::BLACK] = 2000;
            } else {
                limits.time[Stockfish::WHITE] = 60000;
                limits.time[Stockfish::BLACK] = 60000;
                limits.inc[Stockfish::WHITE] = 1000;
                limits.inc[Stockfish::BLACK] = 1000;
            }
        } else {
            limits.time[Stockfish::WHITE] = std::max<Stockfish::TimePoint>(100, static_cast<Stockfish::TimePoint>(whiteTimeMs));
            limits.time[Stockfish::BLACK] = std::max<Stockfish::TimePoint>(100, static_cast<Stockfish::TimePoint>(blackTimeMs));
        }

        if (maxThinkTimeMs > 0) {
            Stockfish::TimePoint clampedMax = std::clamp<Stockfish::TimePoint>(
                static_cast<Stockfish::TimePoint>(maxThinkTimeMs), 50, 60000);
            limits.time[Stockfish::WHITE] = std::min<Stockfish::TimePoint>(limits.time[Stockfish::WHITE], clampedMax);
            limits.time[Stockfish::BLACK] = std::min<Stockfish::TimePoint>(limits.time[Stockfish::BLACK], clampedMax);
            limits.movetime = clampedMax;
        }

        if (clampedElo > Stockfish::Search::Skill::HighestElo) {
            applyStrengthOptions(*engine, false, 20, -1);
            limits.depth = 0;
        } else {
            int uciElo = std::clamp(clampedElo, Stockfish::Search::Skill::LowestElo, Stockfish::Search::Skill::HighestElo);
            applyStrengthOptions(*engine, true, -1, uciElo);
            limits.depth = 4 + (clampedElo - 1320) * 14 / (3190 - 1320);
        }
    }

    engine->go(limits);
    engine->wait_for_search_finished();

    std::string result;
    if (useCustomWeakSearch) {
        std::unordered_map<std::string, WeakCandidate> weakSnapshot;
        int bestDepth = 0;
        std::string fallbackBest;
        {
            std::lock_guard<std::mutex> stateLock(g_primaryState->mutex);
            weakSnapshot = std::move(g_primaryState->weakCandidates);
            bestDepth = g_primaryState->weakBestDepth;
            fallbackBest = g_primaryState->bestMove;
            g_primaryState->collectWeakCandidates = false;
        }
        result = pickWeakMove(weakSnapshot, bestDepth, clampedElo, fallbackBest);
    } else {
        std::lock_guard<std::mutex> stateLock(g_primaryState->mutex);
        result = g_primaryState->bestMove;
    }

    if (result.empty() || result == "(none)") {
        return nullptr;
    }
    return env->NewStringUTF(result.c_str());
}

JNIEXPORT void JNICALL
Java_com_example_stockfishchess_engine_StockfishEngine_nativePrepareAnalysis(
    JNIEnv* /* env */,
    jobject /* thiz */,
    jint hashMB) {
    std::lock_guard<std::mutex> lock(g_engineMutex);
    std::shared_ptr<Stockfish::Engine> engine;
    {
        std::lock_guard<std::mutex> ptrLock(g_ptrMutex);
        engine = g_engine;
    }
    if (!engine) {
        return;
    }
    applyThreads(*engine, 1);
    applyHashMB(*engine, std::clamp(static_cast<int>(hashMB), 16, 128));
    applyStrengthOptions(*engine, false, 20, -1);
    applyShowWdl(*engine, true);
    applyMultiPV(*engine, 2);
    safeSearchClear(*engine);
}

JNIEXPORT jint JNICALL
Java_com_example_stockfishchess_engine_StockfishEngine_nativeOpenAnalysisPool(
    JNIEnv* /* env */,
    jobject /* thiz */,
    jlong poolId,
    jint hashMB) {
    teardownExtraWorkers();
    g_activePoolId.store(static_cast<int64_t>(poolId));

    int clampedHash = std::clamp(static_cast<int>(hashMB), 16, 64);
    std::string dirCopy;
    {
        std::lock_guard<std::mutex> lock(g_engineMutex);
        std::shared_ptr<Stockfish::Engine> engine;
        {
            std::lock_guard<std::mutex> ptrLock(g_ptrMutex);
            engine = g_engine;
        }
        if (!engine) {
            return 0;
        }
        dirCopy = g_filesDir;
        applyThreads(*engine, 1);
        applyHashMB(*engine, clampedHash);
        applyStrengthOptions(*engine, false, 20, -1);
        applyShowWdl(*engine, true);
        applyMultiPV(*engine, 2);
        safeSearchClear(*engine);
    }

    int targetWorkers = computeOptimalAnalysisWorkers();
    std::vector<std::shared_ptr<AnalysisWorker>> created;
    if (targetWorkers > 1 && !dirCopy.empty()) {
        std::filesystem::path fakeBinary = std::filesystem::path(dirCopy) / "stockfish";
        for (int i = 1; i < targetWorkers; ++i) {
            if (g_activePoolId.load() != static_cast<int64_t>(poolId)) {
                break;
            }
            auto worker = std::make_shared<AnalysisWorker>();
            worker->state = std::make_shared<EvalSlotState>();
            worker->engine = std::make_shared<Stockfish::Engine>(fakeBinary);
            attachCallbacks(*worker->engine, worker->state);
            setEngineOption(*worker->engine, "Threads", "1");
            setEngineOption(*worker->engine, "Hash", std::to_string(clampedHash));
            setEngineOption(*worker->engine, "UCI_LimitStrength", "false");
            setEngineOption(*worker->engine, "Skill Level", "20");
            setEngineOption(*worker->engine, "UCI_ShowWDL", "true");
            setEngineOption(*worker->engine, "MultiPV", "2");
            safeSearchClear(*worker->engine);
            created.push_back(std::move(worker));
        }
    }

    {
        std::lock_guard<std::mutex> poolLock(g_poolMutex);
        g_extraWorkers = std::move(created);
    }

    int totalWorkers = 1 + static_cast<int>([&]() {
        std::lock_guard<std::mutex> poolLock(g_poolMutex);
        return g_extraWorkers.size();
    }());
    LOGD("nativeOpenAnalysisPool: poolId=%lld activeWorkers=%d hash=%dMB",
         static_cast<long long>(poolId), totalWorkers, clampedHash);
    return totalWorkers;
}

JNIEXPORT void JNICALL
Java_com_example_stockfishchess_engine_StockfishEngine_nativeStopAnalysisPool(
    JNIEnv* /* env */,
    jobject /* thiz */,
    jlong poolId) {
    int64_t expected = static_cast<int64_t>(poolId);
    if (expected <= 0 || g_activePoolId.load() == expected) {
        g_activePoolId.store(0);
        std::shared_ptr<Stockfish::Engine> engine;
        {
            std::lock_guard<std::mutex> ptrLock(g_ptrMutex);
            engine = g_engine;
        }
        if (engine) {
            engine->stop();
        }
        std::vector<std::shared_ptr<AnalysisWorker>> extraCopy;
        {
            std::lock_guard<std::mutex> poolLock(g_poolMutex);
            extraCopy = g_extraWorkers;
        }
        for (const auto& w : extraCopy) {
            if (w && w->engine) {
                w->engine->stop();
            }
        }
    }
}

JNIEXPORT void JNICALL
Java_com_example_stockfishchess_engine_StockfishEngine_nativeCloseAnalysisPool(
    JNIEnv* /* env */,
    jobject /* thiz */,
    jlong poolId) {
    int64_t target = static_cast<int64_t>(poolId);
    if (target <= 0 || g_activePoolId.load() == target) {
        g_activePoolId.store(0);
    }
    teardownExtraWorkers();
    LOGD("nativeCloseAnalysisPool: poolId=%lld extra workers torn down", static_cast<long long>(poolId));
}

JNIEXPORT jstring JNICALL
Java_com_example_stockfishchess_engine_StockfishEngine_nativeEvaluateOnWorker(
    JNIEnv* env,
    jobject /* thiz */,
    jlong poolId,
    jint workerIndex,
    jstring startFenStr,
    jstring movesSpaceSeparatedStr,
    jint maxDepth,
    jlong maxNodes,
    jint hashMB,
    jboolean clearHashBefore) {
    const int64_t myPool = static_cast<int64_t>(poolId);
    if (g_activePoolId.load() != myPool) {
        return nullptr;
    }
    std::string startFen;
    if (!readJString(env, startFenStr, startFen) || startFen.empty() || startFen.size() > kMaxFenLength) {
        LOGE("Invalid startFen parameter in nativeEvaluateOnWorker");
        return nullptr;
    }
    std::string movesRaw;
    if (movesSpaceSeparatedStr != nullptr) {
        readJString(env, movesSpaceSeparatedStr, movesRaw);
    }
    std::vector<std::string> moves = parseMovesSpaceSeparated(movesRaw);
    const bool shouldClear = (clearHashBefore == JNI_TRUE);

    std::string encoded;
    if (workerIndex <= 0) {
        std::lock_guard<std::mutex> lock(g_engineMutex);
        if (g_activePoolId.load() != myPool) {
            return nullptr;
        }
        std::shared_ptr<Stockfish::Engine> engine;
        {
            std::lock_guard<std::mutex> ptrLock(g_ptrMutex);
            engine = g_engine;
        }
        if (!engine) {
            return nullptr;
        }
        applyThreads(*engine, 1);
        applyHashMB(*engine, std::clamp(static_cast<int>(hashMB), 16, 64));
        applyStrengthOptions(*engine, false, 20, -1);
        applyShowWdl(*engine, true);
        applyMultiPV(*engine, 2);
        encoded = runDeterministicSearch(
            *engine, *g_primaryState, startFen, moves, static_cast<int>(maxDepth), maxNodes, shouldClear);
    } else {
        std::shared_ptr<AnalysisWorker> worker;
        {
            std::lock_guard<std::mutex> poolLock(g_poolMutex);
            size_t idx = static_cast<size_t>(workerIndex - 1);
            if (idx < g_extraWorkers.size()) {
                worker = g_extraWorkers[idx];
            }
        }
        if (!worker || !worker->engine || !worker->state) {
            return nullptr;
        }
        std::lock_guard<std::mutex> runLock(worker->runMutex);
        if (g_activePoolId.load() != myPool || !worker->engine) {
            return nullptr;
        }
        encoded = runDeterministicSearch(
            *worker->engine, *worker->state, startFen, moves, static_cast<int>(maxDepth), maxNodes, shouldClear);
    }

    if (g_activePoolId.load() != myPool || encoded.empty()) {
        return nullptr;
    }
    return env->NewStringUTF(encoded.c_str());
}

JNIEXPORT jstring JNICALL
Java_com_example_stockfishchess_engine_StockfishEngine_nativeEvaluatePosition(
    JNIEnv* env,
    jobject /* thiz */,
    jstring startFenStr,
    jstring movesSpaceSeparatedStr,
    jint maxDepth,
    jlong maxNodes,
    jint hashMB,
    jboolean clearHashBefore) {
    std::string startFen;
    if (!readJString(env, startFenStr, startFen) || startFen.empty() || startFen.size() > kMaxFenLength) {
        LOGE("Invalid startFen parameter in nativeEvaluatePosition");
        return nullptr;
    }
    std::string movesRaw;
    if (movesSpaceSeparatedStr != nullptr) {
        readJString(env, movesSpaceSeparatedStr, movesRaw);
    }
    std::vector<std::string> moves = parseMovesSpaceSeparated(movesRaw);

    std::lock_guard<std::mutex> lock(g_engineMutex);
    std::shared_ptr<Stockfish::Engine> engine;
    {
        std::lock_guard<std::mutex> ptrLock(g_ptrMutex);
        engine = g_engine;
    }
    if (!engine) {
        LOGE("Engine not initialized in nativeEvaluatePosition");
        return nullptr;
    }

    applyThreads(*engine, 1);
    applyHashMB(*engine, std::clamp(static_cast<int>(hashMB), 16, 128));
    applyStrengthOptions(*engine, false, 20, -1);
    applyShowWdl(*engine, true);
    applyMultiPV(*engine, 2);

    const uint64_t myGen = g_singleEvalGeneration.fetch_add(1) + 1;
    std::string encoded = runDeterministicSearch(
        *engine,
        *g_primaryState,
        startFen,
        moves,
        static_cast<int>(maxDepth),
        maxNodes,
        clearHashBefore == JNI_TRUE);

    // Reject interrupted/aborted evaluations so partial Depth-1 moves are never returned or cached.
    if (g_singleEvalGeneration.load() != myGen || encoded.empty()) {
        return nullptr;
    }
    LOGD("nativeEvaluatePosition -> %s", encoded.c_str());
    return env->NewStringUTF(encoded.c_str());
}

JNIEXPORT jstring JNICALL
Java_com_example_stockfishchess_engine_StockfishEngine_nativeGetLiveHint(
    JNIEnv* env,
    jobject /* thiz */,
    jstring startFenStr,
    jstring movesSpaceSeparatedStr,
    jint maxDepth,
    jlong maxNodes) {
    std::string startFen;
    if (!readJString(env, startFenStr, startFen) || startFen.empty() || startFen.size() > kMaxFenLength) {
        LOGE("Invalid startFen parameter in nativeGetLiveHint");
        return nullptr;
    }
    std::string movesRaw;
    if (movesSpaceSeparatedStr != nullptr) {
        readJString(env, movesSpaceSeparatedStr, movesRaw);
    }
    std::vector<std::string> moves = parseMovesSpaceSeparated(movesRaw);

    std::lock_guard<std::mutex> lock(g_engineMutex);
    std::shared_ptr<Stockfish::Engine> engine;
    {
        std::lock_guard<std::mutex> ptrLock(g_ptrMutex);
        engine = g_engine;
    }
    if (!engine) {
        LOGE("Engine not initialized in nativeGetLiveHint");
        return nullptr;
    }

    // Run on all CPU cores with the existing optimal hash and MultiPV=1 so Live Hints
    // stay fast (~0.2-0.4s) with zero thread/hash thrashing against 1P Engine moves.
    applyThreads(*engine, g_defaultThreads);
    applyHashMB(*engine, g_defaultHashMB);
    applyStrengthOptions(*engine, false, 20, -1);
    applyShowWdl(*engine, false);
    applyMultiPV(*engine, 1);

    const uint64_t myGen = g_singleEvalGeneration.fetch_add(1) + 1;
    g_primaryState->reset();

    auto posErr = engine->set_position(startFen, moves);
    if (posErr.has_value()) {
        LOGE("Invalid position rejected by nativeGetLiveHint");
        return nullptr;
    }

    Stockfish::Search::LimitsType limits;
    limits.startTime = Stockfish::now();
    limits.movetime = 0;
    if (maxDepth > 0) {
        limits.depth = std::clamp(static_cast<int>(maxDepth), 1, 30);
    }
    if (maxNodes > 0) {
        limits.nodes = static_cast<uint64_t>(std::clamp<jlong>(maxNodes, 10000, 5000000));
    }
    if (limits.depth == 0 && limits.nodes == 0) {
        limits.depth = 20;
        limits.nodes = 3000000;
    }

    engine->go(limits);
    engine->wait_for_search_finished();

    // Reject interrupted/aborted hints so partial Depth-1 moves are never returned or cached.
    if (g_singleEvalGeneration.load() != myGen) {
        return nullptr;
    }

    std::string result;
    {
        std::lock_guard<std::mutex> stateLock(g_primaryState->mutex);
        result = (!g_primaryState->bestMove.empty() && g_primaryState->bestMove != "(none)")
            ? g_primaryState->bestMove
            : g_primaryState->exactBestMove;
    }

    if (result.empty() || result == "(none)") {
        return nullptr;
    }
    LOGD("nativeGetLiveHint -> %s", result.c_str());
    return env->NewStringUTF(result.c_str());
}

JNIEXPORT void JNICALL
Java_com_example_stockfishchess_engine_StockfishEngine_nativeStreamMultiPv(
    JNIEnv* env,
    jobject /* thiz */,
    jstring startFenStr,
    jstring movesSpaceSeparatedStr,
    jint multiPv,
    jint maxDepth,
    jlong maxNodes,
    jobject callbackObj) {
    if (callbackObj == nullptr) {
        return;
    }
    std::string startFen;
    if (!readJString(env, startFenStr, startFen) || startFen.empty() || startFen.size() > kMaxFenLength) {
        LOGE("Invalid startFen parameter in nativeStreamMultiPv");
        return;
    }
    std::string movesRaw;
    if (movesSpaceSeparatedStr != nullptr) {
        readJString(env, movesSpaceSeparatedStr, movesRaw);
    }
    std::vector<std::string> moves = parseMovesSpaceSeparated(movesRaw);

    jclass cbClass = env->GetObjectClass(callbackObj);
    if (cbClass == nullptr) {
        return;
    }
    jmethodID onUpdateMid = env->GetMethodID(cbClass, "onUpdate", "(Ljava/lang/String;)V");
    env->DeleteLocalRef(cbClass);
    if (onUpdateMid == nullptr) {
        if (env->ExceptionCheck()) env->ExceptionClear();
        LOGE("Failed to resolve MultiPvCallback.onUpdate");
        return;
    }

    std::lock_guard<std::mutex> lock(g_engineMutex);
    std::shared_ptr<Stockfish::Engine> engine;
    {
        std::lock_guard<std::mutex> ptrLock(g_ptrMutex);
        engine = g_engine;
    }
    if (!engine) {
        LOGE("Engine not initialized in nativeStreamMultiPv");
        return;
    }

    const int clampedMultiPv = std::clamp(static_cast<int>(multiPv), 1, EvalSlotState::kMaxLiveMultiPv);
    applyThreads(*engine, g_defaultThreads);
    applyHashMB(*engine, g_defaultHashMB);
    applyStrengthOptions(*engine, false, 20, -1);
    applyShowWdl(*engine, false);
    applyMultiPV(*engine, clampedMultiPv);

    const uint64_t myGen = g_singleEvalGeneration.fetch_add(1) + 1;
    g_primaryState->reset();
    g_primaryState->enableLiveMultiPv(clampedMultiPv);

    auto posErr = engine->set_position(startFen, moves);
    if (posErr.has_value()) {
        LOGE("Invalid position rejected by nativeStreamMultiPv");
        return;
    }

    Stockfish::Search::LimitsType limits;
    limits.startTime = Stockfish::now();
    limits.movetime = 0;
    limits.depth = (maxDepth > 0) ? std::clamp(static_cast<int>(maxDepth), 1, 30) : 22;
    limits.nodes = (maxNodes > 0)
        ? static_cast<uint64_t>(std::clamp<jlong>(maxNodes, 10000, 12000000))
        : 6000000ULL;

    engine->go(limits);

    uint64_t lastDeliveredSeq = 0;
    std::string lastDeliveredPayload;
    auto lastEmitTime = std::chrono::steady_clock::now() - std::chrono::milliseconds(200);

    while (true) {
        std::string pendingPayload;
        bool finished = false;
        {
            std::unique_lock<std::mutex> stateLock(g_primaryState->mutex);
            g_primaryState->liveCv.wait_for(
                stateLock,
                std::chrono::milliseconds(100),
                [&]() {
                    return g_primaryState->liveSeq != lastDeliveredSeq ||
                        g_primaryState->liveSearchFinished ||
                        g_singleEvalGeneration.load() != myGen;
                });

            if (g_singleEvalGeneration.load() != myGen) {
                break;
            }
            finished = g_primaryState->liveSearchFinished;
            const auto nextAllowedEmit = lastEmitTime + std::chrono::milliseconds(85);
            if (!finished && g_primaryState->liveSeq != lastDeliveredSeq &&
                std::chrono::steady_clock::now() < nextAllowedEmit) {
                g_primaryState->liveCv.wait_until(
                    stateLock,
                    nextAllowedEmit,
                    [&]() {
                        return g_primaryState->liveSearchFinished ||
                            g_singleEvalGeneration.load() != myGen;
                    });
                if (g_singleEvalGeneration.load() != myGen) {
                    break;
                }
                finished = g_primaryState->liveSearchFinished;
            }
            if (!finished && g_primaryState->liveSeq != lastDeliveredSeq) {
                lastDeliveredSeq = g_primaryState->liveSeq;
                pendingPayload = g_primaryState->encodeLiveMultiPvLocked(false);
                lastEmitTime = std::chrono::steady_clock::now();
            }
        }

        if (!pendingPayload.empty() && pendingPayload != lastDeliveredPayload) {
            lastDeliveredPayload = pendingPayload;
            jstring jPayload = env->NewStringUTF(pendingPayload.c_str());
            if (jPayload != nullptr) {
                env->CallVoidMethod(callbackObj, onUpdateMid, jPayload);
                env->DeleteLocalRef(jPayload);
            }
            if (env->ExceptionCheck()) {
                env->ExceptionClear();
                engine->stop();
                break;
            }
        }
        if (finished) {
            break;
        }
    }

    engine->wait_for_search_finished();

    std::string finalPayload;
    {
        std::lock_guard<std::mutex> stateLock(g_primaryState->mutex);
        if (g_singleEvalGeneration.load() == myGen) {
            finalPayload = g_primaryState->encodeLiveMultiPvLocked(true);
        }
        g_primaryState->liveMultiPvEnabled = false;
    }

    if (!finalPayload.empty() && g_singleEvalGeneration.load() == myGen && !env->ExceptionCheck()) {
        jstring jFinal = env->NewStringUTF(finalPayload.c_str());
        if (jFinal != nullptr) {
            env->CallVoidMethod(callbackObj, onUpdateMid, jFinal);
            env->DeleteLocalRef(jFinal);
        }
        if (env->ExceptionCheck()) {
            env->ExceptionClear();
        }
    }
}

JNIEXPORT void JNICALL
Java_com_example_stockfishchess_engine_StockfishEngine_nativeStop(
    JNIEnv* /* env */, jobject /* thiz */) {
    // Stop single-engine search only (gameplay / viewer). Parallel analysis pools
    // have their own explicit generation-guarded nativeStopAnalysisPool(poolId).
    if (g_activePoolId.load() != 0) {
        return;
    }
    g_singleEvalGeneration.fetch_add(1);
    g_primaryState->notifyLiveStopped();
    std::shared_ptr<Stockfish::Engine> engine;
    {
        std::lock_guard<std::mutex> ptrLock(g_ptrMutex);
        engine = g_engine;
    }
    if (engine) {
        engine->stop();
    }
}

JNIEXPORT void JNICALL
Java_com_example_stockfishchess_engine_StockfishEngine_nativeDestroy(
    JNIEnv* /* env */, jobject /* thiz */, jlong ownerId) {
    g_activePoolId.store(0);
    g_singleEvalGeneration.fetch_add(1);
    g_primaryState->notifyLiveStopped();
    teardownExtraWorkers();

    std::shared_ptr<Stockfish::Engine> engineToStop;
    {
        std::lock_guard<std::mutex> ptrLock(g_ptrMutex);
        if (g_engine == nullptr || g_engineOwnerId != static_cast<int64_t>(ownerId)) {
            LOGD("nativeDestroy ignored for stale owner=%lld (active=%lld)",
                 static_cast<long long>(ownerId),
                 static_cast<long long>(g_engineOwnerId));
            return;
        }
        engineToStop = g_engine;
    }
    if (engineToStop) {
        engineToStop->stop();
    }

    std::lock_guard<std::mutex> lock(g_engineMutex);
    std::shared_ptr<Stockfish::Engine> oldEngine;
    {
        std::lock_guard<std::mutex> ptrLock(g_ptrMutex);
        if (g_engineOwnerId != static_cast<int64_t>(ownerId)) {
            return;
        }
        oldEngine = std::move(g_engine);
        g_engineOwnerId = 0;
    }
    if (oldEngine) {
        oldEngine->wait_for_search_finished();
    }
}

}  // extern "C"
