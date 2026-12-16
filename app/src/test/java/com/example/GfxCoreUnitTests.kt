package com.example

import android.os.PowerManager
import com.example.data.texture.TextureBackupStore
import com.example.domain.engine.CmdGameParser
import com.example.domain.logic.EditorCalculator
import com.example.domain.model.AutoProfile
import com.example.domain.model.GameSettings
import com.example.domain.model.TextureLevel
import com.example.domain.model.TexturePreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GfxCoreUnitTests {

    @Test
    fun `texture level mapping and preset resolution match specification`() {
        assertEquals(TextureLevel.ORIGINAL, TextureLevel.fromLevel(0))
        assertEquals(TextureLevel.LIGHT, TextureLevel.fromLevel(1))
        assertEquals(TextureLevel.RETRO, TextureLevel.fromLevel(2))
        assertEquals(TextureLevel.BLOCKS, TextureLevel.fromLevel(3))
        assertEquals(TextureLevel.MAX, TextureLevel.fromLevel(4))
        assertEquals(TextureLevel.ORIGINAL, TextureLevel.fromLevel(99))

        val base = GameSettings(packageName = "com.dts.freefireth")
        val soft = EditorCalculator.applyTexturePreset(TexturePreset.SOFT, base)
        assertEquals(1, soft.textureLevel)
        assertFalse(soft.sharpPixels)
        assertFalse(soft.sharpDistance)
        assertEquals(TexturePreset.SOFT, soft.resolveTexturePreset())

        val retro = EditorCalculator.applyTexturePreset(TexturePreset.RETRO, base)
        assertEquals(2, retro.textureLevel)
        assertTrue(retro.sharpPixels)
        assertFalse(retro.sharpDistance)
        assertEquals(TexturePreset.RETRO, retro.resolveTexturePreset())

        val blocks = EditorCalculator.applyTexturePreset(TexturePreset.FULL_BLOCKS, base)
        assertEquals(3, blocks.textureLevel)
        assertTrue(blocks.sharpPixels)
        assertTrue(blocks.sharpDistance)
        assertEquals(TexturePreset.FULL_BLOCKS, blocks.resolveTexturePreset())

        val custom = blocks.copy(textureLevel = 4)
        assertEquals(TexturePreset.CUSTOM, custom.resolveTexturePreset())
    }

    @Test
    fun `fps list builder adapts to display refresh rates and cmd game support`() {
        val sixtyHz = EditorCalculator.buildSupportedFpsOptions(listOf(60f))
        assertEquals(listOf(null, 60, 30), sixtyHz)

        val ninetyHz = EditorCalculator.buildSupportedFpsOptions(listOf(60f, 90f))
        assertEquals(listOf(null, 90, 60, 45, 30), ninetyHz)

        val highRefresh = EditorCalculator.buildSupportedFpsOptions(listOf(60f, 120f, 144f))
        assertEquals(listOf(null, 144, 120, 60, 30), highRefresh)

        val filtered = EditorCalculator.buildSupportedFpsOptions(
            displayRefreshRates = listOf(60f, 120f),
            cmdGameSupportedFps = setOf(30, 60)
        )
        assertEquals(listOf(null, 60, 30), filtered)
    }

    @Test
    fun `auto profile preset table and recommended resolution calculation`() {
        val initial = GameSettings(packageName = "com.dts.freefiremax")

        val battery = EditorCalculator.applyAutoProfile(AutoProfile.BATTERY, 75, initial)
        assertTrue(battery.lightModeEnabled)
        assertEquals(60, battery.resolutionPercent)
        assertEquals(30, battery.fpsLimit)
        assertEquals(2, battery.textureLevel)

        val balanced = EditorCalculator.applyAutoProfile(AutoProfile.BALANCED, 75, initial)
        assertEquals(75, balanced.resolutionPercent)
        assertEquals(60, balanced.fpsLimit)
        assertEquals(1, balanced.textureLevel)

        val perf = EditorCalculator.applyAutoProfile(AutoProfile.PERFORMANCE, 75, initial)
        assertEquals(55, perf.resolutionPercent)
        assertNull(perf.fpsLimit)
        assertEquals(3, perf.textureLevel)
        assertTrue(perf.sharpPixels)
        assertTrue(perf.sharpDistance)

        val recHigh = EditorCalculator.computeRecommendedResolution(
            thermalStatus = PowerManager.THERMAL_STATUS_NONE,
            totalRamBytes = 8L * 1024L * 1024L * 1024L,
            maxRefreshHz = 120f
        )
        assertEquals(80, recHigh.percent)

        val recHotLowRam = EditorCalculator.computeRecommendedResolution(
            thermalStatus = PowerManager.THERMAL_STATUS_SEVERE,
            totalRamBytes = 3L * 1024L * 1024L * 1024L,
            maxRefreshHz = 60f
        )
        assertEquals(50, recHotLowRam.percent)
    }

    @Test
    fun `cmd game and framestats parsers extract real capabilities and metrics`() {
        val helpOutput = """
            Game manager (game) commands:
              set [--mode <MODE>] [--downscale <FACTOR>] [--fps <FPS>] <PACKAGE>
              reset <PACKAGE>
              list-configs <PACKAGE>
        """.trimIndent()
        val caps = CmdGameParser.parseCmdGameHelp(helpOutput)
        assertTrue(caps.supportsGameCommand)
        assertTrue(caps.supportsDownscale)
        assertTrue(caps.supportsFps)
        assertTrue(caps.supportsListConfigs)

        val configsOutput = """
            mode=performance, downscaleFactor=0.70, fps=60
            mode=battery, downscaleFactor=0.60, fps=30
        """.trimIndent()
        val entries = CmdGameParser.parseListConfigs(configsOutput)
        assertEquals(2, entries.size)
        assertEquals("performance", entries[0].mode)
        assertEquals(60, entries[0].fps)
        assertTrue(CmdGameParser.downscaleMatches(entries[0].downscaleFactor, 70))

        assertEquals("performance", CmdGameParser.parseGameModeOutput("2"))
        assertEquals(1080 to 2400, CmdGameParser.parsePhysicalSize("Physical size: 1080x2400"))

        val frameData = buildString {
            appendLine("Total frames rendered: 120")
            appendLine("Janky frames: 6 (5.00%)")
            appendLine("---PROFILEDATA---")
            appendLine("Flags,IntendedVsync,Vsync,FrameCompleted")
            var ts = 1_000_000_000_000L
            repeat(12) {
                ts += 16_666_667L // ~60 FPS intervals
                appendLine("0,${ts - 4_000_000L},${ts - 3_500_000L},$ts")
            }
            appendLine("---PROFILEDATA---")
        }
        val fpsResult = CmdGameParser.parseGfxInfoFramestats(frameData)
        assertNotNull(fpsResult)
        assertEquals(60.0f, fpsResult!!.avgFps, 1.0f)
        assertEquals(5.0f, fpsResult.jankyPercent, 0.1f)
        assertEquals(120, fpsResult.totalFrames)
    }

    @Test
    fun `sha256 hex digest verifies integrity and detects 1-byte mutation`() {
        val original = "gfx_lite_texture_sample_payload".toByteArray()
        val mutated = "gfx_lite_texture_sample_payloae".toByteArray()

        val hash1 = TextureBackupStore.sha256Hex(original)
        val hash2 = TextureBackupStore.sha256Hex(original.copyOf())
        val hashMutated = TextureBackupStore.sha256Hex(mutated)

        assertEquals(64, hash1.length)
        assertEquals(hash1, hash2)
        assertNotEquals(hash1, hashMutated)
    }
}
