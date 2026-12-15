package com.localify.app.domain.model

enum class EqualizerStatus {
    /** Belum ada sesi audio (putar lagu dulu). */
    NotReady,

    /** Perangkat/driver tidak menyediakan efek equalizer. */
    Unsupported,
    Ready
}

data class EqualizerBand(val index: Int, val centerFreqHz: Int, val levelMillibel: Int)

data class EqualizerState(
    val status: EqualizerStatus = EqualizerStatus.NotReady,
    val enabled: Boolean = false,
    val minLevel: Int = 0,
    val maxLevel: Int = 0,
    val bands: List<EqualizerBand> = emptyList(),
    val presets: List<String> = emptyList(),
    /** -1 = kustom. */
    val currentPreset: Int = -1,
    /** Preamp digital (dB, <= 0) yang sedang dipakai untuk headroom EQ; 0 bila EQ mati. */
    val preampDb: Float = 0f,
    /** Mode "Pertahankan keras suara" (preamp lebih ringan). */
    val keepLoudness: Boolean = false
)

/** Satu efek audio opsional (bass, spasial, penguat volume). */
data class EffectState(
    /** Efek disediakan driver/perangkat. */
    val available: Boolean = false,
    val enabled: Boolean = false,
    /** Kekuatan 0..1000 (bass, spasial) atau gain dalam milibel (penguat volume). */
    val value: Int = 0,
    /** false = driver hanya mendukung hidup/mati (tanpa kekuatan yang bisa diatur). */
    val adjustable: Boolean = true
)

/** Efek audio tambahan di luar equalizer. [ready] false = belum ada sesi audio (putar lagu dulu). */
data class AudioEffectsState(
    val ready: Boolean = false,
    val bass: EffectState = EffectState(),
    val spatial: EffectState = EffectState(),
    val loudness: EffectState = EffectState(),
    /** Mode Spasial terpilih (lihat SpatialMode) dan mode yang didukung driver (Otomatis selalu ada). */
    val spatialMode: Int = 0,
    val spatialModes: List<Int> = emptyList(),
    /** Saklar induk "Efek suara": mati = semua efek Localify ditahan sementara (pilihan masing-masing tetap tersimpan). */
    val master: Boolean = true
)
