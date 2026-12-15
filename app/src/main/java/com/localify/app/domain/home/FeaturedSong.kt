package com.localify.app.domain.home

/** Lagu bersampul yang tersedia (kolam ringan header Home); data lengkap diambil hanya untuk yang terpilih. */
data class FeaturedSong(val id: String, val artworkPath: String, val folderId: Long?)
