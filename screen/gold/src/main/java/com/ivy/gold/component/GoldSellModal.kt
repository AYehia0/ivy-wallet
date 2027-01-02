package com.ivy.gold.component

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.ivy.data.model.AccountId
import com.ivy.data.model.GoldItemKind
import com.ivy.data.model.GoldPurchaseId
import com.ivy.design.l0_system.UI
import com.ivy.design.l0_system.style
import com.ivy.domain.usecase.gold.GoldPiece
import com.ivy.domain.usecase.gold.GoldSalePart
import com.ivy.domain.usecase.gold.GoldSalePlanner
import com.ivy.domain.usecase.gold.WholePiecesPlan
import com.ivy.gold.GoldPurchaseUi
import com.ivy.gold.GoldSellForm
import com.ivy.gold.PaidFromAccountUi
import com.ivy.legacy.IvyWalletPreview
import com.ivy.legacy.ivyWalletCtx
import com.ivy.legacy.legacy.ui.theme.modal.ModalNameInput
import com.ivy.legacy.utils.format
import com.ivy.legacy.utils.formatNicely
import com.ivy.legacy.utils.selectEndTextFieldValue
import com.ivy.ui.R
import com.ivy.ui.lowerNameRes
import com.ivy.wallet.ui.theme.components.IvyOutlinedButton
import com.ivy.wallet.ui.theme.modal.IvyModal
import com.ivy.wallet.ui.theme.modal.ModalPositiveButton
import com.ivy.wallet.ui.theme.modal.ModalTitle
import com.ivy.wallet.ui.theme.modal.edit.AmountModal
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

/** A new instance opens a fresh form. */
@Immutable
class GoldSellModalData(
    /** What you have: what's left of each purchase. */
    val holdings: ImmutableList<GoldPurchaseUi>,
    val currency: String,
    /** Today's 24K price per gram, suggested as the price. */
    val currentPricePerPureGram: Double?,
    val today: LocalDate,
) {
    val id: UUID = UUID.randomUUID()
}

private enum class SellMode { WholePieces, AnyWeight }

private enum class SellField { Grams, Price }

// A full screen modal overlay, there's nothing for a caller to modify
@Suppress("LongMethod", "CyclomaticComplexMethod", "ModifierMissing", "ComposeModifierMissing")
@Composable
fun BoxWithConstraintsScope.GoldSellModal(
    modal: GoldSellModalData?,
    depositAccounts: ImmutableList<PaidFromAccountUi>,
    onSell: (GoldSellForm) -> Unit,
    dismiss: () -> Unit,
) {
    val metal = LocalMetal.current
    val metalName = stringResource(metal.lowerNameRes())
    var date by remember(modal) { mutableStateOf(modal?.today ?: LocalDate.now()) }
    val allHoldings = modal?.holdings ?: persistentListOf()
    // Only gold you already had on the day of the sale
    val holdings = remember(allHoldings, date) { allHoldings.filter { !it.date.isAfter(date) } }
    val currency = modal?.currency ?: ""
    val pieces = remember(holdings) {
        holdings.map { GoldPiece(it.purchase, it.remainingGrams, it.boughtAt) }
    }
    val available = holdings.sumOf { it.remainingGrams }

    var mode by remember(modal) { mutableStateOf(SellMode.WholePieces) }
    var grams by remember(modal) { mutableDoubleStateOf(0.0) }
    // Whole pieces chosen for the sale, picked for the weight or tapped by hand
    var selected by remember(modal) { mutableStateOf(emptySet<GoldPurchaseId>()) }
    var noMatch by remember(modal) { mutableStateOf<WholePiecesPlan.NoMatch?>(null) }
    var pricePure by remember(modal) { mutableDoubleStateOf(modal?.currentPricePerPureGram ?: 0.0) }
    var note by remember(modal) { mutableStateOf(selectEndTextFieldValue(null)) }
    var deposit by remember(modal) { mutableStateOf<AccountId?>(null) }

    val ivyContext = ivyWalletCtx()
    var editingField by remember { mutableStateOf<SellField?>(null) }

    fun setWeight(newGrams: Double) {
        grams = newGrams
        if (mode == SellMode.WholePieces) {
            when (val plan = GoldSalePlanner.wholePieces(pieces, newGrams)) {
                is WholePiecesPlan.Exact -> {
                    selected = plan.pieces.map { it.purchase }.toSet()
                    noMatch = null
                }
                is WholePiecesPlan.NoMatch -> {
                    selected = emptySet()
                    noMatch = plan.takeIf { newGrams > 0.0 }
                }
            }
        }
    }

    fun togglePiece(piece: GoldPurchaseUi) {
        selected = if (piece.purchase in selected) selected - piece.purchase else selected + piece.purchase
        grams = holdings.filter { it.purchase in selected }.sumOf { it.remainingGrams }
        noMatch = null
    }

    // A different date can mean different pieces: pick again for the same weight
    LaunchedEffect(holdings) {
        selected = selected.filter { id -> holdings.any { it.purchase == id } }.toSet()
        if (grams > 0.0) setWeight(grams.coerceAtMost(available))
    }

    val parts: List<GoldSalePart> = when (mode) {
        SellMode.WholePieces ->
            holdings
                .filter { it.purchase in selected }
                .map { GoldSalePart(it.purchase, it.remainingGrams) }
        SellMode.AnyWeight -> if (grams > 0.0) GoldSalePlanner.oldestFirst(pieces, grams) else emptyList()
    }
    val holdingsById = holdings.associateBy { it.purchase }
    val received = parts.sumOf { part ->
        val purity = holdingsById[part.purchase]?.purity ?: metal.purityScale
        part.grams * pricePure * purity / metal.purityScale
    }
    val cost = parts.sumOf { part -> part.grams * (holdingsById[part.purchase]?.costPerGram ?: 0.0) }
    val canSell = parts.isNotEmpty() && (deposit == null || pricePure > 0.0)

    // Shops quote the purity you're selling: with one purity, the price is asked in it
    val partPurities = parts.mapNotNull { holdingsById[it.purchase]?.purity }.toSet()
    val pricePurity = partPurities.singleOrNull() ?: metal.referencePurity
    val priceInPurity = pricePure * pricePurity / metal.purityScale

    IvyModal(
        id = modal?.id,
        visible = modal != null,
        dismiss = dismiss,
        PrimaryAction = {
            ModalPositiveButton(
                modifier = Modifier.testTag("gold_sell_confirm"),
                text = stringResource(R.string.gold_sell),
                iconStart = R.drawable.ic_vue_money_card_receive,
                enabled = canSell,
            ) {
                onSell(
                    GoldSellForm(
                        parts = parts,
                        pricePerPureGram = pricePure,
                        date = date,
                        note = note.text.trim(),
                        depositAccount = deposit,
                    )
                )
                dismiss()
            }
        }
    ) {
        Spacer(Modifier.height(32.dp))
        ModalTitle(text = stringResource(R.string.gold_sell_title, metalName))
        Spacer(Modifier.height(4.dp))
        Text(
            modifier = Modifier.padding(horizontal = 32.dp),
            text = stringResource(R.string.gold_sell_available, available.formatGrams()),
            style = UI.typo.b2.style(color = UI.colors.gray, fontWeight = FontWeight.Bold)
        )

        Spacer(Modifier.height(24.dp))
        ChipsRow {
            Chip(
                text = stringResource(R.string.gold_sell_mode_whole),
                selected = mode == SellMode.WholePieces,
            ) {
                mode = SellMode.WholePieces
                setWeight(grams)
            }
            Chip(
                text = stringResource(R.string.gold_sell_mode_custom),
                selected = mode == SellMode.AnyWeight,
            ) {
                mode = SellMode.AnyWeight
                noMatch = null
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            modifier = Modifier.padding(horizontal = 32.dp),
            text = if (mode == SellMode.WholePieces) {
                stringResource(R.string.gold_sell_whole_hint)
            } else {
                stringResource(R.string.gold_sell_custom_hint, metalName)
            },
            style = UI.typo.c.style(color = UI.colors.gray)
        )

        Spacer(Modifier.height(16.dp))
        NumberRow(
            label = stringResource(R.string.gold_weight),
            value = if (grams > 0.0) "${grams.formatGrams()} g" else "—",
            testTag = "gold_sell_grams",
        ) { editingField = SellField.Grams }

        noMatch?.let { plan ->
            Spacer(Modifier.height(12.dp))
            Text(
                modifier = Modifier.padding(horizontal = 32.dp),
                text = stringResource(R.string.gold_sell_no_match, grams.formatGrams()),
                style = UI.typo.c.style(color = UI.colors.red, fontWeight = FontWeight.Bold)
            )
            Spacer(Modifier.height(8.dp))
            ChipsRow {
                listOfNotNull(plan.below, plan.above).forEach { closest ->
                    Chip(text = "${closest.formatGrams()} g", selected = false) { setWeight(closest) }
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        if (mode == SellMode.WholePieces) {
            holdings.sortedBy { it.boughtAt }.forEach { piece ->
                PieceRow(
                    piece = piece,
                    grams = piece.remainingGrams,
                    selected = piece.purchase in selected,
                    onClick = { togglePiece(piece) },
                )
                Spacer(Modifier.height(8.dp))
            }
        } else if (parts.isNotEmpty()) {
            SectionLabel(stringResource(R.string.gold_sell_taken_from))
            Spacer(Modifier.height(8.dp))
            parts.forEach { part ->
                holdingsById[part.purchase]?.let { piece ->
                    PieceRow(piece = piece, grams = part.grams, selected = true, onClick = null)
                    Spacer(Modifier.height(8.dp))
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        NumberRow(
            label = stringResource(R.string.gold_sell_price_karat, metal.purityLabel(pricePurity)),
            value = "${priceInPurity.format(currency)} $currency",
            testTag = "gold_sell_price",
        ) { editingField = SellField.Price }
        val priceHint = when {
            partPurities.size > 1 -> stringResource(
                R.string.gold_sell_price_mixed,
                metal.purityLabel(metal.referencePurity),
            )
            pricePurity != metal.referencePurity -> stringResource(
                R.string.gold_sell_price_as_24k,
                (pricePure * metal.referencePurity / metal.purityScale).format(currency),
                currency,
                metal.purityLabel(metal.referencePurity),
            )
            else -> null
        }
        priceHint?.let {
            Spacer(Modifier.height(8.dp))
            Text(
                modifier = Modifier.padding(horizontal = 32.dp),
                text = it,
                style = UI.typo.c.style(color = UI.colors.gray)
            )
        }

        Spacer(Modifier.height(24.dp))
        Row(
            modifier = Modifier.padding(horizontal = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IvyOutlinedButton(
                text = date.formatNicely(pattern = "EEE, dd MMM yyyy", patternNoWeekDay = "dd MMM yyyy"),
                iconStart = R.drawable.ic_date,
            ) {
                ivyContext.datePicker(initialDate = date) { date = it }
            }
        }

        if (parts.isNotEmpty()) {
            Spacer(Modifier.height(24.dp))
            SellResultCard(received = received, cost = cost, currency = currency)
        }

        Spacer(Modifier.height(24.dp))
        SectionLabel(stringResource(R.string.gold_sale_deposit))
        Spacer(Modifier.height(8.dp))
        ChipsRow {
            Chip(text = stringResource(R.string.gold_sale_deposit_none), selected = deposit == null) {
                deposit = null
            }
            depositAccounts.forEach { account ->
                AccountChip(account = account, selected = deposit == account.account) {
                    deposit = account.account
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            modifier = Modifier.padding(horizontal = 32.dp),
            text = stringResource(R.string.gold_sell_deposit_hint, currency),
            style = UI.typo.c.style(color = UI.colors.gray)
        )

        Spacer(Modifier.height(24.dp))
        ModalNameInput(
            hint = stringResource(R.string.gold_sale_note_hint),
            autoFocusKeyboard = false,
            textFieldValue = note,
            setTextFieldValue = { note = it },
        )
        Spacer(Modifier.height(24.dp))
    }

    val field = editingField
    AmountModal(
        id = remember(field, modal) { UUID.randomUUID() },
        visible = field != null,
        currency = if (field == SellField.Price) currency else "",
        initialAmount = when (field) {
            SellField.Grams -> grams.takeIf { it > 0.0 }
            SellField.Price -> priceInPurity
            null -> null
        },
        decimalCountMax = if (field == SellField.Grams) GramDecimals else 2,
        dismiss = { editingField = null },
    ) { amount ->
        when (field) {
            SellField.Grams -> setWeight(amount.coerceIn(0.0, available))
            SellField.Price -> pricePure = amount.coerceAtLeast(0.0) * metal.purityScale / pricePurity
            null -> Unit
        }
    }
}

@Composable
private fun PieceRow(
    piece: GoldPurchaseUi,
    grams: Double,
    selected: Boolean,
    onClick: (() -> Unit)?,
) {
    val shape = UI.shapes.r4
    Row(
        modifier = Modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .clip(shape)
            .border(2.dp, if (selected) SoldColor else UI.colors.medium, shape)
            .background(if (selected) SoldColor.copy(alpha = 0.12f) else Color.Transparent, shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag("gold_sell_piece"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(UI.shapes.rFull)
                .border(2.dp, if (selected) SoldColor else UI.colors.gray, UI.shapes.rFull)
                .background(if (selected) SoldColor else Color.Transparent, UI.shapes.rFull)
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = piece.label ?: stringResource(kindNameRes(piece.kind)),
                style = UI.typo.b2.style(fontWeight = FontWeight.ExtraBold)
            )
            Text(
                text = stringResource(
                    R.string.gold_bought_on,
                    piece.date.formatNicely(pattern = "dd MMM yyyy", patternNoWeekDay = "dd MMM yyyy")
                ),
                style = UI.typo.c.style(color = UI.colors.gray)
            )
        }
        Text(
            text = "${grams.formatGrams()}g · ${LocalMetal.current.purityLabel(piece.purity)}",
            style = UI.typo.nB2.style(fontWeight = FontWeight.ExtraBold)
        )
    }
}

@Composable
private fun SellResultCard(received: Double, cost: Double, currency: String) {
    val profit = received - cost
    Column(
        modifier = Modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .clip(UI.shapes.r4)
            .background(SoldColor.copy(alpha = 0.12f), UI.shapes.r4)
            .border(2.dp, SoldColor, UI.shapes.r4)
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.gold_sale_you_get).uppercase(),
            style = UI.typo.c.style(fontWeight = FontWeight.ExtraBold, color = UI.colors.gray)
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "${received.format(currency)} $currency",
            style = UI.typo.nH2.style(fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
        )
        Spacer(Modifier.height(16.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(SoldColor.copy(alpha = 0.4f))
        )
        Spacer(Modifier.height(12.dp))
        ResultRow(
            label = stringResource(R.string.gold_sell_cost),
            amount = "${cost.format(currency)} $currency",
            color = UI.colors.pureInverse,
            bold = false,
        )
        Spacer(Modifier.height(4.dp))
        ResultRow(
            label = stringResource(R.string.gold_sale_result),
            amount = signed(profit, currency),
            color = profitColor(profit, UI.colors.gray),
            bold = true,
        )
    }
}

@Composable
private fun ResultRow(label: String, amount: String, color: Color, bold: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            modifier = Modifier.weight(1f),
            text = label,
            style = UI.typo.c.style(
                color = if (bold) UI.colors.pureInverse else UI.colors.gray,
                fontWeight = if (bold) FontWeight.ExtraBold else FontWeight.Bold,
            )
        )
        Text(
            text = amount,
            style = UI.typo.nB2.style(
                color = color,
                fontWeight = if (bold) FontWeight.ExtraBold else FontWeight.Bold,
            )
        )
    }
}

// A plain lookup, not a composable that returns a value: those can't skip recomposition
@StringRes
private fun kindNameRes(kind: GoldItemKind): Int = when (kind) {
    GoldItemKind.Bar -> R.string.gold_kind_bar
    GoldItemKind.Jewelry -> R.string.gold_kind_jewelry
    GoldItemKind.Coin -> R.string.gold_kind_coin
    GoldItemKind.Custom -> R.string.gold_kind_custom
}

@Suppress("MagicNumber")
@Preview
@Composable
private fun Preview() {
    IvyWalletPreview {
        val day = LocalDate.of(2025, 5, 4)
        GoldSellModal(
            modal = GoldSellModalData(
                holdings = listOf(10.0, 5.0, 20.0).mapIndexed { index, grams ->
                    GoldPurchaseUi(
                        purchase = GoldPurchaseId(UUID.randomUUID()),
                        kind = GoldItemKind.Bar,
                        label = null,
                        grams = grams,
                        remainingGrams = grams,
                        purity = 24,
                        gramPrice = 5_520.0,
                        workmanshipPerGram = 0.0,
                        totalPaid = grams * 5_520.0,
                        currency = "EGP",
                        date = day.plusMonths(index.toLong()),
                        boughtAt = Instant.parse("2025-05-04T10:00:00Z").plusSeconds(index * 86_400L),
                        currentValue = null,
                        paidFromAccount = null,
                        paidFromAccountName = null,
                    )
                }.toImmutableList(),
                currency = "EGP",
                currentPricePerPureGram = 6_320.23,
                today = LocalDate.of(2026, 12, 24),
            ),
            depositAccounts = persistentListOf(
                PaidFromAccountUi(AccountId(UUID.randomUUID()), "Bank", 0xFF5C3DF5.toInt(), null),
            ),
            onSell = {},
            dismiss = {},
        )
    }
}
