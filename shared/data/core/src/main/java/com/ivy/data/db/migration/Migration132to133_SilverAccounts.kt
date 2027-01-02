package com.ivy.data.db.migration

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Adds silver next to gold: purchases and prices record their metal, and every
 * existing row is gold (XAU). The price tables get the metal in their primary key,
 * so they're recreated.
 */
@Suppress("MagicNumber", "ClassNaming", "MaxLineLength", "MaximumLineLength")
class Migration132to133_SilverAccounts : Migration(132, 133) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `gold_purchases` ADD COLUMN `metal` TEXT NOT NULL DEFAULT 'XAU'")

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `gold_prices_new` (`metal` TEXT NOT NULL DEFAULT 'XAU', `currency` TEXT NOT NULL, `epochDay` INTEGER NOT NULL, `pricePerGram24k` REAL NOT NULL, PRIMARY KEY(`metal`, `currency`, `epochDay`))"
        )
        db.execSQL(
            "INSERT INTO `gold_prices_new` (`metal`, `currency`, `epochDay`, `pricePerGram24k`) SELECT 'XAU', `currency`, `epochDay`, `pricePerGram24k` FROM `gold_prices`"
        )
        db.execSQL("DROP TABLE `gold_prices`")
        db.execSQL("ALTER TABLE `gold_prices_new` RENAME TO `gold_prices`")

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `gold_price_overrides_new` (`metal` TEXT NOT NULL DEFAULT 'XAU', `currency` TEXT NOT NULL, `pricePerGram24k` REAL NOT NULL, PRIMARY KEY(`metal`, `currency`))"
        )
        db.execSQL(
            "INSERT INTO `gold_price_overrides_new` (`metal`, `currency`, `pricePerGram24k`) SELECT 'XAU', `currency`, `pricePerGram24k` FROM `gold_price_overrides`"
        )
        db.execSQL("DROP TABLE `gold_price_overrides`")
        db.execSQL("ALTER TABLE `gold_price_overrides_new` RENAME TO `gold_price_overrides`")
    }
}
