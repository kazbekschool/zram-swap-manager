package io.github.kazbekschool.zramswapmanager.data

import android.content.res.AssetManager
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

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
    suspend fun snapshot(path: String): EngineCommandResult
    suspend fun benchmark(seconds: Int = 3): EngineCommandResult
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

/** Selects an absolute su path instead of relying on the app process PATH. */
object RootShell {
    private val candidates = listOf(
        "/product/bin/su",
        "/debug_ramdisk/su",
        "/system/bin/su",
        "/system/xbin/su",
        "/sbin/su",
        "/vendor/bin/su",
    )

    @Volatile
    private var selected: String? = null

    @Synchronized
    fun configure(): String {
        selected?.let { return it }
        val path = candidates.firstOrNull { File(it).canExecute() } ?: "su"
        selected = path
        return path
    }

    data class Result(val code: Int, val out: String, val err: String)

    /** Runs exactly `/absolute/path/to/su -c <command>` and captures both streams. */
    fun exec(command: String, timeoutMs: Long): Result? {
        val path = selected ?: configure()
        val process = ProcessBuilder(path, "-c", command).start()
        if (!process.waitFor(timeoutMs, TimeUnit.MILLISECONDS)) {
            process.destroyForcibly()
            return null
        }
        val out = process.inputStream.bufferedReader().use { it.readText() }
        val err = process.errorStream.bufferedReader().use { it.readText() }
        return Result(process.exitValue(), out, err)
    }

    fun candidateDescription(): String = candidates.joinToString(", ")
}

/**
 * Единственный канал связи с корнем: одна команда `sh <path> status`.
 * Таймауты — по spec (5 с). Висящий su-процесс переживёт timeout до своего
 * возврата (поток-жертва) — осознанное упрощение M3.
 */
class RootEngineSource(
    private val enginePath: () -> String,
    private val timeoutMs: Long = 5_000,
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
        val uid = try {
            withTimeoutOrNull(timeoutMs) {
                RootShell.exec("id -u; id; command -v su", timeoutMs)
            }
        } catch (e: Exception) {
            null
        }
        if (uid == null) {
            return@withContext SourceResult.IoFailed(
                "Root-оболочка недоступна через $suPath (timeout, ошибка запуска или Magisk отказал)",
            )
        }
        if (uid.code != 0 || uid.out.lineSequence().none { it.trim() == "0" }) {
            return@withContext SourceResult.NoRoot(
                "su path: $suPath\nexit code: ${uid.code}\nstdout:\n${uid.out}\nstderr:\n${uid.err}",
            )
        }

        val path = enginePath()
        val exists = try {
            withTimeoutOrNull(timeoutMs) {
                RootShell.exec("[ -f '$path' ] && echo yes || echo no", timeoutMs)
            }
        } catch (e: Exception) {
            null
        } ?: return@withContext SourceResult.Timeout(path, timeoutMs)
        if (exists.out.trim() != "yes") return@withContext SourceResult.EngineMissing(path)

        val t0 = System.currentTimeMillis()
        val exec = try {
            withTimeoutOrNull(timeoutMs) {
                RootShell.exec("sh '$path' status", timeoutMs)
            }
        } catch (e: Exception) {
            null
        } ?: return@withContext SourceResult.Timeout(path, timeoutMs)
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

    override suspend fun snapshot(path: String): EngineCommandResult {
        val valid = path.matches(Regex("^/(data/adb/zram-swap-manager/snapshots|sdcard/Download/ZramSwapManager|storage/emulated/0/Download/ZramSwapManager)/[^/]+\\.json$")) && !path.contains("..")
        if (!valid) return EngineCommandResult(3, "", "snapshot path rejected", 0)
        return command("sh ${quote(enginePath())} snapshot ${quote(path)}", timeoutMs)
    }

    override suspend fun benchmark(seconds: Int): EngineCommandResult {
        val bounded = seconds.coerceIn(1, 10)
        return command("sh ${quote(enginePath())} benchmark $bounded", (bounded + 2L) * 1000L)
    }

}
