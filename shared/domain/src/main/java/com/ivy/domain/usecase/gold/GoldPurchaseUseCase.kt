package com.ivy.domain.usecase.gold

import arrow.core.Either
import arrow.core.raise.either
import arrow.core.raise.ensure
import arrow.core.raise.ensureNotNull
import com.ivy.data.model.Account
import com.ivy.data.model.AccountId
import com.ivy.data.model.GoldItemKind
import com.ivy.data.model.GoldPurchase
import com.ivy.data.model.GoldPurchaseId
import com.ivy.data.model.Income
import com.ivy.data.model.Purity
import com.ivy.data.model.metal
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
 * Saves and deletes metal (gold or silver) purchases together with the transaction that records
 * the money: a transfer from the "paid from" account, or an income to the metal account when
 * there's none. The metal comes from the account.
 */
class GoldPurchaseUseCase @Inject constructor(
    private val goldRepository: GoldRepository,
    private val transactionRepository: TransactionRepository,
    private val accountRepository: AccountRepository,
    private val goldSaleUseCase: GoldSaleUseCase,
) {
    data class Input(
        val existingPurchase: GoldPurchaseId?,
        val goldAccount: AccountId,
        val kind: GoldItemKind,
        val label: String?,
        val grams: Double,
        /** In the account's metal units: karats for gold, fineness for silver. */
        val purity: Int,
        val gramPrice: Double,
        val workmanshipPerGram: Double,
        val time: Instant,
        val paidFromAccount: AccountId?,
    )

    suspend fun save(input: Input): Either<String, GoldPurchase> = either {
        val goldAccount = ensureNotNull(accountRepository.findById(input.goldAccount)) {
            "Gold account not found"
        }
        val metal = ensureNotNull(goldAccount.type.metal) { "Not a metal account" }
        ensure(input.gramPrice >= 0.0) { "The price can't be negative" }
        ensure(input.workmanshipPerGram >= 0.0) { "Workmanship can't be negative" }

        val paidFrom = input.paidFromAccount?.let { id ->
            ensureNotNull(accountRepository.findById(id)) { "Paid from account not found" }
        }
        if (paidFrom != null) {
            ensure(paidFrom.id != goldAccount.id) { "Can't pay from the gold account itself" }
            ensure(paidFrom.asset == goldAccount.asset) {
                "The paying account must be in ${goldAccount.asset.code}"
            }
        }

        val grams = PositiveDouble.from(input.grams).bind()
        val purity = ensureNotNull(Purity.from(metal, input.purity)) {
            "Purity must be between 1 and ${metal.purityScale}"
        }
        val totalPaid = PositiveDouble.from(
            GoldCalculator.totalPaid(
                grams = grams.value,
                gramPrice = input.gramPrice,
                workmanshipPerGram = input.workmanshipPerGram
            )
        ).bind()

        val existing = input.existingPurchase?.let { goldRepository.findPurchaseById(it) }
        if (existing != null) {
            val sales = goldRepository.findSalesByPurchase(existing.id)
            val goneGrams = sales.sumOf { it.grams.value }
            ensure(grams.value + GoldGramsEpsilon >= goneGrams) {
                "${DecimalFormat("#.###").format(goneGrams)}g of this item were already sold or given away"
            }
            ensure(sales.none { it.time.isBefore(input.time) }) {
                "Some of this item was sold before that date"
            }
        }
        val transactionId = existing?.transaction ?: TransactionId(UUID.randomUUID())
        val label = input.label?.let(NotBlankTrimmedString::from)?.getOrNull()

        val transaction = purchaseTransaction(
            id = transactionId,
            title = transactionTitle(label, grams.value, purity),
            goldAccount = goldAccount,
            paidFrom = paidFrom,
            total = totalPaid,
            time = input.time,
        )
        transactionRepository.save(transaction)

        val purchase = GoldPurchase(
            id = existing?.id ?: GoldPurchaseId(UUID.randomUUID()),
            account = goldAccount.id,
            kind = input.kind,
            label = label,
            grams = grams,
            purity = purity,
            gramPrice = input.gramPrice,
            workmanshipPerGram = input.workmanshipPerGram,
            totalPaid = totalPaid,
            asset = goldAccount.asset,
            time = input.time,
            transaction = transactionId,
            paidFromAccount = paidFrom?.id,
        )
        goldRepository.savePurchase(purchase)
        if (existing != null) goldSaleUseCase.refreshTransactions(purchase)
        purchase
    }

    /** Deletes the purchase, its transaction and everything sold or given away from it. */
    suspend fun delete(purchase: GoldPurchase) {
        goldSaleUseCase.deleteAllFor(purchase)
        purchase.transaction?.let { transactionRepository.deleteById(it) }
        goldRepository.deletePurchase(purchase.id)
    }

    private fun purchaseTransaction(
        id: TransactionId,
        title: NotBlankTrimmedString?,
        goldAccount: Account,
        paidFrom: Account?,
        total: PositiveDouble,
        time: Instant,
    ): Transaction {
        val metadata = TransactionMetadata(
            recurringRuleId = null,
            paidForDateTime = null,
            loanRecordId = null,
        )
        return if (paidFrom != null) {
            Transfer(
                id = id,
                title = title,
                description = null,
                category = null,
                time = time,
                settled = true,
                metadata = metadata,
                tags = emptyList(),
                fromAccount = paidFrom.id,
                fromValue = PositiveValue(total, paidFrom.asset),
                toAccount = goldAccount.id,
                toValue = PositiveValue(total, goldAccount.asset),
            )
        } else {
            Income(
                id = id,
                title = title,
                description = null,
                category = null,
                time = time,
                settled = true,
                metadata = metadata,
                tags = emptyList(),
                value = PositiveValue(total, goldAccount.asset),
                account = goldAccount.id,
            )
        }
    }

    private fun transactionTitle(
        label: NotBlankTrimmedString?,
        grams: Double,
        purity: Purity,
    ): NotBlankTrimmedString? {
        val weight = "${DecimalFormat("#.###").format(grams)}g ${purity.label} ${purity.metal.name.lowercase()}"
        val title = label?.let { "${it.value} · $weight" } ?: weight
        return NotBlankTrimmedString.from(title).getOrNull()
    }
}
