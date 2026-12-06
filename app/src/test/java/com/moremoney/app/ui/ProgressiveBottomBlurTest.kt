package com.moremoney.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgressiveBottomBlurTest {
    @Test
    fun onlyHardwareAcceleratedAndroid13AndLaterUseNativeBlur() {
        assertFalse(supportsNativeBottomBlur(apiLevel = 26, hardwareAccelerated = true))
        assertFalse(supportsNativeBottomBlur(apiLevel = 32, hardwareAccelerated = true))
        assertFalse(supportsNativeBottomBlur(apiLevel = 35, hardwareAccelerated = false))
        assertTrue(supportsNativeBottomBlur(apiLevel = 33, hardwareAccelerated = true))
        assertTrue(supportsNativeBottomBlur(apiLevel = 35, hardwareAccelerated = true))
    }

    @Test
    fun radiusIsZeroAtBandStartAndGrowsTowardBottom() {
        val profile = requireNotNull(BottomBlurProfile.create(900f, 120f, 16f))

        assertEquals(780f, profile.startY, 0f)
        assertEquals(0f, profile.radiusAt(700f), 0f)
        assertEquals(0f, profile.radiusAt(780f), 0f)
        assertEquals(4f, profile.radiusAt(840f), 0f)
        assertEquals(16f, profile.radiusAt(900f), 0f)
        assertEquals(16f, profile.radiusAt(1000f), 0f)

        val samples = (780..900).map { profile.radiusAt(it.toFloat()) }
        assertTrue(samples.zipWithNext().all { (above, below) -> below > above })
    }

    @Test
    fun invalidDimensionsAreSkippedAndShortContentStartsAtZero() {
        assertNull(BottomBlurProfile.create(0f, 120f, 16f))
        assertNull(BottomBlurProfile.create(-1f, 120f, 16f))
        assertNull(BottomBlurProfile.create(Float.NaN, 120f, 16f))
        assertNull(BottomBlurProfile.create(900f, 0f, 16f))
        assertNull(BottomBlurProfile.create(900f, 120f, 0f))

        val short = requireNotNull(BottomBlurProfile.create(40f, 120f, 16f))
        assertEquals(0f, short.startY, 0f)
        assertEquals(0f, short.radiusAt(0f), 0f)
        assertEquals(16f, short.radiusAt(40f), 0f)
    }
}
