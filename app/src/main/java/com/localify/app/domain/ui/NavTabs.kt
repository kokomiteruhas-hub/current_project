package com.localify.app.domain.ui

/** Tab bilah bawah yang tersorot = tujuan tingkat atas TERDEKAT di back stack (halaman detail mewarisi tab induknya, seperti navigasi normal). Murni agar dapat diuji. */
object NavTabs {
    fun activeTab(stackRoutes: List<String?>, topLevel: Collection<String>): String? = stackRoutes.lastOrNull { it != null && it in topLevel }
}
