package com.ivy.domain.usecase.gold

import com.ivy.data.model.Account
import com.ivy.data.model.AccountId
import com.ivy.data.model.AccountType
import com.ivy.data.model.GoldItemKind
import com.ivy.data.model.GoldPurchase
import com.ivy.data.model.Income
import com.ivy.data.model.Metal
import com.ivy.data.model.Transaction
import com.ivy.data.model.Transfer
import com.ivy.data.model.primitive.AssetCode
import com.ivy.data.model.primitive.ColorInt
import com.ivy.data.model.primitive.NotBlankTrimmedString
import com.ivy.data.repository.AccountRepository
import com.ivy.data.repository.GoldRepository
import com.ivy.data.repository.TransactionRepository
import io.kotest.assertions.arrow.core.shouldBeLeft
import io.kotest.assertions.arrow.core.shouldBeRight
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.util.UUID

class GoldPurchaseUseCaseTest {
    private val goldRepository = mockk<GoldRepository>(relaxed = true)
    private val transactionRepository = mockk<TransactionRepository>(relaxed = true)
    private val accountRepository = mockk<AccountRepository>()

    private lateinit var useCase: GoldPurchaseUseCase

    private val egp = AssetCode.unsafe("EGP")
    private val goldAccount = account("Gold", AccountType.Gold, egp)
    private val bank = account("Bank", AccountType.Regular, egp)
    private val usdBank = account("USD Bank", AccountType.Regular, AssetCode.USD)
    private val silverAccount = account("Silver", AccountType.Silver, egp)

    private fun account(name: String, type: AccountType, asset: AssetCode) = Account(
        id = AccountId(UUID.randomUUID()),
        name = NotBlankTrimmedString.unsafe(name),
        asset = asset,
        color = ColorInt(0),
        icon = null,
        includeInBalance = true,
        orderNum = 0.0,
        type = type,
    )

    private fun input(paidFrom: Account? = null, grams: Double = 20.0) = GoldPurchaseUseCase.Input(
        existingPurchase = null,
        goldAccount = goldAccount.id,
        kind = GoldItemKind.Jewelry,
        label = "Bracelet",
        grams = grams,
        purity = 21,
        gramPrice = 6_800.0,
        workmanshipPerGram = 265.0,
        time = Instant.parse("2026-09-29T10:00:00Z"),
        paidFromAccount = paidFrom?.id,
    )

    @Before
    fun setup() {
        useCase = GoldPurchaseUseCase(
            goldRepository,
            transactionRepository,
            accountRepository,
            GoldSaleUseCase(goldRepository, transactionRepository, accountRepository),
        )
        listOf(goldAccount, bank, usdBank, silverAccount).forEach { acc ->
            coEvery { accountRepository.findById(acc.id) } returns acc
        }
    }

    @Test
    fun `without a paying account it records an income of the total`() = runTest {
        // given
        val trn = slot<Transaction>()
        coEvery { transactionRepository.save(capture(trn)) } returns Unit

        // when
        val result = useCase.save(input())

        // then
        val purchase = result.shouldBeRight()
        purchase.totalPaid.value shouldBe 141_300.0 // (6800 + 265) * 20
        val income = trn.captured.shouldBeInstanceOf<Income>()
        income.account shouldBe goldAccount.id
        income.value.amount.value shouldBe 141_300.0
        income.title?.value shouldBe "Bracelet · 20g 21K gold"
        purchase.transaction shouldBe income.id
        coVerify { goldRepository.savePurchase(purchase) }
    }

    @Test
    fun `with a paying account it records a transfer into the gold account`() = runTest {
        // given
        val trn = slot<Transaction>()
        coEvery { transactionRepository.save(capture(trn)) } returns Unit

        // when
        val purchase = useCase.save(input(paidFrom = bank)).shouldBeRight()

        // then
        val transfer = trn.captured.shouldBeInstanceOf<Transfer>()
        transfer.fromAccount shouldBe bank.id
        transfer.toAccount shouldBe goldAccount.id
        transfer.fromValue.amount.value shouldBe 141_300.0
        transfer.toValue.amount.value shouldBe 141_300.0
        purchase.paidFromAccount shouldBe bank.id
    }

    @Test
    fun `editing a purchase updates its existing transaction`() = runTest {
        // given
        val first = useCase.save(input()).shouldBeRight()
        coEvery { goldRepository.findPurchaseById(first.id) } returns first
        val trn = slot<Transaction>()
        coEvery { transactionRepository.save(capture(trn)) } returns Unit

        // when
        val edited = useCase.save(input(grams = 10.0).copy(existingPurchase = first.id)).shouldBeRight()

        // then
        edited.id shouldBe first.id
        edited.transaction shouldBe first.transaction
        trn.captured.id shouldBe first.transaction
        edited.totalPaid.value shouldBe 70_650.0
    }

    @Test
    fun `rejects a paying account in another currency`() = runTest {
        useCase.save(input(paidFrom = usdBank)).shouldBeLeft()
        coVerify(exactly = 0) { transactionRepository.save(any()) }
    }

    @Test
    fun `rejects a regular account as the gold account`() = runTest {
        useCase.save(input().copy(goldAccount = bank.id)).shouldBeLeft()
    }

    @Test
    fun `rejects zero grams`() = runTest {
        useCase.save(input(grams = 0.0)).shouldBeLeft()
    }

    @Test
    fun `deleting a purchase deletes its transaction too`() = runTest {
        val purchase: GoldPurchase = useCase.save(input()).shouldBeRight()

        useCase.delete(purchase)

        coVerify { transactionRepository.deleteById(purchase.transaction!!) }
        coVerify { goldRepository.deletePurchase(purchase.id) }
    }

    @Test
    fun `a silver purchase takes its metal from the account and its purity as fineness`() = runTest {
        // given
        val trn = slot<Transaction>()
        coEvery { transactionRepository.save(capture(trn)) } returns Unit

        // when: 100 g of sterling silver at 70/g with 5/g workmanship
        val purchase = useCase.save(
            input(grams = 100.0).copy(
                goldAccount = silverAccount.id,
                kind = GoldItemKind.Bar,
                label = null,
                purity = 925,
                gramPrice = 70.0,
                workmanshipPerGram = 5.0,
            )
        ).shouldBeRight()

        // then
        purchase.metal shouldBe Metal.Silver
        purchase.purity.value shouldBe 925
        purchase.pureGrams shouldBe (92.5 plusOrMinus 1e-9)
        purchase.totalPaid.value shouldBe 7_500.0
        trn.captured.title?.value shouldBe "100g 925 silver"
    }

    @Test
    fun `a silver purity above 1000 is rejected`() = runTest {
        useCase.save(input().copy(goldAccount = silverAccount.id, purity = 1001)).shouldBeLeft()
    }

    @Test
    fun `a gold purity above 24K is rejected`() = runTest {
        useCase.save(input().copy(purity = 925)).shouldBeLeft()
    }
}
