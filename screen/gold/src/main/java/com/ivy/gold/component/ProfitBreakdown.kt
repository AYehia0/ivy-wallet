package com.ivy.gold.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ivy.design.l0_system.UI
import com.ivy.design.l0_system.style
import com.ivy.legacy.utils.format
import com.ivy.ui.R
import com.ivy.ui.nameRes

/**
 * Explains a gold profit/loss as its two parts:
 * how much the gold price moved since buying, minus the workmanship that no shop pays back.
 *
 * @param gramPrice the gold price paid per gram, without workmanship
 * @param worthNow what the gold is worth at today's price
 */
@Composable
internal fun ProfitBreakdown(
    grams: Double,
    gramPrice: Double,
    workmanshipPerGram: Double,
    worthNow: Double,
    currency: String,
    modifier: Modifier = Modifier,
) {
    val priceChange = worthNow - gramPrice * grams
    val workmanship = workmanshipPerGram * grams
    val profit = priceChange - workmanship
    val paid = (gramPrice + workmanshipPerGram) * grams

    Column(modifier = modifier.fillMaxWidth()) {
        BreakdownRow(
            label = stringResource(
                R.string.gold_breakdown_price,
                stringResource(LocalMetal.current.nameRes()),
                signed(priceChange / grams, currency),
            ),
            amount = signed(priceChange, currency),
            amountColor = profitColor(priceChange, UI.colors.gray),
        )
        Spacer(Modifier.height(4.dp))
        BreakdownRow(
            label = stringResource(R.string.gold_breakdown_workmanship),
            amount = if (workmanship > 0.0) signed(-workmanship, currency) else "${0.0.format(currency)} $currency",
            amountColor = if (workmanship > 0.0) profitColor(-workmanship, UI.colors.gray) else UI.colors.gray,
        )
        Spacer(Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(UI.colors.medium)
        )
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                modifier = Modifier.weight(1f),
                text = stringResource(R.string.gold_breakdown_result),
                style = UI.typo.b2.style(fontWeight = FontWeight.ExtraBold)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = signed(profit, currency) +
                    if (paid > 0.0) "  (${signedPercent(profit / paid * Percent)})" else "",
                style = UI.typo.nB2.style(
                    color = profitColor(profit, UI.colors.gray),
                    fontWeight = FontWeight.ExtraBold
                )
            )
        }
    }
}

@Composable
private fun BreakdownRow(label: String, amount: String, amountColor: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            modifier = Modifier.weight(1f),
            text = label,
            style = UI.typo.c.style(color = UI.colors.gray)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = amount,
            style = UI.typo.nC.style(color = amountColor, fontWeight = FontWeight.Bold)
        )
    }
}
