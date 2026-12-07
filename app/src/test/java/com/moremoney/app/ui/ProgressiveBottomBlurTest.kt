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

    @Test
    fun homeMistKeepsItsOriginalNativeAndFallbackCurves() {
        val profile = requireNotNull(BottomBlurProfile.create(900f, 120f, 16f))
        assertEquals(0f, profile.nativeMistAt(780f, .52f), 0f)
        assertEquals(.13f, profile.nativeMistAt(840f, .52f), .0001f)
        assertEquals(.52f, profile.nativeMistAt(900f, .52f), 0f)
        val fallback = profile.fallbackMistStops(.84f)
        assertEquals(listOf(0f, .35f, .70f, 1f), fallback.map { it.first })
        listOf(0f, .18f, .55f, .84f).forEachIndexed { index, alpha ->
            assertEquals(alpha, fallback[index].second, .0001f)
        }
    }

    @Test
    fun calculatorBandLeavesEverythingAboveItsTopSharpAndUsesTheSharedCurve() {
        val profile = requireNotNull(BottomBlurProfile.create(720f, 300f, 32f))
        val nativeStrength = .52f
        assertEquals(420f, profile.startY, 0f)
        for (row in 0..420) {
            assertEquals(0f, profile.radiusAt(row.toFloat()), 0f)
            assertEquals(0f, profile.nativeMistAt(row.toFloat(), nativeStrength), 0f)
        }
        assertEquals(.78125f, profile.radiusAt(495f), 0f)
        assertEquals(8f, profile.radiusAt(570f), 0f)
        assertEquals(.13f, profile.nativeMistAt(570f, nativeStrength), .0001f)
        assertEquals(32f, profile.radiusAt(720f), 0f)
        assertEquals(nativeStrength, profile.nativeMistAt(720f, nativeStrength), 0f)
        for (row in 421..720) {
            val y = row.toFloat()
            assertTrue(profile.radiusAt(y) > profile.radiusAt(y - 1f))
            assertTrue(profile.nativeMistAt(y, nativeStrength) > profile.nativeMistAt(y - 1f, nativeStrength))
        }
    }
}
