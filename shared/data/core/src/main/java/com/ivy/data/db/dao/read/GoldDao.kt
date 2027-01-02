package com.ivy.data.db.dao.read

import androidx.room.Dao
import androidx.room.Query
import com.ivy.data.db.entity.GoldPriceEntity
import com.ivy.data.db.entity.GoldPriceOverrideEntity
import com.ivy.data.db.entity.GoldPurchaseEntity
import com.ivy.data.db.entity.GoldSaleEntity
import kotlinx.coroutines.flow.Flow
import java.util.UUID

@Dao
interface GoldDao {
    @Query("SELECT * FROM gold_purchases ORDER BY dateTime ASC")
    suspend fun findAllPurchases(): List<GoldPurchaseEntity>

    @Query("SELECT * FROM gold_purchases WHERE accountId = :accountId ORDER BY dateTime ASC")
    suspend fun findPurchasesByAccountId(accountId: UUID): List<GoldPurchaseEntity>

    @Query("SELECT * FROM gold_purchases WHERE accountId = :accountId ORDER BY dateTime ASC")
    fun observePurchasesByAccountId(accountId: UUID): Flow<List<GoldPurchaseEntity>>

    @Query("SELECT * FROM gold_purchases WHERE id = :id")
    suspend fun findPurchaseById(id: UUID): GoldPurchaseEntity?

    @Query("SELECT * FROM gold_sales ORDER BY dateTime ASC")
    suspend fun findAllSales(): List<GoldSaleEntity>

    @Query("SELECT * FROM gold_sales WHERE accountId = :accountId ORDER BY dateTime ASC")
    suspend fun findSalesByAccountId(accountId: UUID): List<GoldSaleEntity>

    @Query("SELECT * FROM gold_sales WHERE accountId = :accountId ORDER BY dateTime ASC")
    fun observeSalesByAccountId(accountId: UUID): Flow<List<GoldSaleEntity>>

    @Query("SELECT * FROM gold_sales WHERE purchaseId = :purchaseId ORDER BY dateTime ASC")
    suspend fun findSalesByPurchaseId(purchaseId: UUID): List<GoldSaleEntity>

    @Query("SELECT * FROM gold_sales WHERE transactionId = :transactionId ORDER BY dateTime ASC")
    suspend fun findSalesByTransactionId(transactionId: UUID): List<GoldSaleEntity>

    @Query("SELECT * FROM gold_sales WHERE id = :id")
    suspend fun findSaleById(id: UUID): GoldSaleEntity?

    @Query("SELECT * FROM gold_prices")
    suspend fun findAllPrices(): List<GoldPriceEntity>

    @Query("SELECT * FROM gold_prices WHERE metal = :metal AND currency = :currency ORDER BY epochDay ASC")
    suspend fun findPrices(metal: String, currency: String): List<GoldPriceEntity>

    @Query("SELECT * FROM gold_price_overrides")
    suspend fun findAllOverrides(): List<GoldPriceOverrideEntity>

    @Query("SELECT * FROM gold_price_overrides WHERE metal = :metal AND currency = :currency")
    suspend fun findOverride(metal: String, currency: String): GoldPriceOverrideEntity?
}
