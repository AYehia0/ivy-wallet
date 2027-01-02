package com.ivy.data.db.entity

import androidx.annotation.Keep
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.ivy.base.kotlinxserilzation.KSerializerInstant
import com.ivy.base.kotlinxserilzation.KSerializerUUID
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.Instant
import java.util.UUID

@Suppress("DataClassDefaultValues")
@Keep
@Serializable
@Entity(tableName = "gold_sales")
data class GoldSaleEntity(
    @PrimaryKey
    @SerialName("id")
    @Serializable(with = KSerializerUUID::class)
    val id: UUID,
    @SerialName("accountId")
    @Serializable(with = KSerializerUUID::class)
    val accountId: UUID,
    @SerialName("purchaseId")
    @Serializable(with = KSerializerUUID::class)
    val purchaseId: UUID,
    @SerialName("kind")
    val kind: String,
    @SerialName("grams")
    val grams: Double,
    @SerialName("pricePerGram")
    val pricePerGram: Double,
    @SerialName("currency")
    val currency: String,
    @SerialName("dateTime")
    @Serializable(with = KSerializerInstant::class)
    val dateTime: Instant,
    @SerialName("note")
    val note: String? = null,
    @SerialName("transactionId")
    @Serializable(with = KSerializerUUID::class)
    val transactionId: UUID? = null,
    @SerialName("depositAccountId")
    @Serializable(with = KSerializerUUID::class)
    val depositAccountId: UUID? = null,
)
