package io.github.kazbekschool.zramswapmanager

import io.github.kazbekschool.zramswapmanager.data.SwapControlRequest
import io.github.kazbekschool.zramswapmanager.data.SwapControlValidation
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotNull
import org.junit.Test

class SwapControlValidationTest {
    private val valid = SwapControlRequest("lz4", 2048, "/data/adb/zram-swap-manager/swap/swapfile", 1024, 10)
    @Test fun acceptsBoundedRequest() { assertNull(SwapControlValidation.validate(valid)) }
    @Test fun rejectsOutOfRangeSizes() { assertNotNull(SwapControlValidation.validate(valid.copy(zramSizeMiB = 255))); assertNotNull(SwapControlValidation.validate(valid.copy(swapSizeMiB = 8193))) }
    @Test fun rejectsUntrustedPathAndAlgorithm() { assertNotNull(SwapControlValidation.validate(valid.copy(swapPath = "/sdcard/swap"))); assertNotNull(SwapControlValidation.validate(valid.copy(algorithm = "$(id)"))) }
}
