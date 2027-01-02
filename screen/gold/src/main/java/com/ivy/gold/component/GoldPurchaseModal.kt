package com.ivy.gold.component

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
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
import com.ivy.data.model.Metal
import com.ivy.design.l0_system.UI
import com.ivy.design.l0_system.style
import com.ivy.design.utils.thenIf
import com.ivy.domain.usecase.gold.GoldCalculator
import com.ivy.domain.usecase.gold.TroyOunceInGrams
import com.ivy.gold.GoldPurchaseForm
import com.ivy.gold.GoldPurchaseUi
import com.ivy.gold.PaidFromAccountUi
import com.ivy.legacy.IvyWalletPreview
import com.ivy.legacy.ivyWalletCtx
import com.ivy.legacy.legacy.ui.theme.modal.ModalNameInput
import com.ivy.legacy.utils.format
import com.ivy.legacy.utils.formatNicely
import com.ivy.legacy.utils.selectEndTextFieldValue
import com.ivy.ui.R
import com.ivy.ui.lowerNameRes
import com.ivy.ui.nameRes
import com.ivy.ui.purityNameRes
import com.ivy.wallet.ui.theme.components.ItemIconSDefaultIcon
import com.ivy.wallet.ui.theme.components.IvyOutlinedButton
import com.ivy.wallet.ui.theme.findContrastTextColor
import com.ivy.wallet.ui.theme.modal.DeleteModal
import com.ivy.wallet.ui.theme.modal.IvyModal
import com.ivy.wallet.ui.theme.modal.ModalAddSave
import com.ivy.wallet.ui.theme.modal.ModalDelete
import com.ivy.wallet.ui.theme.modal.ModalTitle
import com.ivy.wallet.ui.theme.modal.edit.AmountModal
import com.ivy.wallet.ui.theme.toComposeColor
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import java.time.LocalDate
import java.util.UUID

/** A new instance opens a fresh form. */
@Immutable
class GoldPurchaseModalData(
    val purchase: GoldPurchaseUi?,
    val currency: String,
    /** Today's 24K price per gram: suggested for new purchases and used to value them. */
    val currentPricePerPureGram: Double?,
    val today: LocalDate,
) {
    val id: UUID = UUID.randomUUID()
}

internal const val GramDecimals = 3

private enum class NumberField { Grams, Purity, GramPrice, Workmanship }

private data class CoinPreset(@StringRes val name: Int, val grams: Double, val purity: Int)

private fun coinPresets(metal: Metal): List<CoinPreset> = when (metal) {
    // Egyptian gold pounds are 21K, plus the standard 1 oz bullion coin
    Metal.Gold -> listOf(
        CoinPreset(R.string.gold_coin_pound, grams = 8.0, purity = 21),
        CoinPreset(R.string.gold_coin_half_pound, grams = 4.0, purity = 21),
        CoinPreset(R.string.gold_coin_quarter_pound, grams = 2.0, purity = 21),
        CoinPreset(R.string.metal_coin_ounce, grams = TroyOunceInGrams, purity = 24),
    )
    Metal.Silver -> listOf(
        CoinPreset(R.string.metal_coin_ounce, grams = TroyOunceInGrams, purity = 999),
    )
}

// A full screen modal overlay, there's nothing for a caller to modify
@Suppress("LongMethod", "CyclomaticComplexMethod", "ModifierMissing", "ComposeModifierMissing")
@Composable
fun BoxWithConstraintsScope.GoldPurchaseModal(
    modal: GoldPurchaseModalData?,
    paidFromAccounts: ImmutableList<PaidFromAccountUi>,
    onSave: (GoldPurchaseForm) -> Unit,
    onDelete: (GoldPurchaseId) -> Unit,
    dismiss: () -> Unit,
) {
    val purchase = modal?.purchase
    val currency = modal?.currency ?: ""
    val metal = LocalMetal.current
    val metalName = stringResource(metal.lowerNameRes())
    val purityOptions = metal.commonPurities

    var kind by remember(modal) { mutableStateOf(purchase?.kind ?: GoldItemKind.Bar) }
    var label by remember(modal) { mutableStateOf(selectEndTextFieldValue(purchase?.label)) }
    var grams by remember(modal) { mutableDoubleStateOf(purchase?.grams ?: 0.0) }
    var purity by remember(modal) { mutableIntStateOf(purchase?.purity ?: metal.referencePurity) }
    var gramPrice by remember(modal) {
        mutableDoubleStateOf(
            purchase?.gramPrice
                ?: modal?.currentPricePerPureGram?.let { it * metal.referencePurity / metal.purityScale }
                ?: 0.0
        )
    }
    var workmanship by remember(modal) { mutableDoubleStateOf(purchase?.workmanshipPerGram ?: 0.0) }
    var date by remember(modal) { mutableStateOf(purchase?.date ?: modal?.today ?: LocalDate.now()) }
    var paidFrom by remember(modal) { mutableStateOf(purchase?.paidFromAccount) }
    // Only suggest a price until the user types one
    var gramPriceEdited by remember(modal) { mutableStateOf(purchase != null) }

    val ivyContext = ivyWalletCtx()
    var editingField by remember { mutableStateOf<NumberField?>(null) }
    var deleteModalVisible by remember(modal) { mutableStateOf(false) }

    val total = GoldCalculator.totalPaid(grams, gramPrice, workmanship)
    val canSave = grams > 0.0 && total > 0.0

    fun selectPurity(newPurity: Int) {
        if (!gramPriceEdited) {
            modal?.currentPricePerPureGram?.let { gramPrice = it * newPurity / metal.purityScale }
        }
        purity = newPurity
    }

    IvyModal(
        id = modal?.id,
        visible = modal != null,
        dismiss = dismiss,
        SecondaryActions = purchase?.let {
            {
                ModalDelete { deleteModalVisible = true }
                Spacer(Modifier.width(16.dp))
            }
        },
        PrimaryAction = {
            ModalAddSave(item = purchase, enabled = canSave) {
                onSave(
                    GoldPurchaseForm(
                        existingPurchase = purchase?.purchase,
                        kind = kind,
                        label = label.text.trim(),
                        grams = grams,
                        purity = purity,
                        gramPrice = gramPrice,
                        workmanshipPerGram = workmanship,
                        date = date,
                        paidFromAccount = paidFrom,
                    )
                )
                dismiss()
            }
        }
    ) {
        Spacer(Modifier.height(32.dp))
        ModalTitle(
            text = stringResource(
                if (purchase != null) R.string.gold_edit_purchase else R.string.gold_new_purchase,
                metalName,
            )
        )

        Spacer(Modifier.height(24.dp))
        ChipsRow {
            GoldItemKind.entries.forEach { option ->
                Chip(text = stringResource(kindNameRes(option)), selected = kind == option) { kind = option }
            }
        }

        if (kind == GoldItemKind.Coin) {
            Spacer(Modifier.height(16.dp))
            SectionLabel(stringResource(R.string.gold_coin_presets))
            Spacer(Modifier.height(8.dp))
            ChipsRow {
                coinPresets(metal).forEach { preset ->
                    val name = stringResource(preset.name)
                    Chip(
                        text = "$name · ${preset.grams.format(2)}g ${metal.purityLabel(preset.purity)}",
                        selected = label.text == name && grams == preset.grams && purity == preset.purity,
                    ) {
                        label = selectEndTextFieldValue(name)
                        grams = preset.grams
                        selectPurity(preset.purity)
                    }
                }
            }
        }

        Spacer(Modifier.height(24.dp))
        ModalNameInput(
            hint = stringResource(R.string.gold_label_hint),
            autoFocusKeyboard = false,
            textFieldValue = label,
            setTextFieldValue = { label = it },
        )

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

        Spacer(Modifier.height(24.dp))
        SectionLabel(stringResource(metal.purityNameRes()))
        Spacer(Modifier.height(8.dp))
        ChipsRow {
            purityOptions.forEach { option ->
                Chip(text = metal.purityLabel(option), selected = purity == option) { selectPurity(option) }
            }
            Chip(
                text = if (purity in purityOptions) "…" else metal.purityLabel(purity),
                selected = purity !in purityOptions,
            ) { editingField = NumberField.Purity }
        }

        Spacer(Modifier.height(24.dp))
        NumberRow(
            label = stringResource(R.string.gold_weight),
            value = if (grams > 0.0) "${grams.format(GramDecimals).trimZeros()} g" else "—",
            testTag = "gold_grams",
        ) { editingField = NumberField.Grams }
        Spacer(Modifier.height(12.dp))
        NumberRow(
            label = stringResource(R.string.gold_gram_price, stringResource(metal.nameRes())),
            value = "${gramPrice.format(currency)} $currency",
            testTag = "gold_gram_price",
        ) { editingField = NumberField.GramPrice }
        Spacer(Modifier.height(12.dp))
        NumberRow(
            label = stringResource(R.string.gold_workmanship),
            value = "${workmanship.format(currency)} $currency",
            testTag = "gold_workmanship",
        ) { editingField = NumberField.Workmanship }

        Spacer(Modifier.height(24.dp))
        TotalCard(
            total = total,
            currency = currency,
            gramPrice = gramPrice,
            workmanship = workmanship,
            grams = grams,
            // What this metal would be worth at today's price, workmanship not included
            worthNow = modal?.currentPricePerPureGram
                ?.takeIf { grams > 0.0 }
                ?.let { it * grams * purity / metal.purityScale },
        )

        Spacer(Modifier.height(24.dp))
        SectionLabel(stringResource(R.string.gold_paid_from))
        Spacer(Modifier.height(8.dp))
        ChipsRow {
            Chip(text = stringResource(R.string.gold_paid_from_none), selected = paidFrom == null) {
                paidFrom = null
            }
            paidFromAccounts.forEach { account ->
                AccountChip(account = account, selected = paidFrom == account.account) {
                    paidFrom = account.account
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            modifier = Modifier.padding(horizontal = 32.dp),
            text = stringResource(R.string.gold_paid_from_hint, currency),
            style = UI.typo.c.style(color = UI.colors.gray)
        )
        Spacer(Modifier.height(24.dp))
    }

    val field = editingField
    AmountModal(
        id = remember(field, modal) { UUID.randomUUID() },
        visible = field != null,
        currency = if (field == NumberField.GramPrice || field == NumberField.Workmanship) currency else "",
        initialAmount = when (field) {
            NumberField.Grams -> grams
            NumberField.Purity -> purity.toDouble()
            NumberField.GramPrice -> gramPrice
            NumberField.Workmanship -> workmanship
            null -> null
        },
        decimalCountMax = when (field) {
            NumberField.Grams -> GramDecimals
            NumberField.Purity -> 0
            else -> 2
        },
        dismiss = { editingField = null },
    ) { amount ->
        when (field) {
            NumberField.Grams -> grams = amount.coerceAtLeast(0.0)
            NumberField.Purity -> selectPurity(amount.toInt().coerceIn(1, metal.purityScale))
            NumberField.GramPrice -> {
                gramPrice = amount.coerceAtLeast(0.0)
                gramPriceEdited = true
            }
            NumberField.Workmanship -> workmanship = amount.coerceAtLeast(0.0)
            null -> Unit
        }
    }

    DeleteModal(
        visible = deleteModalVisible,
        title = stringResource(R.string.gold_delete_purchase),
        description = stringResource(R.string.gold_delete_purchase_description),
        dismiss = { deleteModalVisible = false },
    ) {
        purchase?.let { onDelete(it.purchase) }
        deleteModalVisible = false
        dismiss()
    }
}

internal fun String.trimZeros(): String =
    if (contains('.')) trimEnd('0').trimEnd('.') else this

// A plain lookup, not a composable that returns a value: those can't skip recomposition
@StringRes
private fun kindNameRes(kind: GoldItemKind): Int = when (kind) {
    GoldItemKind.Bar -> R.string.gold_kind_bar
    GoldItemKind.Jewelry -> R.string.gold_kind_jewelry
    GoldItemKind.Coin -> R.string.gold_kind_coin
    GoldItemKind.Custom -> R.string.gold_kind_custom
}

@Composable
internal fun SectionLabel(text: String) {
    Text(
        modifier = Modifier.padding(horizontal = 32.dp),
        text = text,
        style = UI.typo.b2.style(
            color = UI.colors.pureInverse,
            fontWeight = FontWeight.ExtraBold
        )
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ChipsRow(content: @Composable () -> Unit) {
    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        content()
    }
}

@Composable
internal fun Chip(
    text: String,
    selected: Boolean,
    selectedColor: Color = GoldColor,
    onClick: () -> Unit,
) {
    val medium = UI.colors.medium
    val rFull = UI.shapes.rFull
    Text(
        modifier = Modifier
            .clip(rFull)
            .thenIf(!selected) { border(2.dp, medium, rFull) }
            .thenIf(selected) { background(selectedColor, rFull) }
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        text = text,
        style = UI.typo.b2.style(
            color = if (selected) findContrastTextColor(selectedColor) else UI.colors.pureInverse,
            fontWeight = FontWeight.ExtraBold
        )
    )
}

@Composable
internal fun AccountChip(
    account: PaidFromAccountUi,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val accountColor = account.color.toComposeColor()
    val textColor = if (selected) findContrastTextColor(accountColor) else UI.colors.pureInverse
    val medium = UI.colors.medium
    val rFull = UI.shapes.rFull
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
}

@Composable
internal fun NumberRow(
    label: String,
    value: String,
    testTag: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .clip(UI.shapes.r4)
            .background(UI.colors.medium, UI.shapes.r4)
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 18.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            modifier = Modifier.weight(1f),
            text = label,
            style = UI.typo.b2.style(fontWeight = FontWeight.Bold)
        )
        Text(
            text = value,
            style = UI.typo.nB2.style(fontWeight = FontWeight.ExtraBold)
        )
    }
}

@Composable
private fun TotalCard(
    total: Double,
    currency: String,
    gramPrice: Double,
    workmanship: Double,
    grams: Double,
    worthNow: Double?,
) {
    Column(
        modifier = Modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .clip(UI.shapes.r4)
            .background(GoldColor.copy(alpha = 0.18f), UI.shapes.r4)
            .border(2.dp, GoldColor, UI.shapes.r4)
            .padding(vertical = 20.dp, horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.gold_total_paid).uppercase(),
            style = UI.typo.c.style(fontWeight = FontWeight.ExtraBold, color = UI.colors.gray)
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "${total.format(currency)} $currency",
            style = UI.typo.nH2.style(fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(
                R.string.gold_total_formula,
                gramPrice.format(currency),
                workmanship.format(currency),
                grams.format(GramDecimals).trimZeros(),
            ),
            style = UI.typo.nC.style(color = UI.colors.gray, textAlign = TextAlign.Center)
        )
        if (worthNow != null && total > 0.0) {
            Spacer(Modifier.height(16.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(GoldColor.copy(alpha = 0.4f))
            )
            Spacer(Modifier.height(12.dp))
            // Buying at today's price, the loss is the workmanship
            ProfitBreakdown(
                grams = grams,
                gramPrice = gramPrice,
                workmanshipPerGram = workmanship,
                worthNow = worthNow,
                currency = currency,
            )
        }
    }
}

@Suppress("MagicNumber")
@Preview
@Composable
private fun Preview() {
    IvyWalletPreview {
        GoldPurchaseModal(
            modal = GoldPurchaseModalData(
                purchase = null,
                currency = "EGP",
                currentPricePerPureGram = 7_771.43,
                today = LocalDate.of(2026, 12, 22),
            ),
            paidFromAccounts = persistentListOf(
                PaidFromAccountUi(AccountId(UUID.randomUUID()), "Bank", 0xFF5C3DF5.toInt(), null),
                PaidFromAccountUi(AccountId(UUID.randomUUID()), "Cash", 0xFF14CC9E.toInt(), "cash"),
            ),
            onSave = {},
            onDelete = {},
            dismiss = {},
        )
    }
}
