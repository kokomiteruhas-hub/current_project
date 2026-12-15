# Localify - build native libwhisper (Phase 8).
# Engine whisper.cpp hanya untuk arm64-v8a (P-22 T9 Opsi B). ABI lain = STUB JNI (instal tetap berhasil).
cmake_minimum_required(VERSION 3.22.1)
project(localify_native C CXX)

# Mesin inferensi selalu dioptimalkan penuh, juga pada varian debug: tanpa ini ggml berjalan tanpa
# optimisasi dan sangat lambat (keputusan pemilik 2026-11-15). Tidak memengaruhi kode Kotlin.
set(CMAKE_C_FLAGS_DEBUG "-O3 -DNDEBUG")
set(CMAKE_CXX_FLAGS_DEBUG "-O3 -DNDEBUG")

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

add_library(localify_whisper SHARED
    localify_whisper_jni.cpp
    localify_whisper_core.cpp)

# LOCALIFY_FORCE_ENGINE=ON hanya untuk uji host (x86_64 Linux), bukan untuk APK.
option(LOCALIFY_FORCE_ENGINE "uji host: kompilasi engine pada ABI non-arm64" OFF)

if (ANDROID_ABI STREQUAL "arm64-v8a" OR LOCALIFY_FORCE_ENGINE)
    set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)
    set(WHISPER_BUILD_TESTS OFF CACHE BOOL "" FORCE)
    set(WHISPER_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
    set(WHISPER_BUILD_SERVER OFF CACHE BOOL "" FORCE)
    set(GGML_OPENMP OFF CACHE BOOL "" FORCE)
    set(GGML_LLAMAFILE OFF CACHE BOOL "" FORCE)
    set(GGML_NATIVE OFF CACHE BOOL "" FORCE)      # larangan -march perangkat-spesifik (P-22 §3.2)
    add_subdirectory(third_party/whisper.cpp whisper_build EXCLUDE_FROM_ALL)
    target_link_libraries(localify_whisper PRIVATE whisper)
    target_compile_definitions(localify_whisper PRIVATE LOCALIFY_WITH_WHISPER=1)
    target_include_directories(localify_whisper PRIVATE third_party/whisper.cpp/include third_party/whisper.cpp/ggml/include)
endif()

if (NOT ANDROID)
    # uji host JNI (tests_host/jni): header JNI dari JDK
    find_package(JNI REQUIRED)
    target_include_directories(localify_whisper PRIVATE ${JNI_INCLUDE_DIRS})
endif()

if (ANDROID)
    find_library(log-lib log)
    target_link_libraries(localify_whisper PRIVATE ${log-lib})
    # 16 KB (K4): NDK r27 butuh flag eksplisit; diverifikasi dengan llvm-objdump -p | grep LOAD (align 2**14).
    target_link_options(localify_whisper PRIVATE -Wl,-z,max-page-size=16384)
endif()
