package com.ivy.gold

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import com.ivy.base.Toaster
import com.ivy.base.time.TimeProvider
import com.ivy.data.model.Account
import com.ivy.data.model.AccountId
import com.ivy.data.model.AccountType
import com.ivy.data.model.GoldPurchase
import com.ivy.data.model.GoldPurchaseId
import com.ivy.data.model.GoldSale
import com.ivy.data.model.GoldSaleId
import com.ivy.data.model.GoldSaleKind
import com.ivy.data.model.metal
import com.ivy.data.model.primitive.AssetCode
import com.ivy.data.model.primitive.PositiveDouble
import com.ivy.data.repository.AccountRepository
import com.ivy.data.repository.CurrencyRepository
import com.ivy.data.repository.GoldRepository
import com.ivy.data.repository.TransactionRepository
import com.ivy.data.db.dao.write.WritePlannedPaymentRuleDao
import com.ivy.domain.usecase.exchange.SyncExchangeRatesUseCase
import com.ivy.domain.usecase.gold.GoldCalculator
import com.ivy.domain.usecase.gold.GoldPriceUseCase
import com.ivy.domain.usecase.gold.GoldPurchaseUseCase
import com.ivy.domain.usecase.gold.GoldSaleUseCase
import com.ivy.legacy.datamodel.Account as LegacyAccount
import com.ivy.navigation.GoldScreen
import com.ivy.navigation.Navigation
import com.ivy.ui.ComposeViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import javax.inject.Inject

@Stable
@HiltViewModel
class GoldViewModel @Inject constructor(
    private val accountRepository: AccountRepository,
    private val goldRepository: GoldRepository,
    private val currencyRepository: CurrencyRepository,
    private val goldPriceUseCase: GoldPriceUseCase,
    private val goldPurchaseUseCase: GoldPurchaseUseCase,
    private val goldSaleUseCase: GoldSaleUseCase,
    private val transactionRepository: TransactionRepository,
    private val plannedPaymentRuleWriter: WritePlannedPaymentRuleDao,
    private val syncExchangeRatesUseCase: SyncExchangeRatesUseCase,
    private val timeProvider: TimeProvider,
    private val nav: Navigation,
    private val toaster: Toaster,
) : ComposeViewModel<GoldState, GoldEvent>() {
    private var state by mutableStateOf(GoldState.Initial)
    private var account: Account? = null
    private var purchases: List<GoldPurchase> = emptyList()
    private var sales: List<GoldSale> = emptyList()
    private var priceCurrency: AssetCode? = null
    private var observeJob: Job? = null

    @Composable
    override fun uiState(): GoldState = state

    /**
     * Called every time the screen is shown. Legacy screens keep their ViewModel alive,
     * so always reload: the account may have been edited or deleted in the meantime.
     */
    fun start(screen: GoldScreen) {
        val accountId = AccountId(screen.accountId)
        if (account?.id != accountId) {
            // Don't flash another gold account's data
            state = GoldState.Initial
            priceCurrency = null
        }
        observeJob?.cancel()
        observeJob = viewModelScope.launch {
            val goldAccount = accountRepository.findById(accountId)
            if (goldAccount?.type?.metal == null) {
                // The account was deleted or isn't a metal account anymore
                nav.back()
                return@launch
            }
            account = goldAccount
            if (priceCurrency == null) priceCurrency = goldAccount.asset

            launch { refreshSpotRates() }

            combine(
                goldRepository.observePurchases(accountId),
                goldRepository.observeSales(accountId),
            ) { newPurchases, newSales -> newPurchases to newSales }
                .collectLatest { (newPurchases, newSales) ->
                    purchases = newPurchases
                    sales = newSales
                    recompute()
                }
        }
    }

    private suspend fun refreshSpotRates() {
        syncExchangeRatesUseCase.sync(currencyRepository.getBaseCurrency())
        recompute()
    }

    private suspend fun recompute() {
        val goldAccount = account ?: return
        val metal = goldAccount.type.metal ?: return
        val asset = goldAccount.asset
        val price = goldPriceUseCase.currentPrice(metal, asset)
        val pricePerPureGram = price?.pricePerPureGram?.value

        val viewCurrency = priceCurrency ?: asset
        val viewPrice = if (viewCurrency == asset) {
            price
        } else {
            goldPriceUseCase.currentPrice(metal, viewCurrency, recordSnapshot = false)
        }

        val summary = GoldCalculator.summary(purchases, sales, pricePerPureGram)
        val chart = GoldCalculator.chart(
            purchases = purchases,
            sales = sales,
            history = goldRepository.findPriceHistory(metal, asset),
            currentPricePerPureGram = pricePerPureGram,
            today = timeProvider.localDateNow(),
            zoneId = timeProvider.getZoneId(),
            now = timeProvider.utcNow(),
        )
        val allAccounts = accountRepository.findAll()
        val accountNames = allAccounts.associate { it.id to it.name.value }
        val zone = timeProvider.getZoneId()

        state = GoldState(
            account = GoldAccountUi(
                account = goldAccount.id,
                name = goldAccount.name.value,
                color = goldAccount.color.value,
                icon = goldAccount.icon?.id,
                currency = asset.code,
                metal = metal,
                includeInBalance = goldAccount.includeInBalance,
                orderNum = goldAccount.orderNum,
            ),
            summary = GoldSummaryUi(
                totalPaid = summary.totalPaid,
                totalGrams = summary.totalGrams,
                pureGrams = summary.pureGrams,
                invested = summary.invested,
                marketValue = summary.marketValue,
                profit = summary.profit,
                profitPercent = summary.profitPercent,
                unrealizedProfit = summary.unrealizedProfit,
                realizedProfit = summary.realizedProfit,
                gramsByPurity = summary.gramsByPurity
                    .mapKeys { it.key.value }
                    .toImmutableMap(),
                soldGrams = summary.soldGrams,
                soldFor = summary.soldFor,
                givenGrams = summary.givenGrams,
                givenValue = summary.givenValue,
            ),
            prices = viewPrice?.let {
                GoldPricesUi(
                    metal = metal,
                    currency = it.asset.code,
                    source = it.source,
                    pricePerPureGram = it.pricePerPureGram.value,
                )
            },
            accountPricePerPureGram = pricePerPureGram,
            priceCurrency = viewCurrency.code,
            chart = chart.toImmutableList(),
            purchases = purchases
                .sortedByDescending { it.time }
                .map { it to GoldCalculator.remainingGrams(it, sales) }
                .filter { (_, remaining) -> remaining > 0.0 }
                .map { (purchase, remaining) ->
                    GoldPurchaseUi(
                        purchase = purchase.id,
                        kind = purchase.kind,
                        label = purchase.label?.value,
                        grams = purchase.grams.value,
                        remainingGrams = remaining,
                        purity = purchase.purity.value,
                        gramPrice = purchase.gramPrice,
                        workmanshipPerGram = purchase.workmanshipPerGram,
                        totalPaid = purchase.totalPaid.value,
                        currency = purchase.asset.code,
                        date = purchase.time.atZone(zone).toLocalDate(),
                        boughtAt = purchase.time,
                        currentValue = pricePerPureGram?.let {
                            GoldCalculator.marketValue(purchase, remaining, it)
                        },
                        paidFromAccount = purchase.paidFromAccount,
                        paidFromAccountName = purchase.paidFromAccount?.let(accountNames::get),
                    )
                }
                .toImmutableList(),
            sales = salesUi(accountNames, zone),
            paidFromAccounts = allAccounts
                .filter {
                    it.type == AccountType.Regular && it.asset == asset && it.id != goldAccount.id
                }
                .map {
                    PaidFromAccountUi(
                        account = it.id,
                        name = it.name.value,
                        color = it.color.value,
                        icon = it.icon?.id,
                    )
                }
                .toImmutableList(),
        )
    }

    private fun salesUi(accountNames: Map<AccountId, String>, zone: ZoneId): ImmutableList<GoldSaleGroupUi> {
        val purchasesById = purchases.associateBy { it.id }
        return sales
            .filter { it.purchase in purchasesById }
            .groupBy { it.transaction?.value ?: it.id.value }
            .values
            .map { group ->
                val first = group.first()
                GoldSaleGroupUi(
                    sale = first.id,
                    date = first.time.atZone(zone).toLocalDate(),
                    grams = group.sumOf { it.grams.value },
                    pieces = group.size,
                    total = group.sumOf { it.total },
                    cost = group.sumOf { GoldCalculator.cost(purchasesById.getValue(it.purchase), it.grams.value) },
                    currency = first.asset.code,
                    note = first.note?.value,
                    depositAccountName = first.depositAccount?.let(accountNames::get),
                    isGift = first.kind == GoldSaleKind.GaveAway,
                ) to first.time
            }
            .sortedByDescending { it.second }
            .map { it.first }
            .toImmutableList()
    }

    override fun onEvent(event: GoldEvent) {
        viewModelScope.launch {
            when (event) {
                is GoldEvent.SavePurchase -> savePurchase(event.form)
                is GoldEvent.DeletePurchase -> deletePurchase(event.purchase)
                is GoldEvent.Sell -> sell(event.form)
                is GoldEvent.UndoSale -> undoSale(event.sale)
                is GoldEvent.EditAccount -> editAccount(event.account)
                GoldEvent.DeleteAccount -> deleteAccount()
                is GoldEvent.SetManualPrice -> setManualPrice(event)
                GoldEvent.UseSpotPrice -> useSpotPrice()
                is GoldEvent.ChangePriceCurrency -> changePriceCurrency(event.currency)
            }
        }
    }

    private suspend fun savePurchase(form: GoldPurchaseForm) {
        val goldAccount = account ?: return
        val existing = form.existingPurchase?.let { id -> purchases.find { it.id == id } }

        goldPurchaseUseCase.save(
            GoldPurchaseUseCase.Input(
                existingPurchase = existing?.id,
                goldAccount = goldAccount.id,
                kind = form.kind,
                label = form.label,
                grams = form.grams,
                purity = form.purity,
                gramPrice = form.gramPrice,
                workmanshipPerGram = form.workmanshipPerGram,
                time = purchaseTime(form.date, existing),
                paidFromAccount = form.paidFromAccount,
            )
        ).onLeft { toaster.show(it) }
        // The purchases flow emits the change and triggers recompute()
    }

    private suspend fun sell(form: GoldSellForm) {
        val goldAccount = account ?: return
        val soldIds = form.parts.map { it.purchase }.toSet()
        val lastBought = purchases.filter { it.id in soldIds }.maxOfOrNull { it.time }
        // On the day of a purchase, the sale goes after it (a past day's sale is at noon otherwise)
        val time = eventTime(form.date, existingTime = null).let { time ->
            if (lastBought != null && time < lastBought &&
                lastBought.atZone(timeProvider.getZoneId()).toLocalDate() == form.date
            ) {
                lastBought.plusSeconds(1)
            } else {
                time
            }
        }
        goldSaleUseCase.sell(
            GoldSaleUseCase.Input(
                goldAccount = goldAccount.id,
                parts = form.parts,
                pricePerPureGram = form.pricePerPureGram,
                time = time,
                note = form.note,
                depositAccount = form.depositAccount,
            )
        ).onLeft { toaster.show(it) }
    }

    private suspend fun undoSale(id: GoldSaleId) {
        val sale = sales.find { it.id == id } ?: return
        goldSaleUseCase.undo(sale)
    }

    private suspend fun editAccount(legacyAccount: LegacyAccount) {
        val updated = legacyAccount.toDomainAccount(currencyRepository).getOrNull() ?: return
        accountRepository.save(updated)
        if (updated.type.metal == null) {
            // Not a metal account anymore, its screen makes no sense
            nav.back()
            return
        }
        account = updated
        recompute()
    }

    private suspend fun deleteAccount() {
        val goldAccount = account ?: return
        observeJob?.cancel()
        transactionRepository.deleteAllByAccountId(goldAccount.id)
        plannedPaymentRuleWriter.deletedByAccountId(goldAccount.id.value)
        goldRepository.deleteAllForAccount(goldAccount.id)
        accountRepository.deleteById(goldAccount.id)
        account = null
        nav.back()
    }

    private fun purchaseTime(date: LocalDate, existing: GoldPurchase?): Instant =
        eventTime(date, existing?.time)

    private fun eventTime(date: LocalDate, existingTime: Instant?): Instant {
        val zone = timeProvider.getZoneId()
        // Keep the original time when only other fields changed
        existingTime?.takeIf { it.atZone(zone).toLocalDate() == date }?.let { return it }

        val time = if (date == timeProvider.localDateNow()) timeProvider.localTimeNow() else LocalTime.NOON
        return date.atTime(time).atZone(zone).toInstant()
    }

    private suspend fun deletePurchase(id: GoldPurchaseId) {
        val purchase = purchases.find { it.id == id } ?: return
        goldPurchaseUseCase.delete(purchase)
    }

    private suspend fun setManualPrice(event: GoldEvent.SetManualPrice) {
        val currency = priceCurrency ?: return
        val metal = account?.type?.metal ?: return
        val pricePerPureGram = event.pricePerGram * metal.purityScale / event.purity
        PositiveDouble.from(pricePerPureGram)
            .onRight { goldPriceUseCase.setManualPrice(metal, currency, it) }
            .onLeft { toaster.show(it) }
        recompute()
    }

    private suspend fun useSpotPrice() {
        val currency = priceCurrency ?: return
        val metal = account?.type?.metal ?: return
        goldPriceUseCase.clearManualPrice(metal, currency)
        recompute()
    }

    private suspend fun changePriceCurrency(code: String) {
        AssetCode.from(code).onRight {
            priceCurrency = it
            recompute()
        }
    }
}
