package com.ivy.data.db.dao.write

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.ivy.data.db.entity.GoldPriceEntity
import com.ivy.data.db.entity.GoldPriceOverrideEntity
import com.ivy.data.db.entity.GoldPurchaseEntity
import com.ivy.data.db.entity.GoldSaleEntity
import java.util.UUID

@Dao
interface WriteGoldDao {
    @Upsert
    suspend fun savePurchase(value: GoldPurchaseEntity)

    @Upsert
    suspend fun savePurchases(values: List<GoldPurchaseEntity>)

    @Query("DELETE FROM gold_purchases WHERE id = :id")
    suspend fun deletePurchaseById(id: UUID)

    @Query("DELETE FROM gold_purchases WHERE accountId = :accountId")
    suspend fun deletePurchasesByAccountId(accountId: UUID)

    @Upsert
    suspend fun saveSale(value: GoldSaleEntity)

    @Upsert
    suspend fun saveSales(values: List<GoldSaleEntity>)

    @Query("DELETE FROM gold_sales WHERE id = :id")
    suspend fun deleteSaleById(id: UUID)

    @Query("DELETE FROM gold_sales WHERE purchaseId = :purchaseId")
    suspend fun deleteSalesByPurchaseId(purchaseId: UUID)

    @Query("DELETE FROM gold_sales WHERE accountId = :accountId")
    suspend fun deleteSalesByAccountId(accountId: UUID)

    @Query("DELETE FROM gold_sales")
    suspend fun deleteAllSales()

    @Upsert
    suspend fun savePrice(value: GoldPriceEntity)

    @Upsert
    suspend fun savePrices(values: List<GoldPriceEntity>)

    @Upsert
    suspend fun saveOverride(value: GoldPriceOverrideEntity)

    @Upsert
    suspend fun saveOverrides(values: List<GoldPriceOverrideEntity>)

    @Query("DELETE FROM gold_price_overrides WHERE metal = :metal AND currency = :currency")
    suspend fun deleteOverride(metal: String, currency: String)

    @Query("DELETE FROM gold_purchases")
    suspend fun deleteAllPurchases()

    @Query("DELETE FROM gold_prices")
    suspend fun deleteAllPrices()

    @Query("DELETE FROM gold_price_overrides")
    suspend fun deleteAllOverrides()
}
