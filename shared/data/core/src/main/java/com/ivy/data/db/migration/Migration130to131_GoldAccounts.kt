package com.ivy.data.db.migration

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Suppress("MagicNumber", "ClassNaming", "MaxLineLength", "MaximumLineLength")
class Migration130to131_GoldAccounts : Migration(130, 131) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE accounts ADD COLUMN type TEXT")

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `gold_purchases` (`id` TEXT NOT NULL, `accountId` TEXT NOT NULL, `kind` TEXT NOT NULL, `label` TEXT, `grams` REAL NOT NULL, `karat` INTEGER NOT NULL, `gramPrice` REAL NOT NULL, `workmanshipPerGram` REAL NOT NULL, `totalPaid` REAL NOT NULL, `currency` TEXT NOT NULL, `dateTime` INTEGER NOT NULL, `transactionId` TEXT, `paidFromAccountId` TEXT, PRIMARY KEY(`id`))"
        )

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `gold_prices` (`currency` TEXT NOT NULL, `epochDay` INTEGER NOT NULL, `pricePerGram24k` REAL NOT NULL, PRIMARY KEY(`currency`, `epochDay`))"
        )

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `gold_price_overrides` (`currency` TEXT NOT NULL, `pricePerGram24k` REAL NOT NULL, PRIMARY KEY(`currency`))"
        )
    }
}
