package com.localify.app.core.design

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

/** Token spacing terpusat. Jangan memakai angka dp acak di layar. */
object Spacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 16.dp
    val lg = 24.dp
    val xl = 32.dp
}

/** Ukuran komponen terpusat. */
object Sizes {
    val artworkSmall = 48.dp
    val artworkMedium = 120.dp
    val icon = 24.dp
    val emptyStateIcon = 56.dp
    val cardWidth = 140.dp
    val detailArtwork = 200.dp
    val playButton = 64.dp
    val lyricsPanel = 340.dp
}

val LocalifyShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(28.dp)
)
