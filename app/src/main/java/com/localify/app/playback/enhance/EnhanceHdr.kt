package com.localify.app.playback.enhance

/**
 * HDR/format yang tidak diproses Video Enhancement (shader mengasumsikan SDR gamma-encoded): fungsi transfer PQ (ST 2084) atau HLG, dan Dolby Vision. Selain itu (termasuk SDR 10-bit
 * dan info warna tidak diketahui) diproses sebagai SDR. Nilai [colorTransfer] memakai konstanta C.COLOR_TRANSFER_* Media3 (ST2084 = 6, HLG = 7).
 */
object EnhanceHdr {
    private const val TRANSFER_ST2084 = 6
    private const val TRANSFER_HLG = 7
    private const val MIME_DOLBY_VISION = "video/dolby-vision"

    fun isHdr(colorTransfer: Int?, sampleMimeType: String?): Boolean =
        colorTransfer == TRANSFER_ST2084 || colorTransfer == TRANSFER_HLG || sampleMimeType == MIME_DOLBY_VISION
}
