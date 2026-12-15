package com.localify.app.feature.video

import kotlinx.coroutines.flow.MutableStateFlow

/** Status PiP video yang dibagi antara MainActivity dan UI. [armed] = PiP otomatis siap (video memutar dan layar penuh). */
object VideoPip {
    val inPip = MutableStateFlow(false)
    @Volatile var armed = false
}
