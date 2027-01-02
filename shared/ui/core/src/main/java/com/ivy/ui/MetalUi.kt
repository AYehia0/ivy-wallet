package com.ivy.ui

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.Color
import com.ivy.data.model.Metal

/** "Gold" or "Silver", for titles and badges. */
@StringRes
fun Metal.nameRes(): Int = when (this) {
    Metal.Gold -> R.string.gold
    Metal.Silver -> R.string.silver
}

/** "gold" or "silver", for use inside a sentence. */
@StringRes
fun Metal.lowerNameRes(): Int = when (this) {
    Metal.Gold -> R.string.metal_gold_lower
    Metal.Silver -> R.string.metal_silver_lower
}

/** What its purity is called: karat for gold, fineness for silver. */
@StringRes
fun Metal.purityNameRes(): Int = when (this) {
    Metal.Gold -> R.string.gold_karat
    Metal.Silver -> R.string.metal_fineness
}

/** The accent color of the metal's account and screen. */
val Metal.color: Color
    get() = when (this) {
        Metal.Gold -> Color(0xFFD4A62A)
        Metal.Silver -> Color(0xFFA7ADB7)
    }

/**
 * The purity a shop usually quotes: 21K gold in Egypt, sterling (925) silver.
 * Used as the first purity when setting a price by hand.
 */
val Metal.shopPurity: Int
    get() = when (this) {
        Metal.Gold -> 21
        Metal.Silver -> 925
    }

/** The purities shown on the prices card. */
val Metal.shownPurities: List<Int>
    get() = when (this) {
        Metal.Gold -> listOf(24, 21, 18)
        Metal.Silver -> listOf(999, 925, 900)
    }
