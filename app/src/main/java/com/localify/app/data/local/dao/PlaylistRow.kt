package com.localify.app.data.local.dao

data class PlaylistRow(
    val id: Long,
    val name: String,
    val createdAt: Long,
    val trackCount: Int,
    val artworkPath: String?
)
