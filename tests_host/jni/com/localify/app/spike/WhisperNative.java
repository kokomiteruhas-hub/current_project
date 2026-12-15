package com.localify.app.spike;
// CERMIN Java (uji host saja) dari WhisperNative.kt: tanda tangan native identik, agar JNI asli diuji di JVM host.
public final class WhisperNative {
    static { System.loadLibrary("localify_whisper"); }
    public static native int nativeEngineAvailable();
    public static native String nativeEngineInfo();
    public static native int nativeCheckHeader(String path);
    public static native long nativeInit(String path);
    public static native int nativeLastError();
    public static native String nativeLastLog();
    public static native void nativeClearLog();
    public static native void nativeFree(long h);
    public static native int nativeTranscribe(long h, float[] pcm, String lang, int threads);
    public static native void nativeCancel(long h);
    public static native int nativeProgress(long h);
    public static native String nativeRunStats(long h);
    public static native int nativeSegCount(long h);
    public static native long nativeSegT0(long h, int i);
    public static native long nativeSegT1(long h, int i);
    public static native byte[] nativeSegTextUtf8(long h, int i);
}
