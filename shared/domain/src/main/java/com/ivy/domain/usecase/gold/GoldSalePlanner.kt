package com.ivy.domain.usecase.gold

import com.ivy.data.model.GoldPurchaseId
import java.time.Instant
import kotlin.math.roundToLong

/** A piece of gold you can sell: what's left of one purchase. */
data class GoldPiece(
    val purchase: GoldPurchaseId,
    val grams: Double,
    val boughtAt: Instant,
)

/** Grams to take out of one purchase. */
data class GoldSalePart(
    val purchase: GoldPurchaseId,
    val grams: Double,
)

sealed interface WholePiecesPlan {
    /** Whole pieces that add up to exactly the weight asked for. */
    data class Exact(val pieces: List<GoldPiece>) : WholePiecesPlan

    /**
     * No whole pieces add up to the weight asked for. [below] and [above] are the closest
     * weights you can sell, `null` when there's none on that side.
     */
    data class NoMatch(val below: Double?, val above: Double?) : WholePiecesPlan
}

/**
 * Decides which gold a sale takes, either:
 * - as whole pieces, like selling 15 g as a 10 g bar and a 5 g bar
 * - as any weight, taken from your oldest gold first
 */
object GoldSalePlanner {
    /** Weights are compared in milligrams so 0.1 + 0.2 still makes 0.3. */
    private const val UnitsPerGram = 1_000.0

    /**
     * Finds whole pieces that add up to exactly [grams], with as few pieces as possible.
     * When several sets have the fewest pieces, it sells the oldest gold.
     */
    fun wholePieces(pieces: List<GoldPiece>, grams: Double): WholePiecesPlan {
        val target = grams.units()
        val sorted = pieces.filter { it.grams > 0.0 }.sortedBy { it.boughtAt }
        val best = bestSubsets(sorted)

        best[target]?.let { indexes -> return WholePiecesPlan.Exact(indexes.map { sorted[it] }) }
        return WholePiecesPlan.NoMatch(
            below = best.keys.filter { it in 1 until target }.maxOrNull()?.grams(),
            above = best.keys.filter { it > target }.minOrNull()?.grams(),
        )
    }

    /** Takes [grams] from the oldest pieces first, splitting the last one if needed. */
    fun oldestFirst(pieces: List<GoldPiece>, grams: Double): List<GoldSalePart> {
        var left = grams.units()
        val parts = mutableListOf<GoldSalePart>()
        for (piece in pieces.filter { it.grams > 0.0 }.sortedBy { it.boughtAt }) {
            if (left <= 0) break
            val take = minOf(left, piece.grams.units())
            parts += GoldSalePart(piece.purchase, take.grams())
            left -= take
        }
        return if (left > 0) emptyList() else parts
    }

    /**
     * For every weight that whole pieces can add up to: the indexes of the pieces,
     * fewest pieces first, then the oldest ones (the earliest indexes).
     */
    private fun bestSubsets(sorted: List<GoldPiece>): Map<Long, List<Int>> {
        val best = mutableMapOf(0L to emptyList<Int>())
        sorted.forEachIndexed { index, piece ->
            val weight = piece.grams.units()
            // Iterate a snapshot so each piece is used at most once
            best.toList().forEach { (sum, indexes) ->
                val candidate = indexes + index
                val current = best[sum + weight]
                if (current == null || candidate.isBetterThan(current)) {
                    best[sum + weight] = candidate
                }
            }
        }
        best.remove(0L)
        return best
    }

    private fun List<Int>.isBetterThan(other: List<Int>): Boolean = when {
        size != other.size -> size < other.size
        else -> zip(other).firstOrNull { (a, b) -> a != b }?.let { (a, b) -> a < b } ?: false
    }

    private fun Double.units(): Long = (this * UnitsPerGram).roundToLong()
    private fun Long.grams(): Double = this / UnitsPerGram
}
