package com.ivy.accounts

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ivy.data.model.Metal
import com.ivy.data.model.metal
import com.ivy.design.l0_system.UI
import com.ivy.design.l0_system.style
import com.ivy.legacy.data.model.AccountData
import com.ivy.legacy.utils.format
import com.ivy.ui.R
import com.ivy.ui.color
import com.ivy.ui.nameRes
import com.ivy.wallet.ui.theme.Green
import com.ivy.wallet.ui.theme.Red
import com.ivy.wallet.ui.theme.components.BalanceRow
import com.ivy.wallet.ui.theme.components.ItemIconSDefaultIcon
import com.ivy.wallet.ui.theme.dynamicContrast
import com.ivy.wallet.ui.theme.findContrastTextColor
import com.ivy.wallet.ui.theme.toComposeColor
import java.text.DecimalFormat
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * A metal (gold or silver) account shows what the metal is worth now and the overall profit/loss,
 * instead of this month's income and expenses.
 */
@Composable
internal fun GoldAccountCard(
    accountData: AccountData,
    gold: GoldCardUi?,
    hideBalance: Boolean,
    onHiddenBalanceClick: () -> Unit,
    onClick: () -> Unit,
) {
    val account = accountData.account
    val metal = account.type.metal ?: Metal.Gold
    val accountColor = account.color.value.toComposeColor()
    val contrastColor = findContrastTextColor(accountColor)
    val currency = account.asset.code

    Column(
        modifier = Modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .clip(UI.shapes.r4)
            .border(2.dp, metal.color, UI.shapes.r4)
            .clickable(onClick = onClick)
            .testTag("gold_account_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(accountColor, UI.shapes.r4Top)
        ) {
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.width(20.dp))
                ItemIconSDefaultIcon(
                    iconName = account.icon?.id,
                    defaultIcon = R.drawable.ic_custom_crown_s,
                    tint = contrastColor
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = account.name.value,
                    style = UI.typo.b1.style(color = contrastColor, fontWeight = FontWeight.ExtraBold)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    modifier = Modifier
                        .background(metal.color, UI.shapes.rFull)
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                    text = stringResource(metal.nameRes()).uppercase(),
                    style = UI.typo.c.style(color = Color.White, fontWeight = FontWeight.ExtraBold)
                )
                if (gold?.isAllSold == true) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.gold_all_sold),
                        style = UI.typo.c.style(color = accountColor.dynamicContrast(), fontWeight = FontWeight.Bold)
                    )
                }
                if (!account.includeInBalance) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.excluded),
                        style = UI.typo.c.style(color = accountColor.dynamicContrast())
                    )
                }
            }

            Spacer(Modifier.height(4.dp))
            BalanceRow(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .then(
                        if (hideBalance) {
                            Modifier.clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = onHiddenBalanceClick,
                            )
                        } else {
                            Modifier
                        }
                    ),
                textColor = contrastColor,
                hiddenMode = hideBalance,
                currency = currency,
                // All sold: what you made (or lost) is what's left to show
                balance = if (gold?.isAllSold == true) gold.profit ?: 0.0 else gold?.marketValue ?: accountData.balance,
                balanceFontSize = 30.sp,
                currencyFontSize = 30.sp,
                currencyUpfront = false
            )

            val profit = gold?.profit
            if (profit != null) {
                Spacer(Modifier.height(4.dp))
                Text(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .background(UI.colors.pure, UI.shapes.rFull)
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    text = profitPillText(
                        gold = gold,
                        profit = profit,
                        currency = currency,
                        hidden = hideBalance,
                        profitWord = stringResource(if (profit >= 0) R.string.gold_profit else R.string.gold_loss)
                    ),
                    style = UI.typo.nC.style(
                        color = if (profit >= 0) Green else Red,
                        fontWeight = FontWeight.ExtraBold
                    )
                )
            }
            Spacer(Modifier.height(16.dp))
        }

        Spacer(Modifier.height(12.dp))
        GoldStats(
            metal = metal,
            gold = gold,
            fallbackBalance = accountData.balance,
            currency = currency,
            hidden = hideBalance,
        )
        Spacer(Modifier.height(12.dp))
    }
}

private const val Thousand = 1_000.0
private const val Million = 1_000_000.0
private const val ShortenFrom = 100_000.0

// Not a composable: one that returns a value can't skip recomposition
private fun profitPillText(
    gold: GoldCardUi,
    profit: Double,
    currency: String,
    hidden: Boolean,
    profitWord: String,
): String {
    val arrow = if (profit >= 0) "▲ " else "▼ "
    val percent = gold.profitPercent?.let { "${if (it >= 0) "+" else ""}${it.format(2)}%" }
    return when {
        // The percentage alone doesn't tell how much money it is
        hidden -> arrow + percent.orEmpty()
        // The amount is the headline above: here what it is and how much of what you paid
        gold.isAllSold -> {
            arrow + profitWord + percent?.let { "  $it" }.orEmpty()
        }
        else -> {
            val amount = "${if (profit >= 0) "+" else "-"}${kotlin.math.abs(profit).format(currency)} $currency"
            arrow + amount + percent?.let { "  ($it)" }.orEmpty()
        }
    }
}

@Composable
private fun GoldStats(
    metal: Metal,
    gold: GoldCardUi?,
    fallbackBalance: Double,
    currency: String,
    hidden: Boolean,
) {
    // Amounts and weight show as **** with "Hide balance": weight times price is the value
    fun shown(value: String): String = if (hidden) "****" else value

    Row(modifier = Modifier.padding(horizontal = 20.dp)) {
        if (gold?.isAllSold == true) {
            GoldStat(
                modifier = Modifier.weight(1f),
                label = stringResource(R.string.gold_card_bought),
                value = shown("${gold.totalPaid.compact(currency)} $currency"),
            )
            GoldStat(
                modifier = Modifier.weight(1f),
                label = stringResource(R.string.gold_card_sold_for),
                value = shown("${gold.soldFor.compact(currency)} $currency"),
            )
            GoldStat(
                modifier = Modifier.weight(1f),
                label = stringResource(R.string.gold_sold_weight),
                value = shown("${gold.soldGrams.format(2)} g"),
            )
            return@Row
        }
        GoldStat(
            modifier = Modifier.weight(1f),
            label = stringResource(R.string.gold_invested),
            value = shown("${(gold?.invested ?: fallbackBalance).compact(currency)} $currency"),
        )
        GoldStat(
            modifier = Modifier.weight(1f),
            label = stringResource(R.string.gold_total_weight),
            value = shown("${(gold?.totalGrams ?: 0.0).format(2)} g"),
        )
        GoldStat(
            modifier = Modifier.weight(1f),
            label = stringResource(R.string.metal_per_gram, metal.purityLabel(metal.referencePurity)),
            // Priced per gram of the purity shown: 24K gold is pure, fine silver is 999
            value = gold?.pricePerPureGram
                ?.let { it * metal.referencePurity / metal.purityScale }
                ?.format(currency) ?: "—",
        )
    }
}

/** "623k", "1.25m"; amounts under 100k still fit and are shown in full. */
internal fun Double.compact(currency: String): String {
    val magnitude = abs(this)
    return when {
        magnitude >= Million -> "${DecimalFormat("#.##").format(this / Million)}m"
        magnitude >= ShortenFrom -> "${(this / Thousand).roundToLong()}k"
        else -> format(currency)
    }
}

@Composable
private fun GoldStat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(
            text = label.uppercase(),
            style = UI.typo.c.style(color = UI.colors.gray, fontWeight = FontWeight.Bold)
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = value,
            style = UI.typo.nB2.style(fontWeight = FontWeight.ExtraBold),
            maxLines = 1,
        )
    }
}
