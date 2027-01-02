package com.ivy.data.db.dao.fake

import com.ivy.data.db.dao.read.GoldDao
import com.ivy.data.db.dao.write.WriteGoldDao
import com.ivy.data.db.entity.GoldPriceEntity
import com.ivy.data.db.entity.GoldPriceOverrideEntity
import com.ivy.data.db.entity.GoldPurchaseEntity
import com.ivy.data.db.entity.GoldSaleEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import org.jetbrains.annotations.VisibleForTesting
import java.util.UUID

@VisibleForTesting
class FakeGoldDao : GoldDao, WriteGoldDao {
    private val purchases = MutableStateFlow<Map<UUID, GoldPurchaseEntity>>(emptyMap())
    private val sales = MutableStateFlow<Map<UUID, GoldSaleEntity>>(emptyMap())
    private val prices = mutableMapOf<Triple<String, String, Long>, GoldPriceEntity>()
    private val overrides = mutableMapOf<Pair<String, String>, GoldPriceOverrideEntity>()

    override suspend fun findAllPurchases(): List<GoldPurchaseEntity> =
        purchases.value.values.sortedBy { it.dateTime }

    override suspend fun findPurchasesByAccountId(accountId: UUID): List<GoldPurchaseEntity> =
        findAllPurchases().filter { it.accountId == accountId }

    override fun observePurchasesByAccountId(accountId: UUID): Flow<List<GoldPurchaseEntity>> =
        purchases.map { all ->
            all.values.filter { it.accountId == accountId }.sortedBy { it.dateTime }
        }

    override suspend fun findPurchaseById(id: UUID): GoldPurchaseEntity? = purchases.value[id]

    override suspend fun findAllSales(): List<GoldSaleEntity> = sales.value.values.sortedBy { it.dateTime }

    override suspend fun findSalesByAccountId(accountId: UUID): List<GoldSaleEntity> =
        findAllSales().filter { it.accountId == accountId }

    override fun observeSalesByAccountId(accountId: UUID): Flow<List<GoldSaleEntity>> =
        sales.map { all -> all.values.filter { it.accountId == accountId }.sortedBy { it.dateTime } }

    override suspend fun findSalesByPurchaseId(purchaseId: UUID): List<GoldSaleEntity> =
        findAllSales().filter { it.purchaseId == purchaseId }

    override suspend fun findSalesByTransactionId(transactionId: UUID): List<GoldSaleEntity> =
        findAllSales().filter { it.transactionId == transactionId }

    override suspend fun findSaleById(id: UUID): GoldSaleEntity? = sales.value[id]

    override suspend fun saveSale(value: GoldSaleEntity) {
        sales.value = sales.value + (value.id to value)
    }

    override suspend fun saveSales(values: List<GoldSaleEntity>) {
        sales.value = sales.value + values.associateBy { it.id }
    }

    override suspend fun deleteSaleById(id: UUID) {
        sales.value = sales.value - id
    }

    override suspend fun deleteSalesByPurchaseId(purchaseId: UUID) {
        sales.value = sales.value.filterValues { it.purchaseId != purchaseId }
    }

    override suspend fun deleteSalesByAccountId(accountId: UUID) {
        sales.value = sales.value.filterValues { it.accountId != accountId }
    }

    override suspend fun deleteAllSales() {
        sales.value = emptyMap()
    }

    override suspend fun findAllPrices(): List<GoldPriceEntity> = prices.values.toList()

    override suspend fun findPrices(metal: String, currency: String): List<GoldPriceEntity> =
        prices.values.filter { it.metal == metal && it.currency == currency }.sortedBy { it.epochDay }

    override suspend fun findAllOverrides(): List<GoldPriceOverrideEntity> = overrides.values.toList()

    override suspend fun findOverride(metal: String, currency: String): GoldPriceOverrideEntity? =
        overrides[metal to currency]

    override suspend fun savePurchase(value: GoldPurchaseEntity) {
        purchases.value = purchases.value + (value.id to value)
    }

    override suspend fun savePurchases(values: List<GoldPurchaseEntity>) {
        purchases.value = purchases.value + values.associateBy { it.id }
    }

    override suspend fun deletePurchaseById(id: UUID) {
        purchases.value = purchases.value - id
    }

    override suspend fun deletePurchasesByAccountId(accountId: UUID) {
        purchases.value = purchases.value.filterValues { it.accountId != accountId }
    }

    override suspend fun savePrice(value: GoldPriceEntity) {
        prices[Triple(value.metal, value.currency, value.epochDay)] = value
    }

    override suspend fun savePrices(values: List<GoldPriceEntity>) {
        values.forEach { savePrice(it) }
    }

    override suspend fun saveOverride(value: GoldPriceOverrideEntity) {
        overrides[value.metal to value.currency] = value
    }

    override suspend fun saveOverrides(values: List<GoldPriceOverrideEntity>) {
        values.forEach { saveOverride(it) }
    }

    override suspend fun deleteOverride(metal: String, currency: String) {
        overrides.remove(metal to currency)
    }

    override suspend fun deleteAllPurchases() {
        purchases.value = emptyMap()
    }

    override suspend fun deleteAllPrices() {
        prices.clear()
    }

    override suspend fun deleteAllOverrides() {
        overrides.clear()
    }
}
