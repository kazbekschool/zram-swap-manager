package io.github.kazbekschool.zramswapmanager

import io.github.kazbekschool.zramswapmanager.core.Format
import org.junit.Assert.assertEquals
import org.junit.Test

class FormatTest {

    @Test
    fun bytes() {
        assertEquals("0 B", Format.bytesHuman(0))
        assertEquals("500 B", Format.bytesHuman(500))
        assertEquals("1.0 MiB", Format.bytesHuman(1048576))
        assertEquals("2.0 GiB", Format.bytesHuman(2147483648L))
        assertEquals("1.4 GiB", Format.kbHuman(1468006))
    }

    @Test
    fun percents() {
        assertEquals("—", Format.percent(1, 0))
        assertEquals("25%", Format.percent(50, 200))
        assertEquals("100%", Format.percent(200, 200))
    }

    @Test
    fun ratios() {
        assertEquals("—", Format.compRatio(0, 5))
        assertEquals("∞", Format.compRatio(100, 0))
        assertEquals("4.00:1", Format.compRatio(400, 100))
        assertEquals("3.83:1", Format.compRatio(812345678, 212345678))
    }

    @Test
    fun uptimes() {
        assertEquals("1д 1ч 1м", Format.uptime(90061))
        assertEquals("5м", Format.uptime(300))
        assertEquals("—", Format.uptime(0))
    }

    @Test
    fun bools() {
        assertEquals("да", Format.bool(true))
        assertEquals("нет", Format.bool(false))
        assertEquals("нет данных", Format.bool(null))
    }
}
