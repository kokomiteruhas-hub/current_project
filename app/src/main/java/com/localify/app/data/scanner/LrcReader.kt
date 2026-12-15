package com.localify.app.data.scanner

import android.content.Context
import android.net.Uri
import java.io.ByteArrayOutputStream

private const val MAX_LRC_BYTES = 512 * 1024

/** Membaca file LRC sebagai UTF-8 (maks 512 KB). null bila gagal atau terlalu besar. */
fun readLrcText(context: Context, uri: Uri): String? = try {
    context.contentResolver.openInputStream(uri)?.use { stream ->
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0
        while (true) {
            val n = stream.read(buffer)
            if (n < 0) break
            total += n
            if (total > MAX_LRC_BYTES) return@use null
            out.write(buffer, 0, n)
        }
        String(out.toByteArray(), Charsets.UTF_8)
    }
} catch (e: Exception) {
    null
}
