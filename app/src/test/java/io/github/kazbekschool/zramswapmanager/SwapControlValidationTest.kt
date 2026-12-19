package io.github.kazbekschool.zramswapmanager

import io.github.kazbekschool.zramswapmanager.data.SwapControlRequest
import io.github.kazbekschool.zramswapmanager.data.SwapControlValidation
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotNull
import org.junit.Test

class SwapControlValidationTest {
    private val valid = SwapControlRequest("lz4", 2048, "/data/adb/zram-swap-manager/swap/swapfile", 1024, 10)
    @Test fun diskSwapPriorityMustBeBelowZram() {
        val base = valid.copy(swapSizeMiB = 1024, swapPriority = 10, zramPriority = 100)
        assertNull(SwapControlValidation.validate(base))
        assertNotNull(SwapControlValidation.validate(base.copy(swapPriority = 100)))
        assertNotNull(SwapControlValidation.validate(base.copy(zramPriority = 5)))
        assertNotNull(SwapControlValidation.validate(base.copy(zramPriority = 40000)))
        // zram only: the disk priority is irrelevant
        assertNull(SwapControlValidation.validate(base.copy(swapSizeMiB = 0, swapPriority = 500)))
    }
    @Test fun diskSwapSizeZeroMeansZramOnly() {
        assertNull(SwapControlValidation.validate(valid.copy(swapSizeMiB = 0)))
        assertNotNull(SwapControlValidation.validate(valid.copy(swapSizeMiB = 127)))
    }
    @Test fun acceptsBoundedRequest() { assertNull(SwapControlValidation.validate(valid)) }
    @Test fun rejectsOutOfRangeSizes() { assertNotNull(SwapControlValidation.validate(valid.copy(zramSizeMiB = 255))); assertNotNull(SwapControlValidation.validate(valid.copy(swapSizeMiB = 8193))) }
    @Test fun logDirAcceptsSdCardAndSharedStorage() {
        assertNull(SwapControlValidation.validateLogDir("/storage/55B5-BAF0/Magisk_Lsposed/ZRAM_and_SWAP_project/LOGs"))
        assertNull(SwapControlValidation.validateLogDir("/storage/55B5-BAF0/Magisk_Lsposed/ZRAM_and_SWAP_project/LOGs/"))
        assertNull(SwapControlValidation.validateLogDir("/storage/emulated/0/Sync/zram logs"))
        assertNull(SwapControlValidation.validateLogDir("default"))
    }
    @Test fun logDirRejectsUnsafePaths() {
        for (bad in listOf("/etc", "/storage/55B5-BAF0/../x", "/sdcard/a;b", "/storage/emulated/1/x", "relative/dir", "/storage/emulated/0/a\"b"))
            assertNotNull(bad, SwapControlValidation.validateLogDir(bad))
    }
    @Test fun rejectsUntrustedPathAndAlgorithm() { assertNotNull(SwapControlValidation.validate(valid.copy(swapPath = "/sdcard/swap"))); assertNotNull(SwapControlValidation.validate(valid.copy(algorithm = "$(id)"))) }
}
