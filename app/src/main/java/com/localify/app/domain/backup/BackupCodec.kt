package com.localify.app.domain.backup

import com.localify.app.domain.theme.MiniJson

/** Berkas backup rusak atau tidak kompatibel. [message] aman ditampilkan ke pengguna. */
class BackupFormatException(message: String) : Exception(message)

/** Encode/decode + validasi penuh backup JSON. Decode melempar [BackupFormatException] sebelum ada yang disentuh di database. */
object BackupCodec {
    private const val MAX_ENTRIES = 1_000_000
    private const val MAX_TEXT = 4_096

    fun encode(d: BackupData): String {
        fun ref(r: MediaRef) = LinkedHashMap<String, Any?>().apply { r.key?.let { put("key", it) }; r.uri?.let { put("uri", it) } }
        fun fav(f: BackupFavorite) = ref(f.ref).also { it["at"] = f.addedAt }
        fun hist(h: BackupHistoryEntry) = ref(h.ref).also { it["at"] = h.playedAt }
        val data = linkedMapOf<String, Any?>(
            "songFavorites" to d.songFavorites.map(::fav),
            "playlists" to d.playlists.map { mapOf("name" to it.name, "createdAt" to it.createdAt, "items" to it.items.map(::ref)) },
            "songHistory" to d.songHistory.map(::hist),
            "videoFavorites" to d.videoFavorites.map(::fav),
            "videoPlaylists" to d.videoPlaylists.map {
                linkedMapOf<String, Any?>(
                    "name" to it.name, "systemKey" to it.systemKey, "createdAt" to it.createdAt, "sortMode" to it.sortMode,
                    "sessionsStarted" to it.sessionsStarted, "sessionsCompleted" to it.sessionsCompleted, "items" to it.items.map(::ref)
                )
            },
            "videoHistory" to d.videoHistory.map(::hist),
            "videoStats" to d.videoStats.map {
                ref(it.ref).also { m -> m["playCount"] = it.playCount; m["lastPlayedAt"] = it.lastPlayedAt; m["lastPositionMs"] = it.lastPositionMs }
            },
            "bookmarks" to d.bookmarks.map {
                mapOf("videoKey" to it.videoKey, "positionMs" to it.positionMs, "name" to it.name, "createdAt" to it.createdAt)
            },
            "settings" to d.settings,
            "watchHistory" to d.watchHistory.map {
                ref(it.ref).also { m -> m["type"] = it.type; m["shorts"] = it.isShorts; m["day"] = it.day; m["at"] = it.playedAt; m["title"] = it.title; m["plays"] = it.plays; it.subtitle?.let { st -> m["subtitle"] = st } }
            }
        )
        return MiniJson.write(linkedMapOf("format" to BACKUP_FORMAT, "version" to BACKUP_VERSION, "createdAt" to d.createdAt, "data" to data))
    }

    fun decode(text: String): BackupData {
        val root = MiniJson.parse(text) as? Map<*, *> ?: bad("Berkas bukan JSON yang valid.")
        if (root["format"] != BACKUP_FORMAT) bad("Bukan berkas backup Localify.")
        val version = (root["version"] as? Double)?.takeIf { it == Math.floor(it) }?.toInt() ?: bad("Versi backup tidak valid.")
        if (version < 1) bad("Versi backup tidak valid.")
        if (version > BACKUP_VERSION) bad("Backup dibuat oleh versi Localify yang lebih baru (format $version). Perbarui aplikasi lebih dulu.")
        val createdAt = long(root["createdAt"], "createdAt")
        val data = root["data"] as? Map<*, *> ?: bad("Isi backup tidak ditemukan.")

        fun list(name: String): List<Map<*, *>> {
            val v = data[name] ?: return emptyList()
            val l = v as? List<*> ?: bad("Bagian \"$name\" rusak.")
            if (l.size > MAX_ENTRIES) bad("Bagian \"$name\" terlalu besar.")
            return l.map { it as? Map<*, *> ?: bad("Bagian \"$name\" memuat entri rusak.") }
        }
        fun ref(m: Map<*, *>, where: String): MediaRef {
            val r = MediaRef(optText(m["key"], where), optText(m["uri"], where))
            if (!r.valid) bad("Entri di \"$where\" tidak punya identitas media.")
            return r
        }
        fun fav(where: String) = list(where).map { BackupFavorite(ref(it, where), time(it["at"], where)) }
        fun hist(where: String) = list(where).map { BackupHistoryEntry(ref(it, where), time(it["at"], where)) }

        val settingsRaw = data["settings"]
        val settings = LinkedHashMap<String, String>()
        var ignored = 0
        if (settingsRaw != null) {
            val m = settingsRaw as? Map<*, *> ?: bad("Bagian \"settings\" rusak.")
            if (m.size > MAX_ENTRIES) bad("Bagian \"settings\" terlalu besar.")
            for ((k, v) in m) {
                val key = k as? String ?: bad("Bagian \"settings\" rusak.")
                val value = v as? String ?: bad("Nilai pengaturan \"$key\" rusak.")
                if (value.length > BackupSettings.MAX_VALUE) bad("Nilai pengaturan \"$key\" terlalu panjang.")
                if (BackupSettings.isAllowed(key)) settings[key] = value else ignored++
            }
        }
        return BackupData(
            createdAt = createdAt,
            songFavorites = fav("songFavorites"),
            playlists = list("playlists").map { m ->
                BackupPlaylist(text(m["name"], "playlists"), time(m["createdAt"], "playlists"), items(m["items"], "playlists"))
            },
            songHistory = hist("songHistory"),
            videoFavorites = fav("videoFavorites"),
            videoPlaylists = list("videoPlaylists").map { m ->
                BackupVideoPlaylist(
                    text(m["name"], "videoPlaylists"), optText(m["systemKey"], "videoPlaylists"), time(m["createdAt"], "videoPlaylists"),
                    optText(m["sortMode"], "videoPlaylists"), count(m["sessionsStarted"], "videoPlaylists"), count(m["sessionsCompleted"], "videoPlaylists"),
                    items(m["items"], "videoPlaylists")
                )
            },
            videoHistory = hist("videoHistory"),
            videoStats = list("videoStats").map {
                BackupVideoStat(ref(it, "videoStats"), count(it["playCount"], "videoStats"), time(it["lastPlayedAt"], "videoStats"), time(it["lastPositionMs"], "videoStats"))
            },
            bookmarks = list("bookmarks").map {
                BackupBookmark(text(it["videoKey"], "bookmarks"), time(it["positionMs"], "bookmarks"), optText(it["name"], "bookmarks") ?: "", time(it["createdAt"], "bookmarks"))
            },
            settings = settings,
            watchHistory = list("watchHistory").map {
                val type = optText(it["type"], "watchHistory")
                if (type != "MUSIC" && type != "VIDEO") bad("Bagian \"watchHistory\" memuat jenis tidak dikenal.")
                BackupWatchEntry(
                    type, ref(it, "watchHistory"), it["shorts"] == true, time(it["day"], "watchHistory"), time(it["at"], "watchHistory"),
                    optText(it["title"], "watchHistory") ?: "", optText(it["subtitle"], "watchHistory"),
                    count(it["plays"] ?: 1.0, "watchHistory")
                )
            },
            ignoredSettings = ignored
        )
    }

    private fun items(v: Any?, where: String): List<MediaRef> {
        if (v == null) return emptyList()
        val l = v as? List<*> ?: bad("Bagian \"$where\" rusak.")
        if (l.size > MAX_ENTRIES) bad("Bagian \"$where\" terlalu besar.")
        return l.map {
            val m = it as? Map<*, *> ?: bad("Bagian \"$where\" memuat entri rusak.")
            MediaRef(optText(m["key"], where), optText(m["uri"], where)).also { r -> if (!r.valid) bad("Entri di \"$where\" tidak punya identitas media.") }
        }
    }

    private fun optText(v: Any?, where: String): String? {
        if (v == null) return null
        val s = v as? String ?: bad("Bagian \"$where\" memuat teks rusak.")
        if (s.length > MAX_TEXT) bad("Bagian \"$where\" memuat teks terlalu panjang.")
        return s
    }
    private fun text(v: Any?, where: String): String = optText(v, where)?.takeIf { it.isNotEmpty() } ?: bad("Bagian \"$where\" memuat nama kosong.")
    private fun long(v: Any?, name: String): Long {
        val d = v as? Double ?: bad("Nilai \"$name\" rusak.")
        if (d.isNaN() || d.isInfinite() || d != Math.floor(d) || d < 0 || d > 9.0e15) bad("Nilai \"$name\" di luar batas.")
        return d.toLong()
    }
    private fun time(v: Any?, where: String): Long = long(v, where)
    private fun count(v: Any?, where: String): Int = long(v ?: 0.0, where).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    private fun bad(msg: String): Nothing = throw BackupFormatException(msg)
}
