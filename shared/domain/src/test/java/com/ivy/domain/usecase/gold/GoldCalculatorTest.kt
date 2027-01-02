package com.ivy.domain.usecase.gold

import com.ivy.data.model.AccountId
import com.ivy.data.model.GoldItemKind
import com.ivy.data.model.GoldPriceSnapshot
import com.ivy.data.model.GoldPurchase
import com.ivy.data.model.GoldPurchaseId
import com.ivy.data.model.GoldSale
import com.ivy.data.model.GoldSaleId
import com.ivy.data.model.GoldSaleKind
import com.ivy.data.model.Metal
import com.ivy.data.model.Purity
import com.ivy.data.model.TransactionId
import com.ivy.data.model.primitive.AssetCode
import com.ivy.data.model.primitive.PositiveDouble
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.UUID

class GoldCalculatorTest {
    private val egp = AssetCode.unsafe("EGP")
    private val zone = ZoneOffset.UTC
    private val accountId = AccountId(UUID.randomUUID())

    private fun purchase(
        grams: Double,
        karat: Int,
        gramPrice: Double,
        workmanship: Double = 0.0,
        date: LocalDate = LocalDate.of(2026, 1, 1),
    ) = GoldPurchase(
        id = GoldPurchaseId(UUID.randomUUID()),
        account = accountId,
        kind = GoldItemKind.Jewelry,
        label = null,
        grams = PositiveDouble.unsafe(grams),
        purity = Purity.gold(karat),
        gramPrice = gramPrice,
        workmanshipPerGram = workmanship,
        totalPaid = PositiveDouble.unsafe(GoldCalculator.totalPaid(grams, gramPrice, workmanship)),
        asset = egp,
        time = date.atStartOfDay(zone).toInstant(),
        transaction = null,
        paidFromAccount = null,
    )

    private fun sale(
        from: GoldPurchase,
        grams: Double,
        pricePerGram: Double,
        kind: GoldSaleKind = GoldSaleKind.Sold,
        date: LocalDate = LocalDate.of(2026, 6, 1),
    ) = GoldSale(
        id = GoldSaleId(UUID.randomUUID()),
        account = accountId,
        purchase = from.id,
        kind = kind,
        grams = PositiveDouble.unsafe(grams),
        pricePerGram = pricePerGram,
        asset = egp,
        time = date.atStartOfDay(zone).toInstant(),
        note = null,
        transaction = null,
        depositAccount = null,
    )

    @Test
    fun `selling part of an item takes its share of the cost out and books the profit`() {
        // given: 20g bought at 100 + 5 workmanship = 2100, so 105 per gram
        val bar = purchase(grams = 20.0, karat = 24, gramPrice = 100.0, workmanship = 5.0)
        val sold = sale(bar, grams = 5.0, pricePerGram = 130.0)

        // when: today's price is 120
        val summary = GoldCalculator.summary(listOf(bar), listOf(sold), pricePerPureGram = 120.0)

        // then
        summary.totalGrams shouldBe (15.0 plusOrMinus 1e-9)
        summary.invested shouldBe (1_575.0 plusOrMinus 1e-9) // 15 * 105
        summary.marketValue!! shouldBe (1_800.0 plusOrMinus 1e-9)
        summary.unrealizedProfit!! shouldBe (225.0 plusOrMinus 1e-9)
        summary.realizedProfit shouldBe (125.0 plusOrMinus 1e-9) // 5 * (130 - 105)
        summary.profit!! shouldBe (350.0 plusOrMinus 1e-9)
        summary.profitPercent!! shouldBe (350.0 / 2_100.0 * 100 plusOrMinus 1e-9)
        summary.soldGrams shouldBe 5.0
        summary.soldFor shouldBe (650.0 plusOrMinus 1e-9)
    }

    @Test
    fun `a gift counts as sold at its value that day`() {
        val bar = purchase(grams = 10.0, karat = 21, gramPrice = 80.0)
        val gift = sale(bar, grams = 10.0, pricePerGram = 90.0, kind = GoldSaleKind.GaveAway)

        val summary = GoldCalculator.summary(listOf(bar), listOf(gift), pricePerPureGram = 200.0)

        summary.totalGrams shouldBe 0.0
        summary.invested shouldBe 0.0
        summary.gramsByPurity shouldBe emptyMap()
        summary.unrealizedProfit!! shouldBe 0.0
        summary.realizedProfit shouldBe (100.0 plusOrMinus 1e-9) // 10 * (90 - 80)
        summary.givenGrams shouldBe 10.0
        summary.givenValue shouldBe (900.0 plusOrMinus 1e-9)
        GoldCalculator.remainingGrams(bar, listOf(gift)) shouldBe 0.0
    }

    @Test
    fun `selling at the market price doesn't move the profit line`() {
        // given: bought at 100, the price is 120 when 5 of the 10 grams are sold for 120
        val jan = LocalDate.of(2026, 1, 1)
        val jun = LocalDate.of(2026, 6, 1)
        val today = LocalDate.of(2026, 7, 1)
        val bar = purchase(grams = 10.0, karat = 24, gramPrice = 100.0, date = jan)

        // when
        val points = GoldCalculator.chart(
            purchases = listOf(bar),
            sales = listOf(sale(bar, grams = 5.0, pricePerGram = 120.0, date = jun)),
            history = emptyList(),
            currentPricePerPureGram = 110.0,
            today = today,
            zoneId = zone,
        )

        // then
        points.map { it.date } shouldBe listOf(jan, jun, jun, today)
        points[1].profit shouldBe (200.0 plusOrMinus 1e-9) // before selling: 10 * (120 - 100)
        points[2].profit shouldBe (200.0 plusOrMinus 1e-9) // after: 100 booked + 5 * 20 still held
        points[2].isSale shouldBe true
        points[2].soldGrams shouldBe 5.0
        points[2].outAmount shouldBe (600.0 plusOrMinus 1e-9)
        points[2].invested shouldBe (500.0 plusOrMinus 1e-9)
        // today: 100 booked + 5 * (110 - 100)
        points[3].profit shouldBe (150.0 plusOrMinus 1e-9)
    }

    @Test
    fun `total paid includes workmanship for every gram`() {
        // (gramPrice + workmanship) * grams
        GoldCalculator.totalPaid(grams = 20.0, gramPrice = 6_800.0, workmanshipPerGram = 265.0) shouldBe 141_300.0
    }

    @Test
    fun `silver is valued by its fineness against the price of pure silver`() {
        // 100 g of sterling (925) silver bought at 70/g; pure silver is 80/g today
        val sterling = purchase(grams = 100.0, karat = 24, gramPrice = 70.0).copy(purity = Purity.unsafe(Metal.Silver, 925))

        val summary = GoldCalculator.summary(listOf(sterling), emptyList(), pricePerPureGram = 80.0)

        summary.pureGrams shouldBe (92.5 plusOrMinus 1e-9)
        summary.marketValue!! shouldBe (7_400.0 plusOrMinus 1e-9) // 92.5 g of pure silver * 80
        summary.profit!! shouldBe (400.0 plusOrMinus 1e-9) // 7400 - 7000
        summary.gramsByPurity shouldBe mapOf(Purity.unsafe(Metal.Silver, 925) to 100.0)
    }

    @Test
    fun `purity must fit the metal's scale`() {
        Purity.from(Metal.Gold, 24).shouldNotBeNull().fraction shouldBe 1.0
        Purity.from(Metal.Gold, 25).shouldBeNull()
        Purity.from(Metal.Silver, 999).shouldNotBeNull().fraction shouldBe 0.999
        Purity.from(Metal.Silver, 1001).shouldBeNull()
        Purity.from(Metal.Silver, 0).shouldBeNull()
    }

    @Test
    fun `21K has 87,5 percent pure gold`() {
        purchase(grams = 8.0, karat = 21, gramPrice = 1.0).pureGrams shouldBe (7.0 plusOrMinus 1e-9)
    }

    @Test
    fun `total profit is the sum of each purchase's profit at today's price`() {
        val purchases = listOf(
            purchase(grams = 10.0, karat = 24, gramPrice = 5_520.0, date = LocalDate.of(2025, 5, 4)),
            purchase(grams = 10.0, karat = 24, gramPrice = 8_480.0, workmanship = 100.0),
            purchase(grams = 8.0, karat = 21, gramPrice = 5_000.0, workmanship = 200.0),
        )
        val price = 6_320.0

        val summary = GoldCalculator.summary(purchases, emptyList(), price)

        val perPurchase = purchases.sumOf { GoldCalculator.marketValue(it, price) - it.totalPaid.value }
        summary.profit!! shouldBe (perPurchase plusOrMinus 1e-6)
    }

    @Test
    fun `summary of no purchases is empty`() {
        GoldCalculator.summary(emptyList(), emptyList(), pricePerPureGram = 100.0) shouldBe GoldSummary.Empty
    }

    @Test
    fun `summary values gold at today's price and counts workmanship as a cost`() {
        // given: 10g 24K bought at 100/g + 10 workmanship, and 8g 21K bought at 87.5/g
        val purchases = listOf(
            purchase(grams = 10.0, karat = 24, gramPrice = 100.0, workmanship = 10.0),
            purchase(grams = 8.0, karat = 21, gramPrice = 87.5),
        )

        // when the 24K price rises to 120/g
        val summary = GoldCalculator.summary(purchases, emptyList(), pricePerPureGram = 120.0)

        // then
        summary.totalGrams shouldBe 18.0
        summary.pureGrams shouldBe (17.0 plusOrMinus 1e-9)
        summary.invested shouldBe (1_800.0 plusOrMinus 1e-9) // 1100 + 700
        summary.marketValue!! shouldBe (2_040.0 plusOrMinus 1e-9) // 17 * 120
        summary.profit!! shouldBe (240.0 plusOrMinus 1e-9)
        summary.profitPercent!! shouldBe (13.333 plusOrMinus 1e-3)
        summary.gramsByPurity shouldBe mapOf(Purity.gold(24) to 10.0, Purity.gold(21) to 8.0)
    }

    @Test
    fun `summary shows a loss when the price drops`() {
        val summary = GoldCalculator.summary(
            listOf(purchase(grams = 10.0, karat = 24, gramPrice = 100.0)),
            sales = emptyList(),
            pricePerPureGram = 90.0,
        )

        summary.profit!! shouldBe (-100.0 plusOrMinus 1e-9)
        summary.profitPercent!! shouldBe (-10.0 plusOrMinus 1e-9)
    }

    @Test
    fun `summary without a price has no market value`() {
        val summary = GoldCalculator.summary(
            listOf(purchase(grams = 10.0, karat = 24, gramPrice = 100.0)),
            sales = emptyList(),
            pricePerPureGram = null,
        )

        summary.invested shouldBe 1_000.0
        summary.marketValue.shouldBeNull()
        summary.profit.shouldBeNull()
    }

    @Test
    fun `chart is empty without purchases`() {
        GoldCalculator.chart(
            purchases = emptyList(),
            sales = emptyList(),
            history = emptyList(),
            currentPricePerPureGram = 100.0,
            today = LocalDate.of(2026, 6, 1),
            zoneId = zone,
        ).shouldBeEmpty()
    }

    @Test
    fun `chart steps up invested at each purchase and values gold at the latest known price`() {
        // given
        val jan = LocalDate.of(2026, 1, 1)
        val mar = LocalDate.of(2026, 3, 1)
        val feb = LocalDate.of(2026, 2, 1)
        val today = LocalDate.of(2026, 4, 1)
        val purchases = listOf(
            purchase(grams = 10.0, karat = 24, gramPrice = 100.0, workmanship = 5.0, date = jan),
            purchase(grams = 8.0, karat = 21, gramPrice = 105.0, date = mar), // 24K = 120/g
        )
        val history = listOf(
            GoldPriceSnapshot(Metal.Gold, egp, feb, PositiveDouble.unsafe(110.0)),
        )

        // when
        val points = GoldCalculator.chart(
            purchases = purchases,
            sales = emptyList(),
            history = history,
            currentPricePerPureGram = 130.0,
            today = today,
            zoneId = zone,
        )

        // then
        points shouldHaveSize 5
        points.map { it.date } shouldBe listOf(jan, feb, mar, mar, today)
        points.map { it.purchasedGrams } shouldBe listOf(10.0, 0.0, 0.0, 8.0, 0.0)

        // Jan: paid 1050, worth 10 * 100 (the price paid, without workmanship)
        points[0].invested shouldBe (1_050.0 plusOrMinus 1e-9)
        points[0].value shouldBe (1_000.0 plusOrMinus 1e-9)
        // Feb: snapshot price 110
        points[1].value shouldBe (1_100.0 plusOrMinus 1e-9)
        // Mar, right before buying: the 10g already owned at that day's price (120)
        points[2].invested shouldBe (1_050.0 plusOrMinus 1e-9)
        points[2].value shouldBe (1_200.0 plusOrMinus 1e-9)
        // Mar, after buying: adds 840 invested and 7 pure grams
        points[3].invested shouldBe (1_890.0 plusOrMinus 1e-9)
        points[3].value shouldBe (2_040.0 plusOrMinus 1e-9)
        // Today: 17 pure grams at the current price
        points[4].value shouldBe (2_210.0 plusOrMinus 1e-9)
    }

    @Test
    fun `chart ignores price history from before the first purchase`() {
        val points = GoldCalculator.chart(
            purchases = listOf(purchase(grams = 1.0, karat = 24, gramPrice = 100.0, date = LocalDate.of(2026, 5, 1))),
            sales = emptyList(),
            history = listOf(GoldPriceSnapshot(Metal.Gold, egp, LocalDate.of(2026, 1, 1), PositiveDouble.unsafe(50.0))),
            currentPricePerPureGram = null,
            today = LocalDate.of(2026, 5, 2),
            zoneId = zone,
        )

        points.map { it.date } shouldBe listOf(LocalDate.of(2026, 5, 1), LocalDate.of(2026, 5, 2))
        points.last().value shouldBe (100.0 plusOrMinus 1e-9)
    }

    @Test
    fun `chart keeps purchases when thinning out a long history`() {
        val start = LocalDate.of(2024, 1, 1)
        val today = start.plusDays(700)
        val purchases = listOf(
            purchase(grams = 1.0, karat = 24, gramPrice = 100.0, date = start),
            purchase(grams = 1.0, karat = 24, gramPrice = 100.0, date = start.plusDays(333)),
        )
        val history = (0L..700L).map {
            GoldPriceSnapshot(Metal.Gold, egp, start.plusDays(it), PositiveDouble.unsafe(100.0 + it))
        }

        val points = GoldCalculator.chart(purchases, emptyList(), history, 900.0, today, zone)

        (points.size <= 125) shouldBe true
        points.count { it.isPurchase } shouldBe 2
        // The point right before the second purchase survives the thinning
        val second = points.indexOfFirst { it.date == start.plusDays(333) && it.isPurchase }
        points[second - 1].date shouldBe start.plusDays(333)
        points.last().date shouldBe today
        points.last().value shouldBe (1_800.0 plusOrMinus 1e-9)
    }

    private val day = LocalDate.of(2026, 12, 26)
    private fun at(hour: Int, minute: Int = 0): Instant = day.atTime(hour, minute).toInstant(zone)

    private fun bought(grams: Double, gramPrice: Double, time: Instant, workmanship: Double = 0.0) =
        purchase(grams = grams, karat = 24, gramPrice = gramPrice, workmanship = workmanship).copy(time = time)

    private fun sold(
        from: GoldPurchase,
        grams: Double,
        pricePerGram: Double,
        time: Instant,
        together: TransactionId? = null,
    ) = sale(from, grams = grams, pricePerGram = pricePerGram).copy(time = time, transaction = together)

    private fun chartOf(
        purchases: List<GoldPurchase>,
        sales: List<GoldSale>,
        currentPrice: Double? = null,
        history: List<GoldPriceSnapshot> = emptyList(),
        now: Instant = at(23),
    ) = GoldCalculator.chart(
        purchases = purchases,
        sales = sales,
        history = history,
        currentPricePerPureGram = currentPrice,
        today = day,
        zoneId = zone,
        now = now,
    )

    @Test
    fun `every purchase and sale on the same day is its own step, in order`() {
        val first = bought(10.0, gramPrice = 100.0, time = at(9))
        val second = bought(10.0, gramPrice = 110.0, time = at(11))
        val sales = listOf(
            sold(first, 10.0, pricePerGram = 120.0, time = at(10)),
            sold(second, 10.0, pricePerGram = 90.0, time = at(12)),
        )

        val points = chartOf(listOf(first, second), sales)

        val events = points.filter { it.isEvent }
        events.map { it.time } shouldBe listOf(at(9), at(10), at(11), at(12))
        events.map { it.isPurchase } shouldBe listOf(true, false, true, false)
        events.all { it.date == day } shouldBe true
        // +200 on the first bar, then -200 on the second one
        events[1].profit shouldBe (200.0 plusOrMinus 1e-9)
        events[3].profit shouldBe (0.0 plusOrMinus 1e-9)
        points.map { it.time } shouldBe points.map { it.time }.sorted()
    }

    @Test
    fun `a sale at a new price shows as a jump right before it, not on the day`() {
        val bar = bought(10.0, gramPrice = 100.0, time = at(9))
        val points = chartOf(listOf(bar), listOf(sold(bar, 5.0, pricePerGram = 150.0, time = at(15))))

        val saleIndex = points.indexOfFirst { it.isSale }
        val before = points[saleIndex - 1]
        before.time shouldBe at(15)
        // Right before selling, all 10 g at the sale's price
        before.profit shouldBe (500.0 plusOrMinus 1e-9)
        // Selling at that price doesn't move the line
        points[saleIndex].profit shouldBe (500.0 plusOrMinus 1e-9)
        points[saleIndex].realized shouldBe (250.0 plusOrMinus 1e-9)
    }

    @Test
    fun `pieces sold together are one sale on the chart`() {
        val a = bought(10.0, gramPrice = 100.0, time = at(8))
        val b = bought(5.0, gramPrice = 100.0, time = at(8, 30))
        val together = TransactionId(UUID.randomUUID())
        val sales = listOf(
            sold(a, 10.0, pricePerGram = 120.0, time = at(10), together = together),
            sold(b, 5.0, pricePerGram = 120.0, time = at(10), together = together),
        )

        val points = chartOf(listOf(a, b), sales)

        val sale = points.single { it.isSale }
        sale.soldGrams shouldBe (15.0 plusOrMinus 1e-9)
        sale.outAmount shouldBe (1_800.0 plusOrMinus 1e-9)
    }

    @Test
    fun `after selling everything the chart and summary show what was made`() {
        val bar = bought(10.0, gramPrice = 100.0, time = at(9))
        val sales = listOf(sold(bar, 10.0, pricePerGram = 130.0, time = at(10)))

        val points = chartOf(listOf(bar), sales, currentPrice = 50.0)
        val summary = GoldCalculator.summary(listOf(bar), sales, pricePerPureGram = null)

        // A price drop after selling doesn't matter any more
        points.last().time shouldBe at(23)
        points.last().isAllGone shouldBe true
        points.last().value shouldBe 0.0
        points.last().profit shouldBe (300.0 plusOrMinus 1e-9)
        points.first().isAllGone shouldBe false
        summary.isAllGone shouldBe true
        summary.totalPaid shouldBe (1_000.0 plusOrMinus 1e-9)
        // Known even without a gold price, nothing is left to value
        summary.profit!! shouldBe (300.0 plusOrMinus 1e-9)
        summary.profitPercent!! shouldBe (30.0 plusOrMinus 1e-9)
    }

    @Test
    fun `buying again after selling everything starts a new holding`() {
        val first = bought(10.0, gramPrice = 100.0, time = at(9))
        val again = bought(10.0, gramPrice = 80.0, time = at(12))
        val sales = listOf(sold(first, 10.0, pricePerGram = 130.0, time = at(10)))

        val points = chartOf(listOf(first, again), sales, currentPrice = 80.0)
        val summary = GoldCalculator.summary(listOf(first, again), sales, pricePerPureGram = 80.0)

        points.single { it.isPurchase && it.time == at(12) }.isAllGone shouldBe false
        points.last().profit shouldBe (300.0 plusOrMinus 1e-9)
        summary.isAllGone shouldBe false
        summary.invested shouldBe (800.0 plusOrMinus 1e-9)
        summary.profitPercent!! shouldBe (300.0 / 1_800.0 * 100 plusOrMinus 1e-9)
    }

    @Test
    fun `giving gold away for nothing doesn't crash the price of the rest`() {
        val bar = bought(10.0, gramPrice = 100.0, time = at(9))
        val points = chartOf(listOf(bar), listOf(sold(bar, 4.0, pricePerGram = 0.0, time = at(10))))

        val sale = points.single { it.isSale }
        // The 6 g left are still worth 100 a gram, the 4 g are a loss of what they cost
        sale.value shouldBe (600.0 plusOrMinus 1e-9)
        sale.profit shouldBe (-400.0 plusOrMinus 1e-9)
    }

    @Test
    fun `a sale dated before its purchase is placed after it`() {
        val bar = bought(10.0, gramPrice = 100.0, time = at(12))
        val points = chartOf(listOf(bar), listOf(sold(bar, 10.0, pricePerGram = 110.0, time = at(9))))

        points.first().isPurchase shouldBe true
        val sale = points.single { it.isSale }
        sale.time shouldBe at(12)
        sale.profit shouldBe (100.0 plusOrMinus 1e-9)
        points.all { it.invested >= 0.0 && it.value >= 0.0 } shouldBe true
    }

    @Test
    fun `a saved price counts from the end of its day, the live price from now`() {
        val bar = bought(10.0, gramPrice = 100.0, time = day.minusDays(2).atTime(9, 0).toInstant(zone))
        val history = listOf(GoldPriceSnapshot(Metal.Gold, egp, day.minusDays(1), PositiveDouble.unsafe(120.0)))

        val points = chartOf(listOf(bar), emptyList(), currentPrice = 90.0, history = history)

        points.map { it.profit } shouldBe listOf(0.0, 200.0, -100.0)
        points.last().time shouldBe at(23)
    }
}
