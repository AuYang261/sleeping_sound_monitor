package com.auyang.sleepsounds.recording

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BatteryAndStorageGuardTest {
    private val gib = 1024L * 1024 * 1024
    private val halfGib = 500L * 1024 * 1024

    @Test
    fun `start is blocked below one gigabyte`() {
        val result = BatteryAndStorageGuard.canStart(
            freeBytes = gib - 1,
            batteryPercent = 80,
        )

        assertFalse(result.canStart)
        assertEquals(StopReason.INSUFFICIENT_STORAGE, result.reason)
    }

    @Test
    fun `start is blocked below five percent battery`() {
        val result = BatteryAndStorageGuard.canStart(
            freeBytes = gib,
            batteryPercent = 4,
        )

        assertFalse(result.canStart)
        assertEquals(StopReason.LOW_BATTERY, result.reason)
    }

    @Test
    fun `start boundary values are accepted`() {
        val result = BatteryAndStorageGuard.canStart(
            freeBytes = gib,
            batteryPercent = 5,
        )

        assertTrue(result.canStart)
        assertNull(result.reason)
    }

    @Test
    fun `unknown battery continues with warning`() {
        val result = BatteryAndStorageGuard.canStart(
            freeBytes = gib,
            batteryPercent = null,
        )

        assertTrue(result.canStart)
        assertNotNull(result.warning)
    }

    @Test
    fun `recording stops below five hundred megabytes`() {
        val reason = BatteryAndStorageGuard.mustStop(
            freeBytes = halfGib - 1,
            batteryPercent = 80,
        )

        assertEquals(StopReason.INSUFFICIENT_STORAGE, reason)
    }

    @Test
    fun `recording continues at five hundred megabyte and five percent boundaries`() {
        assertNull(
            BatteryAndStorageGuard.mustStop(
                freeBytes = halfGib,
                batteryPercent = 5,
            ),
        )
    }

    @Test
    fun `recording stops below five percent battery`() {
        val reason = BatteryAndStorageGuard.mustStop(
            freeBytes = halfGib,
            batteryPercent = 4,
        )

        assertEquals(StopReason.LOW_BATTERY, reason)
    }

    @Test
    fun `unknown battery does not stop recording`() {
        assertNull(
            BatteryAndStorageGuard.mustStop(
                freeBytes = halfGib,
                batteryPercent = null,
            ),
        )
    }
}
