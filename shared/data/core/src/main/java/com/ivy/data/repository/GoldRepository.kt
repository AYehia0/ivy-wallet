package com.ivy.data.repository

import com.ivy.base.threading.DispatchersProvider
import com.ivy.data.db.dao.read.GoldDao
import com.ivy.data.db.dao.write.WriteGoldDao
import com.ivy.data.db.entity.GoldPriceOverrideEntity
import com.ivy.data.model.AccountId
import com.ivy.data.model.GoldPriceSnapshot
import com.ivy.data.model.GoldPurchase
import com.ivy.data.model.GoldPurchaseId
import com.ivy.data.model.GoldSale
import com.ivy.data.model.GoldSaleId
import com.ivy.data.model.Metal
import com.ivy.data.model.TransactionId
import com.ivy.data.model.primitive.AssetCode
import com.ivy.data.model.primitive.PositiveDouble
import com.ivy.data.repository.mapper.GoldMapper
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject

class GoldRepository @Inject constructor(
    private val mapper: GoldMapper,
    private val goldDao: GoldDao,
    private val writeGoldDao: WriteGoldDao,
    private val dispatchers: DispatchersProvider,
) {
    // region Purchases
    fun observePurchases(accountId: AccountId): Flow<List<GoldPurchase>> =
        goldDao.observePurchasesByAccountId(accountId.value)
            .map { entities -> entities.mapNotNull { with(mapper) { it.toDomain() }.getOrNull() } }
            .flowOn(dispatchers.io)

    suspend fun findPurchases(accountId: AccountId): List<GoldPurchase> =
        withContext(dispatchers.io) {
            goldDao.findPurchasesByAccountId(accountId.value)
                .mapNotNull { with(mapper) { it.toDomain() }.getOrNull() }
        }

    suspend fun findPurchaseById(id: GoldPurchaseId): GoldPurchase? =
        withContext(dispatchers.io) {
            goldDao.findPurchaseById(id.value)?.let { with(mapper) { it.toDomain() }.getOrNull() }
        }

    suspend fun savePurchase(value: GoldPurchase) {
        withContext(dispatchers.io) {
            writeGoldDao.savePurchase(with(mapper) { value.toEntity() })
        }
    }

    suspend fun deletePurchase(id: GoldPurchaseId) {
        withContext(dispatchers.io) {
            writeGoldDao.deletePurchaseById(id.value)
        }
    }

    /** Deletes all purchases and sales of a gold account, e.g. when the account is deleted. */
    suspend fun deleteAllForAccount(accountId: AccountId) {
        withContext(dispatchers.io) {
            writeGoldDao.deleteSalesByAccountId(accountId.value)
            writeGoldDao.deletePurchasesByAccountId(accountId.value)
        }
    }
    // endregion

    // region Sales
    fun observeSales(accountId: AccountId): Flow<List<GoldSale>> =
        goldDao.observeSalesByAccountId(accountId.value)
            .map { entities -> entities.mapNotNull { with(mapper) { it.toDomain() }.getOrNull() } }
            .flowOn(dispatchers.io)

    suspend fun findSales(accountId: AccountId): List<GoldSale> =
        withContext(dispatchers.io) {
            goldDao.findSalesByAccountId(accountId.value)
                .mapNotNull { with(mapper) { it.toDomain() }.getOrNull() }
        }

    suspend fun findSalesByPurchase(purchaseId: GoldPurchaseId): List<GoldSale> =
        withContext(dispatchers.io) {
            goldDao.findSalesByPurchaseId(purchaseId.value)
                .mapNotNull { with(mapper) { it.toDomain() }.getOrNull() }
        }

    /** Everything sold together in one go, recorded by one transaction. */
    suspend fun findSalesByTransaction(transactionId: TransactionId): List<GoldSale> =
        withContext(dispatchers.io) {
            goldDao.findSalesByTransactionId(transactionId.value)
                .mapNotNull { with(mapper) { it.toDomain() }.getOrNull() }
        }

    suspend fun findSaleById(id: GoldSaleId): GoldSale? =
        withContext(dispatchers.io) {
            goldDao.findSaleById(id.value)?.let { with(mapper) { it.toDomain() }.getOrNull() }
        }

    suspend fun saveSale(value: GoldSale) {
        withContext(dispatchers.io) {
            writeGoldDao.saveSale(with(mapper) { value.toEntity() })
        }
    }

    suspend fun deleteSale(id: GoldSaleId) {
        withContext(dispatchers.io) {
            writeGoldDao.deleteSaleById(id.value)
        }
    }
    // endregion

    // region Prices
    suspend fun findPriceHistory(metal: Metal, asset: AssetCode): List<GoldPriceSnapshot> =
        withContext(dispatchers.io) {
            goldDao.findPrices(metal.code, asset.code)
                .mapNotNull { with(mapper) { it.toDomain() }.getOrNull() }
        }

    suspend fun savePriceSnapshot(value: GoldPriceSnapshot) {
        withContext(dispatchers.io) {
            writeGoldDao.savePrice(with(mapper) { value.toEntity() })
        }
    }

    suspend fun findPriceOverride(metal: Metal, asset: AssetCode): PositiveDouble? =
        withContext(dispatchers.io) {
            goldDao.findOverride(metal.code, asset.code)?.pricePerGram24k
                ?.let(PositiveDouble::from)?.getOrNull()
        }

    suspend fun savePriceOverride(metal: Metal, asset: AssetCode, pricePerPureGram: PositiveDouble) {
        withContext(dispatchers.io) {
            writeGoldDao.saveOverride(
                GoldPriceOverrideEntity(
                    metal = metal.code,
                    currency = asset.code,
                    pricePerGram24k = pricePerPureGram.value,
                )
            )
        }
    }

    suspend fun deletePriceOverride(metal: Metal, asset: AssetCode) {
        withContext(dispatchers.io) {
            writeGoldDao.deleteOverride(metal.code, asset.code)
        }
    }
    // endregion

    suspend fun deleteAll() {
        withContext(dispatchers.io) {
            writeGoldDao.deleteAllSales()
            writeGoldDao.deleteAllPurchases()
            writeGoldDao.deleteAllPrices()
            writeGoldDao.deleteAllOverrides()
        }
    }
}
