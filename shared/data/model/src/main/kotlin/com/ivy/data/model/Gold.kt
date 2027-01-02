package com.ivy.data.model

import com.ivy.data.model.primitive.AssetCode
import com.ivy.data.model.primitive.NotBlankTrimmedString
import com.ivy.data.model.primitive.PositiveDouble
import com.ivy.data.model.sync.Identifiable
import com.ivy.data.model.sync.UniqueId
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

@JvmInline
value class GoldPurchaseId(override val value: UUID) : UniqueId

/** Gold purity is in karats: 24K is pure. */
private const val GoldKaratScale = 24

/** Silver purity is in parts per thousand: 1000 is pure. */
private const val SilverFinenessScale = 1000
private val GoldKarats = listOf(24, 22, 21, 18, 14)
private val SilverFinenesses = listOf(999, 958, 925, 900, 800)

// Zakat nisab: 85 g of pure gold, or 595 g of pure silver
private const val GoldNisabGrams = 85.0
private const val SilverNisabGrams = 595.0

/**
 * A precious metal that can be held in a metal account.
 *
 * Purity is counted in [purityScale] parts: karats for gold (24K is pure) and
 * fineness for silver (parts per thousand, 999 is fine silver).
 */
enum class Metal(
    /** The ISO 4217 code of the metal's troy ounce, used for its spot price. */
    val code: String,
    val purityScale: Int,
    /** The purities offered first when adding an item, the purest first. */
    val commonPurities: List<Int>,
    /** The weight of pure metal at which zakat becomes due. */
    val nisabGrams: Double,
) {
    Gold(
        code = "XAU",
        purityScale = GoldKaratScale,
        commonPurities = GoldKarats,
        nisabGrams = GoldNisabGrams,
    ),
    Silver(
        code = "XAG",
        purityScale = SilverFinenessScale,
        commonPurities = SilverFinenesses,
        nisabGrams = SilverNisabGrams,
    ),
    ;

    val assetCode: AssetCode get() = AssetCode.unsafe(code)

    /** The purity prices are quoted in: 24K for gold, 999 for silver. */
    val referencePurity: Int get() = commonPurities.first()

    /** How a purity is written, e.g. "21K" for gold and "925" for silver. */
    fun purityLabel(value: Int): String = if (this == Gold) "${value}K" else "$value"

    companion object {
        fun fromCode(code: String?): Metal = entries.firstOrNull { it.code == code } ?: Gold
    }
}

/**
 * The purity of a metal item: [value] parts out of [Metal.purityScale].
 */
data class Purity private constructor(val metal: Metal, val value: Int) {
    /** The fraction of pure metal, e.g. 21K = 0.875 and 925 silver = 0.925 */
    val fraction: Double get() = value / metal.purityScale.toDouble()

    val label: String get() = metal.purityLabel(value)

    companion object {
        fun from(metal: Metal, value: Int): Purity? =
            value.takeIf { it in 1..metal.purityScale }?.let { Purity(metal, it) }

        fun unsafe(metal: Metal, value: Int): Purity =
            requireNotNull(from(metal, value)) { "Invalid ${metal.name} purity: $value" }

        fun gold(karat: Int): Purity = unsafe(Metal.Gold, karat)
    }
}

enum class GoldItemKind {
    Bar,
    Jewelry,
    Coin,
    Custom,
}

/**
 * One physical metal purchase (gold or silver, see [purity]).
 *
 * [gramPrice] is the metal price per gram of the item at purchase time (without workmanship) and
 * [workmanshipPerGram] is the extra craft fee per gram, so
 * `totalPaid = (gramPrice + workmanshipPerGram) * grams`.
 */
data class GoldPurchase(
    override val id: GoldPurchaseId,
    val account: AccountId,
    val kind: GoldItemKind,
    val label: NotBlankTrimmedString?,
    val grams: PositiveDouble,
    val purity: Purity,
    val gramPrice: Double,
    val workmanshipPerGram: Double,
    val totalPaid: PositiveDouble,
    val asset: AssetCode,
    val time: Instant,
    /** The transaction that recorded the money for this purchase. */
    val transaction: TransactionId?,
    val paidFromAccount: AccountId?,
) : Identifiable<GoldPurchaseId> {
    val metal: Metal get() = purity.metal

    /** Grams of pure metal in this item. */
    val pureGrams: Double get() = grams.value * purity.fraction
}

@JvmInline
value class GoldSaleId(override val value: UUID) : UniqueId

enum class GoldSaleKind {
    Sold,
    GaveAway,
}

/**
 * Gold that left your holdings, sold for money or given away. It comes out of one
 * [purchase] (the physical item), all of it or part of it.
 *
 * [pricePerGram] is per gram of the item's purity: what you got for it when [GoldSaleKind.Sold],
 * or what it was worth that day when [GoldSaleKind.GaveAway].
 */
data class GoldSale(
    override val id: GoldSaleId,
    val account: AccountId,
    val purchase: GoldPurchaseId,
    val kind: GoldSaleKind,
    val grams: PositiveDouble,
    val pricePerGram: Double,
    val asset: AssetCode,
    val time: Instant,
    val note: NotBlankTrimmedString?,
    /** The transaction that took the gold out of the gold account. */
    val transaction: TransactionId?,
    /** Where the money from a sale went, if anywhere. */
    val depositAccount: AccountId?,
) : Identifiable<GoldSaleId> {
    /** Money received for a sale, or the value of a gift. */
    val total: Double get() = grams.value * pricePerGram
}

/**
 * The price of one gram of pure [metal] in [asset] on [date].
 */
data class GoldPriceSnapshot(
    val metal: Metal,
    val asset: AssetCode,
    val date: LocalDate,
    val pricePerPureGram: PositiveDouble,
)

enum class GoldPriceSource {
    /** International spot price, derived from the metal's (XAU, XAG) exchange rate. */
    Spot,

    /** A price the user typed in (e.g. the local shop price). */
    Manual,
}

/** The price of one gram of pure [metal] in [asset]. */
data class GoldPrice(
    val metal: Metal,
    val asset: AssetCode,
    val pricePerPureGram: PositiveDouble,
    val source: GoldPriceSource,
)
