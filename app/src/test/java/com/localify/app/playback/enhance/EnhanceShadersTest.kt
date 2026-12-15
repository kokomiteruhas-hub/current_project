package com.localify.app.playback.enhance

import com.localify.app.domain.video.EnhanceParams
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EnhanceShadersTest {
    private val all = EnhanceParams.SHARPEN or EnhanceParams.DENOISE or EnhanceParams.CONTRAST or EnhanceParams.COLOR or EnhanceParams.BRIGHT_GAMMA

    @Test fun everyVariant_hasBalancedBracesAndOneMain() {
        for (m in 0..all) {
            val src = EnhanceShaders.fragment(m)
            assertEquals("mask $m", src.count { it == '{' }, src.count { it == '}' })
            assertEquals("mask $m", src.count { it == '(' }, src.count { it == ')' })
            assertEquals("mask $m", 1, Regex("void main\\(\\)").findAll(src).count())
            assertTrue(src.contains("gl_FragColor"))
        }
    }

    @Test fun passthrough_hasNoEffectCodeOrUniforms() {
        val src = EnhanceShaders.fragment(0)
        listOf("uSharp", "uDenoise", "uContrast", "uColor", "uBright", "uGamma", "uDX", "pow(", "exp(").forEach { assertFalse("$it ada di varian mati", src.contains(it)) }
    }

    @Test fun onlyEnabledEffects_areCompiledIn() {
        val sharp = EnhanceShaders.fragment(EnhanceParams.SHARPEN)
        assertTrue(sharp.contains("uSharp") && sharp.contains("uDX")); assertFalse(sharp.contains("uDenoise") || sharp.contains("uColor") || sharp.contains("exp("))
        val color = EnhanceShaders.fragment(EnhanceParams.COLOR)
        assertTrue(color.contains("uColor")); assertFalse(color.contains("uDX") || color.contains("texture2D(sTex, vTex - uDX"))
        val bg = EnhanceShaders.fragment(EnhanceParams.BRIGHT_GAMMA)
        assertTrue(bg.contains("uBright") && bg.contains("uGamma") && bg.contains("pow("))
        val dn = EnhanceShaders.fragment(EnhanceParams.DENOISE)
        assertTrue(dn.contains("exp(") && dn.contains("uDenoise"))
    }

    @Test fun pointEffects_useDither_andPassthroughDoesNot() {
        assertTrue(EnhanceShaders.fragment(EnhanceParams.CONTRAST).contains("nz"))
        assertFalse(EnhanceShaders.fragment(EnhanceParams.SHARPEN).contains("nz"))
    }

    @Test fun samplesNeighbors_onlyForSpatialEffects() {
        assertFalse(EnhanceShaders.fragment(EnhanceParams.CONTRAST or EnhanceParams.COLOR).contains("n8"))
        assertTrue(EnhanceShaders.fragment(EnhanceParams.DENOISE).contains("n8"))
    }
}
