package com.ivy.gold

import androidx.compose.runtime.Immutable
import com.ivy.data.model.AccountId
import com.ivy.data.model.GoldItemKind
import com.ivy.data.model.GoldPurchaseId
import com.ivy.data.model.GoldSaleId
import com.ivy.data.model.Metal
import com.ivy.data.model.GoldPriceSource
import com.ivy.domain.usecase.gold.GoldChartPoint
import com.ivy.domain.usecase.gold.GoldSalePart
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import java.time.Instant
import java.time.LocalDate

@Immutable
data class GoldState(
    val account: GoldAccountUi?,
    val summary: GoldSummaryUi,
    val prices: GoldPricesUi?,
    /** Today's price per gram of pure metal in the account's currency, for valuing new purchases. */
    val accountPricePerPureGram: Double?,
    val priceCurrency: String,
    val chart: ImmutableList<GoldChartPoint>,
    /** Items you still have, at least part of. */
    val purchases: ImmutableList<GoldPurchaseUi>,
    /** Gold sold, newest first. */
    val sales: ImmutableList<GoldSaleGroupUi>,
    /** Accounts that can pay for gold or receive the money from selling it. */
    val paidFromAccounts: ImmutableList<PaidFromAccountUi>,
) {
    companion object {
        val Initial = GoldState(
            account = null,
            summary = GoldSummaryUi.Empty,
            prices = null,
            accountPricePerPureGram = null,
            priceCurrency = "",
            chart = persistentListOf(),
            purchases = persistentListOf(),
            sales = persistentListOf(),
            paidFromAccounts = persistentListOf(),
        )
    }
}

@Immutable
data class GoldAccountUi(
    val account: AccountId,
    val name: String,
    val color: Int,
    val icon: String?,
    val currency: String,
    val metal: Metal,
    val includeInBalance: Boolean,
    val orderNum: Double,
)

@Immutable
data class GoldSummaryUi(
    /** Everything ever paid for gold, including gold that's gone. */
    val totalPaid: Double,
    val totalGrams: Double,
    val pureGrams: Double,
    val invested: Double,
    val marketValue: Double?,
    /** Overall: on the gold you have plus what you made on gold that's gone. */
    val profit: Double?,
    val profitPercent: Double?,
    val unrealizedProfit: Double?,
    val realizedProfit: Double,
    /** Purity (karat or fineness) to grams, purest first. */
    val gramsByPurity: ImmutableMap<Int, Double>,
    val soldGrams: Double,
    val soldFor: Double,
    val givenGrams: Double,
    val givenValue: Double,
) {
    /** Everything bought was sold or given away. */
    val isAllGone: Boolean get() = totalGrams <= 0.0 && totalPaid > 0.0

    companion object {
        val Empty = GoldSummaryUi(
            totalPaid = 0.0,
            totalGrams = 0.0,
            pureGrams = 0.0,
            invested = 0.0,
            marketValue = null,
            profit = null,
            profitPercent = null,
            unrealizedProfit = null,
            realizedProfit = 0.0,
            gramsByPurity = persistentMapOf(),
            soldGrams = 0.0,
            soldFor = 0.0,
            givenGrams = 0.0,
            givenValue = 0.0,
        )
    }
}

@Immutable
data class GoldPricesUi(
    val metal: Metal,
    val currency: String,
    val source: GoldPriceSource,
    val pricePerPureGram: Double,
)

fun GoldPricesUi.pricePerGram(purity: Int): Double = pricePerPureGram * purity / metal.purityScale

@Immutable
data class GoldPurchaseUi(
    val purchase: GoldPurchaseId,
    val kind: GoldItemKind,
    val label: String?,
    val grams: Double,
    /** Grams you still have, less than [grams] after selling or giving away part of it. */
    val remainingGrams: Double,
    val purity: Int,
    val gramPrice: Double,
    val workmanshipPerGram: Double,
    val totalPaid: Double,
    val currency: String,
    val date: LocalDate,
    val boughtAt: Instant,
    /** What the [remainingGrams] are worth today. */
    val currentValue: Double?,
    val paidFromAccount: AccountId?,
    val paidFromAccountName: String?,
) {
    val isPartlyGone: Boolean get() = remainingGrams < grams

    /** What one gram of it cost, workmanship included. */
    val costPerGram: Double get() = totalPaid / grams
}

/** Everything sold together in one go. */
@Immutable
data class GoldSaleGroupUi(
    /** One of the sales, to undo them all. */
    val sale: GoldSaleId,
    val date: LocalDate,
    val grams: Double,
    val pieces: Int,
    /** Money received (or, without an account, what it was worth). */
    val total: Double,
    /** What the gold cost when it was bought. */
    val cost: Double,
    val currency: String,
    val note: String?,
    val depositAccountName: String?,
    /** Recorded as a gift by an older version of the gold account. */
    val isGift: Boolean,
) {
    val profit: Double get() = total - cost
}

@Immutable
data class PaidFromAccountUi(
    val account: AccountId,
    val name: String,
    val color: Int,
    val icon: String?,
)

/** What the sell form produces when saving. */
@Immutable
data class GoldSellForm(
    val parts: List<GoldSalePart>,
    val pricePerPureGram: Double,
    val date: LocalDate,
    val note: String,
    val depositAccount: AccountId?,
)

/** What the purchase form produces when saving. */
@Immutable
data class GoldPurchaseForm(
    val existingPurchase: GoldPurchaseId?,
    val kind: GoldItemKind,
    val label: String,
    val grams: Double,
    val purity: Int,
    val gramPrice: Double,
    val workmanshipPerGram: Double,
    val date: LocalDate,
    val paidFromAccount: AccountId?,
)
