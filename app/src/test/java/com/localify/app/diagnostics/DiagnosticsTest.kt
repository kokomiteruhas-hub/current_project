package com.localify.app.diagnostics

import com.localify.app.domain.diagnostics.MovingAverage
import com.localify.app.domain.diagnostics.PowerReading
import com.localify.app.domain.diagnostics.RamSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class DiagnosticsTest {
    @Test fun ram_splitsLocalifyOthersAndFree() {
        val gb = 1_073_741_824L
        val r = RamSnapshot(totalBytes = 6 * gb, availBytes = 2 * gb, appBytes = gb / 5)
        assertEquals(4 * gb, r.usedBytes); assertEquals(4 * gb - gb / 5, r.otherBytes); assertEquals(2 * gb, r.freeBytes)
        assertEquals(1f, r.fraction(r.appBytes) + r.fraction(r.otherBytes) + r.fraction(r.freeBytes), 0.0001f)
    }

    @Test fun ram_edgeCases_neverNegative_andZeroTotal() {
        assertEquals(0f, RamSnapshot().fraction(100), 0f)
        val r = RamSnapshot(totalBytes = 100, availBytes = 100, appBytes = 500) // Localify lebih besar dari terpakai: aplikasi lain tetap 0
        assertEquals(0L, r.usedBytes); assertEquals(0L, r.otherBytes)
        assertEquals(100L, RamSnapshot(100, 500, 0).freeBytes) // avail > total dipotong
    }

    @Test fun power_microAndMilliAmps_areNormalised_andSignIgnored() {
        assertEquals(2.0, PowerReading.watts(-500_000, 4000)!!, 0.0001)   // 0,5 A x 4 V (mikroampere, negatif = menguras)
        assertEquals(2.0, PowerReading.watts(500_000, 4000)!!, 0.0001)    // tanda tidak berpengaruh
        assertEquals(2.0, PowerReading.watts(500, 4000)!!, 0.0001)        // miliampere
    }

    @Test fun power_unsupportedReadings_areNull() {
        assertNull(PowerReading.watts(0, 4000)); assertNull(PowerReading.watts(Int.MIN_VALUE.toLong(), 4000)); assertNull(PowerReading.watts(Long.MIN_VALUE, 4000))
        assertNull(PowerReading.watts(500_000, 0)); assertNotNull(PowerReading.watts(500_000, 3800))
    }

    @Test fun milliAmps_matchesAmpereStyleReadings() {
        assertEquals(200.0, PowerReading.milliAmps(-200_000)!!, 0.0001); assertEquals(200.0, PowerReading.milliAmps(200)!!, 0.0001)
        assertNull(PowerReading.milliAmps(0)); assertNull(PowerReading.milliAmps(Int.MIN_VALUE.toLong()))
        assertEquals(0.78, PowerReading.watts(-200_000, 3911)!!, 0.01) // 200 mA x 3,911 V
        assertEquals(0.5f, PowerReading.barFractionMa(750.0), 0.0001f); assertEquals(1f, PowerReading.barFractionMa(9000.0), 0f)
        assertEquals("200 mA", PowerReading.formatMa(200.4))
    }

    @Test fun power_barFractionAndFormat() {
        assertEquals(0.5f, PowerReading.barFraction(3.0), 0.0001f); assertEquals(1f, PowerReading.barFraction(20.0), 0f); assertEquals(0f, PowerReading.barFraction(-1.0), 0f)
        assertEquals("2,3 W", PowerReading.format(2.34))
    }

    @Test fun movingAverage_keepsLastN() {
        val a = MovingAverage(3)
        assertEquals(1.0, a.add(1.0), 0.0001); assertEquals(2.0, a.add(3.0), 0.0001); assertEquals(2.0, a.add(2.0), 0.0001)
        assertEquals((3.0 + 2.0 + 10.0) / 3, a.add(10.0), 0.0001) // 1.0 sudah keluar
        a.clear(); assertEquals(0.0, a.average, 0.0)
    }
}
