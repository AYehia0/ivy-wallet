package com.ivy.domain.usecase.gold

import com.ivy.base.time.TimeProvider
import com.ivy.data.model.GoldPrice
import com.ivy.data.model.GoldPriceSnapshot
import com.ivy.data.model.GoldPriceSource
import com.ivy.data.model.primitive.AssetCode
import com.ivy.data.model.primitive.PositiveDouble
import com.ivy.data.repository.CurrencyRepository
import com.ivy.data.repository.ExchangeRatesRepository
import com.ivy.data.repository.GoldRepository
import kotlinx.coroutines.flow.first
import javax.inject.Inject

/**
 * The current price of gold in any currency.
 *
 * A manual price (e.g. the local shop price) wins over the spot price. The spot price
 * comes from the XAU (troy ounce of gold) exchange rate that's synced with the other rates.
 */
class GoldPriceUseCase @Inject constructor(
    private val goldRepository: GoldRepository,
    private val exchangeRatesRepository: ExchangeRatesRepository,
    private val currencyRepository: CurrencyRepository,
    private val timeProvider: TimeProvider,
) {
    /**
     * @param recordSnapshot saves today's price to the history used by the chart.
     */
    suspend fun currentPrice(asset: AssetCode, recordSnapshot: Boolean = true): GoldPrice? {
        val manual = goldRepository.findPriceOverride(asset)
        val price = if (manual != null) {
            GoldPrice(asset = asset, pricePerGram24k = manual, source = GoldPriceSource.Manual)
        } else {
            spotPricePerGram24k(asset)?.let {
                GoldPrice(asset = asset, pricePerGram24k = it, source = GoldPriceSource.Spot)
            }
        }

        if (price != null && recordSnapshot) {
            goldRepository.savePriceSnapshot(
                GoldPriceSnapshot(
                    asset = asset,
                    date = timeProvider.localDateNow(),
                    pricePerGram24k = price.pricePerGram24k,
                )
            )
        }
        return price
    }

    suspend fun spotPricePerGram24k(asset: AssetCode): PositiveDouble? {
        val baseCurrency = currencyRepository.getBaseCurrency()
        val rates = exchangeRatesRepository.findAll().first()
            .filter { it.baseCurrency == baseCurrency }
            .associate { it.currency to it.rate.value }

        // How many ounces of gold one unit of the base currency buys
        val ouncesPerBase = rates[XAU]
        val assetPerBase = if (asset == baseCurrency) 1.0 else rates[asset]
        if (ouncesPerBase == null || assetPerBase == null) return null

        val pricePerOunce = assetPerBase / ouncesPerBase
        return PositiveDouble.from(pricePerOunce / TroyOunceInGrams).getOrNull()
    }

    suspend fun setManualPrice(asset: AssetCode, pricePerGram24k: PositiveDouble) {
        goldRepository.savePriceOverride(asset, pricePerGram24k)
    }

    suspend fun clearManualPrice(asset: AssetCode) {
        goldRepository.deletePriceOverride(asset)
    }

    companion object {
        val XAU = AssetCode.unsafe("XAU")
    }
}
