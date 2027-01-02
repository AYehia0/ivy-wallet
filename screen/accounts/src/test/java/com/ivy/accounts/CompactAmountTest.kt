package com.ivy.accounts

import io.kotest.matchers.shouldBe
import org.junit.Test

class CompactAmountTest {

    @Test
    fun `hundreds of thousands are shortened to whole k`() {
        623_055.0.compact("EGP") shouldBe "623k"
        100_000.0.compact("EGP") shouldBe "100k"
        999_499.0.compact("EGP") shouldBe "999k"
    }

    @Test
    fun `millions keep up to two decimals`() {
        1_250_000.0.compact("EGP") shouldBe "1.25m"
        2_000_000.0.compact("EGP") shouldBe "2m"
    }

    @Test
    fun `amounts under 100k are shown in full`() {
        53_800.0.compact("EGP") shouldBe "53,800.00"
    }

    @Test
    fun `negative amounts keep their sign`() {
        (-623_055.0).compact("EGP") shouldBe "-623k"
    }
}
