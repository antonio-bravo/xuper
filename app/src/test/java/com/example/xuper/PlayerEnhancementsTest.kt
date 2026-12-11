package com.example.xuper

import com.example.xuper.ui.components.PlayerGestureMath
import com.example.xuper.util.ExoPlayerFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerEnhancementsTest {

    @Test
    fun `getMaxVideoSize allows 4K on TV and limits to 1080p on mobile`() {
        assertEquals(3840 to 2160, ExoPlayerFactory.getMaxVideoSize(allow4k = true))
        assertEquals(1920 to 1080, ExoPlayerFactory.getMaxVideoSize(allow4k = false))
    }

    @Test
    fun `formatVideoQualityLabel formats resolution and bitrate`() {
        assertEquals("2160p (4K) · 15.0 Mbps", ExoPlayerFactory.formatVideoQualityLabel(3840, 2160, 15_000_000))
        assertEquals("1080p · 4.5 Mbps", ExoPlayerFactory.formatVideoQualityLabel(1920, 1080, 4_500_000))
        assertEquals("720p · 800 kbps", ExoPlayerFactory.formatVideoQualityLabel(1280, 720, 800_000))
        assertEquals("480p", ExoPlayerFactory.formatVideoQualityLabel(854, 480, 0))
    }

    @Test
    fun `gesture math detects left vs right side`() {
        assertTrue(PlayerGestureMath.isLeftSide(100f, 1000f))
        assertFalse(PlayerGestureMath.isLeftSide(600f, 1000f))
    }

    @Test
    fun `gesture math clamps brightness and volume correctly`() {
        assertEquals(1f, PlayerGestureMath.adjustBrightness(0.8f, -500f, 1000f), 0.001f)
        assertEquals(0.01f, PlayerGestureMath.adjustBrightness(0.1f, 500f, 1000f), 0.001f)
        assertEquals(0.7f, PlayerGestureMath.adjustVolumeFraction(0.5f, -200f, 1000f), 0.001f)
        assertEquals(0f, PlayerGestureMath.adjustVolumeFraction(0.2f, 500f, 1000f), 0.001f)
        assertEquals(8, PlayerGestureMath.computeDiscreteVolume(0.5f, 15))
        assertEquals(15, PlayerGestureMath.computeDiscreteVolume(1.5f, 15))
    }
}
