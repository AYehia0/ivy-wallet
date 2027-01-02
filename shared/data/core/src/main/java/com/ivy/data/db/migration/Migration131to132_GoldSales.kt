package com.ivy.data.db.migration

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Suppress("MagicNumber", "ClassNaming", "MaxLineLength", "MaximumLineLength")
class Migration131to132_GoldSales : Migration(131, 132) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `gold_sales` (`id` TEXT NOT NULL, `accountId` TEXT NOT NULL, `purchaseId` TEXT NOT NULL, `kind` TEXT NOT NULL, `grams` REAL NOT NULL, `pricePerGram` REAL NOT NULL, `currency` TEXT NOT NULL, `dateTime` INTEGER NOT NULL, `note` TEXT, `transactionId` TEXT, `depositAccountId` TEXT, PRIMARY KEY(`id`))"
        )
    }
}
