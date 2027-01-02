package com.ivy.gold

import com.ivy.data.model.GoldPurchaseId
import com.ivy.data.model.GoldSaleId
import com.ivy.legacy.datamodel.Account as LegacyAccount

sealed interface GoldEvent {
    data class SavePurchase(val form: GoldPurchaseForm) : GoldEvent
    data class DeletePurchase(val purchase: GoldPurchaseId) : GoldEvent
    data class Sell(val form: GoldSellForm) : GoldEvent

    /** Puts everything sold together with [sale] back in the holdings. */
    data class UndoSale(val sale: GoldSaleId) : GoldEvent

    /** A price for one gram of [purity] gold in the currency shown on the prices card. */
    data class SetManualPrice(val pricePerGram: Double, val purity: Int) : GoldEvent
    data object UseSpotPrice : GoldEvent
    data class ChangePriceCurrency(val currency: String) : GoldEvent

    data class EditAccount(val account: LegacyAccount) : GoldEvent
    data object DeleteAccount : GoldEvent
}
