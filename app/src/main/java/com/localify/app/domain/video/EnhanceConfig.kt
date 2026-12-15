package com.localify.app.domain.video

/** Satu efek enhancement: sakelar sendiri dan intensitas 0..1 (nilai disimpan walau sakelar OFF supaya tidak hilang saat dinyalakan lagi). */
data class EnhanceEffect(val on: Boolean = false, val amount: Float = DEFAULT_AMOUNT) {
    fun coerced(): EnhanceEffect = EnhanceEffect(on, if (amount.isNaN()) DEFAULT_AMOUNT else amount.coerceIn(0f, 1f))

    companion object { const val DEFAULT_AMOUNT = 0.4f }
}

enum class EnhancePreset(val id: String, val label: String) {
    ORIGINAL("original", "Original"), NATURAL("natural", "Natural"), VIVID("vivid", "Vivid"), SHARP("sharp", "Sharp"), LOW_LIGHT("lowlight", "Low Light"), CUSTOM("custom", "Custom");

    companion object {
        fun fromId(id: String?): EnhancePreset = entries.firstOrNull { it.id == id } ?: ORIGINAL
    }
}

/** Nilai yang dikirim ke shader (0 = efek mati). Pipeline GL hanya membaca ini; [mask] memilih varian shader. */
data class EnhanceParams(
    val sharpen: Float = 0f, val denoise: Float = 0f, val contrast: Float = 0f, val color: Float = 0f,
    val brightness: Float = 0f, val gamma: Float = 1f, val mask: Int = 0
) {
    companion object {
        const val SHARPEN = 1; const val DENOISE = 2; const val CONTRAST = 4; const val COLOR = 8; const val BRIGHT_GAMMA = 16
    }
}

/**
 * Konfigurasi Video Enhancement (global, bukan per video). Semua efek OFF secara bawaan. [master] OFF tidak menghapus nilai efek. Mengubah parameter apa pun dari UI
 * lewat fungsi `with…` menjadikan [preset] Custom; hanya [applyPreset] yang menetapkan label preset.
 */
data class EnhanceConfig(
    val master: Boolean = false,
    val preset: EnhancePreset = EnhancePreset.ORIGINAL,
    val sharpen: EnhanceEffect = EnhanceEffect(),
    val denoise: EnhanceEffect = EnhanceEffect(),
    val contrast: EnhanceEffect = EnhanceEffect(),
    val color: EnhanceEffect = EnhanceEffect(),
    /** Brightness dan Gamma satu sakelar dengan dua slider terpisah. Brightness -1..1 (0 netral), Gamma 0,6..1,6 (1 netral). */
    val bgOn: Boolean = false,
    val brightness: Float = 0f,
    val gamma: Float = 1f
) {
    /** Ada efek yang benar-benar mengubah gambar? Master ON dengan semua efek OFF atau netral tidak perlu pipeline GL. */
    val isActive: Boolean get() = master && params().mask != 0

    fun params(): EnhanceParams {
        var mask = 0
        val s = if (sharpen.on && sharpen.amount > 0f) { mask = mask or EnhanceParams.SHARPEN; sharpen.amount } else 0f
        val d = if (denoise.on && denoise.amount > 0f) { mask = mask or EnhanceParams.DENOISE; denoise.amount } else 0f
        val c = if (contrast.on && contrast.amount > 0f) { mask = mask or EnhanceParams.CONTRAST; contrast.amount } else 0f
        val co = if (color.on && color.amount > 0f) { mask = mask or EnhanceParams.COLOR; color.amount } else 0f
        val neutralBg = brightness == 0f && gamma == 1f
        val b = if (bgOn && !neutralBg) { mask = mask or EnhanceParams.BRIGHT_GAMMA; brightness } else 0f
        val g = if (bgOn && !neutralBg) gamma else 1f
        return EnhanceParams(s, d, c, co, b * BRIGHT_SCALE, g, mask)
    }

    fun withMaster(on: Boolean) = copy(master = on)
    fun withSharpen(e: EnhanceEffect) = copy(sharpen = e.coerced(), preset = EnhancePreset.CUSTOM)
    fun withDenoise(e: EnhanceEffect) = copy(denoise = e.coerced(), preset = EnhancePreset.CUSTOM)
    fun withContrast(e: EnhanceEffect) = copy(contrast = e.coerced(), preset = EnhancePreset.CUSTOM)
    fun withColor(e: EnhanceEffect) = copy(color = e.coerced(), preset = EnhancePreset.CUSTOM)
    fun withBg(on: Boolean = bgOn, brightness: Float = this.brightness, gamma: Float = this.gamma) =
        copy(bgOn = on, brightness = clampBrightness(brightness), gamma = clampGamma(gamma), preset = EnhancePreset.CUSTOM)

    /** Menerapkan preset: hanya mengubah nilai efek. Original mematikan semua efek (master tidak berubah); preset lain menyalakan master supaya hasilnya terlihat. */
    fun applyPreset(p: EnhancePreset): EnhanceConfig = when (p) {
        EnhancePreset.CUSTOM -> copy(preset = EnhancePreset.CUSTOM)
        EnhancePreset.ORIGINAL -> reset()
        else -> presetValues(p).copy(master = true, preset = p)
    }

    /** Kembali ke Original: semua efek OFF dan nilai bawaan; master tidak diubah. */
    fun reset(): EnhanceConfig = EnhanceConfig(master = master)

    fun encode(): String = listOf(
        "v1", "m=" + if (master) "1" else "0", "p=" + preset.id,
        "sh=" + e(sharpen), "dn=" + e(denoise), "ct=" + e(contrast), "co=" + e(color),
        "bg=" + (if (bgOn) "1" else "0") + "," + f(brightness) + "," + f(gamma)
    ).joinToString(";")

    private fun e(x: EnhanceEffect) = (if (x.on) "1" else "0") + "," + f(x.amount)
    private fun f(v: Float) = String.format(java.util.Locale.US, "%.3f", v)

    companion object {
        /** Skala brightness UI (-1..1) ke nilai shader (-0,35..0,35). */
        const val BRIGHT_SCALE = 0.35f
        const val GAMMA_MIN = 0.6f
        const val GAMMA_MAX = 1.6f

        fun clampBrightness(v: Float) = if (v.isNaN()) 0f else v.coerceIn(-1f, 1f)
        fun clampGamma(v: Float) = if (v.isNaN()) 1f else v.coerceIn(GAMMA_MIN, GAMMA_MAX)

        /** Nilai preset sedang (bukan maksimum). Efek di luar preset tetap OFF. */
        fun presetValues(p: EnhancePreset): EnhanceConfig = when (p) {
            EnhancePreset.NATURAL -> EnhanceConfig(
                sharpen = EnhanceEffect(true, 0.25f), contrast = EnhanceEffect(true, 0.20f), color = EnhanceEffect(true, 0.25f)
            )
            EnhancePreset.VIVID -> EnhanceConfig(
                sharpen = EnhanceEffect(true, 0.25f), contrast = EnhanceEffect(true, 0.40f), color = EnhanceEffect(true, 0.50f)
            )
            EnhancePreset.SHARP -> EnhanceConfig(
                sharpen = EnhanceEffect(true, 0.55f), denoise = EnhanceEffect(true, 0.20f)
            )
            EnhancePreset.LOW_LIGHT -> EnhanceConfig(
                denoise = EnhanceEffect(true, 0.35f), contrast = EnhanceEffect(true, 0.15f),
                bgOn = true, brightness = 0.35f, gamma = 1.25f
            )
            else -> EnhanceConfig()
        }

        /** Mem-parse nilai tersimpan; apa pun yang rusak atau tak dikenal jatuh ke bawaan (semua OFF). */
        fun parse(stored: String?): EnhanceConfig {
            if (stored.isNullOrBlank()) return EnhanceConfig()
            val parts = stored.split(';')
            if (parts.firstOrNull() != "v1") return EnhanceConfig()
            val kv = parts.drop(1).mapNotNull { p -> p.split('=', limit = 2).takeIf { it.size == 2 }?.let { it[0] to it[1] } }.toMap()
            fun eff(key: String): EnhanceEffect {
                val v = kv[key]?.split(',') ?: return EnhanceEffect()
                return EnhanceEffect(v.getOrNull(0) == "1", v.getOrNull(1)?.toFloatOrNull() ?: EnhanceEffect.DEFAULT_AMOUNT).coerced()
            }
            val bg = kv["bg"]?.split(',')
            return EnhanceConfig(
                master = kv["m"] == "1", preset = EnhancePreset.fromId(kv["p"]),
                sharpen = eff("sh"), denoise = eff("dn"), contrast = eff("ct"), color = eff("co"),
                bgOn = bg?.getOrNull(0) == "1",
                brightness = clampBrightness(bg?.getOrNull(1)?.toFloatOrNull() ?: 0f),
                gamma = clampGamma(bg?.getOrNull(2)?.toFloatOrNull() ?: 1f)
            )
        }
    }
}
