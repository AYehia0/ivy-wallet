package com.ivy.accounts

import androidx.compose.runtime.Immutable
import com.ivy.data.model.Metal
import com.ivy.legacy.data.model.AccountData
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap
import java.util.UUID

@Immutable
data class AccountsState(
    val baseCurrency: String,
    val accountsData: ImmutableList<AccountData>,
    val totalBalanceWithExcluded: String,
    val totalBalanceWithExcludedText: String,
    val totalBalanceWithoutExcluded: String,
    val totalBalanceWithoutExcludedText: String,
    val reorderVisible: Boolean,
    val compactAccountsModeEnabled: Boolean,
    val hideTotalBalance: Boolean,
    val goldCards: ImmutableMap<UUID, GoldCardUi>,
    /** "Hide balance" is on: balances show as **** until tapped. */
    val hideBalance: Boolean,
)

/** What a gold account shows on its card instead of the monthly income/expenses. */
@Immutable
data class GoldCardUi(
    val metal: Metal,
    val invested: Double,
    val marketValue: Double?,
    val profit: Double?,
    val profitPercent: Double?,
    val totalGrams: Double,
    val pricePerPureGram: Double?,
    /** Everything ever paid for metal in this account. */
    val totalPaid: Double,
    /** Money received for metal sold (gifts at their value). */
    val soldFor: Double,
    val soldGrams: Double,
) {
    /** Everything bought was sold: the card shows the outcome instead of the holdings. */
    val isAllSold: Boolean get() = totalGrams <= 0.0 && totalPaid > 0.0
}
