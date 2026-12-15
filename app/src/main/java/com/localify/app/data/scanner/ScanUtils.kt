package com.localify.app.data.scanner

import java.security.MessageDigest

private val SUPPORTED_EXTENSIONS = setOf("mp3", "flac", "wav", "m4a", "aac", "ogg", "opus")
/** Wadah video yang dikenali pemindai; bisa-tidaknya DIPUTAR ditentukan codec (lihat VideoPlayability). */
private val SUPPORTED_VIDEO_EXTENSIONS = setOf("mp4", "m4v", "mkv", "webm", "3gp", "3g2", "mov", "avi", "flv")
private val IGNORED_MIME_TYPES = setOf(
    "audio/x-mpegurl", "audio/mpegurl", "audio/x-scpls", "application/vnd.apple.mpegurl"
)

fun fileExtension(name: String): String = name.substringAfterLast('.', "").lowercase()

/**
 * Format yang dikenali pemindai. Mampu/tidaknya DIPUTAR tetap bergantung decoder perangkat
 * (diperiksa saat playback, Phase 3).
 */
fun isSupportedAudio(displayName: String, mimeType: String?): Boolean {
    if (fileExtension(displayName) in SUPPORTED_EXTENSIONS) return true
    return mimeType != null && mimeType.startsWith("audio/") && mimeType !in IGNORED_MIME_TYPES
}

fun titleFromFileName(name: String): String = name.substringBeforeLast('.', name).ifBlank { name }

fun normalizeName(value: String): String = value.trim().lowercase()

/** "3/12" -> 3 */
fun parseTrackNumber(raw: String?): Int? =
    raw?.substringBefore('/')?.trim()?.toIntOrNull()?.takeIf { it > 0 }

/** "2019-05-01" -> 2019 */
fun parseYear(raw: String?): Int? =
    Regex("\\d{4}").find(raw ?: "")?.value?.toIntOrNull()?.takeIf { it in 1000..2999 }

fun sha1Hex(text: String): String =
    MessageDigest.getInstance("SHA-1").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }

/** ID lagu stabil: diturunkan dari URI dokumen. */
fun stableSongId(uri: String): String = sha1Hex(uri)

fun isSupportedVideo(displayName: String, mimeType: String?): Boolean {
    if (fileExtension(displayName) in SUPPORTED_VIDEO_EXTENSIONS) return true
    return mimeType != null && mimeType.startsWith("video/")
}
