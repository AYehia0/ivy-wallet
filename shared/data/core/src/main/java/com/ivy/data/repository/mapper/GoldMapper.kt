package com.ivy.data.repository.mapper

import arrow.core.Either
import arrow.core.raise.either
import arrow.core.raise.ensure
import arrow.core.raise.ensureNotNull
import com.ivy.data.db.entity.GoldPriceEntity
import com.ivy.data.db.entity.GoldPurchaseEntity
import com.ivy.data.db.entity.GoldSaleEntity
import com.ivy.data.model.AccountId
import com.ivy.data.model.GoldItemKind
import com.ivy.data.model.GoldPriceSnapshot
import com.ivy.data.model.GoldPurchase
import com.ivy.data.model.GoldPurchaseId
import com.ivy.data.model.GoldSale
import com.ivy.data.model.GoldSaleId
import com.ivy.data.model.GoldSaleKind
import com.ivy.data.model.Metal
import com.ivy.data.model.Purity
import com.ivy.data.model.TransactionId
import com.ivy.data.model.primitive.AssetCode
import com.ivy.data.model.primitive.NotBlankTrimmedString
import com.ivy.data.model.primitive.PositiveDouble
import java.time.LocalDate
import javax.inject.Inject

class GoldMapper @Inject constructor() {
    fun GoldPurchaseEntity.toDomain(): Either<String, GoldPurchase> = either {
        ensure(gramPrice >= 0.0) { "Gold gram price can't be negative" }
        ensure(workmanshipPerGram >= 0.0) { "Workmanship can't be negative" }

        GoldPurchase(
            id = GoldPurchaseId(id),
            account = AccountId(accountId),
            kind = GoldItemKind.entries.firstOrNull { it.name == kind } ?: GoldItemKind.Custom,
            label = label?.let(NotBlankTrimmedString::from)?.getOrNull(),
            grams = PositiveDouble.from(grams).bind(),
            purity = ensureNotNull(Purity.from(Metal.fromCode(metal), karat)) { "Invalid purity: $karat" },
            gramPrice = gramPrice,
            workmanshipPerGram = workmanshipPerGram,
            totalPaid = PositiveDouble.from(totalPaid).bind(),
            asset = AssetCode.from(currency).bind(),
            time = dateTime,
            transaction = transactionId?.let(::TransactionId),
            paidFromAccount = paidFromAccountId?.let(::AccountId),
        )
    }

    fun GoldPurchase.toEntity(): GoldPurchaseEntity = GoldPurchaseEntity(
        id = id.value,
        accountId = account.value,
        kind = kind.name,
        label = label?.value,
        grams = grams.value,
        karat = purity.value,
        gramPrice = gramPrice,
        workmanshipPerGram = workmanshipPerGram,
        totalPaid = totalPaid.value,
        currency = asset.code,
        dateTime = time,
        transactionId = transaction?.value,
        paidFromAccountId = paidFromAccount?.value,
        metal = purity.metal.code,
    )

    fun GoldSaleEntity.toDomain(): Either<String, GoldSale> = either {
        ensure(pricePerGram >= 0.0) { "Gold sale price can't be negative" }

        GoldSale(
            id = GoldSaleId(id),
            account = AccountId(accountId),
            purchase = GoldPurchaseId(purchaseId),
            kind = GoldSaleKind.entries.firstOrNull { it.name == kind } ?: GoldSaleKind.Sold,
            grams = PositiveDouble.from(grams).bind(),
            pricePerGram = pricePerGram,
            asset = AssetCode.from(currency).bind(),
            time = dateTime,
            note = note?.let(NotBlankTrimmedString::from)?.getOrNull(),
            transaction = transactionId?.let(::TransactionId),
            depositAccount = depositAccountId?.let(::AccountId),
        )
    }

    fun GoldSale.toEntity(): GoldSaleEntity = GoldSaleEntity(
        id = id.value,
        accountId = account.value,
        purchaseId = purchase.value,
        kind = kind.name,
        grams = grams.value,
        pricePerGram = pricePerGram,
        currency = asset.code,
        dateTime = time,
        note = note?.value,
        transactionId = transaction?.value,
        depositAccountId = depositAccount?.value,
    )

    fun GoldPriceEntity.toDomain(): Either<String, GoldPriceSnapshot> = either {
        GoldPriceSnapshot(
            metal = Metal.fromCode(metal),
            asset = AssetCode.from(currency).bind(),
            date = LocalDate.ofEpochDay(epochDay),
            pricePerPureGram = PositiveDouble.from(pricePerGram24k).bind(),
        )
    }

    fun GoldPriceSnapshot.toEntity(): GoldPriceEntity = GoldPriceEntity(
        metal = metal.code,
        currency = asset.code,
        epochDay = date.toEpochDay(),
        pricePerGram24k = pricePerPureGram.value,
    )
}
