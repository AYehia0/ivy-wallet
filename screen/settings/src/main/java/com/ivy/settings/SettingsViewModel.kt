package com.ivy.settings

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewModelScope
import com.ivy.base.legacy.SharedPrefs
import com.ivy.base.legacy.Theme
import com.ivy.base.legacy.refreshWidget
import com.ivy.data.backup.BackupDataUseCase
import com.ivy.data.db.dao.read.SettingsDao
import com.ivy.data.db.dao.write.WriteSettingsDao
import com.ivy.data.model.primitive.AssetCode
import com.ivy.domain.RootScreen
import com.ivy.domain.usecase.csv.ExportCsvUseCase
import com.ivy.domain.usecase.exchange.SyncExchangeRatesUseCase
import com.ivy.frp.monad.Res
import com.ivy.legacy.IvyWalletCtx
import com.ivy.legacy.LogoutLogic
import com.ivy.legacy.domain.action.settings.UpdateSettingsAct
import com.ivy.legacy.utils.getISOFormattedDateTime
import com.ivy.legacy.utils.ioThread
import com.ivy.legacy.utils.timeNowUTC
import com.ivy.legacy.utils.uiThread
import com.ivy.ui.ComposeViewModel
import com.ivy.wallet.domain.action.global.StartDayOfMonthAct
import com.ivy.wallet.domain.action.global.UpdateStartDayOfMonthAct
import com.ivy.wallet.domain.action.settings.SettingsAct
import com.ivy.widget.balance.WalletBalanceWidgetReceiver
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import javax.inject.Inject

@Stable
@SuppressLint("StaticFieldLeak")
@HiltViewModel
class SettingsViewModel
@Inject
constructor(
    private val settingsDao: SettingsDao,
    private val ivyContext: IvyWalletCtx,
    private val logoutLogic: LogoutLogic,
    private val sharedPrefs: SharedPrefs,
    private val backupDataUseCase: BackupDataUseCase,
    private val startDayOfMonthAct: StartDayOfMonthAct,
    private val updateStartDayOfMonthAct: UpdateStartDayOfMonthAct,
    private val syncExchangeRatesUseCase: SyncExchangeRatesUseCase,
    private val settingsAct: SettingsAct,
    private val updateSettingsAct: UpdateSettingsAct,
    private val settingsWriter: WriteSettingsDao,
    private val exportCsvUseCase: ExportCsvUseCase,
    @ApplicationContext private val context: Context
) : ComposeViewModel<SettingsState, SettingsEvent>() {

    private val currencyCode = mutableStateOf("")
    private val name = mutableStateOf("")
    private val currentTheme = mutableStateOf<Theme>(Theme.AUTO)
    private val lockApp = mutableStateOf(false)
    private val showNotifications = mutableStateOf(false)
    private val hideCurrentBalance = mutableStateOf(false)
    private val dailyReminder = mutableStateOf(false)
    private val hideIncome = mutableStateOf(false)
    private val hideAccountsBalance = mutableStateOf(false)
    private val treatTransfersAsIncomeExpense = mutableStateOf(false)
    private val startDateOfMonth = mutableIntStateOf(1)
    private val progressState = mutableStateOf(false)
    private val smsMonitoringEnabled = mutableStateOf(false)
    private val smsAutoAddEnabled = mutableStateOf(false)
    private val monitoredBanks = mutableStateOf("")
    private val showNotificationPermissionDialog = mutableStateOf(false)
    private val requestNotificationPermission = mutableStateOf(false)

    @Composable
    override fun uiState(): SettingsState {
        LaunchedEffect(Unit) { onStart() }

        return SettingsState(
            currencyCode = getCurrencyCode(),
            name = getName(),
            currentTheme = getCurrentTheme(),
            lockApp = getLockApp(),
            showNotifications = getShowNotifications(),
            hideCurrentBalance = getHideCurrentBalance(),
            dailyReminder = getDialyReminder(),
            treatTransfersAsIncomeExpense = getTreatTransfersAsIncomeExpense(),
            startDateOfMonth = getStartDateOfMonth(),
            progressState = getProgressState(),
            hideIncome = getHideIncome(),
            hideAccountsBalance = hideAccountsBalance.value,
            languageOptionVisible = isLanguageOptionVisible(),
            smsMonitoringEnabled = getSmsMonitoringEnabled(),
            smsAutoAddEnabled = getSmsAutoAddEnabled(),
            monitoredBanks = getMonitoredBanks(),
            showNotificationPermissionDialog = getShowNotificationPermissionDialog(),
            requestNotificationPermission = getRequestNotificationPermission()
        )
    }

    private suspend fun onStart() {
        initializeCurrency()
        initializeName()
        initializeCurrentTheme()
        initializeLockApp()
        initializeShowNotifications()
        initializeHideCurrentBalance()
        initializeHideIncome()
        hideAccountsBalance.value = sharedPrefs.getBoolean(SharedPrefs.HIDE_ACCOUNTS_BALANCE, false)
        initializeDialyReminder()
        initializeTransfersAsIncomeExpense()
        initializeStartDateOfMonth()
        initializeSmsMonitoring()
        initializeSmsAutoAdd()
        initializeMonitoredBanks()
    }

    private suspend fun initializeCurrency() {
        val settings = ioThread { settingsDao.findFirst() }

        currencyCode.value = settings.currency
    }

    private suspend fun initializeName() {
        val settings = ioThread { settingsDao.findFirst() }

        name.value = settings.name
    }

    private suspend fun initializeCurrentTheme() {
        currentTheme.value = settingsAct(Unit).theme
    }

    private fun initializeLockApp() {
        lockApp.value = sharedPrefs.getBoolean(SharedPrefs.APP_LOCK_ENABLED, false)
    }

    private fun initializeShowNotifications() {
        showNotifications.value = sharedPrefs.getBoolean(SharedPrefs.SHOW_NOTIFICATIONS, false)
    }

    private fun initializeHideCurrentBalance() {
        hideCurrentBalance.value = sharedPrefs.getBoolean(SharedPrefs.HIDE_CURRENT_BALANCE, false)
    }

    private fun initializeDialyReminder() {
        dailyReminder.value = sharedPrefs.getBoolean(SharedPrefs.GET_DIALY_REMINDER, false)
    }

    private fun initializeHideIncome() {
        hideIncome.value = sharedPrefs.getBoolean(SharedPrefs.HIDE_INCOME, false)
    }

    private fun initializeTransfersAsIncomeExpense() {
        treatTransfersAsIncomeExpense.value =
            sharedPrefs.getBoolean(SharedPrefs.TRANSFERS_AS_INCOME_EXPENSE, false)
    }

    private suspend fun initializeStartDateOfMonth() {
        startDateOfMonth.intValue = startDayOfMonthAct(Unit)
    }

    private fun initializeSmsMonitoring() {
        smsMonitoringEnabled.value =
            sharedPrefs.getBoolean(SharedPrefs.SMS_MONITORING_ENABLED, false)
    }

    private fun initializeSmsAutoAdd() {
        smsAutoAddEnabled.value = sharedPrefs.getBoolean(SharedPrefs.SMS_AUTO_ADD_ENABLED, false)
    }

    private fun initializeMonitoredBanks() {
        monitoredBanks.value =
            sharedPrefs.getString(
                SharedPrefs.MONITORED_BANKS,
                "QNB EGYPT,CIB"
            )
                ?: ""
    }

    @Composable
    private fun getCurrencyCode(): String {
        return currencyCode.value
    }

    @Composable
    private fun getName(): String {
        return name.value
    }

    @Composable
    private fun getCurrentTheme(): Theme {
        return currentTheme.value
    }

    @Composable
    private fun getLockApp(): Boolean {
        return lockApp.value
    }

    @Composable
    private fun getShowNotifications(): Boolean {
        return showNotifications.value
    }

    @Composable
    private fun getHideCurrentBalance(): Boolean {
        return hideCurrentBalance.value
    }

    @Composable
    private fun getDialyReminder(): Boolean {
        return dailyReminder.value
    }

    @Composable
    private fun getHideIncome(): Boolean {
        return hideIncome.value
    }

    @Composable
    private fun getTreatTransfersAsIncomeExpense(): Boolean {
        return treatTransfersAsIncomeExpense.value
    }

    @Composable
    private fun getStartDateOfMonth(): String {
        return startDateOfMonth.intValue.toString()
    }

    @Composable
    private fun getProgressState(): Boolean {
        return progressState.value
    }

    private fun isLanguageOptionVisible(): Boolean {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    }

    @Composable
    private fun getSmsMonitoringEnabled(): Boolean {
        return smsMonitoringEnabled.value
    }

    @Composable
    private fun getSmsAutoAddEnabled(): Boolean {
        return smsAutoAddEnabled.value
    }

    @Composable
    private fun getMonitoredBanks(): String {
        return monitoredBanks.value
    }

    @Composable
    private fun getShowNotificationPermissionDialog(): Boolean {
        return showNotificationPermissionDialog.value
    }

    @Composable
    private fun getRequestNotificationPermission(): Boolean {
        return requestNotificationPermission.value
    }

    override fun onEvent(event: SettingsEvent) {
        when (event) {
            is SettingsEvent.SetCurrency -> setCurrency(event.newCurrency)
            is SettingsEvent.SetName -> setName(event.newName)
            is SettingsEvent.ExportToCsv -> exportToCSV(event.rootScreen)
            is SettingsEvent.BackupData -> exportToZip(event.rootScreen)
            SettingsEvent.SwitchTheme -> switchTheme()
            is SettingsEvent.SetLockApp -> setLockApp(event.lockApp)
            is SettingsEvent.SetShowNotifications -> setShowNotifications(event.showNotifications)
            is SettingsEvent.SetDailyReminder -> setDialyReminder(event.dailyReminder)
            is SettingsEvent.SetHideCurrentBalance ->
                setHideCurrentBalance(event.hideCurrentBalance)
            is SettingsEvent.SetHideIncome -> setHideIncome(event.hideIncome)
            is SettingsEvent.SetHideAccountsBalance -> setHideAccountsBalance(event.hide)
            is SettingsEvent.SetTransfersAsIncomeExpense ->
                setTransfersAsIncomeExpense(event.treatTransfersAsIncomeExpense)
            is SettingsEvent.SetStartDateOfMonth -> setStartDateOfMonth(event.startDate)
            is SettingsEvent.SetSmsMonitoring -> setSmsMonitoring(event.enabled)
            is SettingsEvent.SetSmsAutoAdd -> setSmsAutoAdd(event.enabled)
            is SettingsEvent.SetMonitoredBanks -> setMonitoredBanks(event.banks)
            SettingsEvent.RequestNotificationPermission -> requestNotificationPermission()
            SettingsEvent.DismissNotificationDialog -> dismissNotificationDialog()
            is SettingsEvent.OnPermissionResult -> onPermissionResult(event.granted)
            SettingsEvent.ClearPermissionRequest -> clearPermissionRequest()
            SettingsEvent.DeleteCloudUserData -> deleteCloudUserData()
            SettingsEvent.DeleteAllUserData -> deleteAllUserData()
            SettingsEvent.SwitchLanguage -> switchLanguage()
        }
    }

    private fun setCurrency(newCurrency: String) {
        currencyCode.value = newCurrency

        viewModelScope.launch {
            ioThread {
                settingsWriter.save(settingsDao.findFirst().copy(currency = newCurrency))
                AssetCode.from(newCurrency).onRight { syncExchangeRatesUseCase.sync(it) }
            }
        }
    }

    private fun setName(newName: String) {
        name.value = newName

        viewModelScope.launch {
            ioThread { settingsWriter.save(settingsDao.findFirst().copy(name = newName)) }
        }
    }

    private fun exportToCSV(rootScreen: RootScreen) {
        ivyContext.createNewFile(
            "IvyWalletExport_${
                timeNowUTC().getISOFormattedDateTime()
            }.csv"
        ) { fileUri ->
            viewModelScope.launch {
                exportCsvUseCase.exportToFile(outputFile = fileUri)

                rootScreen.shareCSVFile(fileUri = fileUri)
            }
        }
    }

    private fun exportToZip(rootScreen: RootScreen) {
        ivyContext.createNewFile(
            "IvyWalletBackup_${
                timeNowUTC().getISOFormattedDateTime()
            }.zip"
        ) { fileUri ->
            viewModelScope.launch(Dispatchers.IO) {
                progressState.value = true
                backupDataUseCase.exportToFile(zipFileUri = fileUri)
                progressState.value = false

                sharedPrefs.putBoolean(SharedPrefs.DATA_BACKUP_COMPLETED, true)
                ivyContext.dataBackupCompleted = true

                uiThread { rootScreen.shareZipFile(fileUri = fileUri) }
            }
        }
    }

    private fun switchTheme() {
        viewModelScope.launch {
            settingsAct.getSettingsWithNextTheme().run {
                updateSettingsAct(this)
                ivyContext.switchTheme(this.theme)
                currentTheme.value = this.theme
            }
        }
    }

    private fun setLockApp(lock: Boolean) {
        lockApp.value = lock

        viewModelScope.launch {
            sharedPrefs.putBoolean(SharedPrefs.APP_LOCK_ENABLED, lock)
            refreshWidget(WalletBalanceWidgetReceiver::class.java)
        }
    }

    private fun setShowNotifications(notificationsShow: Boolean) {
        if (notificationsShow) {
            // Check if system notification permission is granted
            val hasPermission = hasNotificationPermission(context)
            if (!hasPermission) {
                // For older Android versions, show dialog to open settings
                // For Android 13+, the UI layer should handle permission request
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                    showNotificationPermissionDialog.value = true
                    return
                }
                // For Android 13+, let the UI handle the permission request
                // The toggle state will be managed by the UI based on actual permission
            }
        }

        showNotifications.value = notificationsShow

        viewModelScope.launch {
            sharedPrefs.putBoolean(SharedPrefs.SHOW_NOTIFICATIONS, notificationsShow)
        }
    }

    private fun setHideCurrentBalance(hideBalance: Boolean) {
        hideCurrentBalance.value = hideBalance

        viewModelScope.launch {
            sharedPrefs.putBoolean(SharedPrefs.HIDE_CURRENT_BALANCE, hideBalance)
        }
    }
    private fun setDialyReminder(dialyRem: Boolean) {
        if (dialyRem) {
            // Check if notification permission is granted
            val hasPermission = hasNotificationPermission(context)
            if (!hasPermission) {
                // For older Android versions, show dialog to open settings
                // For Android 13+, the UI layer should handle permission request
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                    showNotificationPermissionDialog.value = true
                    return
                }
                // For Android 13+, let the UI handle the permission request
            }
        }

        dailyReminder.value = dialyRem

        viewModelScope.launch {
            sharedPrefs.putBoolean(SharedPrefs.GET_DIALY_REMINDER, dialyRem)
            // Send broadcast to update daily reminder
            val intent = Intent("com.ivy.wallet.DAILY_REMINDER_CHANGED").setPackage(context.packageName)
            context.sendBroadcast(intent)
        }
    }

    private fun setHideAccountsBalance(hide: Boolean) {
        hideAccountsBalance.value = hide

        viewModelScope.launch { sharedPrefs.putBoolean(SharedPrefs.HIDE_ACCOUNTS_BALANCE, hide) }
    }

    private fun setHideIncome(isHideIncome: Boolean) {
        hideIncome.value = isHideIncome

        viewModelScope.launch { sharedPrefs.putBoolean(SharedPrefs.HIDE_INCOME, isHideIncome) }
    }

    private fun setTransfersAsIncomeExpense(setTransfersAsIncomeExpense: Boolean) {
        treatTransfersAsIncomeExpense.value = setTransfersAsIncomeExpense

        viewModelScope.launch {
            sharedPrefs.putBoolean(
                SharedPrefs.TRANSFERS_AS_INCOME_EXPENSE,
                treatTransfersAsIncomeExpense.value
            )
        }
    }

    private fun setStartDateOfMonth(startDate: Int) {
        viewModelScope.launch {
            when (val res = updateStartDayOfMonthAct(startDate)) {
                is Res.Err -> {}
                is Res.Ok -> {
                    startDateOfMonth.intValue = res.data
                }
            }
        }
    }

    private fun setSmsMonitoring(enabled: Boolean) {
        smsMonitoringEnabled.value = enabled
        viewModelScope.launch {
            sharedPrefs.putBoolean(SharedPrefs.SMS_MONITORING_ENABLED, enabled)

            // Send broadcast to notify SMS monitoring change
            val intent = Intent("com.ivy.wallet.SMS_MONITORING_CHANGED").setPackage(context.packageName)
            context.sendBroadcast(intent)
        }
    }

    private fun setSmsAutoAdd(enabled: Boolean) {
        smsAutoAddEnabled.value = enabled
        viewModelScope.launch { sharedPrefs.putBoolean(SharedPrefs.SMS_AUTO_ADD_ENABLED, enabled) }
    }

    private fun setMonitoredBanks(banks: String) {
        monitoredBanks.value = banks
        viewModelScope.launch { sharedPrefs.putString(SharedPrefs.MONITORED_BANKS, banks) }
    }

    private fun requestNotificationPermission() {
        // Open system notification settings
        openNotificationSettings(context)
        // Hide the dialog
        showNotificationPermissionDialog.value = false
    }

    private fun dismissNotificationDialog() {
        showNotificationPermissionDialog.value = false
    }

    private fun onPermissionResult(granted: Boolean) {
        requestNotificationPermission.value = false
        showNotificationPermissionDialog.value = false

        if (granted) {
            // Permission granted, we can now enable notifications
            // The user will need to try the toggle again, or we can auto-enable it
            // For better UX, let's show a message that they can now enable notifications
        }
    }

    private fun clearPermissionRequest() {
        requestNotificationPermission.value = false
    }

    private fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // Android 13+ requires POST_NOTIFICATIONS permission
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            // For older versions, check if notifications are enabled
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.areNotificationsEnabled()
        }
    }

    private fun openNotificationSettings(context: Context) {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            // Android 8+ - Open app notification settings
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            }
        } else {
            // Older versions - Open general app settings
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", context.packageName, null)
            }
        }

        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
        context.startActivity(intent)
    }

    private fun deleteCloudUserData() {
        viewModelScope.launch { cloudLogout() }
    }

    private fun cloudLogout() {
        viewModelScope.launch { logoutLogic.cloudLogout() }
    }

    private fun deleteAllUserData() {
        viewModelScope.launch { logout() }
    }

    private fun logout() {
        viewModelScope.launch { logoutLogic.logout() }
    }

    private fun switchLanguage() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val intent = Intent(Settings.ACTION_APP_LOCALE_SETTINGS)
            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            intent.data = Uri.fromParts("package", context.packageName, null)
            context.applicationContext.startActivity(intent)
        }
    }
}
