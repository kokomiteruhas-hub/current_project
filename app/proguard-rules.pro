# Aturan R8/ProGuard Localify (Phase 7). Hilt, Room, Media3, Coil, dan Compose membawa consumer rules sendiri.

# Nomor baris untuk stack trace crash rilis.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Komponen yang dirujuk manifest/sistem (juga dijaga aapt, ditulis eksplisit agar jelas).
-keep class com.localify.app.playback.MusicService { *; }
-keep class com.localify.app.playback.BluetoothAutoPlayReceiver { *; }
-keep class com.localify.app.widget.LocalifyWidgetProvider { *; }

# Peringatan kelas anotasi opsional pada Guava/Media3 (tidak ada di runtime Android).
-dontwarn org.checkerframework.**
-dontwarn javax.annotation.**
-dontwarn com.google.errorprone.annotations.**
-dontwarn com.google.j2objc.annotations.**

# Jembatan JNI ke mesin Whisper: nama kelas dan method native dirujuk dari kode C++ (JNI_FN); R8 tidak boleh mengubahnya.
-keep class com.localify.app.data.ai.WhisperNative { native <methods>; }
