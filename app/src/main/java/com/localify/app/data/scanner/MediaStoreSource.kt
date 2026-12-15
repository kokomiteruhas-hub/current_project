package com.localify.app.data.scanner

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import com.localify.app.domain.scanner.CanonicalKey
import com.localify.app.domain.scanner.DiscoveredMedia
import com.localify.app.domain.scanner.MediaKind
import com.localify.app.domain.scanner.SourceFlags
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import javax.inject.Inject

/** Izin baca media sesuai versi Android (SCANNER_DESIGN bagian 6). */
object MediaStoreAccess {
    fun requiredPermission(): String =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Manifest.permission.READ_MEDIA_AUDIO
        else Manifest.permission.READ_EXTERNAL_STORAGE

    fun hasPermission(context: Context): Boolean = granted(context, requiredPermission())

    /** Izin yang diminta untuk video: Android 14+ juga meminta akses sebagian (READ_MEDIA_VISUAL_USER_SELECTED). */
    fun videoPermissions(): Array<String> = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE ->
            arrayOf(Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> arrayOf(Manifest.permission.READ_MEDIA_VIDEO)
        else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }

    /** Akses video penuh (Android 14+: bukan hanya yang dipilih pengguna). */
    fun hasFullVideoPermission(context: Context): Boolean = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> granted(context, Manifest.permission.READ_MEDIA_VIDEO)
        else -> granted(context, Manifest.permission.READ_EXTERNAL_STORAGE)
    }

    /** Android 14+: pengguna hanya memberi akses ke sebagian video, jadi daftar tidak lengkap. */
    fun hasPartialVideoPermission(context: Context): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
            !hasFullVideoPermission(context) && granted(context, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)

    fun hasAnyVideoPermission(context: Context): Boolean =
        hasFullVideoPermission(context) || hasPartialVideoPermission(context)

    private fun granted(context: Context, permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
}

/** Hasil pencacahan MediaStore. [complete] false = gagal/izin tidak ada: jangan menandai apa pun hilang. */
class StoreEnumeration(val items: List<DiscoveredMedia>, val complete: Boolean)

/**
 * Pencacah cepat media di penyimpanan bersama lewat MediaStore. Hanya membaca daftar (id, nama, ukuran, waktu ubah,
 * mime, durasi, lokasi; video juga lebar dan tinggi); metadata tag audio tetap diekstrak oleh [MetadataExtractor] untuk
 * item baru (nilai tag MediaStore bergantung vendor). Tidak mengubah database.
 */
class MediaStoreSource @Inject constructor(@ApplicationContext private val context: Context) {

    suspend fun enumerate(kind: MediaKind = MediaKind.AUDIO): StoreEnumeration {
        val allowed = if (kind == MediaKind.AUDIO) MediaStoreAccess.hasPermission(context) else MediaStoreAccess.hasAnyVideoPermission(context)
        if (!allowed) return StoreEnumeration(emptyList(), complete = false)
        val sdk = Build.VERSION.SDK_INT
        val video = kind == MediaKind.VIDEO
        val collection: Uri = if (video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val projection = ArrayList<String>().apply {
            add(MediaStore.MediaColumns._ID)
            add(MediaStore.MediaColumns.DISPLAY_NAME)
            add(MediaStore.MediaColumns.SIZE)
            add(MediaStore.MediaColumns.DATE_MODIFIED)
            add(MediaStore.MediaColumns.MIME_TYPE)
            add(MediaStore.MediaColumns.DURATION)
            if (video) {
                add(MediaStore.MediaColumns.WIDTH)
                add(MediaStore.MediaColumns.HEIGHT)
            }
            if (sdk >= Build.VERSION_CODES.Q) {
                add(MediaStore.MediaColumns.RELATIVE_PATH)
                add(MediaStore.MediaColumns.VOLUME_NAME)
            } else {
                @Suppress("DEPRECATION") add(MediaStore.MediaColumns.DATA)
            }
        }.toTypedArray()
        // Audio: nada dering/notifikasi/alarm bukan musik. Keduanya: entri sedang ditulis (pending) atau di sampah dilewati.
        val selection = buildString {
            val clauses = ArrayList<String>()
            if (!video) {
                clauses += "${MediaStore.Audio.Media.IS_RINGTONE} = 0"
                clauses += "${MediaStore.Audio.Media.IS_NOTIFICATION} = 0"
                clauses += "${MediaStore.Audio.Media.IS_ALARM} = 0"
            }
            if (sdk >= Build.VERSION_CODES.Q) clauses += "${MediaStore.MediaColumns.IS_PENDING} = 0"
            if (sdk >= Build.VERSION_CODES.R) clauses += "${MediaStore.MediaColumns.IS_TRASHED} = 0"
            append(clauses.joinToString(" AND "))
        }.ifEmpty { null }
        val items = ArrayList<DiscoveredMedia>()
        try {
            val cursor = context.contentResolver.query(collection, projection, selection, null, null)
                ?: return StoreEnumeration(emptyList(), complete = false)
            cursor.use { c ->
                val iId = c.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                val iName = c.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                val iSize = c.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
                val iMod = c.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_MODIFIED)
                val iMime = c.getColumnIndexOrThrow(MediaStore.MediaColumns.MIME_TYPE)
                val iDur = c.getColumnIndexOrThrow(MediaStore.MediaColumns.DURATION)
                val iW = if (video) c.getColumnIndexOrThrow(MediaStore.MediaColumns.WIDTH) else -1
                val iH = if (video) c.getColumnIndexOrThrow(MediaStore.MediaColumns.HEIGHT) else -1
                val iRel = if (sdk >= Build.VERSION_CODES.Q) c.getColumnIndexOrThrow(MediaStore.MediaColumns.RELATIVE_PATH) else -1
                val iVol = if (sdk >= Build.VERSION_CODES.Q) c.getColumnIndexOrThrow(MediaStore.MediaColumns.VOLUME_NAME) else -1
                @Suppress("DEPRECATION")
                val iData = if (sdk < Build.VERSION_CODES.Q) c.getColumnIndexOrThrow(MediaStore.MediaColumns.DATA) else -1
                var n = 0
                while (c.moveToNext()) {
                    if (++n % 200 == 0) currentCoroutineContext().ensureActive()
                    val name = c.getString(iName) ?: continue
                    val mime = c.getString(iMime)
                    if (video) { if (!isSupportedVideo(name, mime)) continue } else if (!isSupportedAudio(name, mime)) continue
                    val id = c.getLong(iId)
                    var volume: String? = null
                    var relative: String? = null
                    if (iRel >= 0) {
                        volume = CanonicalKey.normalizeVolume(c.getString(iVol))
                        relative = CanonicalKey.normalizePath(c.getString(iRel))
                    } else if (iData >= 0) {
                        val loc = CanonicalKey.locationFromLegacyDataPath(c.getString(iData))
                        volume = loc?.volume
                        relative = loc?.relativePath
                    }
                    items += DiscoveredMedia(
                        kind = kind,
                        source = SourceFlags.MEDIASTORE,
                        volume = volume,
                        relativePath = relative,
                        displayName = name,
                        mimeType = mime,
                        sizeBytes = c.getLong(iSize),
                        modifiedMs = c.getLong(iMod) * 1000L,
                        durationMs = c.getLong(iDur).takeIf { it > 0 },
                        uri = ContentUris.withAppendedId(collection, id).toString(),
                        mediaStoreId = id,
                        width = if (iW >= 0) c.getInt(iW).takeIf { it > 0 } else null,
                        height = if (iH >= 0) c.getInt(iH).takeIf { it > 0 } else null
                    )
                }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            // Izin dicabut di tengah jalan, kolom tidak ada di vendor tertentu, dsb.: hasil tidak lengkap.
            return StoreEnumeration(emptyList(), complete = false)
        }
        return StoreEnumeration(items, complete = true)
    }
}
