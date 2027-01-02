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

/**
 * Gold purity in karats, from 1 to 24 (24K is pure gold).
 */
@JvmInline
value class Karat private constructor(val value: Int) {
    /** The fraction of pure gold, e.g. 21K = 0.875 */
    val purity: Double get() = value / MAX.toDouble()

    companion object {
        const val MAX = 24
        val K24 = Karat(24)
        val K22 = Karat(22)
        val K21 = Karat(21)
        val K18 = Karat(18)

        fun from(value: Int): Karat? = value.takeIf { it in 1..MAX }?.let(::Karat)
        fun unsafe(value: Int): Karat = requireNotNull(from(value)) { "Invalid karat: $value" }
    }
}

enum class GoldItemKind {
    Bar,
    Jewelry,
    Coin,
    Custom,
}

/**
 * One physical gold purchase.
 *
 * [gramPrice] is the gold price per gram at purchase time (without workmanship) and
 * [workmanshipPerGram] is the extra craft fee per gram, so
 * `totalPaid = (gramPrice + workmanshipPerGram) * grams`.
 */
data class GoldPurchase(
    override val id: GoldPurchaseId,
    val account: AccountId,
    val kind: GoldItemKind,
    val label: NotBlankTrimmedString?,
    val grams: PositiveDouble,
    val karat: Karat,
    val gramPrice: Double,
    val workmanshipPerGram: Double,
    val totalPaid: PositiveDouble,
    val asset: AssetCode,
    val time: Instant,
    /** The transaction that recorded the money for this purchase. */
    val transaction: TransactionId?,
    val paidFromAccount: AccountId?,
) : Identifiable<GoldPurchaseId> {
    /** Grams of pure (24K) gold in this item. */
    val pureGrams: Double get() = grams.value * karat.purity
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
 * [pricePerGram] is per gram of the item's karat: what you got for it when [GoldSaleKind.Sold],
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
 * The price of one gram of 24K gold in [asset] on [date].
 */
data class GoldPriceSnapshot(
    val asset: AssetCode,
    val date: LocalDate,
    val pricePerGram24k: PositiveDouble,
)

enum class GoldPriceSource {
    /** International spot price, derived from the XAU exchange rate. */
    Spot,

    /** A price the user typed in (e.g. the local shop price). */
    Manual,
}

data class GoldPrice(
    val asset: AssetCode,
    val pricePerGram24k: PositiveDouble,
    val source: GoldPriceSource,
)
