#include <jni.h>
#include <android/log.h>
#include <unistd.h>

#include <algorithm>
#include <filesystem>
#include <memory>
#include <mutex>
#include <sstream>
#include <string>
#include <string_view>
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

// Lock ordering: always acquire g_engineMutex before g_ptrMutex when both are needed.
// nativeStop() acquires ONLY g_ptrMutex briefly to take a strong shared_ptr copy,
// eliminating any Use-After-Free race with nativeDestroy() / nativeInit().
std::mutex g_engineMutex;
std::mutex g_ptrMutex;
std::mutex g_bestMoveMutex;

std::shared_ptr<Stockfish::Engine> g_engine;
int64_t g_engineOwnerId = 0;
std::string g_bestMove;
bool g_staticInitDone = false;

int g_lastDepth = 0;
int g_lastSelDepth = 0;
uint64_t g_lastNodes = 0;
uint64_t g_lastNps = 0;
uint64_t g_lastTimeMs = 0;

bool g_hasLastScore = false;
bool g_lastScoreIsMate = false;
int g_lastScoreValue = 0;

bool g_hasSecondScore = false;
bool g_secondScoreIsMate = false;
int g_secondScoreValue = 0;

// Cached UCI strength & MultiPV options to skip redundant OptionsMap::setoption stream parsing
int g_cachedLimitStrength = -1;  // -1 unset, 0 false, 1 true
int g_cachedSkillLevel = -1;
int g_cachedUciElo = -1;
int g_cachedMultiPV = -1;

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

void recordScoreLocked(const Stockfish::Score& score) {
    score.visit([](const auto& s) {
        using T = std::decay_t<decltype(s)>;
        if constexpr (std::is_same_v<T, Stockfish::Score::InternalUnits>) {
            g_hasLastScore = true;
            g_lastScoreIsMate = false;
            g_lastScoreValue = s.value;
        } else if constexpr (std::is_same_v<T, Stockfish::Score::Mate>) {
            g_hasLastScore = true;
            g_lastScoreIsMate = true;
            g_lastScoreValue = (s.plies > 0) ? (s.plies + 1) / 2 : (s.plies - 1) / 2;
        } else if constexpr (std::is_same_v<T, Stockfish::Score::Tablebase>) {
            g_hasLastScore = true;
            g_lastScoreIsMate = false;
            g_lastScoreValue = s.win ? 2000 : -2000;
        }
    });
}

void recordSecondScoreLocked(const Stockfish::Score& score) {
    score.visit([](const auto& s) {
        using T = std::decay_t<decltype(s)>;
        if constexpr (std::is_same_v<T, Stockfish::Score::InternalUnits>) {
            g_hasSecondScore = true;
            g_secondScoreIsMate = false;
            g_secondScoreValue = s.value;
        } else if constexpr (std::is_same_v<T, Stockfish::Score::Mate>) {
            g_hasSecondScore = true;
            g_secondScoreIsMate = true;
            g_secondScoreValue = (s.plies > 0) ? (s.plies + 1) / 2 : (s.plies - 1) / 2;
        } else if constexpr (std::is_same_v<T, Stockfish::Score::Tablebase>) {
            g_hasSecondScore = true;
            g_secondScoreIsMate = false;
            g_secondScoreValue = s.win ? 2000 : -2000;
        }
    });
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

int computeOptimalHashMB() {
    long pages = sysconf(_SC_PHYS_PAGES);
    long pageSize = sysconf(_SC_PAGE_SIZE);
    if (pages <= 0 || pageSize <= 0) return 64;
    uint64_t totalMB = (static_cast<uint64_t>(pages) * static_cast<uint64_t>(pageSize)) / (1024ULL * 1024ULL);
    if (totalMB >= 10000) return 256;  // 12GB - 16GB+ devices
    if (totalMB >= 7000) return 128;   // 8GB devices
    if (totalMB >= 3500) return 64;    // 4-6GB devices
    return 32;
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

    newEngine->set_on_bestmove([](std::string_view bestmove, std::string_view /* ponder */) {
        std::lock_guard<std::mutex> bmLock(g_bestMoveMutex);
        g_bestMove = std::string(bestmove);
        LOGD("on_bestmove: %s (depth=%d/%d nodes=%llu nps=%llu time=%llums)",
             g_bestMove.c_str(),
             g_lastDepth,
             g_lastSelDepth,
             static_cast<unsigned long long>(g_lastNodes),
             static_cast<unsigned long long>(g_lastNps),
             static_cast<unsigned long long>(g_lastTimeMs));
    });
    newEngine->set_on_verify_network([](std::string_view msg) {
        LOGD("verify_network: %.*s", static_cast<int>(msg.size()), msg.data());
    });
    newEngine->set_on_iter([](const Stockfish::Engine::InfoIter&) {});
    newEngine->set_on_update_no_moves([](const Stockfish::Engine::InfoShort& info) {
        std::lock_guard<std::mutex> bmLock(g_bestMoveMutex);
        recordScoreLocked(info.score);
    });
    newEngine->set_on_update_full([](const Stockfish::Engine::InfoFull& info) {
        std::lock_guard<std::mutex> bmLock(g_bestMoveMutex);
        g_lastDepth = info.depth;
        g_lastSelDepth = info.selDepth;
        g_lastNodes = info.nodes;
        g_lastNps = info.nps;
        g_lastTimeMs = info.timeMs;
        if (info.multiPV <= 1) {
            recordScoreLocked(info.score);
        } else if (info.multiPV == 2) {
            recordSecondScoreLocked(info.score);
        }
    });
    newEngine->set_on_start([]() {});

    int cores = std::max(1, static_cast<int>(Stockfish::get_hardware_concurrency()));
    int hashMB = computeOptimalHashMB();
    setEngineOption(*newEngine, "Threads", std::to_string(cores));
    setEngineOption(*newEngine, "Hash", std::to_string(hashMB));
    g_cachedLimitStrength = -1;
    g_cachedSkillLevel = -1;
    g_cachedUciElo = -1;
    g_cachedMultiPV = -1;

    {
        std::lock_guard<std::mutex> ptrLock(g_ptrMutex);
        g_engine = std::move(newEngine);
        g_engineOwnerId = static_cast<int64_t>(ownerId);
    }

    LOGD("Stockfish 19 initialized: threads=%d hash=%dMB owner=%lld", cores, hashMB, static_cast<long long>(ownerId));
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

    {
        std::lock_guard<std::mutex> bmLock(g_bestMoveMutex);
        g_bestMove.clear();
        g_lastDepth = 0;
        g_lastSelDepth = 0;
        g_lastNodes = 0;
        g_lastNps = 0;
        g_lastTimeMs = 0;
    }

    auto posErr = engine->set_position(fen, {});
    if (posErr.has_value()) {
        LOGE("Invalid FEN rejected by set_position");
        return nullptr;
    }

    applyMultiPV(*engine, 1);

    int clampedElo = std::clamp(static_cast<int>(elo), 500, 3650);

    Stockfish::Search::LimitsType limits;
    limits.startTime = Stockfish::now();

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
    } else if (clampedElo >= Stockfish::Search::Skill::LowestElo) {
        int uciElo = std::clamp(clampedElo, Stockfish::Search::Skill::LowestElo, Stockfish::Search::Skill::HighestElo);
        applyStrengthOptions(*engine, true, -1, uciElo);
        limits.depth = 4 + (clampedElo - 1320) * 14 / (3190 - 1320);
    } else if (clampedElo <= 500) {
        applyStrengthOptions(*engine, false, 0, -1);
        limits.time[Stockfish::WHITE] = 0;
        limits.time[Stockfish::BLACK] = 0;
        limits.inc[Stockfish::WHITE] = 0;
        limits.inc[Stockfish::BLACK] = 0;
        limits.depth = 1;
    } else {
        int skill = std::clamp((clampedElo - 500) * 10 / (1320 - 500), 0, 10);
        applyStrengthOptions(*engine, false, skill, -1);
        limits.depth = std::clamp(1 + (clampedElo - 500) / 250, 1, 4);
    }

    engine->go(limits);
    engine->wait_for_search_finished();

    std::string result;
    {
        std::lock_guard<std::mutex> bmLock(g_bestMoveMutex);
        result = g_bestMove;
    }

    if (result.empty() || result == "(none)") {
        return nullptr;
    }
    return env->NewStringUTF(result.c_str());
}

JNIEXPORT jstring JNICALL
Java_com_example_stockfishchess_engine_StockfishEngine_nativeEvaluatePosition(
    JNIEnv* env,
    jobject /* thiz */,
    jstring fenStr,
    jlong maxThinkTimeMs) {
    std::string fen;
    if (!readJString(env, fenStr, fen) || fen.empty() || fen.size() > kMaxFenLength) {
        LOGE("Invalid FEN parameter in nativeEvaluatePosition");
        return nullptr;
    }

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

    {
        std::lock_guard<std::mutex> bmLock(g_bestMoveMutex);
        g_bestMove.clear();
        g_hasLastScore = false;
        g_lastScoreIsMate = false;
        g_lastScoreValue = 0;
        g_hasSecondScore = false;
        g_secondScoreIsMate = false;
        g_secondScoreValue = 0;
    }

    auto posErr = engine->set_position(fen, {});
    if (posErr.has_value()) {
        LOGE("Invalid FEN rejected by nativeEvaluatePosition");
        return nullptr;
    }

    applyStrengthOptions(*engine, false, 20, -1);
    applyMultiPV(*engine, 2);

    Stockfish::Search::LimitsType limits;
    limits.startTime = Stockfish::now();
    limits.movetime = std::clamp<Stockfish::TimePoint>(
        static_cast<Stockfish::TimePoint>(maxThinkTimeMs), 80, 1500);
    limits.depth = 16;

    engine->go(limits);
    engine->wait_for_search_finished();

    std::string encoded;
    {
        std::lock_guard<std::mutex> bmLock(g_bestMoveMutex);
        if (g_hasLastScore) {
            if (g_lastScoreIsMate) {
                encoded = "mate:" + std::to_string(g_lastScoreValue);
            } else {
                encoded = "cp:" + std::to_string(g_lastScoreValue);
            }
            encoded += "|";
            if (!g_bestMove.empty() && g_bestMove != "(none)") {
                encoded += g_bestMove;
            }
            if (g_hasSecondScore) {
                encoded += "|";
                if (g_secondScoreIsMate) {
                    encoded += "mate:" + std::to_string(g_secondScoreValue);
                } else {
                    encoded += "cp:" + std::to_string(g_secondScoreValue);
                }
            }
        }
    }

    if (encoded.empty()) {
        return nullptr;
    }
    LOGD("nativeEvaluatePosition -> %s", encoded.c_str());
    return env->NewStringUTF(encoded.c_str());
}

JNIEXPORT void JNICALL
Java_com_example_stockfishchess_engine_StockfishEngine_nativeStop(
    JNIEnv* /* env */, jobject /* thiz */) {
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
