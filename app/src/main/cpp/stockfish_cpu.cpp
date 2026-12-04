#include <jni.h>

#if defined(__aarch64__)
#include <sys/auxv.h>
#include <asm/hwcap.h>
#ifndef HWCAP_ASIMDDP
#define HWCAP_ASIMDDP (1 << 20)
#endif
#endif

extern "C" JNIEXPORT jboolean JNICALL
Java_com_example_stockfishchess_engine_StockfishEngine_nativeHasDotProd(
    JNIEnv* /* env */, jobject /* thiz */) {
#if defined(__aarch64__)
    unsigned long hwcap = getauxval(AT_HWCAP);
    return (hwcap & HWCAP_ASIMDDP) != 0 ? JNI_TRUE : JNI_FALSE;
#else
    return JNI_FALSE;
#endif
}
