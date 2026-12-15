package com.localify.app.data.ai

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.localify.app.domain.ai.BlockReason
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LyricsAndroidPartsTest {
    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun deviceStatus_isPlausible() {
        val s = runBlocking { DeviceStatusReader(ctx).read() }
        val battery = s.batteryPercent
        assertTrue("baterai=" + battery, battery == null || battery in 0..100)
        assertTrue("ruang=" + s.freeBytes, s.freeBytes > 0L)
        val thermal = s.thermalStatus
        if (Build.VERSION.SDK_INT >= 29) assertTrue("suhu=" + thermal, thermal != null && thermal in 0..6)
        else assertEquals(null, thermal)
    }

    @Test fun progressNotification_hasCancelActionAndProgress() {
        LyricsNotifications.ensureChannel(ctx)
        val manager = ctx.getSystemService(NotificationManager::class.java)
        assertNotNull("saluran tidak dibuat", manager.getNotificationChannel(LyricsNotifications.CHANNEL_ID))
        val cancel = PendingIntent.getBroadcast(ctx, 0, Intent("uji.batal").setPackage(ctx.packageName), PendingIntent.FLAG_IMMUTABLE)
        val n = LyricsNotifications.progress(ctx, 42, cancel)
        assertEquals(1, n.actions.size)
        assertEquals("Batal", n.actions[0].title.toString())
        assertEquals(42, n.extras.getInt(Notification.EXTRA_PROGRESS))
        assertTrue((n.flags and Notification.FLAG_ONGOING_EVENT) != 0)
    }

    @Test fun everyBlockReason_hasText() {
        for (r in BlockReason.values()) assertTrue(r.name, LyricsNotifications.reasonText(r).isNotBlank())
        assertTrue(LyricsNotifications.reasonText(null).isNotBlank())
    }
}
