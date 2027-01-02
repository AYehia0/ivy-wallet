package com.ivy.domain.usecase.gold

import arrow.core.Either
import arrow.core.raise.either
import arrow.core.raise.ensure
import arrow.core.raise.ensureNotNull
import com.ivy.data.model.Account
import com.ivy.data.model.AccountId
import com.ivy.data.model.Expense
import com.ivy.data.model.GoldPurchase
import com.ivy.data.model.GoldSale
import com.ivy.data.model.GoldSaleId
import com.ivy.data.model.GoldSaleKind
import com.ivy.data.model.Metal
import com.ivy.data.model.isMetal
import com.ivy.data.model.PositiveValue
import com.ivy.data.model.Transaction
import com.ivy.data.model.TransactionId
import com.ivy.data.model.TransactionMetadata
import com.ivy.data.model.Transfer
import com.ivy.data.model.primitive.NotBlankTrimmedString
import com.ivy.data.model.primitive.PositiveDouble
import com.ivy.data.repository.AccountRepository
import com.ivy.data.repository.GoldRepository
import com.ivy.data.repository.TransactionRepository
import java.text.DecimalFormat
import java.time.Instant
import java.util.UUID
import javax.inject.Inject

/**
 * Sells gold: one or more [GoldSalePart]s, each out of one purchase (the physical item),
 * recorded together by one transaction that takes their cost out of the gold account:
 * - with an account to add the money to: a transfer, the cost out of the gold account
 *   and the money received into the other account
 * - without one (a gift, or cash you don't track): an expense of the cost on the gold account
 *
 * So the gold account's balance stays the cost of the gold you still have.
 */
class GoldSaleUseCase @Inject constructor(
    private val goldRepository: GoldRepository,
    private val transactionRepository: TransactionRepository,
    private val accountRepository: AccountRepository,
) {
    data class Input(
        val goldAccount: AccountId,
        val parts: List<GoldSalePart>,
        /** Per gram of pure metal, lower purities get their share of it. */
        val pricePerPureGram: Double,
        val time: Instant,
        val note: String?,
        val depositAccount: AccountId?,
    )

    suspend fun sell(input: Input): Either<String, List<GoldSale>> = either {
        val goldAccount = ensureNotNull(accountRepository.findById(input.goldAccount)) {
            "Gold account not found"
        }
        ensure(goldAccount.type.isMetal) { "Not a metal account" }
        ensure(input.parts.isNotEmpty()) { "Choose the gold to sell" }
        ensure(input.pricePerPureGram >= 0.0) { "The price can't be negative" }

        val deposit = input.depositAccount?.let { id ->
            ensureNotNull(accountRepository.findById(id)) { "Account not found" }
        }
        if (deposit != null) {
            ensure(deposit.id != goldAccount.id) { "Can't add the money to the gold account itself" }
            ensure(deposit.asset == goldAccount.asset) {
                "The account must be in ${goldAccount.asset.code}"
            }
            ensure(input.pricePerPureGram > 0.0) { "Enter what you sold it for" }
        }

        val transactionId = TransactionId(UUID.randomUUID())
        val note = input.note?.let(NotBlankTrimmedString::from)?.getOrNull()
        val sales = input.parts.groupBy { it.purchase }.map { (purchaseId, parts) ->
            val purchase = ensureNotNull(goldRepository.findPurchaseById(purchaseId)) {
                "Gold item not found"
            }
            ensure(purchase.account == goldAccount.id) { "The gold item isn't in this account" }
            ensure(!input.time.isBefore(purchase.time)) { "Gold can't be sold before the day it was bought" }
            val grams = PositiveDouble.from(parts.sumOf { it.grams }).bind()
            val available = GoldCalculator.remainingGrams(purchase, goldRepository.findSalesByPurchase(purchase.id))
            ensure(grams.value <= available + GoldGramsEpsilon) {
                "Only ${formatGrams(available)}g of an item are left"
            }
            GoldSale(
                id = GoldSaleId(UUID.randomUUID()),
                account = goldAccount.id,
                purchase = purchase.id,
                kind = GoldSaleKind.Sold,
                grams = grams,
                pricePerGram = input.pricePerPureGram * purchase.purity.fraction,
                asset = goldAccount.asset,
                time = input.time,
                note = note,
                transaction = transactionId,
                depositAccount = deposit?.id,
            )
        }
        sales.forEach { goldRepository.saveSale(it) }
        saveTransaction(transactionId)
        sales
    }

    /** Undoes a sale: everything sold together with [sale] goes back to the holdings. */
    suspend fun undo(sale: GoldSale) {
        val together = sale.transaction?.let { goldRepository.findSalesByTransaction(it) }
            ?.takeIf { it.isNotEmpty() }
            ?: listOf(sale)
        together.forEach { goldRepository.deleteSale(it.id) }
        sale.transaction?.let { transactionRepository.deleteById(it) }
    }

    /** Deletes everything sold from this item, e.g. because the item was deleted. */
    suspend fun deleteAllFor(purchase: GoldPurchase) {
        val sales = goldRepository.findSalesByPurchase(purchase.id)
        sales.forEach { goldRepository.deleteSale(it.id) }
        // Other items sold together keep their transaction, with this item taken out
        sales.mapNotNull { it.transaction }.toSet().forEach { saveTransaction(it) }
    }

    /**
     * Updates the transactions of everything sold from this item after the item was edited,
     * because its cost per gram may have changed.
     */
    suspend fun refreshTransactions(purchase: GoldPurchase) {
        goldRepository.findSalesByPurchase(purchase.id)
            .mapNotNull { it.transaction }
            .toSet()
            .forEach { saveTransaction(it) }
    }

    /** (Re)writes the transaction of everything sold together, or deletes it if nothing is left. */
    private suspend fun saveTransaction(transactionId: TransactionId) {
        val sales = goldRepository.findSalesByTransaction(transactionId)
        val first = sales.firstOrNull()
        val goldAccount = first?.let { accountRepository.findById(it.account) }
        val purchases = sales.mapNotNull { goldRepository.findPurchaseById(it.purchase) }
        if (first == null || goldAccount == null || purchases.isEmpty()) {
            transactionRepository.deleteById(transactionId)
            return
        }
        val purchasesById = purchases.associateBy { it.id }
        val cost = sales.sumOf { sale ->
            purchasesById[sale.purchase]?.let { GoldCalculator.cost(it, sale.grams.value) } ?: 0.0
        }
        val received = sales.sumOf { it.total }
        val deposit = first.depositAccount?.let { accountRepository.findById(it) }

        transaction(
            id = transactionId,
            title = transactionTitle(sales, purchases),
            note = first.note,
            time = first.time,
            goldAccount = goldAccount,
            deposit = deposit,
            cost = cost,
            received = received,
        )?.let { transactionRepository.save(it) }
    }

    @Suppress("LongParameterList")
    private fun transaction(
        id: TransactionId,
        title: NotBlankTrimmedString?,
        note: NotBlankTrimmedString?,
        time: Instant,
        goldAccount: Account,
        deposit: Account?,
        cost: Double,
        received: Double,
    ): Transaction? {
        val costValue = PositiveDouble.from(cost).getOrNull() ?: return null
        val metadata = TransactionMetadata(
            recurringRuleId = null,
            paidForDateTime = null,
            loanRecordId = null,
        )
        val receivedValue = PositiveDouble.from(received).getOrNull()
        return if (deposit != null && receivedValue != null) {
            Transfer(
                id = id,
                title = title,
                description = note,
                category = null,
                time = time,
                settled = true,
                metadata = metadata,
                tags = emptyList(),
                fromAccount = goldAccount.id,
                fromValue = PositiveValue(costValue, goldAccount.asset),
                toAccount = deposit.id,
                toValue = PositiveValue(receivedValue, deposit.asset),
            )
        } else {
            Expense(
                id = id,
                title = title,
                description = note,
                category = null,
                time = time,
                settled = true,
                metadata = metadata,
                tags = emptyList(),
                value = PositiveValue(costValue, goldAccount.asset),
                account = goldAccount.id,
            )
        }
    }

    private fun transactionTitle(sales: List<GoldSale>, purchases: List<GoldPurchase>): NotBlankTrimmedString? {
        val grams = formatGrams(sales.sumOf { it.grams.value })
        val purity = purchases.map { it.purity }.toSet().singleOrNull()?.let { " ${it.label}" } ?: ""
        val metal = (purchases.firstOrNull()?.metal ?: Metal.Gold).name.lowercase()
        return NotBlankTrimmedString.from("Sold ${grams}g$purity $metal").getOrNull()
    }

    private fun formatGrams(grams: Double): String = DecimalFormat("#.###").format(grams)
}
