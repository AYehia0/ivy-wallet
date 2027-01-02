package com.ivy.gold

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ivy.data.model.AccountId
import com.ivy.gold.component.LocalMetal
import com.ivy.legacy.datamodel.Account as LegacyAccount
import com.ivy.ui.lowerNameRes
import com.ivy.ui.shopPurity
import com.ivy.ui.shownPurities
import com.ivy.wallet.ui.theme.modal.DeleteModal
import com.ivy.wallet.ui.theme.modal.edit.AccountModal
import com.ivy.wallet.ui.theme.modal.edit.AccountModalData
import com.ivy.data.model.GoldItemKind
import com.ivy.data.model.GoldPurchaseId
import com.ivy.data.model.Metal
import com.ivy.data.model.accountType
import com.ivy.data.model.GoldPriceSource
import com.ivy.design.l0_system.UI
import com.ivy.design.l0_system.style
import com.ivy.gold.component.GoldChart
import com.ivy.gold.component.previewPoint
import com.ivy.gold.component.GoldColor
import com.ivy.gold.component.GoldPurchaseModal
import com.ivy.gold.component.GoldPurchaseModalData
import com.ivy.gold.component.GiftColor
import com.ivy.gold.component.GoldSellModal
import com.ivy.gold.component.GoldSellModalData
import com.ivy.gold.component.SoldColor
import com.ivy.gold.component.ProfitBreakdown
import com.ivy.gold.component.GramDecimals
import com.ivy.gold.component.profitColor
import com.ivy.gold.component.signed
import com.ivy.legacy.IvyWalletPreview
import com.ivy.legacy.utils.format
import com.ivy.legacy.utils.formatNicely
import com.ivy.legacy.utils.setStatusBarDarkTextCompat
import com.ivy.navigation.GoldScreen
import com.ivy.navigation.TransactionsScreen
import com.ivy.navigation.navigation
import com.ivy.ui.R
import com.ivy.wallet.domain.data.IvyCurrency
import com.ivy.wallet.ui.theme.Transparent
import com.ivy.wallet.ui.theme.components.BalanceRow
import com.ivy.wallet.ui.theme.components.CircleButton
import com.ivy.wallet.ui.theme.components.ItemIconMDefaultIcon
import com.ivy.wallet.ui.theme.components.IvyButton
import com.ivy.wallet.ui.theme.components.IvyIcon
import com.ivy.wallet.ui.theme.components.IvyOutlinedButton
import com.ivy.wallet.ui.theme.Gradient
import com.ivy.wallet.ui.theme.components.BackBottomBar
import com.ivy.wallet.ui.theme.dynamicContrast
import com.ivy.wallet.ui.theme.findContrastTextColor
import com.ivy.wallet.ui.theme.isDarkColor
import com.ivy.wallet.ui.theme.modal.CurrencyModal
import com.ivy.wallet.ui.theme.modal.edit.AmountModal
import com.ivy.wallet.ui.theme.toComposeColor
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import java.time.LocalDate
import java.util.UUID

private val GoldButtonGradient = Gradient(Color(0xFFB8860B), Color(0xFFE6BE4A))
private val SilverButtonGradient = Gradient(Color(0xFF7D848F), Color(0xFFC3C8D0))

private fun buttonGradient(metal: Metal): Gradient = when (metal) {
    Metal.Gold -> GoldButtonGradient
    Metal.Silver -> SilverButtonGradient
}

@Composable
fun BoxWithConstraintsScope.GoldScreen(screen: GoldScreen) {
    val viewModel: GoldViewModel = viewModel()
    LaunchedEffect(screen.accountId) {
        viewModel.start(screen)
    }
    val state = viewModel.uiState()
    CompositionLocalProvider(LocalMetal provides (state.account?.metal ?: Metal.Gold)) {
        UI(state = state, onEvent = viewModel::onEvent)
    }
}

@Suppress("LongMethod")
@Composable
private fun BoxWithConstraintsScope.UI(
    state: GoldState,
    onEvent: (GoldEvent) -> Unit,
) {
    val nav = navigation()
    val account = state.account
    val metal = LocalMetal.current
    val metalName = stringResource(metal.lowerNameRes())
    val addText = stringResource(R.string.gold_buy, metalName)
    val itemColor = account?.color?.toComposeColor() ?: GoldColor
    val currency = account?.currency ?: ""

    var purchaseModal by remember { mutableStateOf<GoldPurchaseModalData?>(null) }
    var sellModal by remember { mutableStateOf<GoldSellModalData?>(null) }
    var undoSale by remember { mutableStateOf<GoldSaleGroupUi?>(null) }
    var accountModal by remember { mutableStateOf<AccountModalData?>(null) }
    var deleteAccountVisible by remember { mutableStateOf(false) }
    var priceModalPurity by remember { mutableStateOf<Int?>(null) }
    var currencyModalVisible by remember { mutableStateOf(false) }

    fun openPurchaseModal(purchase: GoldPurchaseUi?) {
        purchaseModal = GoldPurchaseModalData(
            purchase = purchase,
            currency = currency,
            currentPricePerPureGram = state.accountPricePerPureGram,
            today = LocalDate.now(),
        )
    }

    fun openAccountModal() {
        val goldAccount = account ?: return
        accountModal = AccountModalData(
            account = LegacyAccount(
                name = goldAccount.name,
                color = goldAccount.color,
                currency = goldAccount.currency,
                icon = goldAccount.icon,
                orderNum = goldAccount.orderNum,
                includeInBalance = goldAccount.includeInBalance,
                id = goldAccount.account.value,
                type = metal.accountType(),
            ),
            baseCurrency = goldAccount.currency,
            balance = state.summary.invested,
            autoFocusKeyboard = false,
            editingGold = true,
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(itemColor)
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(top = 16.dp)
                .clip(UI.shapes.r1Top)
                .background(UI.colors.pure)
                .testTag("gold_lazy_column"),
        ) {
            item(key = "header") {
                Header(
                    state = state,
                    itemColor = itemColor,
                    onClose = { nav.back() },
                    onEdit = { openAccountModal() },
                    onDelete = { deleteAccountVisible = true },
                )
            }

            item(key = "prices") {
                Spacer(Modifier.height(24.dp))
                PricesCard(
                    prices = state.prices,
                    priceCurrency = state.priceCurrency,
                    onSetPrice = { purity -> priceModalPurity = purity },
                    onUseSpot = { onEvent(GoldEvent.UseSpotPrice) },
                    onChangeCurrency = { currencyModalVisible = true },
                )
            }

            item(key = "chart") {
                Spacer(Modifier.height(16.dp))
                Card {
                    CardTitle(stringResource(R.string.gold_chart_title))
                    Spacer(Modifier.height(16.dp))
                    GoldChart(points = state.chart, currency = currency)
                }
            }

            item(key = "holdings_title") {
                Spacer(Modifier.height(32.dp))
                Row(
                    modifier = Modifier.padding(horizontal = 24.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        modifier = Modifier.weight(1f),
                        text = stringResource(R.string.gold_holdings),
                        style = UI.typo.b1.style(fontWeight = FontWeight.ExtraBold)
                    )
                    state.summary.gramsByPurity.forEach { (purity, grams) ->
                        PurityBadge(text = "${metal.purityLabel(purity)} · ${grams.formatGrams()}g")
                        Spacer(Modifier.width(6.dp))
                    }
                }
                Spacer(Modifier.height(12.dp))
            }

            if (state.purchases.isEmpty()) {
                item(key = "holdings_empty") {
                    Text(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 32.dp, vertical = 24.dp),
                        text = stringResource(
                            if (state.summary.isAllGone) R.string.gold_no_holdings_left else R.string.gold_no_holdings,
                            metalName,
                            addText,
                        ),
                        style = UI.typo.b2.style(color = UI.colors.gray, textAlign = TextAlign.Center)
                    )
                }
            }

            items(items = state.purchases, key = { it.purchase.value.toString() }) { purchase ->
                PurchaseCard(purchase = purchase) { openPurchaseModal(purchase) }
                Spacer(Modifier.height(12.dp))
            }

            if (state.sales.isNotEmpty()) {
                item(key = "sales_title") {
                    Spacer(Modifier.height(20.dp))
                    Text(
                        modifier = Modifier.padding(horizontal = 24.dp),
                        text = stringResource(R.string.gold_sold_title),
                        style = UI.typo.b1.style(fontWeight = FontWeight.ExtraBold)
                    )
                    Spacer(Modifier.height(12.dp))
                }
                items(items = state.sales, key = { it.sale.value.toString() }) { sale ->
                    SaleCard(sale = sale) { undoSale = sale }
                    Spacer(Modifier.height(12.dp))
                }
            }

            item(key = "transactions") {
                Spacer(Modifier.height(12.dp))
                Text(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            account?.let {
                                nav.navigateTo(TransactionsScreen(accountId = it.account.value, categoryId = null))
                            }
                        }
                        .padding(vertical = 16.dp)
                        .testTag("gold_all_transactions"),
                    text = stringResource(R.string.gold_all_transactions),
                    style = UI.typo.b2.style(
                        color = UI.colors.primary,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center
                    )
                )
            }

            item(key = "bottom_spacer") {
                Spacer(Modifier.height(150.dp)) // space for the bottom bar
            }
        }
    }

    BackBottomBar(onBack = { nav.back() }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (state.purchases.isNotEmpty()) {
                IvyOutlinedButton(
                    modifier = Modifier.testTag("gold_sell"),
                    text = stringResource(R.string.gold_sell),
                    iconStart = R.drawable.ic_vue_money_card_receive,
                    solidBackground = true,
                    iconTint = SoldColor,
                    textColor = SoldColor,
                    borderColor = SoldColor,
                    padding = 14.dp,
                ) {
                    sellModal = GoldSellModalData(
                        holdings = state.purchases,
                        currency = currency,
                        currentPricePerPureGram = state.accountPricePerPureGram,
                        today = LocalDate.now(),
                    )
                }
                Spacer(Modifier.width(12.dp))
            }
            IvyButton(
                modifier = Modifier.testTag("gold_buy"),
                text = addText,
                iconStart = R.drawable.ic_plus,
                backgroundGradient = buttonGradient(metal),
                enabled = account != null,
            ) {
                openPurchaseModal(null)
            }
        }
    }

    GoldPurchaseModal(
        modal = purchaseModal,
        paidFromAccounts = state.paidFromAccounts,
        onSave = { onEvent(GoldEvent.SavePurchase(it)) },
        onDelete = { onEvent(GoldEvent.DeletePurchase(it)) },
        dismiss = { purchaseModal = null },
    )

    GoldSellModal(
        modal = sellModal,
        depositAccounts = state.paidFromAccounts,
        onSell = { onEvent(GoldEvent.Sell(it)) },
        dismiss = { sellModal = null },
    )

    DeleteModal(
        visible = undoSale != null,
        title = stringResource(R.string.gold_undo_sale),
        description = stringResource(R.string.gold_undo_sale_description, metalName),
        buttonText = stringResource(R.string.gold_undo),
        dismiss = { undoSale = null },
    ) {
        undoSale?.let { onEvent(GoldEvent.UndoSale(it.sale)) }
        undoSale = null
    }

    AccountModal(
        modal = accountModal,
        onCreateAccount = {},
        onEditAccount = { edited, _ -> onEvent(GoldEvent.EditAccount(edited)) },
        dismiss = { accountModal = null },
    )

    DeleteModal(
        visible = deleteAccountVisible,
        title = stringResource(R.string.gold_delete_account, account?.name ?: ""),
        description = stringResource(R.string.gold_delete_account_description, metalName),
        dismiss = { deleteAccountVisible = false },
    ) {
        deleteAccountVisible = false
        onEvent(GoldEvent.DeleteAccount)
    }

    val purity = priceModalPurity
    AmountModal(
        id = remember(purity) { UUID.randomUUID() },
        visible = purity != null,
        currency = state.priceCurrency,
        initialAmount = purity?.let { state.prices?.pricePerGram(it) },
        Header = {
            Spacer(Modifier.height(24.dp))
            Text(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                text = stringResource(
                    R.string.gold_set_price_title,
                    state.priceCurrency,
                    metal.purityLabel(purity ?: metal.referencePurity),
                ),
                style = UI.typo.b1.style(fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
            )
        },
        dismiss = { priceModalPurity = null },
    ) { price ->
        if (purity != null && price > 0.0) onEvent(GoldEvent.SetManualPrice(price, purity))
    }

    CurrencyModal(
        title = stringResource(R.string.choose_currency),
        initialCurrency = IvyCurrency.fromCode(state.priceCurrency),
        visible = currencyModalVisible,
        dismiss = { currencyModalVisible = false },
    ) {
        onEvent(GoldEvent.ChangePriceCurrency(it))
    }
}

@Composable
private fun Header(
    state: GoldState,
    itemColor: Color,
    onClose: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val contrastColor = findContrastTextColor(itemColor)
    setStatusBarDarkTextCompat(darkText = !isDarkColor(itemColor))
    val account = state.account
    val currency = account?.currency ?: ""
    val summary = state.summary

    Column(modifier = Modifier.background(itemColor)) {
        Spacer(Modifier.height(20.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.width(24.dp))
            CircleButton(
                modifier = Modifier.testTag("gold_close"),
                icon = R.drawable.ic_dismiss,
                borderColor = contrastColor,
                tint = contrastColor,
                backgroundColor = Transparent,
                onClick = onClose,
            )
            Spacer(Modifier.weight(1f))
            IvyOutlinedButton(
                modifier = Modifier.testTag("gold_edit_account"),
                text = stringResource(R.string.edit),
                iconStart = R.drawable.ic_edit,
                borderColor = contrastColor,
                iconTint = contrastColor,
                textColor = contrastColor,
                onClick = onEdit,
            )
            Spacer(Modifier.width(12.dp))
            CircleButton(
                modifier = Modifier.testTag("gold_delete_account"),
                icon = R.drawable.ic_delete,
                borderColor = contrastColor,
                tint = contrastColor,
                backgroundColor = Transparent,
                onClick = onDelete,
            )
            Spacer(Modifier.width(24.dp))
        }

        Spacer(Modifier.height(24.dp))
        Row(
            modifier = Modifier.padding(horizontal = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ItemIconMDefaultIcon(
                iconName = account?.icon,
                defaultIcon = R.drawable.ic_custom_crown_m,
                tint = contrastColor,
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = account?.name ?: "",
                style = UI.typo.b1.style(color = contrastColor, fontWeight = FontWeight.ExtraBold)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(
                    if (summary.isAllGone) R.string.gold_all_sold_got else R.string.gold_market_value
                ),
                style = UI.typo.c.style(color = itemColor.dynamicContrast())
            )
        }

        BalanceRow(
            modifier = Modifier
                .padding(start = 32.dp)
                .testTag("gold_market_value"),
            textColor = contrastColor,
            currency = currency,
            balance = if (summary.isAllGone) {
                summary.soldFor + summary.givenValue
            } else {
                summary.marketValue ?: summary.invested
            },
        )

        Spacer(Modifier.height(4.dp))
        ProfitRow(summary = summary, currency = currency, itemColor = itemColor)
        if (summary.realizedProfit != 0.0 && summary.profit != null && !summary.isAllGone) {
            Spacer(Modifier.height(6.dp))
            Text(
                modifier = Modifier.padding(start = 32.dp, end = 24.dp),
                text = stringResource(
                    R.string.gold_profit_includes,
                    signed(summary.realizedProfit, currency),
                    stringResource(LocalMetal.current.lowerNameRes()),
                ),
                style = UI.typo.c.style(color = itemColor.dynamicContrast(), fontWeight = FontWeight.Bold)
            )
        }

        Spacer(Modifier.height(20.dp))
        Row(
            modifier = Modifier.padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (summary.isAllGone) {
                StatCard(
                    modifier = Modifier.weight(1f),
                    label = stringResource(R.string.gold_paid_in_total),
                    value = summary.totalPaid.format(currency),
                    caption = currency,
                )
                StatCard(
                    modifier = Modifier.weight(1f),
                    label = stringResource(R.string.gold_sold_weight),
                    value = "${(summary.soldGrams + summary.givenGrams).formatGrams()} g",
                    caption = stringResource(
                        R.string.gold_none_left,
                        stringResource(LocalMetal.current.lowerNameRes()),
                    ),
                )
            } else {
                StatCard(
                    modifier = Modifier.weight(1f),
                    label = stringResource(R.string.gold_invested),
                    value = summary.invested.format(currency),
                    caption = currency,
                )
                StatCard(
                    modifier = Modifier.weight(1f),
                    label = stringResource(R.string.gold_total_weight),
                    value = "${summary.totalGrams.formatGrams()} g",
                    caption = stringResource(
                        R.string.gold_pure_weight,
                        stringResource(LocalMetal.current.lowerNameRes()),
                        LocalMetal.current.run { purityLabel(referencePurity) },
                    ) + ": ${summary.pureGrams.formatGrams()} g",
                )
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun ProfitRow(summary: GoldSummaryUi, currency: String, itemColor: Color) {
    val profit = summary.profit ?: return
    val isProfit = profit >= 0.0
    Row(
        modifier = Modifier.padding(start = 32.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            modifier = Modifier
                .background(UI.colors.pure, UI.shapes.rFull)
                .padding(horizontal = 12.dp, vertical = 6.dp)
                .testTag("gold_profit"),
            text = buildString {
                append(if (isProfit) "▲ " else "▼ ")
                append(signed(profit, currency))
                summary.profitPercent?.let {
                    append("  (")
                    append(if (it >= 0) "+" else "")
                    append(it.format(2))
                    append("%)")
                }
            },
            style = UI.typo.nB2.style(color = profitColor(profit, UI.colors.gray), fontWeight = FontWeight.ExtraBold)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = stringResource(if (isProfit) R.string.gold_profit else R.string.gold_loss),
            style = UI.typo.c.style(color = itemColor.dynamicContrast(), fontWeight = FontWeight.Bold)
        )
    }
}

@Composable
private fun StatCard(
    label: String,
    value: String,
    caption: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(UI.shapes.r2)
            .background(UI.colors.pure, UI.shapes.r2)
            .padding(16.dp)
    ) {
        Text(
            text = label.uppercase(),
            style = UI.typo.c.style(fontWeight = FontWeight.ExtraBold)
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = value,
            style = UI.typo.nB1.style(fontWeight = FontWeight.ExtraBold)
        )
        Text(
            text = caption,
            style = UI.typo.c.style(color = UI.colors.gray)
        )
    }
}

@Composable
private fun PricesCard(
    prices: GoldPricesUi?,
    priceCurrency: String,
    onSetPrice: (purity: Int) -> Unit,
    onUseSpot: () -> Unit,
    onChangeCurrency: () -> Unit,
) {
    val metal = LocalMetal.current
    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CardTitle(stringResource(R.string.gold_price_per_gram))
            Spacer(Modifier.width(8.dp))
            prices?.let {
                PurityBadge(
                    text = stringResource(
                        if (it.source == GoldPriceSource.Manual) {
                            R.string.gold_price_manual
                        } else {
                            R.string.gold_price_spot
                        }
                    ),
                    filled = it.source == GoldPriceSource.Manual,
                )
            }
            Spacer(Modifier.weight(1f))
            Text(
                modifier = Modifier
                    .clip(UI.shapes.rFull)
                    .border(2.dp, UI.colors.medium, UI.shapes.rFull)
                    .clickable(onClick = onChangeCurrency)
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .testTag("gold_price_currency"),
                text = "$priceCurrency ▾",
                style = UI.typo.b2.style(fontWeight = FontWeight.ExtraBold)
            )
        }

        Spacer(Modifier.height(16.dp))
        if (prices == null) {
            Text(
                text = stringResource(R.string.gold_price_unavailable, stringResource(metal.lowerNameRes())),
                style = UI.typo.b2.style(color = UI.colors.gray)
            )
            Spacer(Modifier.height(12.dp))
            IvyOutlinedButton(
                text = stringResource(R.string.gold_set_price),
                iconStart = R.drawable.ic_edit,
            ) { onSetPrice(metal.shopPurity) }
            return@Card
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            metal.shownPurities.forEach { purity ->
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(UI.shapes.r3)
                        .background(
                            if (purity == metal.referencePurity) GoldColor.copy(alpha = 0.22f) else UI.colors.medium,
                            UI.shapes.r3,
                        )
                        .clickable { onSetPrice(purity) }
                        .padding(vertical = 14.dp, horizontal = 12.dp)
                        .testTag("gold_price_$purity"),
                ) {
                    Text(
                        text = metal.purityLabel(purity),
                        style = UI.typo.c.style(fontWeight = FontWeight.ExtraBold, color = UI.colors.gray)
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = prices.pricePerGram(purity).format(priceCurrency),
                        style = UI.typo.nB2.style(fontWeight = FontWeight.ExtraBold),
                        maxLines = 1,
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                modifier = Modifier.weight(1f),
                text = stringResource(R.string.gold_prices_in, priceCurrency),
                style = UI.typo.c.style(color = UI.colors.gray),
            )
            if (prices.source == GoldPriceSource.Manual) {
                Text(
                    modifier = Modifier
                        .clip(UI.shapes.rFull)
                        .clickable(onClick = onUseSpot)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                        .testTag("gold_use_spot"),
                    text = stringResource(R.string.gold_use_spot_price),
                    style = UI.typo.c.style(color = UI.colors.primary, fontWeight = FontWeight.ExtraBold)
                )
            } else {
                Text(
                    modifier = Modifier
                        .clip(UI.shapes.rFull)
                        .clickable { onSetPrice(metal.shopPurity) }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    text = stringResource(R.string.gold_set_price),
                    style = UI.typo.c.style(color = UI.colors.primary, fontWeight = FontWeight.ExtraBold)
                )
            }
        }
    }
}

@Suppress("LongMethod")
@Composable
private fun PurchaseCard(purchase: GoldPurchaseUi, onClick: () -> Unit) {
    val metal = LocalMetal.current
    Column(
        modifier = Modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .clip(UI.shapes.r4)
            .border(2.dp, UI.colors.medium, UI.shapes.r4)
            .clickable(onClick = onClick)
            .padding(16.dp)
            .testTag("gold_purchase")
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IvyIcon(
                modifier = Modifier
                    .background(GoldColor.copy(alpha = 0.22f), UI.shapes.rFull)
                    .padding(6.dp),
                icon = kindIcon(purchase.kind),
                tint = GoldColor,
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = purchase.label ?: stringResource(kindNameRes(purchase.kind)),
                    style = UI.typo.b1.style(fontWeight = FontWeight.ExtraBold)
                )
                Text(
                    text = stringResource(
                        R.string.gold_bought_on,
                        purchase.date.formatNicely(pattern = "dd MMM yyyy", patternNoWeekDay = "dd MMM yyyy")
                    ) + (purchase.paidFromAccountName?.let { " · $it" } ?: ""),
                    style = UI.typo.c.style(color = UI.colors.gray)
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "${purchase.remainingGrams.formatGrams()}g · ${metal.purityLabel(purchase.purity)}",
                    style = UI.typo.nB2.style(fontWeight = FontWeight.ExtraBold)
                )
                if (purchase.isPartlyGone) {
                    Text(
                        text = stringResource(
                            R.string.gold_sale_grams_left,
                            purchase.remainingGrams.formatGrams(),
                            purchase.grams.formatGrams(),
                        ),
                        style = UI.typo.c.style(color = UI.colors.gray)
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.gold_total_paid),
                    style = UI.typo.c.style(color = UI.colors.gray)
                )
                Text(
                    text = "${purchase.totalPaid.format(purchase.currency)} ${purchase.currency}",
                    style = UI.typo.nB2.style(fontWeight = FontWeight.Bold)
                )
                Text(
                    text = "${purchase.gramPrice.format(purchase.currency)} + " +
                        "${purchase.workmanshipPerGram.format(purchase.currency)} / g" +
                        if (purchase.isPartlyGone) {
                            " · " + stringResource(R.string.gold_total_paid_for, purchase.grams.formatGrams())
                        } else {
                            ""
                        },
                    style = UI.typo.nC.style(color = UI.colors.gray)
                )
            }
            purchase.currentValue?.let { value ->
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = stringResource(R.string.gold_now_worth),
                        style = UI.typo.c.style(color = UI.colors.gray)
                    )
                    Text(
                        text = "${value.format(purchase.currency)} ${purchase.currency}",
                        style = UI.typo.nB2.style(fontWeight = FontWeight.Bold)
                    )
                }
            }
        }

        purchase.currentValue?.let { value ->
            Spacer(Modifier.height(12.dp))
            ProfitBreakdown(
                grams = purchase.remainingGrams,
                gramPrice = purchase.gramPrice,
                workmanshipPerGram = purchase.workmanshipPerGram,
                worthNow = value,
                currency = purchase.currency,
            )
        }
    }
}

@Composable
private fun SaleCard(sale: GoldSaleGroupUi, onClick: () -> Unit) {
    val accent = if (sale.isGift) GiftColor else SoldColor
    val dateText = sale.date.formatNicely(pattern = "dd MMM yyyy", patternNoWeekDay = "dd MMM yyyy")
    Column(
        modifier = Modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .clip(UI.shapes.r4)
            .border(2.dp, UI.colors.medium, UI.shapes.r4)
            .clickable(onClick = onClick)
            .padding(16.dp)
            .testTag("gold_sale")
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IvyIcon(
                modifier = Modifier
                    .background(accent.copy(alpha = 0.18f), UI.shapes.rFull)
                    .padding(6.dp),
                icon = if (sale.isGift) R.drawable.ic_custom_gift_s else R.drawable.ic_vue_money_card_receive,
                tint = accent,
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = sale.note ?: stringResource(
                        if (sale.isGift) R.string.gold_sale_gave_away else R.string.gold_sale_sold
                    ),
                    style = UI.typo.b1.style(fontWeight = FontWeight.ExtraBold)
                )
                Text(
                    text = dateText + " · " + (
                        sale.depositAccountName?.let { stringResource(R.string.gold_sale_into, it) }
                            ?: stringResource(R.string.gold_sale_not_added)
                        ),
                    style = UI.typo.c.style(color = UI.colors.gray)
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "${sale.grams.formatGrams()} g",
                    style = UI.typo.nB2.style(fontWeight = FontWeight.ExtraBold)
                )
                if (sale.pieces > 1) {
                    Text(
                        text = stringResource(R.string.gold_sale_pieces, sale.pieces),
                        style = UI.typo.c.style(color = UI.colors.gray)
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.gold_sale_got),
                    style = UI.typo.c.style(color = UI.colors.gray)
                )
                Text(
                    text = "${sale.total.format(sale.currency)} ${sale.currency}",
                    style = UI.typo.nB2.style(fontWeight = FontWeight.Bold)
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = stringResource(R.string.gold_sale_profit),
                    style = UI.typo.c.style(color = UI.colors.gray)
                )
                Text(
                    text = signed(sale.profit, sale.currency),
                    style = UI.typo.nB2.style(
                        color = profitColor(sale.profit, UI.colors.gray),
                        fontWeight = FontWeight.ExtraBold
                    )
                )
            }
        }
    }
}

@Composable
private fun Card(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .clip(UI.shapes.r4)
            .border(2.dp, UI.colors.medium, UI.shapes.r4)
            .padding(20.dp)
    ) {
        content()
    }
}

@Composable
private fun CardTitle(text: String) {
    Text(
        text = text,
        style = UI.typo.b1.style(fontWeight = FontWeight.ExtraBold)
    )
}

@Composable
private fun PurityBadge(text: String, filled: Boolean = true) {
    Text(
        modifier = Modifier
            .clip(UI.shapes.rFull)
            .background(if (filled) GoldColor.copy(alpha = 0.22f) else UI.colors.medium, UI.shapes.rFull)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        text = text,
        style = UI.typo.c.style(fontWeight = FontWeight.ExtraBold).copy(fontSize = 11.sp)
    )
}

private fun kindIcon(kind: GoldItemKind): Int = when (kind) {
    GoldItemKind.Bar -> R.drawable.ic_custom_crown_s
    GoldItemKind.Jewelry -> R.drawable.ic_custom_diamond_s
    GoldItemKind.Coin -> R.drawable.ic_vue_money_coins
    GoldItemKind.Custom -> R.drawable.ic_vue_money_card_coin
}

// A plain lookup, not a composable that returns a value: those can't skip recomposition
@StringRes
private fun kindNameRes(kind: GoldItemKind): Int = when (kind) {
    GoldItemKind.Bar -> R.string.gold_kind_bar
    GoldItemKind.Jewelry -> R.string.gold_kind_jewelry
    GoldItemKind.Coin -> R.string.gold_kind_coin
    GoldItemKind.Custom -> R.string.gold_kind_custom
}

private fun Double.formatGrams(): String {
    val text = this.format(GramDecimals)
    return if (text.contains('.')) text.trimEnd('0').trimEnd('.') else text
}

@Suppress("MagicNumber")
@Preview
@Composable
private fun Preview() {
    IvyWalletPreview {
        val start = LocalDate.of(2026, 9, 29)
        UI(
            state = GoldState(
                account = GoldAccountUi(
                    account = AccountId(UUID.randomUUID()),
                    name = "Gold 90",
                    color = 0xFFFFF799.toInt(),
                    icon = null,
                    currency = "EGP",
                    metal = Metal.Gold,
                    includeInBalance = true,
                    orderNum = 0.0,
                ),
                summary = GoldSummaryUi(
                totalPaid = 623_055.0,
                    totalGrams = 90.0,
                    pureGrams = 78.75,
                    invested = 623_055.0,
                    marketValue = 650_150.0,
                    profit = 27_095.0,
                    profitPercent = 4.35,
                    unrealizedProfit = 27_095.0,
                    realizedProfit = 0.0,
                    gramsByPurity = persistentMapOf(21 to 90.0),
                    soldGrams = 0.0,
                    soldFor = 0.0,
                    givenGrams = 0.0,
                    givenValue = 0.0,
                ),
                prices = GoldPricesUi(
                    metal = Metal.Gold,
                    currency = "EGP",
                    source = GoldPriceSource.Spot,
                    pricePerPureGram = 8_256.0,
                ),
                accountPricePerPureGram = 7_771.43,
                priceCurrency = "EGP",
                chart = persistentListOf(
                    previewPoint(start, 141_300.0, 136_000.0, purchased = 10.0),
                    previewPoint(start.plusDays(20), 141_300.0, 142_000.0),
                    previewPoint(start.plusDays(40), 623_055.0, 610_000.0, purchased = 10.0),
                    previewPoint(start.plusDays(80), 623_055.0, 650_150.0),
                ),
                purchases = persistentListOf(
                    GoldPurchaseUi(
                        purchase = GoldPurchaseId(UUID.randomUUID()),
                        kind = GoldItemKind.Jewelry,
                        label = "Bracelet",
                        grams = 20.0,
                        remainingGrams = 20.0,
                        purity = 21,
                        gramPrice = 6_800.0,
                        workmanshipPerGram = 265.0,
                        totalPaid = 141_300.0,
                        currency = "EGP",
                        date = start,
                        boughtAt = start.atStartOfDay(java.time.ZoneOffset.UTC).toInstant(),
                        currentValue = 144_480.0,
                        paidFromAccount = null,
                        paidFromAccountName = "Bank",
                    ),
                ),
                sales = persistentListOf(),
                paidFromAccounts = persistentListOf(),
            ),
            onEvent = {},
        )
    }
}
