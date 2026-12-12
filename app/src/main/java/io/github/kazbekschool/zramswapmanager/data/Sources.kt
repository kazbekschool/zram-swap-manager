package io.github.kazbekschool.zramswapmanager.data

import android.content.res.AssetManager
import com.topjohnwu.superuser.Shell
import java.io.File
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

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
    private var shell: Shell? = null

    @Synchronized
    fun configure(): String {
        selected?.let { return it }
        val path = candidates.firstOrNull { File(it).canExecute() } ?: "su"
        // Magisk's su on some Android 14 builds exits silently when launched
        // without a command from an app process. Start an explicit interactive
        // shell instead: /product/bin/su -c sh.
        shell = Shell.Builder.create().setTimeout(5).build(path, "-c", "sh")
        selected = path
        return path
    }

    fun exec(vararg commands: String): Shell.Result =
        checkNotNull(shell).newJob().add(*commands).exec()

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
) : StatusSource {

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
            withTimeoutOrNull(timeoutMs) { RootShell.exec("id -u", "id", "command -v su") }
        } catch (e: Exception) {
            null
        }
        if (uid == null) {
            return@withContext SourceResult.IoFailed(
                "Root-оболочка недоступна через $suPath (timeout, ошибка запуска или Magisk отказал)",
            )
        }
        if (uid.code != 0 || uid.out.none { it.trim() == "0" }) {
            return@withContext SourceResult.NoRoot(
                "su path: $suPath\nexit code: ${uid.code}\nstdout:\n${uid.out.joinToString("\n")}\nstderr:\n${uid.err.joinToString("\n")}",
            )
        }

        val path = enginePath()
        val exists = try {
            withTimeoutOrNull(timeoutMs) { RootShell.exec("[ -f '$path' ] && echo yes || echo no") }
        } catch (e: Exception) {
            null
        } ?: return@withContext SourceResult.Timeout(path, timeoutMs)
        if (exists.out.firstOrNull()?.trim() != "yes") return@withContext SourceResult.EngineMissing(path)

        val t0 = System.currentTimeMillis()
        val exec = try {
            withTimeoutOrNull(timeoutMs) { RootShell.exec("sh '$path' status") }
        } catch (e: Exception) {
            null
        } ?: return@withContext SourceResult.Timeout(path, timeoutMs)
        val dur = System.currentTimeMillis() - t0

        if (exec.code != 0) {
            return@withContext SourceResult.EngineFailed(path, exec.code, exec.err.joinToString(" | ").take(300))
        }
        val text = exec.out.joinToString("\n")
        Parser.parse(text).fold(
            onSuccess = { SourceResult.Ok(it, it.warnings, dur) },
            onFailure = { SourceResult.BadOutput(text.take(400), it.message ?: "ошибка разбора") },
        )
    }
}
