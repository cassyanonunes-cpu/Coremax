package com.coremax.core.device

enum class Vendor(val label: String) {
    XIAOMI("Xiaomi / Redmi / POCO"),
    SAMSUNG("Samsung"),
    MOTOROLA("Motorola"),
    GOOGLE("Google"),
    ONEPLUS_OPPO("OnePlus / OPPO / realme"),
    OTHER("Outro"),
}

data class CpuCore(
    val index: Int,
    val minKhz: Long?,
    val maxKhz: Long?,
    val currentKhz: Long?,
)

/** Núcleos agrupados pela frequência máxima (aproxima os clusters do SoC). */
data class CpuCluster(val coreIndexes: List<Int>, val maxKhz: Long?)

data class DisplayInfo(
    val widthPx: Int,
    val heightPx: Int,
    val densityDpi: Int,
    val currentHz: Float,
    val supportedHz: List<Float>,
) {
    val maxHz: Float get() = supportedHz.maxOrNull() ?: currentHz
}

/** Identificação estática do aparelho. Campos nulos = o sistema não informou. */
data class DeviceProfile(
    val manufacturer: String,
    val brand: String,
    val model: String,
    val marketName: String?,
    val device: String,
    val socManufacturer: String?,
    val socModel: String?,
    val boardPlatform: String?,
    val androidRelease: String,
    val sdkInt: Int,
    val securityPatch: String,
    val buildDisplay: String,
    val vendor: Vendor,
    val romName: String,
    val romVersion: String?,
    val abis: List<String>,
    val cores: List<CpuCore>,
    val gpu: String?,
    val totalRamBytes: Long,
    val storageTotalBytes: Long,
    val storageFreeBytes: Long,
    val display: DisplayInfo?,
) {
    val displayName: String get() = marketName ?: "$brand $model"

    val clusters: List<CpuCluster>
        get() = cores.groupBy { it.maxKhz }
            .map { (max, list) -> CpuCluster(list.map { it.index }, max) }
            .sortedBy { it.maxKhz ?: 0 }
}
