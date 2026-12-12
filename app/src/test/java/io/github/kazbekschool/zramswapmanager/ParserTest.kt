package io.github.kazbekschool.zramswapmanager

import io.github.kazbekschool.zramswapmanager.data.Parser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ParserTest {

    private fun sample(): String =
        javaClass.classLoader!!.getResourceAsStream("sample_status.json")!!
            .bufferedReader().use { it.readText() }

    @Test
    fun parsesFullSample() {
        val s = Parser.parse(sample()).getOrThrow()
        assertEquals(2, s.schema)
        assertEquals("zswapmgr", s.engine?.name)
        assertEquals(5872720L, s.ram!!.totalKb)
        assertEquals(812345678L, s.zram!!.mmStat!!.origData)
        assertEquals(212345678L, s.zram!!.mmStat!!.compData)
        assertEquals(251658240L, s.zram!!.mmStat!!.memUsedTotal)
        assertEquals(56789L, s.zram!!.mmStat!!.pagesCompacted)
        assertEquals("lz4", s.zram!!.compression!!.current)
        assertEquals(listOf("lzo", "lz4", "deflate"), s.zram!!.compression!!.supported)
        assertEquals(1, s.swaps.size)
        assertEquals("/dev/block/zram0", s.swaps[0].name)
        assertEquals("100", s.sysctls["vm.swappiness"])
        assertEquals(true, s.kernelFeatures["zram"])
        assertEquals(true, s.capabilities["root"])
        assertEquals(1, s.warnings.size)
        assertEquals(false, s.preflight?.safeForApply)
        assertNotNull(s.raw["scriptVersion"])
    }

    @Test
    fun parsesRedmiNote8ProFixture() {
        val text = javaClass.classLoader!!.getResourceAsStream("redmi-note-8-pro-status.json")!!
            .bufferedReader().use { it.readText() }
        val s = Parser.parse(text).getOrThrow()
        assertEquals("Redmi Note 8 Pro", s.device?.model)
        assertEquals("begonia", s.device?.board)
        assertEquals(5772108L, s.ram?.totalKb)
        assertEquals(3249946624L, s.zram?.diskSizeBytes)
        assertEquals(450676L, s.swaps.single().usedKb)
        assertEquals(1, s.schema)
    }

    @Test
    fun minimalJsonGetsDefaults() {
        val s = Parser.parse("""{"schema":2}""").getOrThrow()
        assertEquals(2, s.schema)
        assertEquals(null, s.ram)
        assertEquals(null, s.zram)
        assertTrue(s.swaps.isEmpty())
        assertTrue(s.warnings.isEmpty())
    }

    @Test
    fun unknownFieldsIgnored() {
        val s = Parser.parse("""{"schema":2,"futureThing":{"a":1},"ram":{"totalKb":10,"weird":5}}""").getOrThrow()
        assertEquals(10L, s.ram!!.totalKb)
    }

    @Test
    fun unknownSchemaRejected() {
        assertTrue(Parser.parse("""{"schema":99}""").isFailure)
    }

    @Test
    fun garbageRejected() {
        assertTrue(Parser.parse("").isFailure)
        assertTrue(Parser.parse("Not a JSON at all").isFailure)
        assertTrue(Parser.parse("""{"schema":2,"ram":broken""").isFailure)
    }
}
