package com.ivy.data.repository.mapper

import com.ivy.data.db.entity.AccountEntity
import com.ivy.data.model.AccountType
import com.ivy.data.model.Metal
import com.ivy.data.model.accountType
import com.ivy.data.model.metal
import com.ivy.data.repository.CurrencyRepository
import io.kotest.assertions.arrow.core.shouldBeRight
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.util.UUID

class AccountTypeMappingTest {
    private val mapper = AccountMapper(currencyRepository = mockk<CurrencyRepository>(relaxed = true))

    private val entity = AccountEntity(
        name = "Gold",
        currency = "EGP",
        color = 0,
        id = UUID.randomUUID(),
    )

    @Test
    fun `regular accounts are stored without a type so old rows stay valid`() {
        AccountType.Regular.toEntityType().shouldBeNull()
        accountTypeFromEntity(null) shouldBe AccountType.Regular
    }

    @Test
    fun `unknown types fall back to regular`() {
        accountTypeFromEntity("SOMETHING_NEW") shouldBe AccountType.Regular
    }

    @Test
    fun `gold type survives a round trip`() = runTest {
        val domain = with(mapper) { entity.copy(type = "GOLD").toDomain() }.shouldBeRight()
        domain.type shouldBe AccountType.Gold

        with(mapper) { domain.toEntity() }.type shouldBe "GOLD"
    }

    @Test
    fun `silver type survives a round trip`() = runTest {
        val domain = with(mapper) { entity.copy(type = "SILVER").toDomain() }.shouldBeRight()
        domain.type shouldBe AccountType.Silver
        domain.type.metal shouldBe Metal.Silver

        with(mapper) { domain.toEntity() }.type shouldBe "SILVER"
    }

    @Test
    fun `only gold and silver accounts hold a metal`() {
        AccountType.Regular.metal.shouldBeNull()
        AccountType.Gold.metal shouldBe Metal.Gold
        Metal.entries.forEach { it.accountType().metal shouldBe it }
    }
}
