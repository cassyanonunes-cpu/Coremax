package com.coremax.core.device

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ParsersTest {

    @Test
    fun parsesPressure() {
        val text = "some avg10=1.25 avg60=0.50 avg300=0.10 total=123\nfull avg10=0.30 avg60=0.10 avg300=0.00 total=45\n"
        val p = LiveSampler.parsePressure(text)!!
        assertEquals(1.25f, p.someAvg10, 0.001f)
        assertEquals(0.50f, p.someAvg60, 0.001f)
        assertEquals(0.30f, p.fullAvg10!!, 0.001f)
    }

    @Test
    fun invalidPressureIsNull() {
        assertNull(LiveSampler.parsePressure("garbage"))
    }

    @Test
    fun parsesCpuInfoSortedByUsage() {
        val text = """
            Load: 4.1 / 4.0 / 3.9
            CPU usage from 60000ms to 0ms ago:
              3.1% 1234/system_server: 2% user + 1.1% kernel / faults: 100 minor
              12% 5678/com.example.game: 10% user + 2% kernel
              0.5% 42/surfaceflinger: 0.3% user + 0.2% kernel
            15% TOTAL: 10% user + 5% kernel
        """.trimIndent()
        val list = LiveSampler.parseCpuInfo(text)
        assertEquals(3, list.size)
        assertEquals("com.example.game", list[0].name)
        assertEquals(5678, list[0].pid)
        assertEquals(12f, list[0].cpuPercent, 0.001f)
    }
}
