package io.github.kazbekschool.zramswapmanager.core

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Format {

    private val units = listOf("B", "KiB", "MiB", "GiB", "TiB")

    fun bytesHuman(bytes: Long): String {
        if (bytes <= 0) return "0 B"
        var v = bytes.toDouble()
        var i = 0
        while (v >= 1024.0 && i < units.lastIndex) {
            v /= 1024.0
            i++
        }
        return String.format(Locale.ROOT, if (i == 0) "%.0f %s" else "%.1f %s", v, units[i])
    }

    fun kbHuman(kb: Long): String = bytesHuman(if (kb > Long.MAX_VALUE / 1024) Long.MAX_VALUE else kb * 1024)

    fun percent(part: Long, total: Long): String {
        if (total <= 0L) return "—"
        val p = part * 100.0 / total
        return String.format(Locale.ROOT, "%.0f%%", p.coerceIn(0.0, 999.0))
    }

    /** orig/comp — коэффициент сжатия zram. */
    fun compRatio(orig: Long, comp: Long): String {
        if (orig <= 0L) return "—"
        if (comp <= 0L) return "∞"
        return String.format(Locale.ROOT, "%.2f:1", orig.toDouble() / comp)
    }

    fun uptime(seconds: Long): String {
        if (seconds <= 0L) return "—"
        val d = seconds / 86400
        val h = (seconds % 86400) / 3600
        val m = (seconds % 3600) / 60
        return buildString {
            if (d > 0) append("${d}д ")
            if (d > 0 || h > 0) append("${h}ч ")
            append("${m}м")
        }
    }

    fun epoch(ts: Long): String {
        if (ts <= 0L) return "—"
        return SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT).format(Date(ts * 1000))
    }

    fun bool(v: Boolean?): String = when (v) {
        true -> "да"
        false -> "нет"
        null -> "нет данных"
    }
}
