package com.ivy.settings

import com.ivy.base.legacy.Theme

data class SettingsState(
    val currencyCode: String,
    val name: String,
    val currentTheme: Theme,
    val lockApp: Boolean,
    val showNotifications: Boolean,
    val hideCurrentBalance: Boolean,
    val dailyReminder: Boolean,
    val hideIncome: Boolean,
    val hideAccountsBalance: Boolean,
    val treatTransfersAsIncomeExpense: Boolean,
    val startDateOfMonth: String,
    val progressState: Boolean,
    val languageOptionVisible: Boolean,
    val smsMonitoringEnabled: Boolean,
    val smsAutoAddEnabled: Boolean,
    val monitoredBanks: String,
    val showNotificationPermissionDialog: Boolean,
    val requestNotificationPermission: Boolean
)
