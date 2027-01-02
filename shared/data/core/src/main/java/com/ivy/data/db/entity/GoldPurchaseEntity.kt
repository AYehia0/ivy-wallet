package com.ivy.data.db.entity

import androidx.annotation.Keep
import androidx.room.ColumnInfo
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
    /** Purity in the metal's units: karats for gold, fineness (out of 1000) for silver. */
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
    /** The metal's code: XAU for gold, XAG for silver. Backups from before silver are gold. */
    @SerialName("metal")
    @ColumnInfo(defaultValue = MetalGoldCode)
    val metal: String = MetalGoldCode,
)

/** The metal code that rows from before silver support default to. */
const val MetalGoldCode = "XAU"
