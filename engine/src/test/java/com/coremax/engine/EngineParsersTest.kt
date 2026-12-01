package com.coremax.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EngineParsersTest {

    @Test
    fun targetRefRoundTrip() {
        val refs = listOf(
            TargetRef.Setting(SettingsNamespace.SYSTEM, "peak_refresh_rate"),
            TargetRef.AppOp("com.example", "RUN_ANY_IN_BACKGROUND"),
            TargetRef.StandbyBucket("com.example"),
            TargetRef.PackageState("com.example"),
            TargetRef.Compilation("com.example"),
            TargetRef.BackgroundDexopt,
        )
        refs.forEach { assertEquals(it, TargetRef.decode(it.encoded)) }
        assertNull(TargetRef.decode("unknown:x"))
    }

    @Test
    fun numericValuesMatchWithDifferentFormatting() {
        val ref = TargetRef.Setting(SettingsNamespace.GLOBAL, "window_animation_scale")
        assertTrue(SystemStateAccess.valuesMatch(ref, "0.5", "0.50"))
        assertTrue(SystemStateAccess.valuesMatch(ref, "0", "0.0"))
        assertFalse(SystemStateAccess.valuesMatch(ref, "0.5", "1.0"))
        assertFalse(SystemStateAccess.valuesMatch(ref, "0.5", null))
    }

    @Test
    fun parsesCompilerFilter() {
        val dump = """
            Packages:
              Package [com.example] (abc):
            Dexopt state:
              [com.example]
                path: /data/app/base.apk
                  arm64: [status=speed-profile] [reason=bg-dexopt]
        """.trimIndent()
        assertEquals("speed-profile", SystemStateAccess.parseCompilerFilter(dump))
    }

    @Test
    fun parsesGfxInfo() {
        val text = """
            Total frames rendered: 1200
            Janky frames: 36 (3.00%)
            50th percentile: 8ms
            90th percentile: 12ms
            95th percentile: 16ms
            99th percentile: 33ms
        """.trimIndent()
        val fs = Benchmarks.parseGfxInfo(text)
        assertEquals(1200, fs.totalFrames)
        assertEquals(36, fs.jankyFrames)
        assertEquals(3.0f, fs.jankyPercent, 0.001f)
        assertEquals(8, fs.p50Ms)
        assertEquals(33, fs.p99Ms)
    }

    @Test
    fun protectedPackagesAreBlocked() {
        assertTrue(ProtectedPackages.reason("com.android.systemui", "com.coremax.engine", false, emptySet()) != null)
        assertTrue(ProtectedPackages.reason("com.android.providers.media", "com.coremax.engine", false, emptySet()) != null)
        assertTrue(ProtectedPackages.reason("com.coremax.engine", "com.coremax.engine", false, emptySet()) != null)
        assertNull(ProtectedPackages.reason("com.example.game", "com.coremax.engine", false, emptySet()))
    }
}
