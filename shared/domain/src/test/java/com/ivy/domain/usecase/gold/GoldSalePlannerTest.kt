package com.ivy.domain.usecase.gold

import com.ivy.data.model.GoldPurchaseId
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import org.junit.Test
import java.time.Instant
import java.util.UUID

class GoldSalePlannerTest {
    private var day = 0L

    // Each piece is a day newer than the one before
    private fun piece(grams: Double) = GoldPiece(
        purchase = GoldPurchaseId(UUID.randomUUID()),
        grams = grams,
        boughtAt = Instant.parse("2026-01-01T00:00:00Z").plusSeconds(86_400 * day++),
    )

    // 10 + 10 + 5 + 5 + 20 + 20 + 20, oldest first
    private val pieces = listOf(10.0, 10.0, 5.0, 5.0, 20.0, 20.0, 20.0).map(::piece)

    @Test
    fun `sells whole pieces that add up exactly, as few as possible`() {
        val plan = GoldSalePlanner.wholePieces(pieces, 20.0).shouldBeInstanceOf<WholePiecesPlan.Exact>()

        // One 20g bar beats 10 + 10 or 10 + 5 + 5
        plan.pieces shouldBe listOf(pieces[4])
    }

    @Test
    fun `among the fewest pieces it sells the oldest`() {
        val plan = GoldSalePlanner.wholePieces(pieces, 15.0).shouldBeInstanceOf<WholePiecesPlan.Exact>()

        plan.pieces shouldBe listOf(pieces[0], pieces[2])
    }

    @Test
    fun `never sells a piece twice`() {
        // 90g is every piece once, 95g would need one of them twice
        val plan = GoldSalePlanner.wholePieces(pieces, 90.0).shouldBeInstanceOf<WholePiecesPlan.Exact>()
        plan.pieces shouldBe pieces

        GoldSalePlanner.wholePieces(pieces, 95.0) shouldBe WholePiecesPlan.NoMatch(below = 90.0, above = null)
    }

    @Test
    fun `without an exact match it offers the closest weights`() {
        GoldSalePlanner.wholePieces(pieces, 7.0) shouldBe WholePiecesPlan.NoMatch(below = 5.0, above = 10.0)
        GoldSalePlanner.wholePieces(pieces, 3.0) shouldBe WholePiecesPlan.NoMatch(below = null, above = 5.0)
    }

    @Test
    fun `any weight is taken from the oldest gold first`() {
        val parts = GoldSalePlanner.oldestFirst(pieces, 23.5)

        parts shouldBe listOf(
            GoldSalePart(pieces[0].purchase, 10.0),
            GoldSalePart(pieces[1].purchase, 10.0),
            GoldSalePart(pieces[2].purchase, 3.5),
        )
        GoldSalePlanner.oldestFirst(pieces, 91.0).shouldBeEmpty()
    }
}
