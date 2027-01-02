package com.ivy.accounts

import android.annotation.SuppressLint
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import com.ivy.base.legacy.SharedPrefs
import com.ivy.base.time.TimeConverter
import com.ivy.base.time.TimeProvider
import com.ivy.data.DataObserver
import com.ivy.data.DataWriteEvent
import com.ivy.data.model.Account
import com.ivy.data.model.metal
import com.ivy.data.model.isMetal
import com.ivy.data.repository.AccountRepository
import com.ivy.data.repository.GoldRepository
import com.ivy.domain.usecase.gold.GoldCalculator
import com.ivy.domain.usecase.gold.GoldPriceUseCase
import kotlinx.collections.immutable.PersistentMap
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.toPersistentMap
import java.util.UUID
import com.ivy.domain.features.Features
import com.ivy.legacy.IvyWalletCtx
import com.ivy.legacy.data.model.AccountData
import com.ivy.legacy.data.model.toCloseTimeRange
import com.ivy.legacy.utils.format
import com.ivy.legacy.utils.ioThread
import com.ivy.ui.ComposeViewModel
import com.ivy.ui.R
import com.ivy.wallet.domain.action.settings.BaseCurrencyAct
import com.ivy.wallet.domain.action.viewmodel.account.AccountDataAct
import com.ivy.wallet.domain.action.wallet.CalcWalletBalanceAct
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import javax.inject.Inject

@Stable
@SuppressLint("StaticFieldLeak")
@HiltViewModel
class AccountsViewModel @Inject constructor(
    @ApplicationContext
    private val context: Context,
    private val ivyContext: IvyWalletCtx,
    private val sharedPrefs: SharedPrefs,
    private val calcWalletBalanceAct: CalcWalletBalanceAct,
    private val baseCurrencyAct: BaseCurrencyAct,
    private val accountDataAct: AccountDataAct,
    private val accountRepository: AccountRepository,
    private val dataObserver: DataObserver,
    private val features: Features,
    private val timeProvider: TimeProvider,
    private val timeConverter: TimeConverter,
    private val goldRepository: GoldRepository,
    private val goldPriceUseCase: GoldPriceUseCase,
) : ComposeViewModel<AccountsState, AccountsEvent>() {
    private var baseCurrency by mutableStateOf("")
    private var accountsData by mutableStateOf(listOf<AccountData>())
    private var totalBalanceWithExcluded by mutableStateOf("")
    private var totalBalanceWithExcludedText by mutableStateOf("")
    private var totalBalanceWithoutExcluded by mutableStateOf("")
    private var totalBalanceWithoutExcludedText by mutableStateOf("")
    private var reorderVisible by mutableStateOf(false)
    private var goldCards by mutableStateOf(persistentMapOf<UUID, GoldCardUi>())
    private var hideBalance by mutableStateOf(false)

    /** Hidden amounts were tapped: they stay shown until the tab is opened again. */
    private var revealed = false

    init {
        viewModelScope.launch {
            dataObserver.writeEvents.collectLatest { event ->
                when (event) {
                    is DataWriteEvent.AccountChange -> {
                        onStart()
                    }

                    else -> {
                        // do nothing
                    }
                }
            }
        }
    }

    @Composable
    override fun uiState(): AccountsState {
        LaunchedEffect(Unit) {
            onStart()
        }

        return AccountsState(
            baseCurrency = getBaseCurrency(),
            accountsData = getAccountsData(),
            totalBalanceWithExcluded = getTotalBalanceWithExcluded(),
            totalBalanceWithExcludedText = getTotalBalanceWithExcludedText(),
            totalBalanceWithoutExcluded = getTotalBalanceWithoutExcluded(),
            totalBalanceWithoutExcludedText = getTotalBalanceWithoutExcludedText(),
            reorderVisible = getReorderVisible(),
            compactAccountsModeEnabled = getCompactAccountsMode(),
            hideTotalBalance = getHideTotalBalance(),
            goldCards = goldCards,
            hideBalance = hideBalance,
        )
    }

    @Composable
    private fun getHideTotalBalance(): Boolean {
        return features.hideTotalBalance.asEnabledState()
    }

    @Composable
    private fun getBaseCurrency(): String {
        return baseCurrency
    }

    @Composable
    private fun getAccountsData(): ImmutableList<AccountData> {
        return accountsData.toImmutableList()
    }

    @Composable
    private fun getTotalBalanceWithExcluded(): String {
        return totalBalanceWithExcluded
    }

    @Composable
    private fun getTotalBalanceWithExcludedText(): String {
        return totalBalanceWithExcludedText
    }

    @Composable
    private fun getTotalBalanceWithoutExcluded(): String {
        return totalBalanceWithoutExcluded
    }

    @Composable
    private fun getTotalBalanceWithoutExcludedText(): String {
        return totalBalanceWithoutExcludedText
    }

    @Composable
    private fun getReorderVisible(): Boolean {
        return reorderVisible
    }

    @Composable
    private fun getCompactAccountsMode(): Boolean {
        return features.compactAccountsMode.asEnabledState()
    }

    override fun onEvent(event: AccountsEvent) {
        viewModelScope.launch(Dispatchers.Default) {
            when (event) {
                is AccountsEvent.OnReorder -> reorder(event.reorderedList)
                is AccountsEvent.OnReorderModalVisible -> reorderModalVisible(event.reorderVisible)
                AccountsEvent.OnHiddenBalanceClick -> revealBalance()
            }
        }
    }

    private suspend fun reorder(newOrder: List<AccountData>) {
        ioThread {
            newOrder.mapIndexed { index, accountData ->
                accountRepository.save(accountData.account.copy(orderNum = index.toDouble()))
            }
        }

        startInternally()
    }

    private fun onStart() {
        revealed = false
        viewModelScope.launch(Dispatchers.Default) {
            startInternally()
        }
    }

    // Stays shown while you scroll: until the tab is opened again
    private fun revealBalance() {
        revealed = true
        hideBalance = false
    }

    private suspend fun startInternally() {
        hideBalance = !revealed && sharedPrefs.getBoolean(SharedPrefs.HIDE_ACCOUNTS_BALANCE, false)
        val period = com.ivy.legacy.data.model.TimePeriod.currentMonth(
            startDayOfMonth = ivyContext.startDayOfMonth
        ) // this must be monthly
        val range = period.toRange(ivyContext.startDayOfMonth, timeConverter, timeProvider)

        val baseCurrencyCode = baseCurrencyAct(Unit)
        val accounts = accountRepository.findAll().toImmutableList()

        val includeTransfersInCalc =
            sharedPrefs.getBoolean(SharedPrefs.TRANSFERS_AS_INCOME_EXPENSE, false)

        val accountsDataList = accountDataAct(
            AccountDataAct.Input(
                accounts = accounts,
                range = range.toCloseTimeRange(),
                baseCurrency = baseCurrencyCode,
                includeTransfersInCalc = includeTransfersInCalc
            )
        )

        // Show the accounts as soon as their balances are ready: the totals and the gold
        // card follow a moment later, instead of holding the whole tab back
        baseCurrency = baseCurrencyCode
        // Metal accounts always come first, the rest keep their order
        accountsData = accountsDataList.sortedBy { !it.account.type.isMetal }

        val (totalBalanceWithExcludedAccounts, totalBalanceWithoutExcludedAccounts, gold) = coroutineScope {
            val withExcluded = async {
                calcWalletBalanceAct(
                    CalcWalletBalanceAct.Input(baseCurrency = baseCurrencyCode, withExcluded = true)
                ).toDouble()
            }
            val withoutExcluded = async {
                calcWalletBalanceAct(CalcWalletBalanceAct.Input(baseCurrency = baseCurrencyCode)).toDouble()
            }
            val goldCardsData = async { calculateGoldCards(accounts.filter { it.type.isMetal }) }
            Triple(withExcluded.await(), withoutExcluded.await(), goldCardsData.await())
        }

        goldCards = gold
        totalBalanceWithExcluded = totalBalanceWithExcludedAccounts.toString()
        totalBalanceWithExcludedText = context.getString(
            R.string.total,
            baseCurrencyCode,
            totalBalanceWithExcludedAccounts.format(
                baseCurrencyCode
            )
        )
        totalBalanceWithoutExcluded = totalBalanceWithoutExcludedAccounts.toString()
        totalBalanceWithoutExcludedText = context.getString(
            R.string.total_exclusive,
            baseCurrencyCode,
            totalBalanceWithoutExcludedAccounts.format(
                baseCurrencyCode
            )
        )
    }

    private suspend fun calculateGoldCards(goldAccounts: List<Account>): PersistentMap<UUID, GoldCardUi> =
        goldAccounts.mapNotNull { account -> account.type.metal?.let { account to it } }.associate { (account, metal) ->
            val price = goldPriceUseCase.currentPrice(metal, account.asset)?.pricePerPureGram?.value
            val summary = GoldCalculator.summary(
                purchases = goldRepository.findPurchases(account.id),
                sales = goldRepository.findSales(account.id),
                pricePerPureGram = price,
            )
            account.id.value to GoldCardUi(
                metal = metal,
                invested = summary.invested,
                marketValue = summary.marketValue,
                profit = summary.profit,
                profitPercent = summary.profitPercent,
                totalGrams = summary.totalGrams,
                pricePerPureGram = price,
                totalPaid = summary.totalPaid,
                soldFor = summary.soldFor + summary.givenValue,
                soldGrams = summary.soldGrams + summary.givenGrams,
            )
        }.toPersistentMap()

    private fun reorderModalVisible(visible: Boolean) {
        reorderVisible = visible
    }
}

/** How long a tap shows hidden balances, like on the Home screen. */
