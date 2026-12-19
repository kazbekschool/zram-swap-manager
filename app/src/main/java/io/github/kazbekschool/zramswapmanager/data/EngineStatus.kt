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
data class StockInfo(
    val algorithm: String = "",
    val zramBytes: Long = 0,
    val zramSwapPriority: Long = 0,
    val capturedAt: Long = 0,
    val source: String = "",
)

@Serializable
data class BootApplyInfo(
    val enabled: Boolean = false,
    val algorithm: String = "",
    val zramSizeMiB: Long = 0,
    val swapPath: String = "",
    val swapSizeMiB: Long = 0,
    val swapPriority: Long = 0,
    val zramPriority: Long = 100,
)

@Serializable
data class ToolCapability(val present: Boolean? = null, val path: String? = null, val executable: Boolean? = null)

@Serializable
data class FilesystemCapability(val available: Boolean? = null, val dfReadable: Boolean? = null, val filesystem: String? = null, val totalKb: Long? = null, val usedKb: Long? = null, val availableKb: Long? = null)

@Serializable
data class SelinuxCapability(val enforcing: Boolean? = null, val state: String? = null, val source: String? = null)

@Serializable
data class ZramNodeCapability(val path: String? = null, val present: Boolean? = null, val fields: Map<String, ZramFieldCapability> = emptyMap())

@Serializable
data class ZramFieldCapability(val exists: Boolean? = null, val readable: Boolean? = null, val writable: Boolean? = null)

@Serializable
data class MountInfo(val mountPoint: String? = null, val fs: String? = null)

@Serializable
data class PreflightInfo(
    val selinux: SelinuxCapability? = null,
    val tools: Map<String, ToolCapability> = emptyMap(),
    val filesystems: Map<String, FilesystemCapability> = emptyMap(),
    val mountinfoReadable: Boolean? = null,
    val mounts: List<MountInfo> = emptyList(),
    val zramNodes: List<ZramNodeCapability> = emptyList(),
    val safeForApply: Boolean? = null,
    val notes: List<String> = emptyList(),
)

@Serializable
data class BenchmarkInfo(
    val requestedSeconds: Int? = null, val elapsedSeconds: Int? = null,
    val iterations: Long? = null, val zramReadOnly: Boolean? = null, val bounded: Boolean? = null,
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
    val stock: StockInfo? = null,
    val bootApply: BootApplyInfo? = null,
    val sysctls: Map<String, String> = emptyMap(),
    val kernelFeatures: Map<String, Boolean> = emptyMap(),
    val capabilities: Map<String, Boolean> = emptyMap(),
    val preflight: PreflightInfo? = null,
    val benchmark: BenchmarkInfo? = null,
    val warnings: List<String> = emptyList(),
    val raw: Map<String, String> = emptyMap(),
)

data class SwapControlRequest(
    val algorithm: String,
    val zramSizeMiB: Int,
    val swapPath: String,
    val swapSizeMiB: Int,
    val swapPriority: Int,
    val persist: Boolean = false,
    val zramPriority: Int = 100,
)

data class EnginePlan(
    val raw: String,
    val valid: Boolean,
    val error: String? = null,
)
