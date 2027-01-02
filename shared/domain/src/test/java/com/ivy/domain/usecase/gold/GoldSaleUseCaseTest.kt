package com.ivy.domain.usecase.gold

import com.ivy.base.TestDispatchersProvider
import com.ivy.data.db.dao.fake.FakeGoldDao
import com.ivy.data.model.Account
import com.ivy.data.model.AccountId
import com.ivy.data.model.AccountType
import com.ivy.data.model.Expense
import com.ivy.data.model.GoldItemKind
import com.ivy.data.model.GoldPurchase
import com.ivy.data.model.GoldPurchaseId
import com.ivy.data.model.Purity
import com.ivy.data.model.Transaction
import com.ivy.data.model.Transfer
import com.ivy.data.model.primitive.AssetCode
import com.ivy.data.model.primitive.ColorInt
import com.ivy.data.model.primitive.NotBlankTrimmedString
import com.ivy.data.model.primitive.PositiveDouble
import com.ivy.data.repository.AccountRepository
import com.ivy.data.repository.GoldRepository
import com.ivy.data.repository.TransactionRepository
import com.ivy.data.repository.mapper.GoldMapper
import io.kotest.assertions.arrow.core.shouldBeLeft
import io.kotest.assertions.arrow.core.shouldBeRight
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.util.UUID

class GoldSaleUseCaseTest {
    private val dao = FakeGoldDao()
    private val goldRepository = GoldRepository(
        mapper = GoldMapper(),
        goldDao = dao,
        writeGoldDao = dao,
        dispatchers = TestDispatchersProvider,
    )
    private val transactionRepository = mockk<TransactionRepository>(relaxed = true)
    private val accountRepository = mockk<AccountRepository>()
    private val savedTransactions = mutableListOf<Transaction>()

    private lateinit var useCase: GoldSaleUseCase

    private val egp = AssetCode.unsafe("EGP")
    private val goldAccount = account("Gold", AccountType.Gold)
    private val bank = account("Bank", AccountType.Regular)

    // 10g of 24K at 100/g + 5 workmanship: 105 per gram
    private val bar10 = bar(grams = 10.0, totalPaid = 1_050.0)

    // 5g of 21K at 80/g: 80 per gram
    private val ring5 = bar(grams = 5.0, totalPaid = 400.0, purity = Purity.gold(21))

    private fun account(name: String, type: AccountType) = Account(
        id = AccountId(UUID.randomUUID()),
        name = NotBlankTrimmedString.unsafe(name),
        asset = egp,
        color = ColorInt(0),
        icon = null,
        includeInBalance = true,
        orderNum = 0.0,
        type = type,
    )

    private fun bar(grams: Double, totalPaid: Double, purity: Purity = Purity.gold(24)) = GoldPurchase(
        id = GoldPurchaseId(UUID.randomUUID()),
        account = goldAccount.id,
        kind = GoldItemKind.Bar,
        label = null,
        grams = PositiveDouble.unsafe(grams),
        purity = purity,
        gramPrice = totalPaid / grams,
        workmanshipPerGram = 0.0,
        totalPaid = PositiveDouble.unsafe(totalPaid),
        asset = egp,
        time = Instant.parse("2026-01-01T10:00:00Z"),
        transaction = null,
        paidFromAccount = null,
    )

    private fun input(
        vararg parts: Pair<GoldPurchase, Double>,
        price24k: Double = 120.0,
        deposit: Account? = null,
    ) = GoldSaleUseCase.Input(
        goldAccount = goldAccount.id,
        parts = parts.map { (purchase, grams) -> GoldSalePart(purchase.id, grams) },
        pricePerPureGram = price24k,
        time = Instant.parse("2026-06-01T10:00:00Z"),
        note = "Wedding",
        depositAccount = deposit?.id,
    )

    @Before
    fun setup() = runTest {
        useCase = GoldSaleUseCase(goldRepository, transactionRepository, accountRepository)
        listOf(goldAccount, bank).forEach { acc ->
            coEvery { accountRepository.findById(acc.id) } returns acc
        }
        coEvery { transactionRepository.save(any()) } answers { savedTransactions += firstArg<Transaction>() }
        goldRepository.savePurchase(bar10)
        goldRepository.savePurchase(ring5)
    }

    @Test
    fun `selling several pieces into an account records one transfer for all of them`() = runTest {
        // when
        val sales = useCase.sell(input(bar10 to 10.0, ring5 to 5.0, deposit = bank)).shouldBeRight()

        // then
        sales shouldHaveSize 2
        sales.map { it.transaction }.toSet() shouldHaveSize 1
        // The 21K ring gets 21/24 of the 24K price
        sales.first { it.purchase == ring5.id }.pricePerGram shouldBe (105.0 plusOrMinus 1e-9)
        val transfer = savedTransactions.single().shouldBeInstanceOf<Transfer>()
        transfer.fromAccount shouldBe goldAccount.id
        transfer.fromValue.amount.value shouldBe (1_450.0 plusOrMinus 1e-9) // what both cost
        transfer.toAccount shouldBe bank.id
        transfer.toValue.amount.value shouldBe (1_725.0 plusOrMinus 1e-9) // 10 * 120 + 5 * 105
        transfer.title?.value shouldBe "Sold 15g gold"
        transfer.description?.value shouldBe "Wedding"
    }

    @Test
    fun `without an account to add the money to, the cost leaves as an expense`() = runTest {
        useCase.sell(input(bar10 to 4.0)).shouldBeRight()

        val expense = savedTransactions.single().shouldBeInstanceOf<Expense>()
        expense.account shouldBe goldAccount.id
        expense.value.amount.value shouldBe (420.0 plusOrMinus 1e-9)
        expense.title?.value shouldBe "Sold 4g 24K gold"
        GoldCalculator.remainingGrams(bar10, goldRepository.findSalesByPurchase(bar10.id)) shouldBe
            (6.0 plusOrMinus 1e-9)
    }

    @Test
    fun `can't sell more than what's left of a piece`() = runTest {
        useCase.sell(input(bar10 to 8.0)).shouldBeRight()

        useCase.sell(input(bar10 to 3.0)).shouldBeLeft()
        useCase.sell(input(bar10 to 2.0)).shouldBeRight()
    }

    @Test
    fun `adding the money to an account needs a price`() = runTest {
        useCase.sell(input(bar10 to 1.0, price24k = 0.0, deposit = bank)).shouldBeLeft()
        useCase.sell(input(bar10 to 1.0, price24k = 0.0)).shouldBeRight()
    }

    @Test
    fun `undo puts everything sold together back and deletes its transaction`() = runTest {
        val sales = useCase.sell(input(bar10 to 10.0, ring5 to 5.0, deposit = bank)).shouldBeRight()

        useCase.undo(sales.first())

        goldRepository.findSales(goldAccount.id).shouldBeEmpty()
        coVerify { transactionRepository.deleteById(sales.first().transaction!!) }
    }

    @Test
    fun `deleting a piece keeps the transaction of what was sold with it`() = runTest {
        val sales = useCase.sell(input(bar10 to 10.0, ring5 to 5.0, deposit = bank)).shouldBeRight()
        savedTransactions.clear()

        useCase.deleteAllFor(ring5)

        goldRepository.findSales(goldAccount.id).map { it.purchase } shouldBe listOf(bar10.id)
        val transfer = savedTransactions.single().shouldBeInstanceOf<Transfer>()
        transfer.id shouldBe sales.first().transaction
        transfer.fromValue.amount.value shouldBe (1_050.0 plusOrMinus 1e-9)
        transfer.toValue.amount.value shouldBe (1_200.0 plusOrMinus 1e-9)
    }

    @Test
    fun `can't sell gold before the day it was bought`() = runTest {
        useCase.sell(input(bar10 to 1.0).copy(time = Instant.parse("2025-12-31T10:00:00Z"))).shouldBeLeft()
        useCase.sell(input(bar10 to 1.0).copy(time = bar10.time)).shouldBeRight()
    }
}
