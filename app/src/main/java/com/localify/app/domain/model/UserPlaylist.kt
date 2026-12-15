package com.localify.app.domain.model

data class UserPlaylist(
    val id: Long,
    val name: String,
    val trackCount: Int,
    val createdAt: Long,
    val artworkPath: String? = null
)
