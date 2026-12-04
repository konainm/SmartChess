#include <jni.h>
#include <android/log.h>
#include <unistd.h>

#include <algorithm>
#include <atomic>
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
#define LOGD(...) __android_log_print(ANDROID_LOG_DEBUG, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace {

std::mutex g_engineMutex;
std::mutex g_bestMoveMutex;
std::unique_ptr<Stockfish::Engine> g_engine;
std::atomic<Stockfish::Engine*> g_engineRaw{nullptr};
std::string g_bestMove;
bool g_staticInitDone = false;

int g_lastDepth = 0;
int g_lastSelDepth = 0;
uint64_t g_lastNodes = 0;
uint64_t g_lastNps = 0;
uint64_t g_lastTimeMs = 0;

void setEngineOption(Stockfish::Engine& engine, const std::string& name, const std::string& value) {
    std::istringstream iss("name " + name + " value " + value);
    engine.get_options().setoption(iss);
}

int computeOptimalHashMB() {
    long pages = sysconf(_SC_PHYS_PAGES);
    long pageSize = sysconf(_SC_PAGE_SIZE);
    if (pages <= 0 || pageSize <= 0) return 64;
    uint64_t totalMB = (static_cast<uint64_t>(pages) * static_cast<uint64_t>(pageSize)) / (1024ULL * 1024ULL);
    if (totalMB >= 10000) return 256;  // 12GB - 16GB+ devices (Pixel 10, S26 Ultra)
    if (totalMB >= 7000) return 128;   // 8GB devices
    if (totalMB >= 3500) return 64;    // 4-6GB devices
    return 32;
}

}  // namespace

extern "C" {

JNIEXPORT jboolean JNICALL
Java_com_example_stockfishchess_engine_StockfishEngine_nativeInit(
    JNIEnv* env, jobject /* thiz */, jstring filesDirPath) {
    std::lock_guard<std::mutex> lock(g_engineMutex);

    const char* rawDir = env->GetStringUTFChars(filesDirPath, nullptr);
    std::string dirStr = rawDir ? rawDir : "";
    if (rawDir) env->ReleaseStringUTFChars(filesDirPath, rawDir);

    if (!g_staticInitDone) {
        Stockfish::Attacks::init();
        Stockfish::Position::init();
        g_staticInitDone = true;
    }

    if (g_engine) {
        g_engineRaw.store(nullptr);
        g_engine->stop();
        g_engine->wait_for_search_finished();
        g_engine.reset();
    }

    std::filesystem::path fakeBinary = std::filesystem::path(dirStr) / "stockfish";
    g_engine = std::make_unique<Stockfish::Engine>(fakeBinary);
    Stockfish::Tune::init(g_engine->get_options());

    g_engine->set_on_bestmove([](std::string_view bestmove, std::string_view /* ponder */) {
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
    g_engine->set_on_verify_network([](std::string_view msg) {
        LOGD("verify_network: %.*s", static_cast<int>(msg.size()), msg.data());
    });
    g_engine->set_on_iter([](const Stockfish::Engine::InfoIter&) {});
    g_engine->set_on_update_no_moves([](const Stockfish::Engine::InfoShort&) {});
    g_engine->set_on_update_full([](const Stockfish::Engine::InfoFull& info) {
        g_lastDepth = info.depth;
        g_lastSelDepth = info.selDepth;
        g_lastNodes = info.nodes;
        g_lastNps = info.nps;
        g_lastTimeMs = info.timeMs;
    });
    g_engine->set_on_start([]() {});

    int cores = std::max(1, static_cast<int>(Stockfish::get_hardware_concurrency()));
    int hashMB = computeOptimalHashMB();
    setEngineOption(*g_engine, "Threads", std::to_string(cores));
    setEngineOption(*g_engine, "Hash", std::to_string(hashMB));

    g_engineRaw.store(g_engine.get());
    LOGD("Stockfish 19 initialized: threads=%d hash=%dMB compiler=%s",
         cores, hashMB, Stockfish::compiler_info().c_str());
    return JNI_TRUE;
}

JNIEXPORT jboolean JNICALL
Java_com_example_stockfishchess_engine_StockfishEngine_nativeLoadNetwork(
    JNIEnv* env, jobject /* thiz */, jstring networkPath) {
    std::lock_guard<std::mutex> lock(g_engineMutex);
    if (!g_engine) return JNI_FALSE;

    const char* rawPath = env->GetStringUTFChars(networkPath, nullptr);
    std::string pathStr = rawPath ? rawPath : "";
    if (rawPath) env->ReleaseStringUTFChars(networkPath, rawPath);

    if (pathStr.empty()) return JNI_FALSE;

    setEngineOption(*g_engine, "EvalFile", pathStr);
    LOGD("Loaded network from %s", pathStr.c_str());
    return JNI_TRUE;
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
    std::lock_guard<std::mutex> lock(g_engineMutex);
    if (!g_engine) {
        LOGE("Engine not initialized in nativeGetBestMove");
        return nullptr;
    }

    const char* rawFen = env->GetStringUTFChars(fenStr, nullptr);
    std::string fen = rawFen ? rawFen : "";
    if (rawFen) env->ReleaseStringUTFChars(fenStr, rawFen);

    {
        std::lock_guard<std::mutex> bmLock(g_bestMoveMutex);
        g_bestMove.clear();
    }
    g_lastDepth = 0;
    g_lastSelDepth = 0;
    g_lastNodes = 0;
    g_lastNps = 0;
    g_lastTimeMs = 0;

    auto posErr = g_engine->set_position(fen, {});
    if (posErr.has_value()) {
        LOGE("Invalid FEN in set_position: %s", fen.c_str());
        return nullptr;
    }

    int cores = std::max(1, static_cast<int>(Stockfish::get_hardware_concurrency()));
    int clampedElo = std::clamp(static_cast<int>(elo), 500, 3650);

    Stockfish::Search::LimitsType limits;
    limits.startTime = Stockfish::now();

    if (isUnlimited) {
        // Virtual clock pool so Stockfish's TimeManagement thinks ~2-3s on normal moves
        // and automatically extends up to ~12-15s when a tactical move needs deeper evaluation.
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
        limits.time[Stockfish::WHITE] = std::min<Stockfish::TimePoint>(limits.time[Stockfish::WHITE], static_cast<Stockfish::TimePoint>(maxThinkTimeMs));
        limits.time[Stockfish::BLACK] = std::min<Stockfish::TimePoint>(limits.time[Stockfish::BLACK], static_cast<Stockfish::TimePoint>(maxThinkTimeMs));
        limits.movetime = maxThinkTimeMs;
    }

    if (clampedElo > Stockfish::Search::Skill::HighestElo) {
        // Above UCI_Elo cap (3190): uncapped max strength using adaptive time management
        setEngineOption(*g_engine, "UCI_LimitStrength", "false");
        setEngineOption(*g_engine, "Skill Level", "20");
        limits.depth = 0;
    } else if (clampedElo >= Stockfish::Search::Skill::LowestElo) {
        // 1320..3190: use Stockfish UCI_Elo + proportional depth
        int uciElo = std::clamp(clampedElo, Stockfish::Search::Skill::LowestElo, Stockfish::Search::Skill::HighestElo);
        setEngineOption(*g_engine, "UCI_LimitStrength", "true");
        setEngineOption(*g_engine, "UCI_Elo", std::to_string(uciElo));
        limits.depth = 4 + (clampedElo - 1320) * 14 / (3190 - 1320);
    } else if (clampedElo <= 500) {
        // Min setting: lowest possible depth (depth 1) and lowest Skill Level
        setEngineOption(*g_engine, "UCI_LimitStrength", "false");
        setEngineOption(*g_engine, "Skill Level", "0");
        limits.time[Stockfish::WHITE] = 0;
        limits.time[Stockfish::BLACK] = 0;
        limits.inc[Stockfish::WHITE] = 0;
        limits.inc[Stockfish::BLACK] = 0;
        limits.depth = 1;
    } else {
        // 501..1319: low Skill Level + shallow depth
        int skill = std::clamp((clampedElo - 500) * 10 / (1320 - 500), 0, 10);
        setEngineOption(*g_engine, "UCI_LimitStrength", "false");
        setEngineOption(*g_engine, "Skill Level", std::to_string(skill));
        limits.depth = std::clamp(1 + (clampedElo - 500) / 250, 1, 4);
    }

    LOGD("Searching FEN=%s elo=%d depthLimit=%d wtime=%lld btime=%lld unlimited=%d cores=%d",
         fen.c_str(),
         clampedElo,
         limits.depth,
         static_cast<long long>(limits.time[Stockfish::WHITE]),
         static_cast<long long>(limits.time[Stockfish::BLACK]),
         isUnlimited ? 1 : 0,
         cores);

    g_engine->go(limits);
    g_engine->wait_for_search_finished();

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

JNIEXPORT void JNICALL
Java_com_example_stockfishchess_engine_StockfishEngine_nativeStop(
    JNIEnv* /* env */, jobject /* thiz */) {
    Stockfish::Engine* engine = g_engineRaw.load();
    if (engine) {
        engine->stop();
    }
}

JNIEXPORT void JNICALL
Java_com_example_stockfishchess_engine_StockfishEngine_nativeDestroy(
    JNIEnv* /* env */, jobject /* thiz */) {
    Stockfish::Engine* raw = g_engineRaw.exchange(nullptr);
    if (raw) {
        raw->stop();
    }
    std::lock_guard<std::mutex> lock(g_engineMutex);
    if (g_engine) {
        g_engine->wait_for_search_finished();
        g_engine.reset();
    }
}

}  // extern "C"
