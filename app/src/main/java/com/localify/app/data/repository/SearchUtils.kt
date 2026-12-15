package com.localify.app.data.repository

/** Meng-escape karakter khusus LIKE (% _ \\) agar input pengguna dicari apa adanya. Dipakai dengan ESCAPE '\\'. */
fun escapeLike(input: String): String =
    input.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
