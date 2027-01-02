package com.ivy.data.db.entity

import androidx.annotation.Keep
import androidx.room.ColumnInfo
import androidx.room.Entity
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Daily history of the price per gram of pure [metal], used to draw the metal chart.
 * [epochDay] is [java.time.LocalDate.toEpochDay]. The price column keeps its old name.
 */
// Old rows and backups have no metal: they are gold
@Suppress("DataClassDefaultValues")
@Keep
@Serializable
@Entity(tableName = "gold_prices", primaryKeys = ["metal", "currency", "epochDay"])
data class GoldPriceEntity(
    @SerialName("metal")
    @ColumnInfo(defaultValue = MetalGoldCode)
    val metal: String = MetalGoldCode,
    @SerialName("currency")
    val currency: String,
    @SerialName("epochDay")
    val epochDay: Long,
    @SerialName("pricePerGram24k")
    val pricePerGram24k: Double,
)

/**
 * A price per gram of pure [metal] the user typed in for a currency (e.g. the local shop
 * price). While it exists, it's used instead of the spot price.
 */
@Suppress("DataClassDefaultValues")
@Keep
@Serializable
@Entity(tableName = "gold_price_overrides", primaryKeys = ["metal", "currency"])
data class GoldPriceOverrideEntity(
    @SerialName("metal")
    @ColumnInfo(defaultValue = MetalGoldCode)
    val metal: String = MetalGoldCode,
    @SerialName("currency")
    val currency: String,
    @SerialName("pricePerGram24k")
    val pricePerGram24k: Double,
)
