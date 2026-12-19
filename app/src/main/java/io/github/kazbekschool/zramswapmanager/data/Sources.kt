package io.github.kazbekschool.zramswapmanager.data

import android.content.res.AssetManager
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class EngineCommandResult(val code: Int, val out: String, val err: String, val durationMs: Long)

sealed interface SourceResult {
    data class Ok(val status: EngineStatus, val warnings: List<String>, val durationMs: Long) : SourceResult
    data class NoRoot(val details: String) : SourceResult
    data class EngineMissing(val path: String) : SourceResult
    data class EngineFailed(val path: String, val code: Int, val stderr: String) : SourceResult
    data class Timeout(val path: String, val timeoutMs: Long) : SourceResult
    data class BadOutput(val snippet: String, val error: String) : SourceResult
    data class IoFailed(val message: String) : SourceResult
}

interface StatusSource {
    suspend fun status(): SourceResult
}

interface EngineOperations {
    suspend fun log(event: String, message: String = ""): EngineCommandResult
    suspend fun snapshot(path: String): EngineCommandResult
    suspend fun benchmark(seconds: Int = 3): EngineCommandResult
    suspend fun plan(request: SwapControlRequest): EngineCommandResult
    suspend fun apply(request: SwapControlRequest): EngineCommandResult
    suspend fun logDirGet(): EngineCommandResult
    suspend fun logDirSet(path: String): EngineCommandResult
    suspend fun persistClear(): EngineCommandResult
}

object SwapControlValidation {
    val algorithms = setOf("lzo", "lzo-rle", "lz4", "lz4hc", "zstd", "deflate", "842")
    private val path = Regex("^/(data/adb/zram-swap-manager/swap|data/local/tmp/zram-swap-manager)/[^/]+$")
    private val logDir = Regex("^(/storage/emulated/0|/storage/[0-9A-Fa-f]+-[0-9A-Fa-f-]+|/sdcard|/data/media/0|/data/adb/zram-swap-manager)(/[^/\\\\\"'`\$;|&<>*?]+)*$")

    /** "default" resets to /storage/emulated/0; otherwise only shared storage or the module-owned directory. */
    fun validateLogDir(path: String): String? = when {
        path == "default" -> null
        path.contains("..") -> "Путь не должен содержать .."
        !logDir.matches(path.trimEnd('/')) -> "Папка логов: только /storage/emulated/0/…, /storage/<карта>/…, /sdcard/… или /data/adb/zram-swap-manager/… без спецсимволов"
        else -> null
    }

    fun validate(request: SwapControlRequest): String? = when {
        request.algorithm !in algorithms -> "Неподдерживаемый алгоритм"
        request.zramSizeMiB !in 256..8192 -> "Размер ZRAM должен быть 256..8192 MiB"
        request.swapSizeMiB != 0 && request.swapSizeMiB !in 128..8192 -> "Размер disk swap: 0 (не использовать) или 128..8192 MiB"
        !path.matches(request.swapPath) || request.swapPath.contains("..") || request.swapPath.any { it == ' ' || it == ';' || it == '|' || it == '&' || it == '`' || it == '$' } -> "Путь swapfile разрешён только в module-owned каталогах"
        request.swapPriority !in -32768..32767 -> "Приоритет должен быть -32768..32767"
        request.zramPriority !in 0..32767 -> "Приоритет zram должен быть 0..32767"
        request.swapSizeMiB != 0 && request.swapPriority >= 0 && request.swapPriority >= request.zramPriority ->
            "Приоритет disk swap должен быть ниже приоритета zram: swap используется от большего приоритета к меньшему"
        else -> null
    }
}

class DemoSource(private val assets: AssetManager) : StatusSource {
    override suspend fun status(): SourceResult = withContext(Dispatchers.IO) {
        val text = runCatching {
            assets.open(DEMO_ASSET).bufferedReader().use { it.readText() }
        }.getOrElse {
            return@withContext SourceResult.IoFailed("Не найден демо-файл $DEMO_ASSET")
        }
        Parser.parse(text).fold(
            onSuccess = {
                SourceResult.Ok(
                    it,
                    it.warnings + "Демо-режим: данные из assets, устройство не опрашивалось",
                    0,
                )
            },
            onFailure = { SourceResult.BadOutput(text.take(400), it.message ?: "ошибка разбора демо-JSON") },
        )
    }

    companion object {
        const val DEMO_ASSET = "demo_status.json"
    }
}

/**
 * Finds the `su` binary on any root solution (Magisk, KernelSU, APatch, legacy) without a hard-coded
 * location: the app's own PATH first, then the well-known directories, then plain `su`. A candidate that
 * cannot be started is skipped, so a priv-app with restricted file visibility still finds a working one.
 */
object RootShell {
    private val extraDirs = listOf(
        "/product/bin", "/debug_ramdisk", "/system/bin", "/system/xbin", "/sbin",
        "/vendor/bin", "/odm/bin", "/data/adb/ksu/bin", "/data/adb/ap/bin", "/data/adb/magisk",
    )

    @Volatile
    private var selected: String? = null

    private fun candidates(): List<String> {
        val fromPath = System.getenv("PATH").orEmpty().split(':').filter { it.startsWith("/") }
        return (fromPath + extraDirs).map { it.trimEnd('/') + "/su" }.distinct()
    }

    @Synchronized
    fun configure(): String {
        selected?.let { return it }
        val path = candidates().firstOrNull { File(it).canExecute() } ?: "su"
        selected = path
        return path
    }

    data class Result(val code: Int, val out: String, val err: String)

    /** Runs `<su> -c <command>` through the first su that starts, captures both streams; null on timeout. */
    fun exec(command: String, timeoutMs: Long): Result? {
        val order = (listOfNotNull(selected) + candidates() + "su").distinct()
        var lastError: IOException? = null
        for (path in order) {
            val process = try {
                ProcessBuilder(path, "-c", command).start()
            } catch (e: IOException) {
                lastError = e
                if (selected == path) selected = null
                continue
            }
            selected = path
            // Nothing is ever written to the root shell: close stdin right away so no tool in the chain can wait on it.
            runCatching { process.outputStream.close() }
            val out = StringBuilder()
            val err = StringBuilder()
            val outThread = thread(start = true, name = "zsm-stdout") { process.inputStream.bufferedReader().useLines { it.forEach { line -> out.append(line).append('\n') } } }
            val errThread = thread(start = true, name = "zsm-stderr") { process.errorStream.bufferedReader().useLines { it.forEach { line -> err.append(line).append('\n') } } }
            if (!process.waitFor(timeoutMs, TimeUnit.MILLISECONDS)) {
                process.destroyForcibly()
                outThread.join(250)
                errThread.join(250)
                return null
            }
            outThread.join(1000)
            errThread.join(1000)
            return Result(process.exitValue(), out.toString(), err.toString())
        }
        throw lastError ?: IOException("su not found")
    }

    fun candidateDescription(): String = candidates().joinToString(", ")
}

/**
 * Единственный канал связи с корнем: одна команда `sh <path> status`.
 * Таймаут 15 с на каждый шаг (su-старт + движок на загруженном телефоне). Висящий su-процесс переживёт timeout до своего
 * возврата (поток-жертва) — осознанное упрощение M3.
 */
class RootEngineSource(
    private val enginePath: () -> String,
    private val timeoutMs: Long = 15_000,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) : StatusSource, EngineOperations {

    override suspend fun status(): SourceResult = withContext(dispatcher) {
        val suPath = try {
            RootShell.configure()
        } catch (e: Exception) {
            return@withContext SourceResult.IoFailed(
                "Не удалось запустить root shell. Проверены: ${RootShell.candidateDescription()}. " +
                    (e.message ?: e::class.simpleName.orEmpty()),
            )
        }
        var failure: String? = null
        fun run(command: String): RootShell.Result? = try {
            RootShell.exec(command, timeoutMs)
        } catch (e: Exception) {
            failure = "${e::class.simpleName}: ${e.message}"
            null
        }

        val uid = run("id -u; id; command -v su")
        if (uid == null) {
            return@withContext SourceResult.IoFailed(
                failure?.let { "Не удалось выполнить команду через $suPath: $it" }
                    ?: "Root-оболочка недоступна через $suPath (нет ответа за $timeoutMs мс: Magisk не выдал root или su завис)",
            )
        }
        if (uid.code != 0 || uid.out.lineSequence().none { it.trim() == "0" }) {
            return@withContext SourceResult.NoRoot(
                "su path: $suPath\nexit code: ${uid.code}\nstdout:\n${uid.out}\nstderr:\n${uid.err}",
            )
        }

        val path = enginePath()
        val exists = run("[ -f '$path' ] && echo yes || echo no")
            ?: return@withContext failure?.let { SourceResult.IoFailed("Проверка движка не удалась: $it") }
                ?: SourceResult.Timeout(path, timeoutMs)
        if (exists.out.trim() != "yes") return@withContext SourceResult.EngineMissing(path)

        val t0 = System.currentTimeMillis()
        val exec = run("sh '$path' status")
            ?: return@withContext failure?.let { SourceResult.IoFailed("Запуск движка не удался: $it") }
                ?: SourceResult.Timeout(path, timeoutMs)
        val dur = System.currentTimeMillis() - t0

        if (exec.code != 0) {
            return@withContext SourceResult.EngineFailed(path, exec.code, exec.err.take(300))
        }
        val text = exec.out
        Parser.parse(text).fold(
            onSuccess = { SourceResult.Ok(it, it.warnings, dur) },
            onFailure = { SourceResult.BadOutput(text.take(400), it.message ?: "ошибка разбора") },
        )
    }
    private fun quote(value: String): String = "'" + value.replace("'", "'\"'\"'") + "'"

    private suspend fun command(command: String, timeout: Long): EngineCommandResult = withContext(dispatcher) {
        val started = System.currentTimeMillis()
        val r = runCatching { RootShell.exec(command, timeout) }.getOrNull()
        val elapsed = System.currentTimeMillis() - started
        r?.let { EngineCommandResult(it.code, it.out, it.err, elapsed) }
            ?: EngineCommandResult(-1, "", "timeout", elapsed)
    }

    override suspend fun log(event: String, message: String): EngineCommandResult = command("sh ${quote(enginePath())} log ${quote(event)} ${quote(message.take(240))}", timeoutMs)

    override suspend fun snapshot(path: String): EngineCommandResult {
        val valid = path.matches(Regex("^/(data/adb/zram-swap-manager/snapshots|sdcard/Download/ZramSwapManager|storage/emulated/0/Download/ZramSwapManager)/[^/]+\\.json$")) && !path.contains("..")
        if (!valid) return EngineCommandResult(3, "", "snapshot path rejected", 0)
        return command("sh ${quote(enginePath())} snapshot ${quote(path)}", timeoutMs)
    }

    override suspend fun benchmark(seconds: Int): EngineCommandResult {
        val bounded = seconds.coerceIn(1, 10)
        return command("sh ${quote(enginePath())} benchmark $bounded", 5_000L)
    }

    private fun controlCommand(name: String, request: SwapControlRequest): EngineCommandResult {
        val error = SwapControlValidation.validate(request)
        if (error != null) return EngineCommandResult(3, "", error, 0)
        val args = "--algorithm ${quote(request.algorithm)} --zram-size-mib ${request.zramSizeMiB} " +
            "--swap-path ${quote(request.swapPath)} --swap-size-mib ${request.swapSizeMiB} " +
            "--swap-priority ${request.swapPriority} --zram-priority ${request.zramPriority}"
        val confirmation = if (name == "apply") (if (request.persist) " --persist" else "") + " --confirm APPLY" else ""
        val timeout = if (name == "apply") 300_000L else timeoutMs
        return runBlockingCommand("sh ${quote(enginePath())} $name $args$confirmation", timeout)
    }

    private fun runBlockingCommand(command: String, timeout: Long): EngineCommandResult {
        val started = System.currentTimeMillis()
        val r = runCatching { RootShell.exec(command, timeout) }.getOrNull()
        val elapsed = System.currentTimeMillis() - started
        return r?.let { EngineCommandResult(it.code, it.out, it.err, elapsed) }
            ?: EngineCommandResult(-1, "", "timeout", elapsed)
    }

    override suspend fun persistClear(): EngineCommandResult = command("sh ${quote(enginePath())} persist clear", timeoutMs)

    override suspend fun logDirGet(): EngineCommandResult = command("sh ${quote(enginePath())} logdir get", timeoutMs)

    override suspend fun logDirSet(path: String): EngineCommandResult {
        val error = SwapControlValidation.validateLogDir(path)
        if (error != null) return EngineCommandResult(3, "", error, 0)
        return command("sh ${quote(enginePath())} logdir set ${quote(path)}", timeoutMs)
    }

    override suspend fun plan(request: SwapControlRequest): EngineCommandResult = withContext(dispatcher) {
        controlCommand("plan", request)
    }

    override suspend fun apply(request: SwapControlRequest): EngineCommandResult = withContext(dispatcher) {
        controlCommand("apply", request)
    }

}
