package io.github.kazbekschool.zramswapmanager.data

import kotlinx.serialization.Serializable

@Serializable
data class EngineInfo(
    val name: String = "",
    val version: String = "",
    val readOnly: Boolean? = null,
)

@Serializable
data class DeviceInfo(
    val model: String = "",
    val board: String = "",
    val androidSdk: Int = 0,
    val kernel: String = "",
    val magisk: String = "",
)

@Serializable
data class RamInfo(
    val totalKb: Long = 0,
    val freeKb: Long = 0,
    val availableKb: Long = 0,
    val buffersKb: Long = 0,
    val cachedKb: Long = 0,
    val dirtyKb: Long = 0,
)

@Serializable
data class ZramMmStat(
    val origData: Long = 0,
    val compData: Long = 0,
    val memUsedTotal: Long = 0,
    val memLimit: Long = 0,
    val memUsedMax: Long = 0,
    val samePages: Long = 0,
    val pagesCompacted: Long = 0,
    val hugePages: Long = 0,
    val hugePagesSince: Long = 0,
)

@Serializable
data class ZramCompression(
    val current: String = "",
    val supported: List<String> = emptyList(),
)

@Serializable
data class ZramInfo(
    val present: Boolean = false,
    val diskSizeBytes: Long = 0,
    val backingDev: String = "",
    val priority: Long = 0,
    val ioActive: Boolean? = null,
    val compression: ZramCompression? = null,
    val mmStat: ZramMmStat? = null,
)

@Serializable
data class SwapEntry(
    val name: String = "",
    val type: String = "",
    val sizeKb: Long = 0,
    val usedKb: Long = 0,
    val priority: Long = 0,
)

@Serializable
data class EngineStatus(
    val schema: Int = 0,
    val engine: EngineInfo? = null,
    val ts: Long = 0,
    val uptimeS: Long = 0,
    val device: DeviceInfo? = null,
    val ram: RamInfo? = null,
    val zram: ZramInfo? = null,
    val swaps: List<SwapEntry> = emptyList(),
    val sysctls: Map<String, String> = emptyMap(),
    val kernelFeatures: Map<String, Boolean> = emptyMap(),
    val capabilities: Map<String, Boolean> = emptyMap(),
    val warnings: List<String> = emptyList(),
    val raw: Map<String, String> = emptyMap(),
)
