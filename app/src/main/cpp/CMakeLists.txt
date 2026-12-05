cmake_minimum_required(VERSION 3.22.1)
project("stockfish_jni")

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

set(STOCKFISH_DIR "${CMAKE_CURRENT_SOURCE_DIR}/stockfish")

set(STOCKFISH_SOURCES
    "${STOCKFISH_DIR}/attacks.cpp"
    "${STOCKFISH_DIR}/benchmark.cpp"
    "${STOCKFISH_DIR}/bitboard.cpp"
    "${STOCKFISH_DIR}/engine.cpp"
    "${STOCKFISH_DIR}/evaluate.cpp"
    "${STOCKFISH_DIR}/memory.cpp"
    "${STOCKFISH_DIR}/misc.cpp"
    "${STOCKFISH_DIR}/movegen.cpp"
    "${STOCKFISH_DIR}/movepick.cpp"
    "${STOCKFISH_DIR}/position.cpp"
    "${STOCKFISH_DIR}/score.cpp"
    "${STOCKFISH_DIR}/search.cpp"
    "${STOCKFISH_DIR}/thread.cpp"
    "${STOCKFISH_DIR}/timeman.cpp"
    "${STOCKFISH_DIR}/tt.cpp"
    "${STOCKFISH_DIR}/tune.cpp"
    "${STOCKFISH_DIR}/uci.cpp"
    "${STOCKFISH_DIR}/ucioption.cpp"
    "${STOCKFISH_DIR}/syzygy/tbprobe.cpp"
    "${STOCKFISH_DIR}/nnue/nnue_accumulator.cpp"
    "${STOCKFISH_DIR}/nnue/nnue_misc.cpp"
    "${STOCKFISH_DIR}/nnue/network.cpp"
    "${STOCKFISH_DIR}/nnue/features/half_ka_v2_hm.cpp"
    "${STOCKFISH_DIR}/nnue/features/full_threats.cpp"
    "${STOCKFISH_DIR}/nnue/features/pp_3wide.cpp"
)

# Small runtime CPU feature detector
add_library(stockfish_cpu SHARED stockfish_cpu.cpp)
target_compile_options(stockfish_cpu PRIVATE -fvisibility=hidden)
target_link_options(stockfish_cpu PRIVATE
    "-Wl,-z,max-page-size=16384"
    "-Wl,-z,relro,-z,now"
)

find_library(log-lib log)

function(configure_stockfish_target TARGET_NAME)
    target_include_directories(${TARGET_NAME} PRIVATE "${STOCKFISH_DIR}")
    target_compile_definitions(${TARGET_NAME} PRIVATE
        IS_64BIT
        NNUE_EMBEDDING_OFF
        USE_POPCNT
        NDEBUG
    )
    target_compile_options(${TARGET_NAME} PRIVATE
        -O3
        -flto=thin
        -fno-exceptions
        -fvisibility=hidden
        -Wall
        -Wno-unused-parameter
        -Wno-missing-field-initializers
    )
    target_link_options(${TARGET_NAME} PRIVATE
        "-flto=thin"
        "-Wl,-z,max-page-size=16384"
        "-Wl,-z,relro,-z,now"
    )
    target_link_libraries(${TARGET_NAME} ${log-lib})
endfunction()

# Universal baseline library (NEON on arm64, SSE4.1 on x86_64)
add_library(stockfish_neon SHARED
    stockfish_jni.cpp
    ${STOCKFISH_SOURCES}
)
configure_stockfish_target(stockfish_neon)

if(ANDROID_ABI STREQUAL "arm64-v8a")
    target_compile_definitions(stockfish_neon PRIVATE USE_NEON=8)

    # High-performance ARMv8.2-A + DotProd library (Snapdragon 8 Elite, Tensor G1-G5, etc.)
    add_library(stockfish_dotprod SHARED
        stockfish_jni.cpp
        ${STOCKFISH_SOURCES}
    )
    configure_stockfish_target(stockfish_dotprod)
    target_compile_definitions(stockfish_dotprod PRIVATE USE_NEON=8 USE_NEON_DOTPROD)
    target_compile_options(stockfish_dotprod PRIVATE -march=armv8.2-a+dotprod)
elseif(ANDROID_ABI STREQUAL "x86_64")
    target_compile_definitions(stockfish_neon PRIVATE USE_SSE2 USE_SSSE3 USE_SSE41)
    target_compile_options(stockfish_neon PRIVATE -msse4.1 -mpopcnt)
endif()
