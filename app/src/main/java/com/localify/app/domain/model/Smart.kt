package com.localify.app.domain.model

/** Playlist cerdas: dihitung otomatis dari database lokal (bukan tersimpan). */
enum class SmartPlaylist(val title: String, val description: String) {
    RecentlyAdded("Baru ditambahkan", "100 lagu terbaru"),
    MostPlayed("Paling sering diputar", "50 lagu terbanyak diputar"),
    NeverPlayed("Belum pernah diputar", "Lagu yang belum kamu putar"),
    NotPlayedLately("Lama tak diputar", "Terakhir diputar >30 hari lalu")
}

data class PlayStat(val songId: String, val plays: Int, val lastPlayedAt: Long)

data class PlayCount(val name: String, val plays: Int)

data class ListeningStats(
    val totalPlays: Int = 0,
    val uniqueSongs: Int = 0,
    /** Perkiraan: jumlah putaran x durasi lagu (bukan waktu dengar sebenarnya). */
    val estimatedListeningMs: Long = 0L,
    val topSongs: List<PlayCount> = emptyList(),
    val topArtists: List<PlayCount> = emptyList()
)
