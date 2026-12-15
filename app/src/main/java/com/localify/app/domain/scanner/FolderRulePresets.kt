package com.localify.app.domain.scanner

/**
 * Saran aturan yang TIDAK aktif otomatis (keputusan D2). Path berbeda antar perangkat/vendor, jadi ini hanya titik awal;
 * pengguna menyalakannya satu per satu dan bisa mematikannya lagi.
 */
data class FolderRulePreset(val key: String, val title: String, val description: String, val scope: Int, val paths: List<String>) {
    fun rules(): List<FolderRule> = paths.mapNotNull { FolderRuleMatcher.createRule(null, it, scope, title) }
}

object FolderRulePresets {
    val ALL: List<FolderRulePreset> = listOf(
        FolderRulePreset(
            "download", "Download", "Berkas unduhan (audio dan video).", RuleScope.ALL,
            listOf("download")
        ),
        FolderRulePreset(
            "recordings", "Rekaman suara", "Perekam suara dan memo (audio).", RuleScope.AUDIO,
            listOf("recordings", "music/recordings", "voicerecorder", "sounds")
        ),
        FolderRulePreset(
            "chat", "Media aplikasi chat", "WhatsApp: media yang diterima (audio dan video).", RuleScope.ALL,
            listOf("android/media/com.whatsapp", "whatsapp/media")
        )
    )

    fun byKey(key: String): FolderRulePreset? = ALL.firstOrNull { it.key == key }
}
