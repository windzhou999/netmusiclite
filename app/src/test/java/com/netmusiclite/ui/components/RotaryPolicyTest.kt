package com.netmusiclite.ui.components

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RotaryPolicyTest {

    @Test
    fun xiaomiNeverUsesNativeWearRotary() {
        for (sdk in listOf(25, 26, 29, 30, 33, 35, 36)) {
            assertFalse("Xiaomi SDK $sdk must keep custom rotary pipeline", shouldUseNativeWearRotary(sdk, true))
        }
    }

    @Test
    fun nonXiaomiUsesNativeFromApi26Only() {
        assertFalse(shouldUseNativeWearRotary(25, false))
        for (sdk in listOf(26, 29, 30, 33, 35, 36)) {
            assertTrue("Non-Xiaomi SDK $sdk should prefer overlay-backed native rotary", shouldUseNativeWearRotary(sdk, false))
        }
    }

    @Test
    fun customInertiaAndFallbackPipelineConstantsRemainUnchanged() {
        val candidates = listOf(
            File("src/main/java/com/netmusiclite/ui/components/Rotary.kt"),
            File("app/src/main/java/com/netmusiclite/ui/components/Rotary.kt"),
        )
        val source = candidates.firstOrNull { it.isFile }?.readText() ?: error("Rotary.kt not found")
        assertTrue(source.contains("private const val RATE_TAU_MS = 120f"))
        assertTrue(source.contains("private const val SERVO_TAU_MS = 120f"))
        assertTrue(source.contains("private const val VEL_TAU_MS = 60f"))
        assertTrue(source.contains("private const val IDLE_AFTER_MS = 110L"))
        assertTrue(source.contains("private const val GLIDE_MIN_VELOCITY = 450f"))
        assertTrue(source.contains("private const val GLIDE_TAU_MS = 550f"))
        assertTrue(source.contains("private const val STOP_VELOCITY = 12f"))
        assertTrue(source.contains("if (AppHaptics.isXiaomi) -px else px"))
    }
}
