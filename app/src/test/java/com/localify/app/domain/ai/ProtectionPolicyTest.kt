package com.localify.app.domain.ai

import org.junit.Assert.assertEquals
import org.junit.Test

class ProtectionPolicyTest {

    private fun status(
        battery: Int? = 80,
        charging: Boolean = false,
        powerSave: Boolean = false,
        thermal: Int? = 0,
        free: Long = 10L * 1024 * 1024 * 1024
    ) = DeviceStatus(battery, charging, powerSave, thermal, free)

    private fun eval(s: DeviceStatus, settings: ProtectionSettings = ProtectionSettings()) =
        ProtectionPolicy.evaluate(s, settings)

    @Test fun allClear_goes() {
        assertEquals(ProtectionDecision.Go, eval(status()))
    }

    @Test fun chargingOnly_waitsUnlessCharging() {
        val only = ProtectionSettings(chargingOnly = true)
        assertEquals(ProtectionDecision.Wait(BlockReason.NOT_CHARGING), eval(status(charging = false), only))
        assertEquals(ProtectionDecision.Go, eval(status(charging = true), only))
    }

    @Test fun lowBattery_waitsOnlyWhenNotCharging() {
        assertEquals(ProtectionDecision.Wait(BlockReason.LOW_BATTERY), eval(status(battery = 19)))
        assertEquals(ProtectionDecision.Go, eval(status(battery = 20)))
        assertEquals(ProtectionDecision.Go, eval(status(battery = 5, charging = true)))
    }

    @Test fun unknownBattery_doesNotBlock() {
        assertEquals(ProtectionDecision.Go, eval(status(battery = null)))
    }

    @Test fun powerSave_waits() {
        assertEquals(ProtectionDecision.Wait(BlockReason.POWER_SAVE), eval(status(powerSave = true)))
    }

    @Test fun thermal_waitsFromModerateUp() {
        assertEquals(ProtectionDecision.Go, eval(status(thermal = 0)))
        assertEquals(ProtectionDecision.Go, eval(status(thermal = 1)))
        assertEquals(ProtectionDecision.Wait(BlockReason.TOO_HOT), eval(status(thermal = 2)))
        assertEquals(ProtectionDecision.Wait(BlockReason.TOO_HOT), eval(status(thermal = 4)))
        assertEquals(ProtectionDecision.Go, eval(status(thermal = null)))
    }

    @Test fun thermalPauseOff_ignoresHeat() {
        assertEquals(ProtectionDecision.Go, eval(status(thermal = 5), ProtectionSettings(pauseOnThermal = false)))
    }

    @Test fun lowSpace_refuses_boundaryAllows() {
        val min = ProtectionPolicy.DEFAULT_MIN_FREE_BYTES
        assertEquals(ProtectionDecision.Refuse(BlockReason.NOT_ENOUGH_SPACE), eval(status(free = min - 1)))
        assertEquals(ProtectionDecision.Go, eval(status(free = min)))
    }

    @Test fun priority_spaceFirst_thenChargingOnly_thenOthers() {
        val bad = status(battery = 5, powerSave = true, thermal = 4, free = 0L)
        assertEquals(ProtectionDecision.Refuse(BlockReason.NOT_ENOUGH_SPACE), eval(bad))
        val enoughSpace = bad.copy(freeBytes = 10L * 1024 * 1024 * 1024)
        assertEquals(ProtectionDecision.Wait(BlockReason.NOT_CHARGING), eval(enoughSpace, ProtectionSettings(chargingOnly = true)))
        assertEquals(ProtectionDecision.Wait(BlockReason.POWER_SAVE), eval(enoughSpace))
    }
}
