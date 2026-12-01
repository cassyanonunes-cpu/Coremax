package com.coremax.core.device

import android.app.ActivityManager
import android.content.Context
import android.hardware.display.DisplayManager
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.GLES20
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.view.Display
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

/**
 * Device Intelligence Engine — coleta de identificação.
 * Usa apenas APIs públicas e leituras permitidas a apps comuns
 * (getprop, sysfs legível, EGL). Nada aqui exige Shizuku.
 */
class DeviceInspector(context: Context) {

    private val appContext = context.applicationContext

    fun inspect(): DeviceProfile {
        val vendor = detectVendor(Build.MANUFACTURER, Build.BRAND)
        val (romName, romVersion) = detectRom(vendor)
        return DeviceProfile(
            manufacturer = Build.MANUFACTURER,
            brand = Build.BRAND,
            model = Build.MODEL,
            marketName = SystemProps.first(
                "ro.product.marketname",
                "ro.product.vendor.marketname",
                "ro.product.odm.marketname",
                "ro.config.marketing_name",
            ),
            device = Build.DEVICE,
            socManufacturer = Build.SOC_MANUFACTURER.takeUnless { it.isBlank() || it == Build.UNKNOWN },
            socModel = Build.SOC_MODEL.takeUnless { it.isBlank() || it == Build.UNKNOWN },
            boardPlatform = SystemProps.get("ro.board.platform"),
            androidRelease = Build.VERSION.RELEASE,
            sdkInt = Build.VERSION.SDK_INT,
            securityPatch = Build.VERSION.SECURITY_PATCH,
            buildDisplay = Build.DISPLAY,
            vendor = vendor,
            romName = romName,
            romVersion = romVersion,
            abis = Build.SUPPORTED_ABIS.toList(),
            cores = readCores(),
            gpu = queryGpuRenderer(),
            totalRamBytes = totalRam(),
            storageTotalBytes = StatFs(Environment.getDataDirectory().path).totalBytes,
            storageFreeBytes = StatFs(Environment.getDataDirectory().path).availableBytes,
            display = readDisplay(appContext),
        )
    }

    private fun totalRam(): Long {
        val am = appContext.getSystemService(ActivityManager::class.java)
        val info = ActivityManager.MemoryInfo()
        am.getMemoryInfo(info)
        return info.totalMem
    }

    companion object {

        fun detectVendor(manufacturer: String, brand: String): Vendor {
            val m = "${manufacturer.lowercase()} ${brand.lowercase()}"
            return when {
                listOf("xiaomi", "redmi", "poco").any { it in m } -> Vendor.XIAOMI
                "samsung" in m -> Vendor.SAMSUNG
                "motorola" in m -> Vendor.MOTOROLA
                "google" in m -> Vendor.GOOGLE
                listOf("oneplus", "oppo", "realme").any { it in m } -> Vendor.ONEPLUS_OPPO
                else -> Vendor.OTHER
            }
        }

        fun detectRom(vendor: Vendor): Pair<String, String?> {
            SystemProps.get("ro.mi.os.version.name")?.let { name ->
                val incremental = SystemProps.get("ro.mi.os.version.incremental")
                return "HyperOS" to listOfNotNull(name, incremental).joinToString(" · ")
            }
            SystemProps.get("ro.miui.ui.version.name")?.let { return "MIUI" to it }
            SystemProps.get("ro.build.version.oneui")?.toIntOrNull()?.let { code ->
                return "One UI" to "${code / 10000}.${(code / 100) % 100}"
            }
            SystemProps.get("ro.build.version.oplusrom")?.let { v ->
                val name = if (Build.BRAND.equals("oneplus", ignoreCase = true)) "OxygenOS" else "ColorOS"
                return name to v
            }
            return when (vendor) {
                Vendor.GOOGLE -> "Pixel (AOSP)" to null
                Vendor.MOTOROLA -> "Motorola (base AOSP)" to null
                else -> "Android (interface não identificada)" to null
            }
        }

        fun readCores(): List<CpuCore> {
            val count = Runtime.getRuntime().availableProcessors()
            return (0 until count).map { i ->
                val base = "/sys/devices/system/cpu/cpu$i/cpufreq"
                CpuCore(
                    index = i,
                    minKhz = readLong("$base/cpuinfo_min_freq"),
                    maxKhz = readLong("$base/cpuinfo_max_freq"),
                    currentKhz = readLong("$base/scaling_cur_freq"),
                )
            }
        }

        fun readDisplay(context: Context): DisplayInfo? = try {
            val dm = context.getSystemService(DisplayManager::class.java)
            val display = dm.getDisplay(Display.DEFAULT_DISPLAY)
            val mode = display.mode
            DisplayInfo(
                widthPx = mode.physicalWidth,
                heightPx = mode.physicalHeight,
                densityDpi = context.resources.displayMetrics.densityDpi,
                currentHz = roundHz(display.refreshRate),
                supportedHz = display.supportedModes.map { roundHz(it.refreshRate) }.distinct().sorted(),
            )
        } catch (e: Exception) {
            null
        }

        fun roundHz(hz: Float): Float = (hz * 10).roundToInt() / 10f

        internal fun readLong(path: String): Long? = try {
            File(path).readText().trim().toLongOrNull()
        } catch (e: Exception) {
            null
        }

        /** Consulta o driver gráfico via EGL/OpenGL ES para obter o nome real da GPU. */
        fun queryGpuRenderer(): String? {
            try {
                val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
                val version = IntArray(2)
                if (!EGL14.eglInitialize(display, version, 0, version, 1)) return null
                val attribs = intArrayOf(
                    EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                    EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
                    EGL14.EGL_NONE,
                )
                val configs = arrayOfNulls<EGLConfig>(1)
                val numConfigs = IntArray(1)
                EGL14.eglChooseConfig(display, attribs, 0, configs, 0, 1, numConfigs, 0)
                val config = configs[0]
                if (numConfigs[0] == 0 || config == null) {
                    EGL14.eglTerminate(display)
                    return null
                }
                val context = EGL14.eglCreateContext(
                    display, config, EGL14.EGL_NO_CONTEXT,
                    intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0,
                )
                val surface = EGL14.eglCreatePbufferSurface(
                    display, config,
                    intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE), 0,
                )
                EGL14.eglMakeCurrent(display, surface, surface, context)
                val vendor = GLES20.glGetString(GLES20.GL_VENDOR)
                val renderer = GLES20.glGetString(GLES20.GL_RENDERER)
                EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
                EGL14.eglDestroySurface(display, surface)
                EGL14.eglDestroyContext(display, context)
                EGL14.eglTerminate(display)
                return listOfNotNull(vendor, renderer).joinToString(" · ").ifBlank { null }
            } catch (t: Throwable) {
                return null
            }
        }
    }
}

/** Leitura de propriedades do sistema via getprop (permitido a apps comuns para a maioria das chaves ro.*). */
object SystemProps {
    fun get(key: String): String? = try {
        val process = ProcessBuilder("getprop", key).redirectErrorStream(true).start()
        val value = process.inputStream.bufferedReader().use { it.readText() }.trim()
        process.waitFor(2, TimeUnit.SECONDS)
        value.ifBlank { null }
    } catch (e: Exception) {
        null
    }

    fun first(vararg keys: String): String? = keys.firstNotNullOfOrNull { get(it) }
}
