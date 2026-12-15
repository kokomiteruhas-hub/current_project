// JNI tipis (Spike 8.0). Kelas Kotlin: com.localify.app.data.ai.WhisperNative
#include <jni.h>
#include <string>
#include "localify_whisper_core.h"

#define JNI_FN(name) Java_com_localify_app_data_ai_WhisperNative_##name

static lw::Ctx* C(jlong h) { return reinterpret_cast<lw::Ctx*>(h); }

static std::string jstr(JNIEnv* env, jstring s) {
    if (!s) return "";
    const char* c = env->GetStringUTFChars(s, nullptr);
    std::string r = c ? c : "";
    if (c) env->ReleaseStringUTFChars(s, c);
    return r;
}

extern "C" {

JNIEXPORT jint JNICALL JNI_FN(nativeEngineAvailable)(JNIEnv*, jclass) { return lw::engine_available(); }

JNIEXPORT jstring JNICALL JNI_FN(nativeEngineInfo)(JNIEnv* env, jclass) {
    return env->NewStringUTF(lw::engine_info().c_str());
}

JNIEXPORT jint JNICALL JNI_FN(nativeCheckHeader)(JNIEnv* env, jclass, jstring path) {
    return lw::check_header(jstr(env, path).c_str(), nullptr);
}

// Mengembalikan handle buram: 0 = GAGAL (alasan: nativeLastError()/nativeLastLog()); selain 0 = sukses.
// PENTING (perbaikan bug Spike B-1): handle adalah pointer; di Android 11+ arm64 pointer heap ber-tag di byte
// teratas (mis. 0xb4...) sehingga NEGATIF sebagai jlong. Jangan pernah menguji "> 0" dan jangan menumpangkan
// kode galat pada nilai balik yang sama.
JNIEXPORT jlong JNICALL JNI_FN(nativeInit)(JNIEnv* env, jclass, jstring path) {
    int err = 0;
    lw::Ctx* c = lw::init(jstr(env, path).c_str(), &err);
    return reinterpret_cast<jlong>(c);   // nullptr -> 0
}

JNIEXPORT jint JNICALL JNI_FN(nativeLastError)(JNIEnv*, jclass) { return lw::last_error(); }
JNIEXPORT jstring JNICALL JNI_FN(nativeLastLog)(JNIEnv* env, jclass) {
    // Log bisa memuat byte non-UTF-8 termodifikasi -> saring ke ASCII agar NewStringUTF aman.
    std::string s = lw::last_log();
    for (char& ch : s) { unsigned char u = static_cast<unsigned char>(ch); if (u >= 0x80 || (u < 0x20 && ch != '\n' && ch != '\t')) ch = '?'; }
    return env->NewStringUTF(s.c_str());
}
JNIEXPORT void JNICALL JNI_FN(nativeClearLog)(JNIEnv*, jclass) { lw::clear_log(); }

JNIEXPORT void JNICALL JNI_FN(nativeFree)(JNIEnv*, jclass, jlong h) { lw::free_ctx(C(h)); }

JNIEXPORT jint JNICALL JNI_FN(nativeTranscribe)(JNIEnv* env, jclass, jlong h, jfloatArray pcm, jstring lang, jint threads) {
    if (!pcm) return lw::BAD_ARG;
    jsize n = env->GetArrayLength(pcm);
    jfloat* data = env->GetFloatArrayElements(pcm, nullptr);
    if (!data) return lw::BAD_ARG;
    int rc = lw::transcribe(C(h), data, static_cast<int>(n), jstr(env, lang).c_str(), threads);
    env->ReleaseFloatArrayElements(pcm, data, JNI_ABORT);
    return rc;
}

JNIEXPORT void JNICALL JNI_FN(nativeCancel)(JNIEnv*, jclass, jlong h) { lw::cancel(C(h)); }
JNIEXPORT jint JNICALL JNI_FN(nativeProgress)(JNIEnv*, jclass, jlong h) { return lw::progress(C(h)); }
JNIEXPORT jstring JNICALL JNI_FN(nativeRunStats)(JNIEnv* env, jclass, jlong h) {
    return env->NewStringUTF(lw::run_stats(C(h)).c_str());   // ASCII murni (dibangun dari angka)
}
JNIEXPORT jint JNICALL JNI_FN(nativeSegCount)(JNIEnv*, jclass, jlong h) { return lw::seg_count(C(h)); }
JNIEXPORT jlong JNICALL JNI_FN(nativeSegT0)(JNIEnv*, jclass, jlong h, jint i) { return lw::seg_t0(C(h), i); }
JNIEXPORT jlong JNICALL JNI_FN(nativeSegT1)(JNIEnv*, jclass, jlong h, jint i) { return lw::seg_t1(C(h), i); }
// Teks segmen dikembalikan sebagai byte UTF-8 mentah: NewStringUTF memakai "Modified UTF-8" dan dapat
// abort pada karakter 4-byte (emoji/simbol musik) atau UTF-8 terpotong dari model.
JNIEXPORT jbyteArray JNICALL JNI_FN(nativeSegTextUtf8)(JNIEnv* env, jclass, jlong h, jint i) {
    std::string t = lw::seg_text(C(h), i);
    jbyteArray a = env->NewByteArray(static_cast<jsize>(t.size()));
    if (a && !t.empty()) env->SetByteArrayRegion(a, 0, static_cast<jsize>(t.size()), reinterpret_cast<const jbyte*>(t.data()));
    return a;
}

JNIEXPORT void JNICALL JNI_FN(nativeSetTokenTimestamps)(JNIEnv*, jclass, jlong h, jboolean enabled) {
    lw::set_token_timestamps(C(h), enabled == JNI_TRUE);
}
JNIEXPORT jint JNICALL JNI_FN(nativeTokCount)(JNIEnv*, jclass, jlong h, jint seg) { return lw::tok_count(C(h), seg); }
JNIEXPORT jlong JNICALL JNI_FN(nativeTokT0)(JNIEnv*, jclass, jlong h, jint seg, jint j) { return lw::tok_t0(C(h), seg, j); }
JNIEXPORT jlong JNICALL JNI_FN(nativeTokT1)(JNIEnv*, jclass, jlong h, jint seg, jint j) { return lw::tok_t1(C(h), seg, j); }
// Byte UTF-8 mentah per token: karakter multi-byte bisa terpotong antar token, jadi penggabungan dilakukan di Kotlin.
JNIEXPORT jbyteArray JNICALL JNI_FN(nativeTokTextUtf8)(JNIEnv* env, jclass, jlong h, jint seg, jint j) {
    std::string t = lw::tok_text(C(h), seg, j);
    jbyteArray a = env->NewByteArray(static_cast<jsize>(t.size()));
    if (a && !t.empty()) env->SetByteArrayRegion(a, 0, static_cast<jsize>(t.size()), reinterpret_cast<const jbyte*>(t.data()));
    return a;
}

}  // extern "C"
