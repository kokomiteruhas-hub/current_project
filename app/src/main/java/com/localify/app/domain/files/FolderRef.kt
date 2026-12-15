package com.localify.app.domain.files

/**
 * Lokasi folder yang netral terhadap cara akses (penyimpanan langsung atau SAF): [volume] ("primary" atau id kartu SD huruf kecil) dan [path]
 * relatif terhadap akar volume tanpa garis miring di ujung ("" = akar volume). Murni, dites di JVM.
 */
data class FolderRef(val volume: String, val path: String) {
    fun encode(): String = "$volume|$path"

    /**
     * Potongan jalur dari akar tersimpan ([rootRelPath], relatif terhadap volume yang sama) menuju folder ini: pasangan (nama, jalur relatif volume)
     * dari yang terdekat akar. null bila folder ini tidak berada di bawah akar itu. Akar sendiri menghasilkan daftar kosong.
     */
    fun crumbsWithin(rootRelPath: String): List<Pair<String, String>>? {
        val root = rootRelPath.trim('/')
        val mine = path.trim('/')
        val rest = when {
            mine == root -> ""
            root.isEmpty() -> mine
            mine.startsWith("$root/") -> mine.removePrefix("$root/")
            else -> return null
        }
        if (rest.isEmpty()) return emptyList()
        val out = ArrayList<Pair<String, String>>()
        var acc = root
        for (seg in rest.split('/').filter { it.isNotEmpty() }) {
            acc = if (acc.isEmpty()) seg else "$acc/$seg"
            out += seg to acc
        }
        return out
    }

    companion object {
        fun decode(stored: String?): FolderRef? {
            if (stored.isNullOrBlank()) return null
            val i = stored.indexOf('|')
            if (i <= 0) return null
            return FolderRef(stored.substring(0, i), stored.substring(i + 1).trim('/'))
        }

        /** Dari volume MediaStore ("external_primary", "1234-5678") dan RELATIVE_PATH ("Movies/Sub/"). */
        fun fromMediaStore(volumeName: String?, relativePath: String?): FolderRef? {
            val rel = relativePath ?: return null
            val vol = when {
                volumeName == null || volumeName == "external_primary" || volumeName == "external" -> "primary"
                else -> volumeName.lowercase()
            }
            return FolderRef(vol, rel.trim('/'))
        }

        /** Dari id dokumen SAF berkas ("primary:Music/a/b.mp3") menjadi folder induknya ("primary", "Music/a"). */
        fun parentOfDocumentId(docId: String?): FolderRef? {
            val id = docId ?: return null
            val i = id.indexOf(':')
            if (i <= 0) return null
            val vol = id.substring(0, i).lowercase()
            val path = id.substring(i + 1).trim('/')
            return FolderRef(vol, if (path.contains('/')) path.substringBeforeLast('/') else "")
        }

        /** Dari jalur mutlak berkas dan daftar volume (id ke path akar), memilih akar terpanjang yang cocok; folder = induk berkas. */
        fun parentOfFilePath(absolutePath: String, volumes: Map<String, String>): FolderRef? {
            val best = volumes.entries.filter { absolutePath.startsWith(it.value.trimEnd('/') + "/") }.maxByOrNull { it.value.length } ?: return null
            val rel = absolutePath.removePrefix(best.value.trimEnd('/') + "/")
            return FolderRef(best.key, if (rel.contains('/')) rel.substringBeforeLast('/') else "")
        }
    }
}
