package com.ivy.legacy.ui.component.transaction

import android.annotation.SuppressLint
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ivy.base.legacy.Transaction
import com.ivy.base.model.TransactionType
import com.ivy.data.model.AccountId
import com.ivy.design.l0_system.UI
import com.ivy.design.l0_system.style
import com.ivy.design.utils.thenIf
import com.ivy.legacy.datamodel.Account
import com.ivy.legacy.utils.format
import com.ivy.ui.R
import com.ivy.wallet.ui.theme.components.ItemIconSDefaultIcon
import com.ivy.wallet.ui.theme.findContrastTextColor
import com.ivy.wallet.ui.theme.modal.IvyModal
import com.ivy.wallet.ui.theme.modal.ModalPositiveButton
import com.ivy.wallet.ui.theme.modal.ModalTitle
import com.ivy.wallet.ui.theme.modal.edit.AmountModal
import com.ivy.wallet.ui.theme.toComposeColor
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap
import java.util.UUID

/**
 * Getting (or paying) a planned payment, e.g. a salary planned in USD that the bank pays in EGP.
 * A new instance opens a fresh form.
 */
@Immutable
class SettlePlannedModalData(
    val transaction: Transaction,
    /** The planned payment's own currency: its account's. */
    val currency: String,
    /** The accounts it can go into (or be paid from). */
    val accounts: ImmutableList<Account>,
    /** 1 [currency] in each currency the [accounts] have, from the app's exchange rates. */
    val rates: ImmutableMap<String, Double>,
    val baseCurrency: String,
    val id: UUID = UUID.randomUUID(),
)

@Immutable
data class SettlePlannedForm(
    val transaction: Transaction,
    /** Where the money goes (or comes from). */
    val account: AccountId,
    /** What lands in (or leaves) the account, in its currency. */
    val amount: Double,
    /** The planned amount, in the planned payment's currency. */
    val plannedAmount: Double,
    val plannedCurrency: String,
    val accountCurrency: String,
)

private enum class SettleField { Planned, Rate, Final }

private const val RateDecimals = 4

/** The form's choices and what follows from them. */
@Stable
private class SettleState(private val modal: SettlePlannedModalData) {
    val transaction = modal.transaction
    val currency = modal.currency
    val isExpense = transaction.type == TransactionType.EXPENSE
    var accountId by mutableStateOf(transaction.accountId)
    var planned by mutableDoubleStateOf(transaction.amount.toDouble())

    // The rate starts from the app's rates for the chosen account, and is kept once changed
    private var customRates by mutableStateOf(emptyMap<String, Double>())

    val account: Account? get() = modal.accounts.firstOrNull { it.id == accountId }
    val accountCurrency: String get() = account?.currency ?: modal.baseCurrency
    val converts: Boolean get() = account != null && accountCurrency != currency
    val rate: Double get() = customRates[accountCurrency] ?: modal.rates[accountCurrency] ?: 1.0
    val final: Double get() = if (converts) planned * rate else planned

    fun setRate(newRate: Double) {
        if (newRate > 0.0) customRates = customRates + (accountCurrency to newRate)
    }

    // The bank's final amount decides the rate
    fun setFinal(amount: Double) {
        if (amount > 0.0 && planned > 0.0) setRate(amount / planned)
    }

    fun form(): SettlePlannedForm? = account?.let {
        SettlePlannedForm(
            transaction = transaction,
            account = AccountId(it.id),
            amount = final,
            plannedAmount = planned,
            plannedCurrency = currency,
            accountCurrency = accountCurrency,
        )
    }
}

@SuppressLint("ComposeModifierMissing")
@Suppress("ModifierMissing")
@Composable
fun BoxWithConstraintsScope.SettlePlannedModal(
    modal: SettlePlannedModalData?,
    onSettle: (SettlePlannedForm) -> Unit,
    dismiss: () -> Unit,
) {
    val state = remember(modal) { modal?.let(::SettleState) }
    var editing by remember { mutableStateOf<SettleField?>(null) }
    val isExpense = state?.isExpense == true

    IvyModal(
        id = modal?.id,
        visible = modal != null,
        dismiss = dismiss,
        shiftIfKeyboardShown = false,
        PrimaryAction = {
            ModalPositiveButton(
                modifier = Modifier.testTag("settle_planned_confirm"),
                text = stringResource(if (isExpense) R.string.pay else R.string.get),
                iconStart = if (isExpense) R.drawable.ic_expense else R.drawable.ic_income,
                enabled = state?.form() != null && state.final > 0.0,
            ) {
                state?.form()?.let(onSettle)
                dismiss()
            }
        }
    ) {
        if (state != null && modal != null) {
            SettleContent(state = state, accounts = modal.accounts, onEdit = { editing = it })
        }
    }

    if (state != null) {
        SettleAmountModal(state = state, field = editing, dismiss = { editing = null })
    }
}

@Composable
private fun SettleContent(
    state: SettleState,
    accounts: ImmutableList<Account>,
    onEdit: (SettleField) -> Unit,
) {
    Column {
        Spacer(Modifier.height(32.dp))
        ModalTitle(
            text = stringResource(if (state.isExpense) R.string.settle_pay_title else R.string.settle_get_title)
        )
        state.transaction.title?.takeIf { it.isNotBlank() }?.let {
            Spacer(Modifier.height(4.dp))
            Text(
                modifier = Modifier.padding(horizontal = 32.dp),
                text = it,
                style = UI.typo.b2.style(color = UI.colors.gray, fontWeight = FontWeight.Bold)
            )
        }

        Spacer(Modifier.height(24.dp))
        ValueRow(
            label = stringResource(R.string.settle_planned_amount),
            value = "${state.planned.format(state.currency)} ${state.currency}",
        ) { onEdit(SettleField.Planned) }

        Spacer(Modifier.height(24.dp))
        Text(
            modifier = Modifier.padding(horizontal = 32.dp),
            text = stringResource(if (state.isExpense) R.string.settle_from else R.string.settle_into),
            style = UI.typo.b2.style(fontWeight = FontWeight.ExtraBold)
        )
        Spacer(Modifier.height(12.dp))
        LazyRow(modifier = Modifier.fillMaxWidth()) {
            item { Spacer(Modifier.width(24.dp)) }
            items(accounts, key = { it.id }) {
                AccountChip(account = it, selected = it.id == state.accountId) { state.accountId = it.id }
            }
            item { Spacer(Modifier.width(16.dp)) }
        }

        if (state.converts) {
            Conversion(
                isExpense = state.isExpense,
                rateText = stringResource(
                    R.string.settle_rate_value,
                    state.currency,
                    state.rate.format(RateDecimals),
                    state.accountCurrency,
                ),
                finalText = "${state.final.format(state.accountCurrency)} ${state.accountCurrency}",
                onEdit = onEdit,
            )
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun BoxWithConstraintsScope.SettleAmountModal(
    state: SettleState,
    field: SettleField?,
    dismiss: () -> Unit,
) {
    AmountModal(
        id = remember(field, state) { UUID.randomUUID() },
        visible = field != null,
        currency = when (field) {
            SettleField.Planned -> state.currency
            SettleField.Final -> state.accountCurrency
            SettleField.Rate, null -> ""
        },
        initialAmount = when (field) {
            SettleField.Planned -> state.planned
            SettleField.Rate -> state.rate
            SettleField.Final -> state.final
            null -> null
        },
        decimalCountMax = if (field == SettleField.Rate) RateDecimals else 2,
        dismiss = dismiss,
    ) { amount ->
        when (field) {
            SettleField.Planned -> state.planned = amount.coerceAtLeast(0.0)
            SettleField.Rate -> state.setRate(amount)
            SettleField.Final -> state.setFinal(amount)
            null -> Unit
        }
    }
}

/** The rate and the converted amount: changing either one changes the other. */
@Composable
private fun Conversion(
    isExpense: Boolean,
    rateText: String,
    finalText: String,
    onEdit: (SettleField) -> Unit,
) {
    Column {
        Spacer(Modifier.height(24.dp))
        ValueRow(label = stringResource(R.string.settle_rate), value = rateText) { onEdit(SettleField.Rate) }
        Spacer(Modifier.height(12.dp))
        ValueRow(
            label = stringResource(if (isExpense) R.string.settle_you_pay else R.string.settle_you_get),
            value = finalText,
            highlight = true,
        ) { onEdit(SettleField.Final) }
        Spacer(Modifier.height(8.dp))
        Text(
            modifier = Modifier.padding(horizontal = 32.dp),
            text = stringResource(R.string.settle_rate_hint),
            style = UI.typo.c.style(color = UI.colors.gray)
        )
    }
}

@Composable
private fun ValueRow(
    label: String,
    value: String,
    highlight: Boolean = false,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .padding(horizontal = 24.dp)
            .fillMaxWidth()
            .clip(UI.shapes.r4)
            .background(UI.colors.medium, UI.shapes.r4)
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = UI.typo.b2.style(color = UI.colors.gray, fontWeight = FontWeight.Bold)
        )
        Spacer(Modifier.weight(1f))
        Text(
            text = value,
            style = UI.typo.nB1.style(
                color = if (highlight) UI.colors.green else UI.colors.pureInverse,
                fontWeight = FontWeight.ExtraBold
            )
        )
    }
}

@Composable
private fun AccountChip(
    account: Account,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val accountColor = account.color.toComposeColor()
    val textColor = if (selected) findContrastTextColor(accountColor) else UI.colors.pureInverse
    val medium = UI.colors.medium
    val rFull = UI.shapes.rFull
    Row {
        Row(
            modifier = Modifier
                .clip(rFull)
                .thenIf(!selected) { border(2.dp, medium, rFull) }
                .thenIf(selected) { background(accountColor, rFull) }
                .clickable(onClick = onClick)
                .padding(start = 12.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ItemIconSDefaultIcon(
                iconName = account.icon,
                defaultIcon = R.drawable.ic_custom_account_s,
                tint = textColor
            )
            Spacer(Modifier.width(4.dp))
            Text(
                modifier = Modifier.padding(vertical = 10.dp),
                text = account.name,
                style = UI.typo.b2.style(color = textColor, fontWeight = FontWeight.ExtraBold)
            )
        }
        Spacer(Modifier.width(8.dp))
    }
}
