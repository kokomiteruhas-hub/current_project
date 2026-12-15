package com.localify.app.data.ai

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class WhisperNativeTest {

    @Test fun library_loads_and_jniSymbolsBindUnderProductionName() {
        assertTrue("library tidak termuat: " + WhisperNative.loadError, WhisperNative.loaded)
        assertEquals("engine tidak tersedia pada ABI ini", 1, WhisperNative.nativeEngineAvailable())
        assertTrue(WhisperNative.nativeEngineInfo().isNotBlank())
    }

    @Test fun checkHeader_distinguishesMissingAndNonModelFiles() {
        assertTrue("library tidak termuat: " + WhisperNative.loadError, WhisperNative.loaded)
        assertEquals(WhisperNative.FILE_MISSING, WhisperNative.nativeCheckHeader("/tidak/ada/model.bin"))
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val f = File(ctx.cacheDir, "bukan-model.bin")
        f.writeText("ini bukan berkas model ggml sama sekali, hanya teks biasa")
        assertEquals(WhisperNative.BAD_MAGIC, WhisperNative.nativeCheckHeader(f.absolutePath))
    }
}
