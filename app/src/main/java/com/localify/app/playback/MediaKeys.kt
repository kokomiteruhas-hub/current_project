package com.localify.app.playback

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.KeyEvent
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaButtonReceiver

/** Event tombol media ke MediaButtonReceiver (Media3) -> MediaSession yang sama dengan notifikasi/UI/headset. */
object MediaKeys {
    @OptIn(UnstableApi::class)
    fun intent(context: Context, keyCode: Int): Intent =
        Intent(Intent.ACTION_MEDIA_BUTTON)
            .setComponent(ComponentName(context, MediaButtonReceiver::class.java))
            .putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
}
