package com.ivy.domain.usecase.gold

import com.ivy.data.model.GoldPriceSnapshot
import com.ivy.data.model.GoldPurchase
import com.ivy.data.model.GoldSale
import com.ivy.data.model.GoldSaleKind
import com.ivy.data.model.Purity
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

const val TroyOunceInGrams = 31.1034768
private const val Percent = 100

/** Grams left over below this are rounding noise, the item is gone. */
const val GoldGramsEpsilon = 0.0005

data class GoldSummary(
    /** Everything you ever paid for gold, including gold that's gone. */
    val totalPaid: Double,
    /** Grams you still have. */
    val totalGrams: Double,
    /** Grams of pure (24K) gold you still have. */
    val pureGrams: Double,
    /** What the gold you still have cost you. */
    val invested: Double,
    /** What the gold you still have is worth today. `null` when there's no gold price yet. */
    val marketValue: Double?,
    /** [marketValue] minus [invested]: the profit you'd make selling everything today. */
    val unrealizedProfit: Double?,
    /** Profit already made on gold that's gone: sold, or given away (at its value that day). */
    val realizedProfit: Double,
    /** The overall result: [realizedProfit] plus [unrealizedProfit]. */
    val profit: Double?,
    /** [profit] against everything you ever paid for gold. */
    val profitPercent: Double?,
    val gramsByPurity: Map<Purity, Double>,
    val soldGrams: Double,
    /** Money received for all sold gold. */
    val soldFor: Double,
    val givenGrams: Double,
    /** What the given away gold was worth when you gave it. */
    val givenValue: Double,
) {
    /** Everything bought was sold or given away. */
    val isAllGone: Boolean get() = totalGrams <= 0.0 && totalPaid > 0.0

    companion object {
        val Empty = GoldSummary(
            totalPaid = 0.0,
            totalGrams = 0.0,
            pureGrams = 0.0,
            invested = 0.0,
            marketValue = null,
            unrealizedProfit = null,
            realizedProfit = 0.0,
            profit = null,
            profitPercent = null,
            gramsByPurity = emptyMap(),
            soldGrams = 0.0,
            soldFor = 0.0,
            givenGrams = 0.0,
            givenValue = 0.0,
        )
    }
}

data class GoldChartPoint(
    /** When this point is: points right before and right after a purchase or sale share it. */
    val time: Instant,
    val date: LocalDate,
    /** What the gold you had on [date] cost you. */
    val invested: Double,
    /** What the gold you had on [date] was worth. */
    val value: Double,
    /** Profit made so far on gold that was sold or given away. */
    val realized: Double,
    /** Everything paid for gold until [date], including gold that's gone since. */
    val paidSoFar: Double,
    /** Grams of pure gold you had on [date]. */
    val heldGrams: Double,
    /** Grams bought on this point, 0 when it isn't a purchase. */
    val purchasedGrams: Double,
    /** What the gold bought on this point cost. */
    val purchasedAmount: Double,
    /** Grams sold on this point. */
    val soldGrams: Double,
    /** Grams given away on this point. */
    val givenGrams: Double,
    /** Money received (sales) or value given away on this point. */
    val outAmount: Double,
) {
    val isPurchase: Boolean get() = purchasedGrams > 0.0
    val isSale: Boolean get() = soldGrams > 0.0
    val isGift: Boolean get() = givenGrams > 0.0
    val isEvent: Boolean get() = isPurchase || isSale || isGift

    /** Nothing left: everything bought until then was sold or given away. */
    val isAllGone: Boolean get() = heldGrams <= 0.0 && paidSoFar > 0.0

    /** The overall profit if you had sold everything you had on [date]. */
    val profit: Double get() = value - invested + realized

    /** [profit] against everything paid so far. */
    val profitPercent: Double? get() = paidSoFar.takeIf { it > 0.0 }?.let { profit / it * Percent }
}

/**
 * Pure gold calculations. Market value only counts the gold itself: workmanship is a cost
 * you don't get back when selling, so it shows up as part of the profit/loss.
 *
 * Selling or giving away takes grams out of one purchase (the physical item). Its share of
 * what you paid leaves with it, so [GoldSummary.invested] is always the cost of what you still have.
 * A gift counts as if you sold it at its value that day and spent the money on the gift.
 */
object GoldCalculator {
    private const val MAX_CHART_POINTS = 120

    fun totalPaid(grams: Double, gramPrice: Double, workmanshipPerGram: Double): Double =
        (gramPrice + workmanshipPerGram) * grams

    /** What you paid for one gram of this item, workmanship included. */
    fun costPerGram(purchase: GoldPurchase): Double = purchase.totalPaid.value / purchase.grams.value

    /** What [grams] of this item cost you. */
    fun cost(purchase: GoldPurchase, grams: Double): Double = costPerGram(purchase) * grams

    /** Grams of this item you still have. */
    fun remainingGrams(purchase: GoldPurchase, sales: List<GoldSale>): Double {
        val gone = sales.filter { it.purchase == purchase.id }.sumOf { it.grams.value }
        return (purchase.grams.value - gone).takeIf { it > GoldGramsEpsilon } ?: 0.0
    }

    fun marketValue(purchase: GoldPurchase, pricePerPureGram: Double): Double =
        purchase.pureGrams * pricePerPureGram

    /** What [grams] of this item are worth at [pricePerPureGram]. */
    fun marketValue(purchase: GoldPurchase, grams: Double, pricePerPureGram: Double): Double =
        grams * purchase.purity.fraction * pricePerPureGram

    /** Money received minus what the gold cost: the profit made by this sale or gift. */
    fun saleProfit(sale: GoldSale, purchase: GoldPurchase): Double =
        sale.total - cost(purchase, sale.grams.value)

    fun summary(
        purchases: List<GoldPurchase>,
        sales: List<GoldSale>,
        pricePerPureGram: Double?,
    ): GoldSummary {
        if (purchases.isEmpty()) return GoldSummary.Empty
        val purchasesById = purchases.associateBy { it.id }
        val validSales = sales.filter { it.purchase in purchasesById }

        val held = purchases.map { it to remainingGrams(it, validSales) }.filter { it.second > 0.0 }
        val invested = held.sumOf { (purchase, grams) -> cost(purchase, grams) }
        val pureGrams = held.sumOf { (purchase, grams) -> grams * purchase.purity.fraction }
        // With nothing left, the price doesn't matter
        val marketValue = if (held.isEmpty()) 0.0 else pricePerPureGram?.let { pureGrams * it }
        val unrealized = marketValue?.let { it - invested }
        val realized = validSales.sumOf { saleProfit(it, purchasesById.getValue(it.purchase)) }
        val profit = unrealized?.let { it + realized }
        val everPaid = purchases.sumOf { it.totalPaid.value }

        val sold = validSales.filter { it.kind == GoldSaleKind.Sold }
        val given = validSales.filter { it.kind == GoldSaleKind.GaveAway }

        return GoldSummary(
            totalPaid = everPaid,
            totalGrams = held.sumOf { it.second },
            pureGrams = pureGrams,
            invested = invested,
            marketValue = marketValue,
            unrealizedProfit = unrealized,
            realizedProfit = realized,
            profit = profit,
            profitPercent = profit?.takeIf { everPaid > 0.0 }?.let { it / everPaid * Percent },
            gramsByPurity = held
                .groupBy { it.first.purity }
                .mapValues { (_, items) -> items.sumOf { it.second } }
                .toSortedMap(compareByDescending { it.value }),
            soldGrams = sold.sumOf { it.grams.value },
            soldFor = sold.sumOf { it.total },
            givenGrams = given.sumOf { it.grams.value },
            givenValue = given.sumOf { it.total },
        )
    }

    /**
     * Builds the profit chart from the first purchase until [now].
     *
     * Every purchase and every sale (everything sold together in one go) is its own step, in the
     * order they happened, even several on the same day. A step is valued at its own price per gram,
     * between steps the most recent known price applies: a saved daily price from [history]
     * (at the end of its day) or today's [currentPricePerPureGram] (at [now]).
     *
     * Each step gets two points at the same time: right before it, at its price, and right after it.
     * Buying or selling at the market price then doesn't move the profit line, only price changes
     * (and workmanship) do.
     */
    @Suppress("LongParameterList")
    fun chart(
        purchases: List<GoldPurchase>,
        sales: List<GoldSale>,
        history: List<GoldPriceSnapshot>,
        currentPricePerPureGram: Double?,
        today: LocalDate,
        zoneId: ZoneId,
        now: Instant = today.plusDays(1).atStartOfDay(zoneId).toInstant().minusMillis(1),
    ): List<GoldChartPoint> {
        if (purchases.isEmpty()) return emptyList()
        val steps = timeline(purchases, sales, history, currentPricePerPureGram, today, zoneId, now)

        val state = ChartState()
        var price: Double? = null
        val points = mutableListOf<GoldChartPoint>()

        // Before any price is known, assume the gold is worth what was paid
        fun value() = price?.let { state.pureGrams * it } ?: state.invested

        steps.forEach { step ->
            val date = step.time.atZone(zoneId).toLocalDate()
            when (step) {
                is Step.Price -> {
                    price = step.pricePerPureGram ?: price
                    points += state.point(step.time, date, value())
                }
                is Step.Buy -> {
                    price = step.pricePerPureGram ?: price
                    if (points.isNotEmpty()) points += state.point(step.time, date, value())
                    state.buy(step.purchase)
                    points += state.point(
                        time = step.time,
                        date = date,
                        value = value(),
                        purchasedGrams = step.purchase.grams.value,
                        purchasedAmount = step.purchase.totalPaid.value,
                    )
                }
                is Step.Sell -> {
                    price = step.pricePerPureGram ?: price
                    points += state.point(step.time, date, value())
                    step.sales.forEach { state.remove(it.first, it.second) }
                    points += state.point(
                        time = step.time,
                        date = date,
                        value = value(),
                        soldGrams = step.sales.filter { it.first.kind == GoldSaleKind.Sold }
                            .sumOf { it.first.grams.value },
                        givenGrams = step.sales.filter { it.first.kind == GoldSaleKind.GaveAway }
                            .sumOf { it.first.grams.value },
                        outAmount = step.sales.sumOf { it.first.total },
                    )
                }
            }
        }

        return downsample(points)
    }

    private sealed interface Step {
        val time: Instant

        /** Sorts steps at the same time: buying before selling, prices last. */
        val order: Int

        data class Buy(
            override val time: Instant,
            val purchase: GoldPurchase,
            val pricePerPureGram: Double?,
        ) : Step {
            override val order: Int = 0
        }

        data class Sell(
            override val time: Instant,
            val sales: List<Pair<GoldSale, GoldPurchase>>,
            val pricePerPureGram: Double?,
        ) : Step {
            override val order: Int = 1
        }

        /** A known price, or with `null` just the line carried on until then. */
        data class Price(override val time: Instant, val pricePerPureGram: Double?) : Step {
            override val order: Int = 2
        }
    }

    @Suppress("LongParameterList")
    private fun timeline(
        purchases: List<GoldPurchase>,
        sales: List<GoldSale>,
        history: List<GoldPriceSnapshot>,
        currentPricePerPureGram: Double?,
        today: LocalDate,
        zoneId: ZoneId,
        now: Instant,
    ): List<Step> {
        val purchasesById = purchases.associateBy { it.id }
        val firstPurchase = purchases.minOf { it.time }

        val buys = purchases.map { purchase ->
            Step.Buy(
                time = purchase.time,
                purchase = purchase,
                pricePerPureGram = (purchase.gramPrice / purchase.purity.fraction).takeIf { it > 0.0 },
            )
        }
        val sells = sales
            .filter { it.purchase in purchasesById }
            .groupBy { it.transaction?.value ?: it.id.value }
            .values
            .map { group ->
                val withPurchases = group.map { it to purchasesById.getValue(it.purchase) }
                val pureGrams = withPurchases.sumOf { (sale, purchase) -> sale.grams.value * purchase.purity.fraction }
                Step.Sell(
                    // Gold can't leave before it was bought, even if the dates say so
                    time = maxOf(group.minOf { it.time }, withPurchases.maxOf { it.second.time }),
                    sales = withPurchases,
                    pricePerPureGram = (group.sumOf { it.total } / pureGrams).takeIf { it > 0.0 },
                )
            }
        val lastEvent = (buys + sells).maxOf { it.time }
        val end = maxOf(now, lastEvent)
        val prices = history
            // Today's live price wins over the one saved for today
            .filter { it.date != today || currentPricePerPureGram == null }
            .map { snapshot ->
                Step.Price(
                    time = snapshot.date.plusDays(1).atStartOfDay(zoneId).toInstant().minusMillis(1),
                    pricePerPureGram = snapshot.pricePerPureGram.value,
                )
            } + listOfNotNull(
            // Today's price, or without one the line carried on until now
            Step.Price(time = end, pricePerPureGram = currentPricePerPureGram)
                .takeIf { currentPricePerPureGram != null || now > lastEvent }
        )

        return (buys + sells + prices.filter { it.time > firstPurchase && it.time <= end })
            .sortedWith(compareBy<Step> { it.time }.thenBy { it.order })
    }

    private class ChartState {
        var invested = 0.0
        var pureGrams = 0.0
        var realized = 0.0
        var paidSoFar = 0.0

        fun buy(purchase: GoldPurchase) {
            paidSoFar += purchase.totalPaid.value
            invested += purchase.totalPaid.value
            pureGrams += purchase.pureGrams
        }

        fun remove(sale: GoldSale, purchase: GoldPurchase) {
            val cost = cost(purchase, sale.grams.value)
            invested = (invested - cost).coerceAtLeast(0.0)
            pureGrams = (pureGrams - sale.grams.value * purchase.purity.fraction).coerceAtLeast(0.0)
            if (pureGrams < GoldGramsEpsilon) {
                pureGrams = 0.0
                invested = 0.0
            }
            realized += sale.total - cost
        }

        @Suppress("LongParameterList")
        fun point(
            time: Instant,
            date: LocalDate,
            value: Double,
            purchasedGrams: Double = 0.0,
            purchasedAmount: Double = 0.0,
            soldGrams: Double = 0.0,
            givenGrams: Double = 0.0,
            outAmount: Double = 0.0,
        ): GoldChartPoint = GoldChartPoint(
            time = time,
            date = date,
            invested = invested,
            value = value,
            realized = realized,
            paidSoFar = paidSoFar,
            heldGrams = pureGrams,
            purchasedGrams = purchasedGrams,
            purchasedAmount = purchasedAmount,
            soldGrams = soldGrams,
            givenGrams = givenGrams,
            outAmount = outAmount,
        )
    }

    /** Keeps purchases and sales (and the point right before each) and the latest point. */
    private fun downsample(points: List<GoldChartPoint>): List<GoldChartPoint> {
        if (points.size <= MAX_CHART_POINTS) return points

        val step = points.size.toDouble() / MAX_CHART_POINTS
        val keepIndexes = (0 until MAX_CHART_POINTS).map { (it * step).toInt() }.toSet()
        return points.filterIndexed { index, point ->
            point.isEvent ||
                points.getOrNull(index + 1)?.isEvent == true ||
                index in keepIndexes ||
                index == points.lastIndex
        }
    }
}
