package com.localify.app.feature.home

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.localify.app.domain.repository.VideoItem
import com.localify.app.domain.video.ThumbnailQuality
import com.localify.app.feature.video.VideoLibraryViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/**
 * Menyaring video untuk header Home: thumbnail-nya harus ada dan tidak "kosong hitam". Memeriksa secukupnya (acak, berhenti setelah
 * cukup yang lolos) agar tidak membuat thumbnail seluruh library; hasil per video disimpan selama proses hidup.
 *
 * Pemeriksaan dilakukan bertahap (satu per satu, jeda singkat setiap [BATCH] pembuatan thumbnail baru) dengan anggaran [MAX_CHECKS] per
 * pemanggilan, sehingga CPU tidak penuh saat aplikasi dibuka, tetapi kolam tidak lagi dibatasi hanya 8 video. Bila anggaran habis
 * sebelum cukup lolos, hasil sementara dikembalikan dan pemanggilan berikutnya melanjutkan (verdict tersimpan).
 */
object FeaturedVideoVetter {
    private val verdicts = ConcurrentHashMap<String, Boolean>()
    const val ENOUGH = 16 // cukup untuk pilihan yang bervariasi; naik mengikuti jumlah slot (lihat [wantFor])
    private const val MAX_CHECKS = 48 // pembuatan thumbnail baru per pemanggilan
    private const val BATCH = 4 // jeda singkat setiap sekian pemeriksaan baru
    private const val BATCH_PAUSE_MS = 40L
    private const val START_DELAY_MS = 1_200L // beri waktu layar pertama selesai digambar dulu

    /** Jumlah video lolos yang dikumpulkan: minimal [ENOUGH], dan sedikitnya dua kali jumlah slot agar pilihan tetap bervariasi. */
    fun wantFor(slotCount: Int): Int = maxOf(ENOUGH, slotCount * 2)

    // Hasil penyaringan dipakai ulang selama jumlah video tidak berubah dan sudah lengkap, supaya daftar tidak teracak ulang (pilihan
    // header ikut goyah) tiap data video berubah, misalnya hitungan putar.
    private var cachedIds: Set<String>? = null
    private var cachedForCount = -1
    private var cachedWant = 0

    suspend fun vet(videos: List<VideoItem>, vm: VideoLibraryViewModel, want: Int = ENOUGH): List<VideoItem> = withContext(Dispatchers.IO) {
        if (cachedIds == null) kotlinx.coroutines.delay(START_DELAY_MS)
        cachedIds?.let { ids -> if (cachedForCount == videos.size && cachedWant >= want) return@withContext videos.filter { it.id in ids && !it.isMissing && it.playable } }
        val usable = videos.filter { !it.isMissing && it.playable }
        // Video panjang (> 5 menit) didahulukan diperiksa agar rekomendasi selalu punya kandidat panjang bila ada.
        val candidates = (usable.filter { it.durationMs > com.localify.app.domain.home.FeaturedPicker.LONG_VIDEO_MS }.shuffled().take(12) + usable.shuffled()).distinctBy { it.id }
        val passed = ArrayList<VideoItem>()
        var checks = 0
        var unchecked = false
        for (v in candidates) {
            if (passed.size >= want) break
            val known = verdicts[v.id]
            val ok = known ?: run {
                if (checks >= MAX_CHECKS) { unchecked = true; return@run null }
                checks++
                val good = isGoodThumbnail(vm.thumbnail(v.id))
                verdicts[v.id] = good
                if (checks % BATCH == 0) kotlinx.coroutines.delay(BATCH_PAUSE_MS)
                good
            }
            if (ok == true) passed += v
        }
        // Lengkap bila cukup yang lolos atau semua kandidat sudah diperiksa; selain itu jangan dikunci agar bisa dilanjutkan.
        if (passed.size >= want || !unchecked) {
            cachedIds = passed.mapTo(HashSet()) { it.id }
            cachedForCount = videos.size
            cachedWant = want
        }
        passed
    }

    private fun isGoodThumbnail(path: String?): Boolean {
        if (path == null) return false
        val opts = BitmapFactory.Options().apply { inSampleSize = 8 }
        val bmp = BitmapFactory.decodeFile(path, opts) ?: return false
        val small = Bitmap.createScaledBitmap(bmp, 16, 16, true)
        val px = IntArray(16 * 16)
        small.getPixels(px, 0, 16, 0, 0, 16, 16)
        if (small !== bmp) small.recycle()
        bmp.recycle()
        val lumas = IntArray(px.size) {
            val p = px[it]
            ((0.299 * ((p shr 16) and 0xFF)) + (0.587 * ((p shr 8) and 0xFF)) + (0.114 * (p and 0xFF))).toInt()
        }
        return !ThumbnailQuality.isBlank(lumas)
    }
}
