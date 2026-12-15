package com.localify.app.domain.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class WindowAlphaTest {
    @Test fun lightDefaults() {
        assertEquals(0.96f, WindowAlpha.defaultAlpha(WindowRole.DIALOG, false), 0f)
        assertEquals(0.96f, WindowAlpha.defaultAlpha(WindowRole.SHEET, false), 0f)
        assertEquals(0.94f, WindowAlpha.defaultAlpha(WindowRole.OVERLAY, false), 0f)
        assertEquals(0.40f, WindowAlpha.scrimAlpha(false), 0f)
    }

    @Test fun darkDefaults() {
        assertEquals(0.94f, WindowAlpha.defaultAlpha(WindowRole.DIALOG, true), 0f)
        assertEquals(0.92f, WindowAlpha.defaultAlpha(WindowRole.SHEET, true), 0f)
        assertEquals(0.90f, WindowAlpha.defaultAlpha(WindowRole.OVERLAY, true), 0f)
        assertEquals(0.50f, WindowAlpha.scrimAlpha(true), 0f)
    }

    @Test fun userSetting_followedFully_forOverlay_floored_forAppDialogsAndSheets() {
        for (dark in listOf(true, false)) {
            assertEquals(if (dark) 0.55f else WindowAlpha.MIN_LIGHT_OVERLAY, WindowAlpha.effective(0.55f, WindowRole.OVERLAY, dark), 0f)
            assertEquals(WindowAlpha.MIN_APP_WINDOW, WindowAlpha.effective(0.55f, WindowRole.DIALOG, dark), 0f)
            assertEquals(WindowAlpha.MIN_APP_WINDOW, WindowAlpha.effective(0.6f, WindowRole.SHEET, dark), 0f)
            assertEquals(0.9f, WindowAlpha.effective(0.9f, WindowRole.DIALOG, dark), 0f)
        }
    }

    @Test fun userSetting_overridesEveryRoleAndMode() {
        for (r in WindowRole.entries) for (dark in listOf(true, false)) {
            assertEquals(0.9f, WindowAlpha.effective(0.9f, r, dark), 0f)
            assertEquals(1f, WindowAlpha.effective(1f, r, dark), 0f)
        }
    }

    @Test fun noUserSetting_usesDefaults_andClamps() {
        assertEquals(0.92f, WindowAlpha.effective(null, WindowRole.SHEET, true), 0f)
        assertEquals(1f, WindowAlpha.effective(9f, WindowRole.DIALOG, true), 0f)
    }
}
