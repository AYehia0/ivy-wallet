package com.ivy.data.db.entity

import androidx.annotation.Keep
import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Daily history of the 24K gold price per gram, used to draw the gold chart.
 * [epochDay] is [java.time.LocalDate.toEpochDay].
 */
@Keep
@Serializable
@Entity(tableName = "gold_prices", primaryKeys = ["currency", "epochDay"])
data class GoldPriceEntity(
    @SerialName("currency")
    val currency: String,
    @SerialName("epochDay")
    val epochDay: Long,
    @SerialName("pricePerGram24k")
    val pricePerGram24k: Double,
)

/**
 * A gold price the user typed in for a currency (e.g. the local shop price).
 * While it exists, it's used instead of the spot price.
 */
@Keep
@Serializable
@Entity(tableName = "gold_price_overrides")
data class GoldPriceOverrideEntity(
    @PrimaryKey
    @SerialName("currency")
    val currency: String,
    @SerialName("pricePerGram24k")
    val pricePerGram24k: Double,
)
