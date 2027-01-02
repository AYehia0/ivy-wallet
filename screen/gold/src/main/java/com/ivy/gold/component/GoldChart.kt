package com.ivy.gold.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.ivy.data.model.Metal
import com.ivy.design.l0_system.UI
import com.ivy.design.l0_system.style
import com.ivy.domain.usecase.gold.GoldChartPoint
import com.ivy.legacy.IvyWalletComponentPreview
import com.ivy.legacy.utils.format
import com.ivy.ui.R
import com.ivy.ui.color
import com.ivy.ui.lowerNameRes
import com.ivy.wallet.ui.theme.Green
import com.ivy.wallet.ui.theme.Red
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import java.text.DecimalFormat
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * The metal the screen shows, gold or silver: it picks the accent color and the wording.
 * Nearly every gold composable needs it, so it's provided once by the screen instead of passed down.
 */
@Suppress("CompositionLocalAllowlist")
val LocalMetal = staticCompositionLocalOf { Metal.Gold }

/** The accent color of the metal shown on the screen. */
val GoldColor: Color
    @Composable
    @ReadOnlyComposable
    get() = LocalMetal.current.color
val SoldColor = Color(0xFF5C3DF5)
val GiftColor = Color(0xFFF53D9D)

private const val YPaddingRatio = 0.08f

/** The smallest share of the width a purchase or sale gets. */
private const val MinEventGap = 0.05f

/** The most of the width all those gaps together can take. */
private const val MaxEventGapsShare = 0.4f
private const val AreaAlpha = 0.3f
private val DashIntervals = floatArrayOf(10f, 10f)

/**
 * Profit over time: what you'd have made (or lost) if you had sold all your gold on that day.
 * Above the zero line you're in profit (green), below it you're losing (red).
 */
@Composable
fun GoldChart(
    points: ImmutableList<GoldChartPoint>,
    currency: String,
    modifier: Modifier = Modifier,
) {
    var selectedIndex by remember(points) { mutableStateOf<Int?>(null) }
    val shownIndex = selectedIndex ?: points.lastIndex

    Column(modifier = modifier) {
        // When there are several purchases or sales on a day, the time tells them apart
        val busyDays = remember(points) {
            points.filter { it.isEvent }.groupingBy { it.date }.eachCount().filterValues { it > 1 }.keys
        }
        points.getOrNull(shownIndex)?.let { point ->
            ChartReadout(point = point, currency = currency, showTime = point.isEvent && point.date in busyDays)
            Spacer(Modifier.height(12.dp))
        }

        if (points.isEmpty()) {
            Text(
                modifier = Modifier.padding(vertical = 32.dp),
                text = stringResource(R.string.gold_chart_empty),
                style = UI.typo.b2.style(color = UI.colors.gray)
            )
            return@Column
        }

        val zeroColor = UI.colors.gray
        val guideColor = UI.colors.medium
        val pureColor = UI.colors.pure
        val accentColor = GoldColor
        val gainColor = Green
        val lossColor = Red
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(180.dp)
                .pointerInput(points) {
                    detectTapGestures { offset ->
                        selectedIndex = nearestIndex(points, offset.x, size.width.toFloat())
                    }
                }
                .pointerInput(points) {
                    detectDragGestures(
                        onDragEnd = { selectedIndex = null },
                        onDragCancel = { selectedIndex = null },
                    ) { change, _ ->
                        selectedIndex = nearestIndex(points, change.position.x, size.width.toFloat())
                    }
                }
        ) {
            val chart = ChartGeometry(points, size.width, size.height)

            // Each purchase and sale: a faint vertical marker
            points.indices.filter { points[it].isEvent }.forEach { index ->
                val x = chart.x(index)
                drawLine(
                    color = guideColor,
                    start = Offset(x, 0f),
                    end = Offset(x, size.height),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(DashIntervals),
                )
            }

            drawProfitArea(
                points = points,
                chart = chart,
                gainColor = gainColor.copy(alpha = AreaAlpha),
                lossColor = lossColor.copy(alpha = AreaAlpha),
            )

            // Break-even
            val zeroY = chart.y(0.0)
            drawLine(
                color = zeroColor,
                start = Offset(0f, zeroY),
                end = Offset(size.width, zeroY),
                strokeWidth = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(DashIntervals),
            )

            val profitPath = Path().apply {
                points.forEachIndexed { index, point ->
                    if (index == 0) {
                        moveTo(chart.x(index), chart.y(point.profit))
                    } else {
                        lineTo(chart.x(index), chart.y(point.profit))
                    }
                }
            }
            drawPath(
                path = profitPath,
                color = accentColor,
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
            )

            points.indices.filter { points[it].isEvent }.forEach { index ->
                val point = points[index]
                val center = Offset(chart.x(index), chart.y(point.profit))
                drawCircle(color = pureColor, radius = 6.dp.toPx(), center = center)
                drawCircle(color = point.markerColor(accentColor), radius = 4.dp.toPx(), center = center)
            }

            selectedIndex?.takeIf { it in points.indices }?.let { index ->
                val point = points[index]
                val x = chart.x(index)
                drawLine(
                    color = zeroColor,
                    start = Offset(x, 0f),
                    end = Offset(x, size.height),
                    strokeWidth = 1.dp.toPx(),
                )
                drawCircle(color = accentColor, radius = 7.dp.toPx(), center = Offset(x, chart.y(point.profit)))
            }
        }

        Spacer(Modifier.height(12.dp))
        ChartLegend(
            gainColor = gainColor,
            lossColor = lossColor,
            showSold = points.any { it.isSale },
            showGift = points.any { it.isGift },
        )
    }
}

private fun GoldChartPoint.markerColor(purchaseColor: Color): Color = when {
    isPurchase -> purchaseColor
    isSale -> SoldColor
    else -> GiftColor
}

@Suppress("LongMethod")
@Composable
private fun ChartReadout(point: GoldChartPoint, currency: String, showTime: Boolean) {
    val metalName = stringResource(LocalMetal.current.lowerNameRes())
    val profit = point.profit
    val date = if (showTime) {
        point.time.atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT))
    } else {
        point.date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
    }
    Column {
        Text(
            text = if (point.isAllGone) {
                stringResource(R.string.gold_chart_all_gone_on, date, metalName)
            } else {
                stringResource(R.string.gold_chart_if_sold_on, date)
            },
            style = UI.typo.c.style(color = UI.colors.gray, fontWeight = FontWeight.Bold)
        )
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = signed(profit, currency),
                style = UI.typo.nB1.style(
                    color = profitColor(profit, UI.colors.gray),
                    fontWeight = FontWeight.ExtraBold
                )
            )
            point.profitPercent?.let { percent ->
                Spacer(Modifier.width(8.dp))
                Text(
                    modifier = Modifier.padding(bottom = 2.dp),
                    text = "(${signedPercent(percent)})",
                    style = UI.typo.nB2.style(color = profitColor(profit, UI.colors.gray), fontWeight = FontWeight.Bold)
                )
            }
        }
        Spacer(Modifier.height(2.dp))
        Text(
            text = if (point.isAllGone) {
                stringResource(R.string.gold_chart_sold_everything)
            } else {
                stringResource(
                    R.string.gold_chart_worth_paid,
                    point.value.format(currency),
                    point.invested.format(currency),
                    currency,
                )
            },
            style = UI.typo.nC.style(color = UI.colors.gray)
        )
        // With nothing left, all the profit is from selling: the line above says it
        if (point.realized != 0.0 && !point.isAllGone) {
            Text(
                text = stringResource(R.string.gold_chart_realized, metalName, signed(point.realized, currency)),
                style = UI.typo.nC.style(color = UI.colors.gray)
            )
        }
        if (point.isSale) {
            Text(
                text = stringResource(
                    R.string.gold_chart_sold_at,
                    point.soldGrams.formatGrams(),
                    (point.outAmount / (point.soldGrams + point.givenGrams)).format(currency),
                    currency,
                ),
                style = UI.typo.nC.style(color = SoldColor, fontWeight = FontWeight.Bold)
            )
        }
        if (point.isGift) {
            Text(
                text = stringResource(R.string.gold_chart_gave_away, point.givenGrams.formatGrams()),
                style = UI.typo.nC.style(color = GiftColor, fontWeight = FontWeight.Bold)
            )
        }
        if (point.isPurchase) {
            val paidPerGram = point.purchasedAmount / point.purchasedGrams
            Text(
                text = stringResource(
                    R.string.gold_chart_bought_at,
                    point.purchasedGrams.formatGrams(),
                    paidPerGram.format(currency),
                    currency,
                ),
                style = UI.typo.nC.style(color = GoldColor, fontWeight = FontWeight.Bold)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChartLegend(gainColor: Color, lossColor: Color, showSold: Boolean, showGift: Boolean) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        LegendItem(color = gainColor, text = stringResource(R.string.gold_profit))
        LegendItem(color = lossColor, text = stringResource(R.string.gold_loss))
        LegendDot(color = GoldColor, text = stringResource(R.string.gold_chart_purchase))
        if (showSold) LegendDot(color = SoldColor, text = stringResource(R.string.gold_sale_sold))
        if (showGift) LegendDot(color = GiftColor, text = stringResource(R.string.gold_sale_gave_away))
    }
}

@Composable
private fun LegendDot(color: Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .background(color, CircleShape)
        )
        Spacer(Modifier.width(6.dp))
        Text(text = text, style = UI.typo.c.style(color = UI.colors.gray))
    }
}

@Composable
private fun LegendItem(color: Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .width(16.dp)
                .height(8.dp)
                .background(color.copy(alpha = AreaAlpha * 2), UI.shapes.rFull)
        )
        Spacer(Modifier.width(6.dp))
        Text(text = text, style = UI.typo.c.style(color = UI.colors.gray))
    }
}

/**
 * Fills the space between the profit line and zero, segment by segment. A segment that
 * crosses zero is split at the crossing so each side gets its color.
 */
private fun DrawScope.drawProfitArea(
    points: List<GoldChartPoint>,
    chart: ChartGeometry,
    gainColor: Color,
    lossColor: Color,
) {
    val zeroY = chart.y(0.0)
    fun area(corners: List<Offset>, color: Color) {
        val path = Path().apply {
            moveTo(corners.first().x, corners.first().y)
            corners.drop(1).forEach { lineTo(it.x, it.y) }
            close()
        }
        drawPath(path = path, color = color)
    }

    points.indices.toList().zipWithNext().forEach { (fromIndex, toIndex) ->
        val from = points[fromIndex]
        val to = points[toIndex]
        val x0 = chart.x(fromIndex)
        val x1 = chart.x(toIndex)
        if (x1 <= x0) return@forEach // the step of a purchase or sale has no width

        val p0 = from.profit
        val p1 = to.profit
        val start = Offset(x0, chart.y(p0))
        val end = Offset(x1, chart.y(p1))
        if (p0 * p1 >= 0.0) {
            val color = if (p0 + p1 >= 0.0) gainColor else lossColor
            area(listOf(start, end, Offset(x1, zeroY), Offset(x0, zeroY)), color = color)
        } else {
            val cross = Offset(x0 + (x1 - x0) * (p0 / (p0 - p1)).toFloat(), zeroY)
            area(listOf(start, cross, Offset(x0, zeroY)), color = if (p0 > 0.0) gainColor else lossColor)
            area(listOf(cross, end, Offset(x1, zeroY)), color = if (p1 > 0.0) gainColor else lossColor)
        }
    }
}

internal fun Double.formatGrams(): String = DecimalFormat("#.###").format(this)

internal const val Percent = 100

internal fun signedPercent(percent: Double): String =
    "${if (percent >= 0.0) "+" else "-"}${DecimalFormat("0.00").format(abs(percent))}%"

/**
 * Maps chart points to pixels: x by time, y by profit (zero always in view).
 *
 * Every purchase and sale gets at least a small gap of its own, so several on the same day
 * don't end up on top of each other. The rest of the width is shared out by time.
 */
private class ChartGeometry(
    points: List<GoldChartPoint>,
    private val width: Float,
    private val height: Float,
) {
    private val xs: FloatArray = xPositions(points)
    private val minY: Double
    private val maxY: Double

    init {
        val profits = points.map { it.profit } + 0.0
        val min = profits.min()
        val max = profits.max()
        val padding = ((max - min).takeIf { it > 0.0 } ?: 1.0) * YPaddingRatio
        minY = min - padding
        maxY = max + padding
    }

    private fun xPositions(points: List<GoldChartPoint>): FloatArray {
        if (points.size == 1) return floatArrayOf(width / 2)
        val times = points.map { it.time.toEpochMilli() }
        val eventTimes = points.filter { it.isEvent }.map { it.time.toEpochMilli() }.toSet()
        val isEventStep = times.indices.map { i -> i > 0 && times[i] != times[i - 1] && times[i] in eventTimes }
        val eventSteps = isEventStep.count { it }
        val gap = if (eventSteps == 0) 0f else minOf(MinEventGap, MaxEventGapsShare / eventSteps)
        val timeShare = 1f - gap * eventSteps
        val span = (times.last() - times.first()).coerceAtLeast(1L).toFloat()

        var steps = 0
        return FloatArray(points.size) { i ->
            if (isEventStep[i]) steps++
            ((times[i] - times.first()) / span * timeShare + gap * steps) * width
        }
    }

    fun x(index: Int): Float = xs[index]

    fun y(amount: Double): Float =
        height - ((amount - minY) / (maxY - minY)).toFloat() * height
}

private fun nearestIndex(points: List<GoldChartPoint>, x: Float, width: Float): Int? {
    if (points.isEmpty() || width <= 0f) return null
    val geometry = ChartGeometry(points, width, 1f)
    // The points right before and after a purchase or sale share their x: prefer the one after
    return points.indices.reversed().minByOrNull { abs(geometry.x(it) - x) }
}

// Not a composable: one that returns a value can't skip recomposition
internal fun profitColor(amount: Double?, neutral: Color): Color = when {
    amount == null -> neutral
    amount >= 0.0 -> Green
    else -> Red
}

internal fun signed(amount: Double, currency: String): String {
    val sign = if (amount >= 0.0) "+" else "-"
    return "$sign${abs(amount).format(currency)} $currency"
}

@Suppress("MagicNumber")
@Preview
@Composable
private fun Preview() {
    IvyWalletComponentPreview {
        val start = LocalDate.of(2026, 1, 1)
        GoldChart(
            modifier = Modifier.padding(24.dp),
            currency = "EGP",
            points = persistentListOf(
                previewPoint(start, 141_300.0, 136_000.0, purchased = 10.0, paid = 141_300.0),
                previewPoint(start.plusDays(30), 141_300.0, 142_500.0),
                previewPoint(start.plusDays(60), 300_000.0, 296_000.0, purchased = 10.0, paid = 300_000.0),
                previewPoint(start.plusDays(90), 300_000.0, 318_000.0, paid = 300_000.0),
                previewPoint(start.plusDays(120), 623_055.0, 640_000.0, purchased = 10.0, paid = 623_055.0),
                previewPoint(start.plusDays(150), 623_055.0, 668_000.0, paid = 623_055.0),
            )
        )
    }
}

@Suppress("LongParameterList")
internal fun previewPoint(
    date: LocalDate,
    invested: Double,
    value: Double,
    purchased: Double = 0.0,
    paid: Double = invested,
): GoldChartPoint = GoldChartPoint(
    time = date.atStartOfDay(ZoneId.systemDefault()).toInstant(),
    date = date,
    invested = invested,
    value = value,
    realized = 0.0,
    paidSoFar = paid,
    heldGrams = if (invested > 0.0) 1.0 else 0.0,
    purchasedGrams = purchased,
    purchasedAmount = if (purchased > 0.0) invested / 3 else 0.0,
    soldGrams = 0.0,
    givenGrams = 0.0,
    outAmount = 0.0,
)
