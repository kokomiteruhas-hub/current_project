package com.localify.app.data.kanji

import com.localify.app.domain.lyrics.MorphTokenizer

/**
 * Menyimpan pemecah kata yang sudah dimuat (kamus besar, dimuat sekali). Hasil gagal juga disimpan sampai
 * [release], agar kamus rusak tidak dicoba muat berulang kali. [loader] tidak boleh melempar ke pemanggil.
 */
class TokenizerHolder(private val loader: () -> MorphTokenizer?) {
    private var loaded = false
    private var value: MorphTokenizer? = null

    @Synchronized
    fun get(): MorphTokenizer? {
        if (!loaded) {
            value = try {
                loader()
            } catch (e: Exception) {
                null
            } catch (e: OutOfMemoryError) {
                null
            }
            loaded = true
        }
        return value
    }

    /** Melepas kamus dari memori; pemanggilan [get] berikutnya memuat ulang. */
    @Synchronized
    fun release() {
        loaded = false
        value = null
    }
}
