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
@Entity(tableName = "gold_purchases")
data class GoldPurchaseEntity(
    @PrimaryKey
    @SerialName("id")
    @Serializable(with = KSerializerUUID::class)
    val id: UUID,
    @SerialName("accountId")
    @Serializable(with = KSerializerUUID::class)
    val accountId: UUID,
    @SerialName("kind")
    val kind: String,
    @SerialName("label")
    val label: String? = null,
    @SerialName("grams")
    val grams: Double,
    @SerialName("karat")
    val karat: Int,
    @SerialName("gramPrice")
    val gramPrice: Double,
    @SerialName("workmanshipPerGram")
    val workmanshipPerGram: Double,
    @SerialName("totalPaid")
    val totalPaid: Double,
    @SerialName("currency")
    val currency: String,
    @SerialName("dateTime")
    @Serializable(with = KSerializerInstant::class)
    val dateTime: Instant,
    @SerialName("transactionId")
    @Serializable(with = KSerializerUUID::class)
    val transactionId: UUID? = null,
    @SerialName("paidFromAccountId")
    @Serializable(with = KSerializerUUID::class)
    val paidFromAccountId: UUID? = null,
)
