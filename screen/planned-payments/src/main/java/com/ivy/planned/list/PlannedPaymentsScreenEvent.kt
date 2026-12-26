package com.ivy.planned.list

import com.ivy.base.legacy.Transaction
import com.ivy.legacy.ui.component.transaction.SettlePlannedForm

sealed interface PlannedPaymentsScreenEvent {
    /** Pays or gets a payment now, also one that isn't due yet (e.g. a salary that came early). */
    data class PayOrGet(val transaction: Transaction) : PlannedPaymentsScreenEvent
    data class Skip(val transaction: Transaction) : PlannedPaymentsScreenEvent
    data class Settle(val form: SettlePlannedForm) : PlannedPaymentsScreenEvent
    data object DismissSettle : PlannedPaymentsScreenEvent
    data class OnOneTimePaymentsExpanded(val isExpanded: Boolean) : PlannedPaymentsScreenEvent
    data class OnRecurringPaymentsExpanded(val isExpanded: Boolean) : PlannedPaymentsScreenEvent
}
