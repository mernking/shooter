package com.example

import com.example.camera.ColorGradingEngine
import com.example.camera.ShutterAngle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {
    @Test
    fun formatShutterSpeed_formatsFractionsCorrectly() {
        assertEquals("1/48", ColorGradingEngine.formatShutterSpeed(20_833_333L))
        assertEquals("1/1.0k", ColorGradingEngine.formatShutterSpeed(1_000_000L))
    }

    @Test
    fun shutterAngle360_doublesExposureForLowLight() {
        val angle180 = ColorGradingEngine.computeShutterFromAngle(24, ShutterAngle.ANGLE_180)
        val angle360 = ColorGradingEngine.computeShutterFromAngle(24, ShutterAngle.ANGLE_360)
        assertTrue(angle360 > angle180)
        assertEquals(angle180 * 2, angle360)
    }
}
