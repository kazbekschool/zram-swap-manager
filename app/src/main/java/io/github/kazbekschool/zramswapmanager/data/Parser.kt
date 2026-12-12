package io.github.kazbekschool.zramswapmanager.data

import kotlinx.serialization.json.Json

object Parser {

    const val EXPECTED_SCHEMA = 2
    private val supportedSchemas = setOf(1, EXPECTED_SCHEMA)

    private val lenient = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val pretty = Json {
        prettyPrint = true
        encodeDefaults = true
    }

    fun parse(text: String): Result<EngineStatus> = runCatching {
        val trimmed = text.trim()
        require(trimmed.isNotEmpty()) { "Пустой вывод движка" }
        require(trimmed.startsWith("{")) { "Вывод не похож на JSON" }
        val status = lenient.decodeFromString<EngineStatus>(trimmed)
        require(status.schema in supportedSchemas) {
            "Неизвестная схема протокола ${status.schema} — нужно обновить приложение"
        }
        status
    }

    fun pretty(status: EngineStatus): String = pretty.encodeToString(EngineStatus.serializer(), status)
}
