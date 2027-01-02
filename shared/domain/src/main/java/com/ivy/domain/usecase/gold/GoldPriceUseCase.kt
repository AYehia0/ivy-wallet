package com.ivy.domain.usecase.gold

import com.ivy.base.time.TimeProvider
import com.ivy.data.model.GoldPrice
import com.ivy.data.model.GoldPriceSnapshot
import com.ivy.data.model.GoldPriceSource
import com.ivy.data.model.Metal
import com.ivy.data.model.primitive.AssetCode
import com.ivy.data.model.primitive.PositiveDouble
import com.ivy.data.repository.CurrencyRepository
import com.ivy.data.repository.ExchangeRatesRepository
import com.ivy.data.repository.GoldRepository
import kotlinx.coroutines.flow.first
import javax.inject.Inject

/**
 * The current price of a metal (gold or silver) in any currency, per gram of pure metal.
 *
 * A manual price (e.g. the local shop price) wins over the spot price. The spot price
 * comes from the metal's troy ounce exchange rate (XAU, XAG) that's synced with the other rates.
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
    suspend fun currentPrice(
        metal: Metal,
        asset: AssetCode,
        recordSnapshot: Boolean = true,
    ): GoldPrice? {
        val manual = goldRepository.findPriceOverride(metal, asset)
        val price = if (manual != null) {
            GoldPrice(metal = metal, asset = asset, pricePerPureGram = manual, source = GoldPriceSource.Manual)
        } else {
            spotPricePerPureGram(metal, asset)?.let {
                GoldPrice(metal = metal, asset = asset, pricePerPureGram = it, source = GoldPriceSource.Spot)
            }
        }

        if (price != null && recordSnapshot) {
            goldRepository.savePriceSnapshot(
                GoldPriceSnapshot(
                    metal = metal,
                    asset = asset,
                    date = timeProvider.localDateNow(),
                    pricePerPureGram = price.pricePerPureGram,
                )
            )
        }
        return price
    }

    suspend fun spotPricePerPureGram(metal: Metal, asset: AssetCode): PositiveDouble? {
        val baseCurrency = currencyRepository.getBaseCurrency()
        val rates = exchangeRatesRepository.findAll().first()
            .filter { it.baseCurrency == baseCurrency }
            .associate { it.currency to it.rate.value }

        // How many ounces of gold one unit of the base currency buys
        val ouncesPerBase = rates[metal.assetCode]
        val assetPerBase = if (asset == baseCurrency) 1.0 else rates[asset]
        if (ouncesPerBase == null || assetPerBase == null) return null

        val pricePerOunce = assetPerBase / ouncesPerBase
        return PositiveDouble.from(pricePerOunce / TroyOunceInGrams).getOrNull()
    }

    suspend fun setManualPrice(metal: Metal, asset: AssetCode, pricePerPureGram: PositiveDouble) {
        goldRepository.savePriceOverride(metal, asset, pricePerPureGram)
    }

    suspend fun clearManualPrice(metal: Metal, asset: AssetCode) {
        goldRepository.deletePriceOverride(metal, asset)
    }
}
