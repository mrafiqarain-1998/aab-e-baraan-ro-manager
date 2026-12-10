package com.example.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.LoginOutcome
import com.example.data.WaterPlantRepository
import com.example.model.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*
import com.example.data.room.*

class WaterPlantViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = WaterPlantRepository.getInstance(application)

    val currentUser = repository.currentUser
    val userAccounts = repository.userAccounts
    val passwordResetRequests = repository.passwordResetRequests
    val customers = repository.customers
    val bottleSizes = repository.bottleSizes
    val customerRates = repository.customerRates
    val securityDeposits = repository.securityDeposits
    val customerAllocations = repository.customerAllocations
    val deliveries: StateFlow<List<Delivery>> = combine(repository.deliveries, repository.currentUser) { list, user ->
        repository.filterVisibleDeliveries(list, user)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, repository.filterVisibleDeliveries(repository.deliveries.value, repository.currentUser.value))

    val invoices: StateFlow<List<Invoice>> = combine(repository.invoices, repository.currentUser) { list, user ->
        repository.filterVisibleInvoices(list, user)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, repository.filterVisibleInvoices(repository.invoices.value, repository.currentUser.value))

    val payments: StateFlow<List<Payment>> = combine(repository.payments, repository.currentUser) { list, user ->
        repository.filterVisiblePayments(list, user)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, repository.filterVisiblePayments(repository.payments.value, repository.currentUser.value))

    val expenses: StateFlow<List<Expense>> = combine(repository.expenses, repository.currentUser) { list, user ->
        repository.filterVisibleExpenses(list, user)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, repository.filterVisibleExpenses(repository.expenses.value, repository.currentUser.value))

    val expenseCategories = repository.expenseCategories
    val allInventoryCategories: StateFlow<List<String>> = repository.expenseCategories
        .map { cats -> repository.getAllInventoryCategories(cats) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, repository.getAllInventoryCategories(repository.expenseCategories.value))

    val inventory = repository.inventory
    val bottleMovements: StateFlow<List<BottleMovement>> = combine(repository.bottleMovements, repository.currentUser) { list, user ->
        repository.filterVisibleBottleMovements(list, user)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, repository.filterVisibleBottleMovements(repository.bottleMovements.value, repository.currentUser.value))

    val roPlantItems = repository.roPlantItems
    val roTransactions = repository.roTransactions
    val bottlePurchases = repository.bottlePurchases
    val bottleRefills = repository.bottleRefills
    val bottleIssueSales = repository.bottleIssueSales
    val factoryMaterials = repository.factoryMaterials
    val materialTransactions: StateFlow<List<MaterialTransaction>> = combine(repository.materialTransactions, repository.currentUser) { list, user ->
        repository.filterVisibleMaterialTransactions(list, user)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, repository.filterVisibleMaterialTransactions(repository.materialTransactions.value, repository.currentUser.value))

    val bottleCostings = repository.bottleCostings
    val monthlyRecurringExpenses = repository.monthlyRecurringExpenses
    val monthlyOperationalCosts = repository.monthlyOperationalCosts
    val plantWorkers = repository.plantWorkers
    val cashClosings: StateFlow<List<CashClosing>> = combine(repository.cashClosings, repository.currentUser) { list, user ->
        repository.filterVisibleCashClosings(list, user)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, repository.filterVisibleCashClosings(repository.cashClosings.value, repository.currentUser.value))
    val notifications = repository.notifications
    val notificationsEnabled = repository.notificationsEnabled
    val syncStatus = repository.syncStatus
    val isCloudConnected = repository.isCloudConnected
    val cloudUserEmail = repository.cloudUserEmail
    val isDarkMode = repository.isDarkMode
    val auditLogs = repository.auditLogs
    val plantBranches = repository.plantBranches
    val activePlantId = repository.activePlantId
    val backendConfig = repository.backendConfig
    val isSyncFlushing = repository.isSyncFlushing
    val syncQueueItems = repository.syncQueueItems
    val syncConflicts = repository.syncConflicts
    val isDeviceOnline = repository.isDeviceOnline
    val appReleaseInfo = repository.appReleaseInfo
    val availableAppUpdate = repository.availableAppUpdate
    val isCheckingAppUpdate = repository.isCheckingAppUpdate
    val appUpdateStatusMessage = repository.appUpdateStatusMessage
    val lastUpdateCheckMillis = repository.lastUpdateCheckMillis
    val seenRecordKeys = repository.seenRecordKeys
    val aiSettings = repository.aiSettings
    val gestureSettings = repository.gestureSettings
    val transactionViews = repository.transactionViews
    val customerOrders = repository.customerOrders

    private var voiceManagerInstance: com.example.util.VoiceConfirmationManager? = null
    private fun getVoiceManager(): com.example.util.VoiceConfirmationManager {
        return voiceManagerInstance ?: com.example.util.VoiceConfirmationManager(getApplication()).also {
            voiceManagerInstance = it
        }
    }

    private fun speakIfVoiceEnabled(action: com.example.util.VoiceConfirmationManager.() -> Unit) {
        if (gestureSettings.value.voiceConfirmationEnabled) {
            getVoiceManager().action()
        }
    }

    fun testVoiceConfirmation() {
        getVoiceManager().speakTestVoice()
        _userFeedbackMessage.value = "Pakistani male voice test chalu hai..."
    }

    data class UndoActionBanner(
        val id: Long = System.currentTimeMillis(),
        val message: String,
        val durationMs: Long = 5000L,
        val onUndo: () -> Boolean
    )

    private val _pendingUndoAction = MutableStateFlow<UndoActionBanner?>(null)
    val pendingUndoAction: StateFlow<UndoActionBanner?> = _pendingUndoAction.asStateFlow()
    private var undoTimerJob: Job? = null

    private fun offerUndo(message: String, onUndo: () -> Boolean) {
        undoTimerJob?.cancel()
        val banner = UndoActionBanner(
            id = System.currentTimeMillis(),
            message = message,
            durationMs = 5000L,
            onUndo = onUndo
        )
        _pendingUndoAction.value = banner
        undoTimerJob = viewModelScope.launch {
            delay(banner.durationMs)
            if (_pendingUndoAction.value?.id == banner.id) {
                _pendingUndoAction.value = null
            }
        }
    }

    fun performUndo(): Boolean {
        val current = _pendingUndoAction.value ?: return false
        undoTimerJob?.cancel()
        _pendingUndoAction.value = null
        val restored = current.onUndo()
        _userFeedbackMessage.value = if (restored) {
            "Undone! Record restored successfully."
        } else {
            "Could not undo this action."
        }
        return restored
    }

    fun dismissUndo() {
        undoTimerJob?.cancel()
        _pendingUndoAction.value = null
    }

    override fun onCleared() {
        super.onCleared()
        undoTimerJob?.cancel()
        voiceManagerInstance?.shutdown()
        voiceManagerInstance = null
    }

    private val onlineAiAdvisor by lazy { com.example.ai.OnlineAiAdvisorService() }
    private val _onlineAiState = MutableStateFlow<OnlineAiState>(OnlineAiState.Idle)
    val onlineAiState: StateFlow<OnlineAiState> = _onlineAiState.asStateFlow()

    private val _aiChatMessages = MutableStateFlow<List<AiChatMessage>>(emptyList())
    val aiChatMessages: StateFlow<List<AiChatMessage>> = _aiChatMessages.asStateFlow()
    private val _isAiChatStreaming = MutableStateFlow(false)
    val isAiChatStreaming: StateFlow<Boolean> = _isAiChatStreaming.asStateFlow()

    val offlineAiAlerts: StateFlow<List<AiAlertItem>> = merge(
        repository.deliveries.map { Unit },
        repository.expenses.map { Unit },
        repository.payments.map { Unit },
        repository.customers.map { Unit },
        repository.inventory.map { Unit },
        repository.factoryMaterials.map { Unit },
        repository.materialTransactions.map { Unit },
        repository.bottlePurchases.map { Unit },
        repository.bottleRefills.map { Unit },
        repository.cashClosings.map { Unit },
        repository.customerRates.map { Unit },
        repository.monthlyRecurringExpenses.map { Unit },
        repository.aiSettings.map { Unit }
    ).map {
        repository.evaluateOfflineAiAlerts()
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        repository.evaluateOfflineAiAlerts()
    )

    val allAiAlerts: StateFlow<List<AiAlertItem>> = combine(
        offlineAiAlerts,
        onlineAiState,
        aiSettings
    ) { offline, online, settings ->
        if (!settings.enabled) {
            emptyList()
        } else {
            val onlineItems = if (settings.mode == AiMode.HYBRID_ONLINE && online is OnlineAiState.Success) {
                online.roleInsights.filter { settings.isRoleEnabled(it.role) }
            } else {
                emptyList()
            }
            offline + onlineItems
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, offlineAiAlerts.value)

    fun markRecordSeen(type: String, recordId: String, lastEditedAt: Long = 0L) {
        repository.markRecordSeen(type, recordId, lastEditedAt)
    }

    fun markRecordEditSeen(type: String, recordId: String, lastEditedAt: Long) {
        repository.markRecordEditSeen(type, recordId, lastEditedAt)
    }

    fun isRecordEditedUnseenForCurrentUser(
        type: String,
        recordId: String,
        lastEditedAt: Long,
        lastEditedByUid: String,
        lastEditedByName: String,
        seenKeys: Set<String> = seenRecordKeys.value,
        user: UserProfile = currentUser.value
    ): Boolean {
        return repository.isRecordEditedUnseenForCurrentUser(
            type = type,
            recordId = recordId,
            lastEditedAt = lastEditedAt,
            lastEditedByUid = lastEditedByUid,
            lastEditedByName = lastEditedByName,
            seenKeys = seenKeys,
            user = user
        )
    }

    fun isRecordNewForCurrentUser(
        type: String,
        recordId: String,
        createdByUid: String,
        createdByName: String,
        createdAt: Long,
        seenKeys: Set<String> = seenRecordKeys.value,
        user: UserProfile = currentUser.value
    ): Boolean {
        return repository.isRecordNewForCurrentUser(
            type = type,
            recordId = recordId,
            createdByUid = createdByUid,
            createdByName = createdByName,
            createdAt = createdAt,
            seenKeys = seenKeys,
            user = user
        )
    }

    fun hasPermission(module: AppModule, action: PermissionAction): Boolean {
        return repository.hasPermission(module, action)
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        repository.setNotificationsEnabled(enabled)
    }

    fun toggleNotifications() {
        repository.toggleNotifications()
    }

    // Room Database Reactive Flows (Customer deliveries, outstanding balances, daily plant expenses, and stock items)
    val roomDeliveries: StateFlow<List<CustomerDeliveryEntity>> = repository.deliveryDao.getAllDeliveries()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val roomOutstandingBalances: StateFlow<List<CustomerBalanceEntity>> = repository.customerBalanceDao.getCustomersWithOutstandingBalance()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val roomAllBalances: StateFlow<List<CustomerBalanceEntity>> = repository.customerBalanceDao.getAllCustomerBalances()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val roomDailyExpenses: StateFlow<List<DailyPlantExpenseEntity>> = repository.expenseDao.getAllExpenses()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val roomStock: StateFlow<List<StockItemEntity>> = repository.stockDao.getAllStock()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Backup & Restore states
    val backupHistory = repository.backupHistory
    val isAutoBackupEnabled = repository.isAutoBackupEnabled
    val lastBackupTime = repository.lastBackupTime
    val isBackupInProgress = repository.isBackupInProgress

    private val _selectedCustomer = MutableStateFlow<Customer?>(null)
    val selectedCustomer = _selectedCustomer.asStateFlow()

    private val _selectedDeliveryForDetail = MutableStateFlow<Delivery?>(null)
    val selectedDeliveryForDetail = _selectedDeliveryForDetail.asStateFlow()

    private val _userFeedbackMessage = MutableStateFlow<String?>(null)
    val userFeedbackMessage = _userFeedbackMessage.asStateFlow()

    fun clearFeedback() {
        _userFeedbackMessage.value = null
    }

    fun selectCustomer(customer: Customer?) {
        _selectedCustomer.value = customer
    }

    fun selectDeliveryForDetail(delivery: Delivery?) {
        _selectedDeliveryForDetail.value = delivery
    }

    // Authentication & User Management (Admin creates & updates ID & Password)
    suspend fun loginWithOutcome(username: String, pass: String): LoginOutcome {
        val (outcome, profile) = repository.authenticateWithOutcome(username, pass)
        when (outcome) {
            LoginOutcome.SUCCESS -> _userFeedbackMessage.value = "Welcome, ${profile?.name ?: username}!"
            LoginOutcome.INACTIVE_ACCOUNT -> _userFeedbackMessage.value = "Account is deactivated by Admin."
            LoginOutcome.CLOUD_SYNC_REQUIRED -> _userFeedbackMessage.value = "Connect internet or Admin Google/Cloud Sync to verify this staff account."
            LoginOutcome.INVALID_CREDENTIALS -> _userFeedbackMessage.value = "Invalid username or password."
        }
        return outcome
    }

    suspend fun login(username: String, pass: String): Boolean {
        return loginWithOutcome(username, pass) == LoginOutcome.SUCCESS
    }

    fun loginWithBiometrics(targetUsername: String? = null): Boolean {
        val success = repository.loginWithBiometrics(targetUsername)
        if (success) {
            _userFeedbackMessage.value = "Fingerprint verified / فنگر پرنٹ کی تصدیق کامیاب"
        }
        return success
    }

    fun getLastLoggedInUser(): String? {
        return repository.getLastLoggedInUser()
    }

    fun isUserLoggedIn(): Boolean {
        return repository.isUserLoggedIn()
    }

    fun logout() {
        repository.logout()
        _userFeedbackMessage.value = "Logged out successfully"
    }

    fun handleGoogleAuthSuccess(uid: String, email: String, displayName: String): Boolean {
        val success = repository.handleGoogleAuthSuccess(uid, email, displayName)
        if (success) {
            _userFeedbackMessage.value = "Signed in as ${displayName.ifEmpty { email }} (Cloud Connected)"
        } else {
            _userFeedbackMessage.value = "Google account '$email' is not authorized. Ask Admin to add staff or use Admin Google account."
        }
        return success
    }

    suspend fun handleGoogleAuthSuccessAsync(uid: String, email: String, displayName: String): Boolean {
        val success = repository.handleGoogleAuthSuccessAsync(uid, email, displayName)
        if (success) {
            _userFeedbackMessage.value = "Signed in as ${displayName.ifEmpty { email }} (Cloud Connected)"
        } else {
            _userFeedbackMessage.value = "Google account '$email' is not authorized. Ask Admin to add your Gmail in Staff Accounts or use Admin Google account."
        }
        return success
    }

    fun connectGoogleCloudSession(uid: String, email: String, displayName: String): Boolean {
        val success = repository.connectGoogleCloudSession(uid, email, displayName)
        if (success) {
            _userFeedbackMessage.value = "Cloud Sync activated for $email (کلاؤڈ سنک فعال ہو گیا)"
        } else {
            _userFeedbackMessage.value = "Google account '$email' is not authorized for plant Cloud Sync."
        }
        return success
    }

    fun createUserAccount(account: UserAccount) {
        repository.createUserAccount(account)
        _userFeedbackMessage.value = "Staff account created: ${account.username}"
    }

    fun updateUserAccount(account: UserAccount) {
        repository.updateUserAccount(account)
        _userFeedbackMessage.value = "Updated credentials for ${account.name}"
    }

    fun resetUserPassword(userId: String, newPassword: String): Boolean {
        val success = repository.resetUserPassword(userId, newPassword)
        if (success) {
            _userFeedbackMessage.value = "Password updated successfully"
        }
        return success
    }

    fun requestPasswordReset(username: String): String {
        val reqId = repository.requestPasswordReset(username)
        _userFeedbackMessage.value = "Password reset request submitted for '$username'."
        return reqId
    }

    fun resolvePasswordReset(requestId: String, newPassword: String? = null): Boolean {
        val success = repository.resolvePasswordReset(requestId, newPassword)
        if (success) {
            _userFeedbackMessage.value = "Password reset request resolved."
        }
        return success
    }

    fun deleteUserAccount(id: String, onResult: ((Boolean, String) -> Unit)? = null) {
        val (success, msg) = repository.deleteUserAccount(id)
        _userFeedbackMessage.value = msg
        onResult?.invoke(success, msg)
    }

    fun toggleUserAccountActive(userId: String, onResult: ((Boolean, String) -> Unit)? = null) {
        val (success, msg) = repository.toggleUserAccountActive(userId)
        _userFeedbackMessage.value = msg
        onResult?.invoke(success, msg)
    }

    fun changeOwnPassword(
        currentPassword: String,
        newPassword: String,
        onResult: ((Boolean, String) -> Unit)? = null
    ) {
        val (success, msg) = repository.changeOwnPassword(currentPassword, newPassword)
        _userFeedbackMessage.value = msg
        onResult?.invoke(success, msg)
    }

    fun switchUserWithCredentials(
        username: String,
        password: String,
        onResult: (Boolean, String) -> Unit
    ) {
        viewModelScope.launch {
            val (success, msg) = repository.switchUserByCredentialsAsync(username, password)
            if (success) {
                _userFeedbackMessage.value = msg
            }
            onResult(success, msg)
        }
    }

    fun switchRole(role: UserRole) {
        repository.switchUserRole(role)
        _userFeedbackMessage.value = "Switched to ${role.displayName} view"
    }

    fun verifyAdminPassword(password: String): Boolean {
        return repository.verifyAdminPassword(password)
    }

    fun verifyRolePassword(role: UserRole, password: String): Boolean {
        return repository.verifyRolePassword(role, password)
    }

    fun refreshDataFromCloud() {
        val signedIn = try {
            com.google.firebase.auth.FirebaseAuth.getInstance().currentUser != null
        } catch (_: Exception) {
            false
        }
        if (!signedIn) {
            _userFeedbackMessage.value = "Sign in with Staff ID or Google first to sync with Cloud."
            return
        }
        repository.flushOfflineSyncQueueNow()
        repository.refreshCloudData()
        _userFeedbackMessage.value = "Cloud sync triggered (کلاؤڈ ڈیٹا سنک ہو رہا ہے)"
    }

    fun retrySyncQueueItem(itemId: String) {
        repository.retrySyncQueueItem(itemId)
        _userFeedbackMessage.value = "Retrying queued sync item..."
    }

    fun retrySyncActionGroup(groupId: String) {
        repository.retrySyncActionGroup(groupId)
        _userFeedbackMessage.value = "Retrying pending sync action..."
    }

    fun retryAllFailedSyncItems() {
        repository.retryAllFailedSyncItems()
        _userFeedbackMessage.value = "Retrying all queued & failed actions..."
    }

    fun flushOfflineSyncQueueNow() {
        repository.flushOfflineSyncQueueNow()
        _userFeedbackMessage.value = "Syncing offline queue..."
    }

    fun clearCompletedSyncItems() {
        repository.clearCompletedSyncItems()
    }

    fun resolveSyncConflict(conflictId: String, resolutionNote: String = "Reviewed & acknowledged") {
        repository.resolveSyncConflict(conflictId, resolutionNote)
        _userFeedbackMessage.value = "Sync conflict marked as resolved."
    }

    fun switchActivePlantBranch(plantId: String): Boolean {
        val (ok, msg) = repository.switchActivePlantBranch(plantId)
        _userFeedbackMessage.value = msg
        return ok
    }

    fun addOrUpdatePlantBranch(branch: PlantBranch): Boolean {
        val (ok, msg) = repository.addOrUpdatePlantBranch(branch)
        _userFeedbackMessage.value = msg
        return ok
    }

    fun checkForAppUpdate(force: Boolean = true) {
        repository.checkForAppUpdate(force = force)
    }

    fun setAutoUpdateSchedule(schedule: AutoUpdateSchedule) {
        repository.setAutoUpdateSchedule(schedule)
    }

    fun publishAppRelease(
        versionCode: Int,
        versionName: String,
        downloadUrl: String,
        githubRepo: String,
        releaseNotes: String,
        mandatory: Boolean = false,
        onResult: ((Boolean, String) -> Unit)? = null
    ) {
        viewModelScope.launch {
            val (ok, msg) = repository.publishAppRelease(
                versionCode = versionCode,
                versionName = versionName,
                downloadUrl = downloadUrl,
                githubRepo = githubRepo,
                releaseNotes = releaseNotes,
                mandatory = mandatory
            )
            _userFeedbackMessage.value = msg
            onResult?.invoke(ok, msg)
        }
    }

    fun updateBackendConfig(staffAuthUrl: String) {
        repository.updateBackendConfig(staffAuthUrl)
        _userFeedbackMessage.value = "Backend Server URL saved."
    }

    fun testBackendConnection(onResult: (Boolean, String) -> Unit = { _, _ -> }) {
        viewModelScope.launch {
            val (ok, msg) = repository.testBackendConnection()
            _userFeedbackMessage.value = msg
            onResult(ok, msg)
        }
    }

    // Bottle Sizes & Rates
    fun addBottleSize(size: BottleSize) {
        repository.addBottleSize(size)
        _userFeedbackMessage.value = "Added bottle size '${size.name}' (Rate: Rs. ${size.defaultRefillPrice})"
    }

    fun updateBottleSize(size: BottleSize) {
        repository.updateBottleSize(size)
        _userFeedbackMessage.value = "Updated rate for '${size.name}' to Rs. ${size.defaultRefillPrice}"
    }

    fun getCustomerPrice(customerId: String, bottleSizeId: String): Double {
        return repository.getCustomerPrice(customerId, bottleSizeId)
    }

    fun toggleDarkMode() {
        repository.toggleDarkMode()
    }

    fun setDarkMode(enabled: Boolean) {
        repository.setDarkMode(enabled)
    }

    fun getAssignedCustomerRates(customerId: String): List<com.example.model.CustomerRate> {
        return repository.getAssignedCustomerRates(customerId)
    }

    fun getCustomerRates(customerId: String): List<com.example.model.CustomerRate> {
        return repository.getCustomerRates(customerId)
    }

    fun assignCustomerBottleRate(
        customerId: String,
        bottleSizeId: String,
        bottleSizeName: String,
        rate: Double,
        appliedDate: String
    ) {
        repository.setCustomerPrice(customerId, bottleSizeId, rate, bottleSizeName, appliedDate)
        _userFeedbackMessage.value = "Updated $bottleSizeName at Rs. $rate"
    }

    fun removeCustomerBottleSize(customerId: String, bottleSizeId: String) {
        repository.removeCustomerBottleSize(customerId, bottleSizeId)
        _userFeedbackMessage.value = "Bottle size unassigned from customer"
    }

    fun reactivateCustomerBottleSize(customerId: String, bottleSizeId: String) {
        repository.reactivateCustomerBottleSize(customerId, bottleSizeId)
        _userFeedbackMessage.value = "Bottle size reactivated for customer"
    }

    fun getCustomerRateForDate(customerId: String, bottleSizeId: String, deliveryDate: String): Double {
        return repository.getCustomerRateForDate(customerId, bottleSizeId, deliveryDate)
    }

    fun getCustomerSecurityDeposits(customerId: String): List<com.example.model.SecurityDepositTransaction> {
        return repository.getCustomerSecurityDeposits(customerId)
    }

    fun getCustomerSecurityDepositBalance(customerId: String): Double {
        return repository.getCustomerSecurityDepositBalance(customerId)
    }

    fun recordSecurityDepositTransaction(tx: com.example.model.SecurityDepositTransaction) {
        repository.recordSecurityDepositTransaction(tx)
        _userFeedbackMessage.value = "Security deposit transaction recorded"
    }

    fun setCustomerPrice(customerId: String, bottleSizeId: String, customPrice: Double) {
        repository.setCustomerPrice(customerId, bottleSizeId, customPrice)
        _userFeedbackMessage.value = "Updated custom bottle price"
    }

    fun findCustomerRate(
        customerId: String,
        bottleSizeId: String,
        assignedOnly: Boolean = false
    ): CustomerRate? {
        return repository.findCustomerRate(customerId, bottleSizeId, assignedOnly)
    }

    fun recordTransactionViewed(type: String, recordId: String) {
        repository.recordTransactionViewed(type, recordId)
    }

    fun getMergedViewersForTransaction(
        type: String,
        recordId: String,
        legacyViewedBy: List<RecordViewEntry>,
        receipts: List<TransactionViewReceipt> = transactionViews.value
    ): List<RecordViewEntry> {
        return repository.getMergedViewersForTransaction(type, recordId, legacyViewedBy, receipts)
    }

    fun updateGestureSettings(transform: (GestureShortcutSettings) -> GestureShortcutSettings) {
        repository.updateGestureSettings(transform)
    }

    // Customer Operations
    fun addCustomer(customer: Customer): String {
        val newId = repository.addCustomer(customer)
        if (newId.isNotBlank()) {
            _userFeedbackMessage.value = "Customer ${customer.name} saved!"
            speakIfVoiceEnabled { speakCustomerAdded(customer.name) }
        } else {
            _userFeedbackMessage.value = "Permission denied: cannot add customer."
        }
        return newId
    }

    fun updateCustomer(customer: Customer) {
        repository.updateCustomer(customer)
        _userFeedbackMessage.value = "Customer details updated"
    }

    fun deleteCustomer(customerId: String): Boolean {
        val success = repository.deleteCustomer(customerId)
        if (success) {
            _userFeedbackMessage.value = "Customer deleted successfully"
        } else {
            _userFeedbackMessage.value = "Cannot delete customer with pending balance or bottles held."
        }
        return success
    }

    fun isValidStrongPassword(password: String): Boolean = repository.isValidStrongPassword(password)

    fun changeUserPassword(userId: String, newPass: String): Boolean = repository.changeUserPassword(userId, newPass)

    fun toggleCustomerActive(customerId: String) {
        repository.toggleCustomerActive(customerId)
        _userFeedbackMessage.value = "Customer active status updated"
    }

    // Customer Bottle Allocation & Damage Tracking
    fun getCustomerBottleAllocations(customerId: String): List<CustomerBottleAllocation> {
        return repository.getCustomerBottleAllocations(customerId)
    }

    fun recordCustomerDamage(customerId: String, bottleSizeId: String, count: Int, reason: String) {
        repository.recordCustomerDamage(customerId, bottleSizeId, count, reason)
        _userFeedbackMessage.value = "Recorded $count broken/damaged bottles for this customer"
    }

    fun issueBottlesToCustomer(customerId: String, bottleSizeId: String, count: Int, deposit: Double) {
        repository.issueBottlesToCustomer(customerId, bottleSizeId, count, deposit)
        _userFeedbackMessage.value = "Issued $count bottles to customer"
    }

    fun returnBottlesFromCustomer(customerId: String, bottleSizeId: String, count: Int, isFull: Boolean, reason: String) {
        repository.returnBottlesFromCustomer(customerId, bottleSizeId, count, isFull, reason)
        _userFeedbackMessage.value = "Returned $count bottles from customer and added to inventory"
    }

    fun addPlantStock(bottleSizeId: String, count: Int, purchaseCost: Double, notes: String) {
        repository.addPlantStock(bottleSizeId, count, purchaseCost, notes)
        _userFeedbackMessage.value = "Added $count bottles to plant inventory"
    }

    // Customer Orders (Scheduled / Pending / Half Delivered)
    fun nextCustomerOrderNumber(): String = repository.nextCustomerOrderNumber()

    fun addCustomerOrder(
        customerId: String,
        deliveryDate: String,
        items: List<CustomerOrderItem>,
        deliveryInstruction: String,
        explicitOrderNumber: String = "",
        onResult: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        val (ok, msg) = repository.addCustomerOrder(
            customerId = customerId,
            deliveryDate = deliveryDate,
            items = items,
            deliveryInstruction = deliveryInstruction,
            explicitOrderNumber = explicitOrderNumber
        )
        _userFeedbackMessage.value = msg
        onResult(ok, msg)
    }

    fun updateCustomerOrder(
        orderId: String,
        customerId: String,
        deliveryDate: String,
        items: List<CustomerOrderItem>,
        deliveryInstruction: String,
        onResult: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        val (ok, msg) = repository.updateCustomerOrder(
            orderId = orderId,
            customerId = customerId,
            deliveryDate = deliveryDate,
            items = items,
            deliveryInstruction = deliveryInstruction
        )
        _userFeedbackMessage.value = msg
        onResult(ok, msg)
    }

    fun rescheduleCustomerOrder(
        orderId: String,
        newDate: String,
        onResult: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        val (ok, msg) = repository.rescheduleCustomerOrder(orderId, newDate)
        _userFeedbackMessage.value = msg
        onResult(ok, msg)
    }

    fun cancelCustomerOrder(
        orderId: String,
        onResult: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        val (ok, msg) = repository.cancelCustomerOrder(orderId)
        _userFeedbackMessage.value = msg
        onResult(ok, msg)
    }

    // Deliveries
    fun recordDelivery(
        customerId: String,
        items: List<DeliveryItem>,
        assignedStaffName: String,
        notes: String,
        deliveryCharges: Double = 0.0,
        immediatePaymentAmount: Double = 0.0,
        paymentMethod: PaymentMethod = PaymentMethod.CASH,
        deliveryDate: String? = null,
        discount: Double = 0.0,
        linkedOrderId: String = "",
        linkedOrderNumber: String = "",
        promisedPaymentDate: String = ""
    ) {
        val (delNum, wasDuplicateBlocked) = repository.recordDeliveryGuarded(
            customerId = customerId,
            items = items,
            assignedStaffName = assignedStaffName,
            notes = notes,
            deliveryCharges = deliveryCharges,
            immediatePaymentAmount = immediatePaymentAmount,
            paymentMethod = paymentMethod,
            deliveryDate = deliveryDate,
            discount = discount,
            linkedOrderId = linkedOrderId,
            linkedOrderNumber = linkedOrderNumber,
            promisedPaymentDate = promisedPaymentDate
        )
        if (wasDuplicateBlocked) {
            _userFeedbackMessage.value = "Duplicate delivery blocked — $delNum was already recorded just now."
            return
        }
        if (delNum.startsWith("DEL-")) {
            val orderSuffix = if (linkedOrderNumber.isNotBlank()) " (Order $linkedOrderNumber)" else ""
            val schedSuffix = if (promisedPaymentDate.isNotBlank()) " • Pay due $promisedPaymentDate" else ""
            _userFeedbackMessage.value = "Delivery $delNum$orderSuffix recorded!$schedSuffix"
            val custName = repository.customers.value.firstOrNull { it.id == customerId }?.name.orEmpty()
            speakIfVoiceEnabled { speakDeliverySaved(custName) }
        } else {
            _userFeedbackMessage.value = delNum.ifBlank { "Unable to record delivery." }
        }
    }

    fun rescheduleDeliveryPaymentDate(deliveryId: String, newDate: String) {
        val (_, msg) = repository.rescheduleDeliveryPaymentDate(deliveryId, newDate)
        _userFeedbackMessage.value = msg
    }

    fun getUnpaidInvoicesForCustomer(customerId: String): List<Invoice> {
        return repository.getUnpaidInvoicesForCustomer(customerId)
    }

    fun getCustomerTotalDue(customer: Customer): Double {
        val invoiceDue = repository.getUnpaidInvoicesForCustomer(customer.id).sumOf { it.balanceDue }
        val unpaidDeliveriesDue = repository.deliveries.value
            .filter { it.customerId == customer.id && (it.paymentMethod == "Unpaid" || it.paymentCollected < it.totalAmount) }
            .sumOf { it.totalAmount - it.paymentCollected }
        val calculatedDue = maxOf(customer.currentBalance, invoiceDue, unpaidDeliveriesDue)
        return if (calculatedDue > 0.0) calculatedDue else customer.currentBalance
    }

    fun recordPayment(
        customerId: String,
        amount: Double,
        method: PaymentMethod,
        allocations: Map<String, Double>?,
        notes: String,
        paymentDate: String? = null,
        discount: Double = 0.0
    ): Payment {
        val (payment, wasDuplicateBlocked) = repository.recordPaymentGuarded(
            customerId = customerId,
            amount = amount,
            method = method,
            manualAllocations = allocations,
            notes = notes,
            paymentDate = paymentDate,
            discount = discount
        )
        if (wasDuplicateBlocked) {
            _userFeedbackMessage.value = "Duplicate payment blocked — Rs. ${amount.toInt()} (${payment.receiptNumber}) was already recorded just now."
            return payment
        }
        _userFeedbackMessage.value = if (discount > 0.0) {
            "Receipt ${payment.receiptNumber} generated! (Discount Rs. ${discount.toInt()} applied)"
        } else {
            "Receipt ${payment.receiptNumber} generated! Allocated across invoices."
        }
        speakIfVoiceEnabled { speakPaymentReceived(amount) }
        return payment
    }

    fun addExpense(
        categoryId: String,
        categoryName: String,
        description: String,
        amount: Double,
        method: PaymentMethod,
        payee: String,
        notes: String,
        type: ExpenseType = ExpenseType.OPEX,
        expenseDate: String? = null,
        paymentSource: PaymentSource = PaymentSource.PAY_FROM_SALE,
        invoiceNumber: String = "",
        staffMemberId: String = "",
        staffMemberName: String = "",
        salaryMonth: String = "",
        expenseTargetMonth: String = ""
    ) {
        val (voucher, wasDuplicateBlocked) = repository.addExpenseGuarded(
            categoryId = categoryId,
            categoryName = categoryName,
            description = description,
            amount = amount,
            method = method,
            payee = payee,
            notes = notes,
            type = type,
            expenseDate = expenseDate,
            paymentSource = paymentSource,
            invoiceNumber = invoiceNumber,
            staffMemberId = staffMemberId,
            staffMemberName = staffMemberName,
            salaryMonth = salaryMonth,
            expenseTargetMonth = expenseTargetMonth
        )
        if (wasDuplicateBlocked) {
            _userFeedbackMessage.value = "Duplicate expense blocked — $voucher was already recorded just now."
            return
        }
        if (voucher.isNotBlank()) {
            _userFeedbackMessage.value = "Expense voucher $voucher saved!"
            speakIfVoiceEnabled { speakExpenseSaved(amount) }
        } else {
            _userFeedbackMessage.value = "Permission denied: cannot add expense."
        }
    }

    fun recordExpenseWithMaterialRefill(
        materialId: String,
        quantity: Double,
        unitCost: Double,
        categoryId: String,
        categoryName: String,
        expenseType: ExpenseType,
        description: String,
        supplierName: String,
        invoiceNo: String,
        notes: String,
        expenseDate: String,
        paymentSource: PaymentSource,
        paymentMethod: PaymentMethod,
        onResult: ((Boolean, String) -> Unit)? = null
    ) {
        val (success, msg) = repository.recordExpenseWithMaterialRefill(
            materialId = materialId,
            quantity = quantity,
            unitCost = unitCost,
            categoryId = categoryId,
            categoryName = categoryName,
            expenseType = expenseType,
            description = description,
            supplierName = supplierName,
            invoiceNo = invoiceNo,
            notes = notes,
            expenseDate = expenseDate,
            paymentSource = paymentSource,
            paymentMethod = paymentMethod
        )
        _userFeedbackMessage.value = msg
        onResult?.invoke(success, msg)
    }

    fun recordMultiItemInventoryExpense(
        items: List<ExpenseInventoryLineItem>,
        expenseType: ExpenseType,
        supplierName: String,
        invoiceNo: String,
        notes: String,
        expenseDate: String,
        paymentSource: PaymentSource,
        paymentMethod: PaymentMethod,
        onResult: ((Boolean, String) -> Unit)? = null
    ) {
        val (success, msg) = repository.recordMultiItemInventoryExpense(
            items = items,
            expenseType = expenseType,
            supplierName = supplierName,
            invoiceNo = invoiceNo,
            notes = notes,
            expenseDate = expenseDate,
            paymentSource = paymentSource,
            paymentMethod = paymentMethod
        )
        _userFeedbackMessage.value = msg
        onResult?.invoke(success, msg)
    }

    fun recordExpenseWithBottlePurchase(
        bottleSizeId: String,
        quantity: Int,
        unitCost: Double,
        categoryId: String,
        categoryName: String,
        expenseType: ExpenseType,
        description: String,
        supplierName: String,
        invoiceNo: String,
        notes: String,
        expenseDate: String,
        paymentSource: PaymentSource,
        paymentMethod: PaymentMethod,
        onResult: ((Boolean, String) -> Unit)? = null
    ) {
        val (success, msg) = repository.recordExpenseWithBottlePurchase(
            bottleSizeId = bottleSizeId,
            quantity = quantity,
            unitCost = unitCost,
            categoryId = categoryId,
            categoryName = categoryName,
            expenseType = expenseType,
            description = description,
            supplierName = supplierName,
            invoiceNo = invoiceNo,
            notes = notes,
            expenseDate = expenseDate,
            paymentSource = paymentSource,
            paymentMethod = paymentMethod
        )
        _userFeedbackMessage.value = msg
        onResult?.invoke(success, msg)
    }

    fun addPlantWorker(
        worker: PlantWorker,
        onResult: ((Boolean, String) -> Unit)? = null
    ) {
        val (success, msg) = repository.addPlantWorker(worker)
        _userFeedbackMessage.value = msg
        onResult?.invoke(success, msg)
    }

    fun updatePlantWorker(
        worker: PlantWorker,
        onResult: ((Boolean, String) -> Unit)? = null
    ) {
        val (success, msg) = repository.updatePlantWorker(worker)
        _userFeedbackMessage.value = msg
        onResult?.invoke(success, msg)
    }

    fun deletePlantWorker(
        workerId: String,
        onResult: ((Boolean, String) -> Unit)? = null
    ) {
        val (success, msg) = repository.deletePlantWorker(workerId)
        _userFeedbackMessage.value = msg
        onResult?.invoke(success, msg)
    }

    fun getWorkerMonthlySalarySummary(
        workerId: String,
        month: String = SimpleDateFormat("yyyy-MM", Locale.US).format(Date())
    ): WorkerSalarySummary {
        return repository.getWorkerMonthlySalarySummary(workerId, month)
    }

    fun acknowledgeExpense(expenseId: String) {
        repository.acknowledgeExpense(expenseId)
        _userFeedbackMessage.value = "Expense voucher verified by Admin."
    }

    fun acknowledgePayment(paymentId: String) {
        repository.acknowledgePayment(paymentId)
        _userFeedbackMessage.value = "Payment marked Clear by Admin."
    }

    fun acknowledgePayments(paymentIds: List<String>) {
        repository.acknowledgePayments(paymentIds)
        _userFeedbackMessage.value = "Payment(s) marked Clear by Admin."
    }

    fun deleteDelivery(deliveryId: String) {
        val snapshot = repository.captureDeliveryUndoSnapshot(deliveryId)
        if (repository.deleteDelivery(deliveryId)) {
            _userFeedbackMessage.value = "Delivery deleted successfully"
            if (snapshot != null) {
                offerUndo("Deleted ${snapshot.delivery.deliveryNumber} (${snapshot.delivery.customerName})") {
                    repository.restoreDeletedDelivery(snapshot)
                }
            }
        } else {
            _userFeedbackMessage.value = "Failed to delete delivery (Admin permission required)"
        }
    }

    fun updateDelivery(delivery: Delivery): Boolean {
        val previous = repository.deliveries.value.find { it.id == delivery.id }
        val success = repository.updateDelivery(delivery)
        if (success) {
            _userFeedbackMessage.value = "Delivery updated successfully"
            if (previous != null) {
                offerUndo("Edited ${delivery.deliveryNumber} (${delivery.customerName})") {
                    repository.updateDelivery(previous.copy(lastEditNote = "Undo edit"))
                }
            }
        } else {
            _userFeedbackMessage.value = "Failed to update delivery (check values or Admin permission)"
        }
        return success
    }

    fun reconcileDeliveryPayments(deliveryId: String): Boolean {
        val success = repository.reconcileDeliveryPayments(deliveryId)
        if (success) {
            _userFeedbackMessage.value = "Payment records reconciled with delivery"
        } else {
            _userFeedbackMessage.value = "Unable to reconcile payment records"
        }
        return success
    }

    fun deleteExpense(expenseId: String) {
        val snapshot = repository.expenses.value.find { it.id == expenseId }
        if (repository.deleteExpense(expenseId)) {
            _userFeedbackMessage.value = "Expense voucher deleted successfully"
            if (snapshot != null) {
                offerUndo("Deleted ${snapshot.voucherNumber} (Rs. ${snapshot.amount.toInt()})") {
                    repository.restoreDeletedExpense(snapshot)
                }
            }
        } else {
            _userFeedbackMessage.value = "Failed to delete expense (Admin permission required)"
        }
    }

    fun approveDeliveriesBulk(deliveryIds: Set<String>) {
        if (deliveryIds.isEmpty()) return
        if (!hasPermission(AppModule.PAYMENTS_BALANCES, PermissionAction.APPROVE)) {
            _userFeedbackMessage.value = "Approval permission required."
            return
        }
        val selectedDels = repository.filterVisibleDeliveries(
            repository.deliveries.value,
            repository.currentUser.value
        ).filter { it.id in deliveryIds }
        val allPays = repository.payments.value
        val unsettledPaymentIds = linkedSetOf<String>()
        selectedDels.forEach { del ->
            com.example.util.PdfGenerator.findRelatedPaymentsForDelivery(del, allPays)
                .filter { !it.isAcknowledged }
                .forEach { unsettledPaymentIds.add(it.id) }
            repository.markRecordSeen("delivery", del.id, del.lastEditedAt)
        }
        if (unsettledPaymentIds.isNotEmpty()) {
            repository.acknowledgePayments(unsettledPaymentIds.toList())
            _userFeedbackMessage.value = "Cleared ${unsettledPaymentIds.size} payment(s) across ${selectedDels.size} delivery record(s)."
        } else {
            _userFeedbackMessage.value = "Selected deliveries have no pending payments to clear."
        }
    }

    fun deleteDeliveriesBulk(deliveryIds: Set<String>): Int {
        if (deliveryIds.isEmpty()) return 0
        if (!hasPermission(AppModule.DELIVERIES, PermissionAction.DELETE)) {
            _userFeedbackMessage.value = "Delete permission required."
            return 0
        }
        var deletedCount = 0
        deliveryIds.forEach { id ->
            if (repository.deleteDelivery(id)) deletedCount++
        }
        _userFeedbackMessage.value = if (deletedCount > 0) {
            "Deleted $deletedCount delivery record(s)."
        } else {
            "No deliveries could be deleted."
        }
        return deletedCount
    }

    fun approveExpensesBulk(expenseIds: Set<String>): Int {
        if (expenseIds.isEmpty()) return 0
        if (!hasPermission(AppModule.EXPENSES, PermissionAction.APPROVE)) {
            _userFeedbackMessage.value = "Approval permission required."
            return 0
        }
        var approvedCount = 0
        val targets = repository.filterVisibleExpenses(
            repository.expenses.value,
            repository.currentUser.value
        ).filter { it.id in expenseIds }
        targets.forEach { exp ->
            repository.markRecordSeen("expense", exp.id, exp.lastEditedAt)
            if (!exp.isAcknowledged) {
                repository.acknowledgeExpense(exp.id)
                approvedCount++
            }
        }
        _userFeedbackMessage.value = if (approvedCount > 0) {
            "Verified $approvedCount expense voucher(s)."
        } else {
            "Selected expenses are already verified."
        }
        return approvedCount
    }

    fun deleteExpensesBulk(expenseIds: Set<String>): Int {
        if (expenseIds.isEmpty()) return 0
        if (!hasPermission(AppModule.EXPENSES, PermissionAction.DELETE)) {
            _userFeedbackMessage.value = "Delete permission required."
            return 0
        }
        var deletedCount = 0
        expenseIds.forEach { id ->
            if (repository.deleteExpense(id)) deletedCount++
        }
        _userFeedbackMessage.value = if (deletedCount > 0) {
            "Deleted $deletedCount expense voucher(s)."
        } else {
            "No expenses could be deleted."
        }
        return deletedCount
    }

    fun updateExpense(expense: Expense): Boolean {
        val previous = repository.expenses.value.find { it.id == expense.id }
        val success = repository.updateExpense(expense)
        if (success) {
            _userFeedbackMessage.value = "Expense voucher updated successfully"
            if (previous != null) {
                offerUndo("Edited ${expense.voucherNumber} (Rs. ${expense.amount.toInt()})") {
                    repository.updateExpense(previous.copy(lastEditNote = "Undo edit"))
                }
            }
        } else {
            _userFeedbackMessage.value = "Failed to update expense (Admin permission required)"
        }
        return success
    }

    fun deletePayment(paymentId: String) {
        val snapshot = repository.payments.value.find { it.id == paymentId }
        if (repository.deletePayment(paymentId)) {
            _userFeedbackMessage.value = "Payment deleted & ledger recalculated"
            if (snapshot != null) {
                offerUndo("Deleted ${snapshot.receiptNumber} (${snapshot.customerName})") {
                    repository.restoreDeletedPayment(snapshot)
                }
            }
        }
    }

    fun findDuplicatePaymentClusters(
        paymentsList: List<Payment>? = null
    ): List<WaterPlantRepository.DuplicatePaymentCluster> {
        return repository.findDuplicatePaymentClusters(paymentsList ?: repository.payments.value)
    }

    fun cleanupDuplicatePaymentCluster(
        cluster: WaterPlantRepository.DuplicatePaymentCluster
    ): WaterPlantRepository.DuplicateCleanupResult {
        val result = repository.cleanupDuplicatePaymentClusters(listOf(cluster))
        _userFeedbackMessage.value = result.summaryMessage
        return result
    }

    fun cleanupAllDuplicatePaymentClusters(
        clusters: List<WaterPlantRepository.DuplicatePaymentCluster> = repository.findDuplicatePaymentClusters()
    ): WaterPlantRepository.DuplicateCleanupResult {
        val result = repository.cleanupDuplicatePaymentClusters(clusters)
        _userFeedbackMessage.value = result.summaryMessage
        return result
    }

    fun addExpenseCategory(
        name: String,
        urdu: String,
        type: ExpenseType = ExpenseType.OPEX,
        isInventoryCategory: Boolean = false
    ) {
        repository.addExpenseCategory(name, urdu, type, isInventoryCategory)
        val kind = if (isInventoryCategory) "Inventory" else "Non-Inventory"
        _userFeedbackMessage.value = "$kind category '$name' added"
    }

    fun deleteExpenseCategory(categoryId: String): Boolean {
        val success = repository.deleteExpenseCategory(categoryId)
        if (success) {
            _userFeedbackMessage.value = "Category deleted (existing stock items moved to Uncategorized)"
        }
        return success
    }

    fun getDailyCashSummary(date: String = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())): CashClosingSummary {
        return repository.getDailyCashSummary(date)
    }

    fun submitCashClosing(summary: CashClosingSummary, actualCash: Double, notes: String) {
        val closing = repository.submitCashClosing(summary, actualCash, notes)
        val diffText = if (closing.isBalanced) {
            "Perfect match!"
        } else {
            "Difference Rs. ${closing.difference.toInt()} sent to Admin for approval."
        }
        _userFeedbackMessage.value = "Daily cash closing submitted. $diffText"
        speakIfVoiceEnabled { speakCashClosingSaved() }
    }

    fun approveCashClosingDifference(closingId: String): Boolean {
        val ok = repository.approveCashClosingDifference(closingId)
        _userFeedbackMessage.value = if (ok) {
            "Cash closing difference approved — next day opens with actual drawer cash."
        } else {
            "Only Admin can approve cash closing differences."
        }
        return ok
    }

    fun rejectCashClosingDifference(closingId: String): Boolean {
        val ok = repository.rejectCashClosingDifference(closingId)
        _userFeedbackMessage.value = if (ok) {
            "Cash closing difference rejected — next day continues from expected cash."
        } else {
            "Only Admin can reject cash closing differences."
        }
        return ok
    }

    fun deleteCashClosing(closingId: String): Boolean {
        val ok = repository.deleteCashClosing(closingId)
        _userFeedbackMessage.value = if (ok) {
            "Past closing record deleted."
        } else {
            "Admin permission required to delete closing records."
        }
        return ok
    }

    fun clearPastCashClosings(beforeDate: String? = null): Int {
        val count = repository.clearPastCashClosings(beforeDate)
        _userFeedbackMessage.value = if (count > 0) {
            "Cleared $count past closing record(s)."
        } else {
            "No past closing records to clear."
        }
        return count
    }

    fun updatePayment(payment: Payment): Boolean {
        val previous = repository.payments.value.find { it.id == payment.id }
        val ok = repository.updatePayment(payment)
        if (ok) {
            _userFeedbackMessage.value = "Payment ${payment.receiptNumber} updated."
            if (previous != null) {
                offerUndo("Edited ${payment.receiptNumber} (${payment.customerName})") {
                    repository.updatePayment(previous)
                }
            }
        }
        return ok
    }

    fun getPrimaryAdminPhone(): String = repository.getPrimaryAdminPhone()

    fun adjustInventory(sizeId: String, full: Int, empty: Int, damaged: Int, reason: String) {
        repository.adjustBottleStock(sizeId, fullChange = full, emptyChange = empty, damagedChange = damaged, reason = reason)
        _userFeedbackMessage.value = "Inventory updated: $reason"
    }

    // -------------------------------------------------------------------------
    // BOTTLE FLEET & COST MANAGEMENT METHODS
    // -------------------------------------------------------------------------
    fun recordBottlePurchase(
        bottleSizeId: String,
        quantity: Int,
        unitCost: Double,
        supplierName: String,
        invoiceOrBillNo: String,
        notes: String
    ): String {
        val id = repository.recordBottlePurchase(
            bottleSizeId = bottleSizeId,
            quantity = quantity,
            unitCost = unitCost,
            supplierName = supplierName,
            invoiceOrBillNo = invoiceOrBillNo,
            notes = notes
        )
        _userFeedbackMessage.value = "Recorded purchase of $quantity new bottles."
        return id
    }

    fun recordBottleRefill(
        bottleSizeId: String,
        quantity: Int,
        refillCostPerBottle: Double,
        operatorName: String,
        notes: String
    ): Boolean {
        val success = repository.recordBottleRefill(
            bottleSizeId = bottleSizeId,
            quantity = quantity,
            refillCostPerBottle = refillCostPerBottle,
            operatorName = operatorName,
            notes = notes
        )
        if (success) {
            _userFeedbackMessage.value = "Recorded refill batch of $quantity bottles."
        }
        return success
    }

    fun updateBottleCostConfig(
        bottleSizeId: String,
        refillCost: Double,
        deliveryCost: Double,
        deliveryUnit: DeliveryUnit,
        packetPackagingQty: Int,
        isReturnableBottle: Boolean
    ): Boolean {
        val success = repository.updateBottleCostConfig(
            bottleSizeId = bottleSizeId,
            refillCost = refillCost,
            deliveryCost = deliveryCost,
            deliveryUnit = deliveryUnit,
            packetPackagingQty = packetPackagingQty,
            isReturnableBottle = isReturnableBottle
        )
        if (success) {
            _userFeedbackMessage.value = "Updated refill & delivery cost configuration."
        }
        return success
    }

    // -------------------------------------------------------------------------
    // RO PLANT GENERAL INVENTORY & SPARES METHODS
    // -------------------------------------------------------------------------
    fun addRoPlantItem(item: RoPlantItem): String {
        val id = repository.addRoPlantItem(item)
        _userFeedbackMessage.value = "Added '${item.name}' to RO Plant inventory."
        return id
    }

    fun updateRoPlantItem(item: RoPlantItem): Boolean {
        val success = repository.updateRoPlantItem(item)
        if (success) {
            _userFeedbackMessage.value = "Updated RO Plant item '${item.name}'."
        }
        return success
    }

    fun deleteRoPlantItem(itemId: String): Boolean {
        val success = repository.deleteRoPlantItem(itemId)
        if (success) {
            _userFeedbackMessage.value = "Item removed from catalog."
        }
        return success
    }

    fun recordRoItemAction(
        itemId: String,
        actionType: InventoryActionType,
        quantity: Double,
        unitCost: Double,
        employee: String,
        reasonOrPurpose: String,
        notes: String
    ): Boolean {
        val success = repository.recordRoItemAction(
            itemId = itemId,
            actionType = actionType,
            quantity = quantity,
            unitCost = unitCost,
            employee = employee,
            reasonOrPurpose = reasonOrPurpose,
            notes = notes
        )
        if (success) {
            _userFeedbackMessage.value = "Recorded ${actionType.label}: ${quantity} units."
        }
        return success
    }

    // Dashboard Statistics
    val dashboardStats = combine(
        deliveries,
        payments,
        expenses,
        customers,
        inventory
    ) { dels, pays, exps, custs, invs ->
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        val todayDeliveries = dels.filter { it.date == today }
        val todaySales = todayDeliveries.sumOf { it.totalAmount }
        val todayCashCollected = pays.filter { it.date == today && it.paymentMethod.isCash }.sumOf { it.amount } +
                todayDeliveries.filter { it.paymentMethod == "Cash" }.sumOf { it.paymentCollected }
        val todayDigitalCollected = pays.filter { it.date == today && !it.paymentMethod.isCash }.sumOf { it.amount }

        val totalDelivered19L = todayDeliveries.flatMap { it.items }.filter { it.bottleSizeId == "size_19l" }.sumOf { it.quantity }
        val totalDeliveredOther = todayDeliveries.flatMap { it.items }.filter { it.bottleSizeId != "size_19l" }.sumOf { it.quantity }
        val totalEmptyCollected = todayDeliveries.sumOf { it.totalEmptyCollected }

        val todayExpenses = exps.filter { it.date == today }.sumOf { it.amount }
        val estimatedProfit = todaySales - todayExpenses

        val totalReceivables = custs.sumOf { cust ->
            val due = getCustomerTotalDue(cust)
            if (due > 0.0) due else 0.0
        }
        val activeCustomerCount = custs.count { it.active }

        val totalBottlesAtPlant = invs.sumOf { it.totalPlantBottles }
        val totalBottlesWithCustomers = invs.sumOf { it.withCustomers }
        val totalDamagedBottles = invs.sumOf { it.damaged }

        DashboardStats(
            todaySales = todaySales,
            todayCashCollected = todayCashCollected,
            todayDigitalCollected = todayDigitalCollected,
            todayTotalCollected = todayCashCollected + todayDigitalCollected,
            todayExpenses = todayExpenses,
            estimatedProfit = estimatedProfit,
            deliveryCount = todayDeliveries.size,
            delivered19L = totalDelivered19L,
            deliveredOther = totalDeliveredOther,
            emptyBottlesCollected = totalEmptyCollected,
            totalReceivables = totalReceivables,
            activeCustomers = activeCustomerCount,
            bottlesAtPlant = totalBottlesAtPlant,
            bottlesWithCustomers = totalBottlesWithCustomers,
            totalDamagedBottles = totalDamagedBottles
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        DashboardStats()
    )

    fun generateCustomerStatement(customer: Customer): String {
        val unpaidInvs = repository.getUnpaidInvoicesForCustomer(customer.id)
        val allocations = repository.getCustomerBottleAllocations(customer.id)
        val sb = StringBuilder()
        sb.appendLine("AAB E BARAAN RO PLANT")
        sb.appendLine("Customer Statement")
        sb.appendLine("--------------------------------")
        sb.appendLine("Customer: ${customer.name} (${customer.customerCode})")
        if (customer.address.isNotBlank()) sb.appendLine("Address: ${customer.address}")
        sb.appendLine("Total Outstanding: Rs. ${customer.currentBalance.toInt()}")
        sb.appendLine("Empty Bottles Owed: ${customer.emptyBottlesOwed} bottles")
        val broken = allocations.sumOf { it.damagedCount }
        if (broken > 0) {
            sb.appendLine("Damaged / Broken Bottles: $broken bottles")
        }
        sb.appendLine("--------------------------------")
        if (unpaidInvs.isNotEmpty()) {
            sb.appendLine("Pending Invoices:")
            unpaidInvs.forEach { inv ->
                sb.appendLine("• ${inv.invoiceNumber} (${inv.date}): Rs. ${inv.balanceDue.toInt()}")
            }
            sb.appendLine("--------------------------------")
        }
        sb.appendLine("JazakAllah Khair!")
        return sb.toString()
    }

    fun generateCustomerLedgerText(
        customer: Customer,
        startDate: String,
        endDate: String,
        periodDeliveries: List<Delivery>,
        periodPayments: List<Payment>
    ): String {
        val s = minOf(startDate, endDate)
        val e = maxOf(startDate, endDate)
        val rangeLabel = if (s == e) s else "$s to $e"
        val totalDelivered = periodDeliveries.sumOf { it.totalAmount }
        val totalPaid = periodPayments.sumOf { it.amount }
        val sb = StringBuilder()
        sb.appendLine("AAB E BARAAN RO PLANT")
        sb.appendLine("Customer Ledger — $rangeLabel")
        sb.appendLine("================================")
        sb.appendLine("Customer: ${customer.name} (${customer.customerCode})")
        sb.appendLine("--------------------------------")
        sb.appendLine("DELIVERIES (${periodDeliveries.size}):")
        if (periodDeliveries.isEmpty()) {
            sb.appendLine("  No deliveries in selected range.")
        } else {
            periodDeliveries.sortedWith(compareBy<Delivery> { it.date }.thenBy { it.createdAt })
                .forEachIndexed { idx, del ->
                    val itemsStr = del.items.joinToString(", ") { "${it.quantity}x ${it.bottleName}" }
                    sb.appendLine("${idx + 1}. ${del.date} | ${del.deliveryNumber} | $itemsStr | Rs. ${del.totalAmount.toInt()}")
                }
        }
        sb.appendLine("Total Delivered: Rs. ${totalDelivered.toInt()}")
        sb.appendLine("--------------------------------")
        sb.appendLine("PAYMENTS (${periodPayments.size}):")
        if (periodPayments.isEmpty()) {
            sb.appendLine("  No payments in selected range.")
        } else {
            periodPayments.sortedWith(compareBy<Payment> { it.date }.thenBy { it.createdAt })
                .forEachIndexed { idx, pay ->
                    sb.appendLine("${idx + 1}. ${pay.date} | ${pay.receiptNumber} | ${pay.paymentMethod.label} | Rs. ${pay.amount.toInt()}")
                }
        }
        sb.appendLine("Total Paid: Rs. ${totalPaid.toInt()}")
        sb.appendLine("--------------------------------")
        sb.appendLine("Period Net (Delivered - Paid): Rs. ${(totalDelivered - totalPaid).toInt()}")
        sb.appendLine("Current Total Balance: Rs. ${customer.currentBalance.toInt()}")
        sb.appendLine("================================")
        return sb.toString()
    }

    /**
     * Standardized plain-text report for Daily / Weekly / Monthly sharing:
     * Brand Name -> Report Type + Date -> One-line Customer Deliveries (Qty, Bill, Paid, Bal)
     * -> Old Delivery Payments (only previous deliveries paid in this period) -> Expenses.
     */
    fun generatePeriodTextReport(
        periodLabel: String,
        dateLabel: String,
        periodDeliveries: List<Delivery>,
        periodPayments: List<Payment>,
        periodExpenses: List<Expense>,
        cashClosingSummary: CashClosingSummary? = null,
        submittedCashClosing: CashClosing? = null
    ): String {
        val allDeliveries = deliveries.value
        val periodDeliveryKeys = buildSet {
            periodDeliveries.forEach { d ->
                add(d.id)
                if (d.invoiceId.isNotBlank()) add(d.invoiceId)
                add("inv_${d.id}")
            }
        }
        val deliveryByKey = buildMap<String, Delivery> {
            allDeliveries.forEach { d ->
                put(d.id, d)
                if (d.invoiceId.isNotBlank()) put(d.invoiceId, d)
                put("inv_${d.id}", d)
            }
        }

        val totalSales = periodDeliveries.sumOf { it.totalAmount }
        val totalBottles = periodDeliveries.sumOf { it.totalFullDelivered }
        var totalPeriodDeliveryPaid = 0.0
        var totalPeriodDeliveryBal = 0.0
        val totalExpenseAmount = periodExpenses.sumOf { it.amount }

        val sb = StringBuilder()
        sb.appendLine("AAB E BARAAN RO PLANT")
        sb.appendLine("$periodLabel — $dateLabel")
        sb.appendLine("================================")

        // 1. Customer-wise Deliveries (One clean line per customer: Name | Qty | Bill | Paid | Bal)
        sb.appendLine("DELIVERIES (Customer-wise):")
        if (periodDeliveries.isEmpty()) {
            sb.appendLine("  No deliveries recorded.")
        } else {
            val groupedDels = periodDeliveries.groupBy { it.customerName.ifBlank { "Walk-in Customer" } }
            var idx = 1
            groupedDels.forEach { (custName, dels) ->
                val custQty = dels.sumOf { it.totalFullDelivered }
                val custBill = dels.sumOf { it.totalAmount }
                val custPaid = dels.sumOf { d ->
                    val linkedPaid = periodPayments.sumOf { p ->
                        p.allocations.filter { alloc ->
                            (d.invoiceId.isNotBlank() && alloc.invoiceId == d.invoiceId) ||
                                alloc.invoiceId == d.id ||
                                alloc.invoiceId == "inv_${d.id}"
                        }.sumOf { it.allocatedAmount }
                    }
                    maxOf(d.paymentCollected, linkedPaid).coerceAtMost(d.totalAmount)
                }
                val custBal = (custBill - custPaid).coerceAtLeast(0.0)
                totalPeriodDeliveryPaid += custPaid
                totalPeriodDeliveryBal += custBal
                sb.appendLine(
                    "$idx. $custName | Qty: $custQty | Bill: Rs.${custBill.toInt()} | Paid: Rs.${custPaid.toInt()} | Bal: Rs.${custBal.toInt()}"
                )
                idx++
            }
        }
        sb.appendLine(
            "Total: $totalBottles Btl | Bill: Rs.${totalSales.toInt()} | Paid: Rs.${totalPeriodDeliveryPaid.toInt()} | Bal: Rs.${totalPeriodDeliveryBal.toInt()}"
        )
        sb.appendLine("--------------------------------")

        // 2. Old Delivery Payments ONLY (payments received in this period against earlier deliveries)
        data class OldPaymentEntry(
            val customerName: String,
            val deliveryRef: String,
            val amount: Double,
            val mode: String
        )

        val periodCustomerIds = periodDeliveries.map { it.customerId }.filter { it.isNotBlank() }.toSet()
        val oldDeliveryPayments = buildList {
            periodPayments.forEach { p ->
                val modeShort = p.paymentMethod.label.substringBefore(" (")
                if (p.allocations.isNotEmpty()) {
                    // Check each allocation — include ONLY allocations pointing to OLD deliveries (not in periodDeliveries)
                    val oldAllocs = p.allocations.filter { it.invoiceId !in periodDeliveryKeys }
                    oldAllocs.forEach { alloc ->
                        val oldDel = deliveryByKey[alloc.invoiceId]
                        val ref = if (oldDel != null) {
                            "${oldDel.deliveryNumber.ifBlank { oldDel.id.take(8) }} (${oldDel.date})"
                        } else {
                            alloc.invoiceNumber.ifBlank { "Prev Bill" }
                        }
                        add(
                            OldPaymentEntry(
                                customerName = p.customerName.ifBlank { "Customer" },
                                deliveryRef = ref,
                                amount = alloc.allocatedAmount,
                                mode = modeShort
                            )
                        )
                    }
                } else {
                    // Unallocated payment: include ONLY if it's NOT already covered by this customer's period delivery spot collection
                    val custPeriodPaid = periodDeliveries
                        .filter { it.customerId == p.customerId || it.customerName.equals(p.customerName, ignoreCase = true) }
                        .sumOf { it.paymentCollected }
                    val isOldRecovery = p.customerId !in periodCustomerIds || custPeriodPaid <= 0.0
                    if (isOldRecovery) {
                        val ref = p.notes.trim().ifBlank { "Previous Balance" }
                        add(
                            OldPaymentEntry(
                                customerName = p.customerName.ifBlank { "Customer" },
                                deliveryRef = ref,
                                amount = p.amount,
                                mode = modeShort
                            )
                        )
                    }
                }
            }
        }

        if (oldDeliveryPayments.isNotEmpty()) {
            sb.appendLine("OLD DELIVERY PAYMENTS (Previous Recovery):")
            oldDeliveryPayments.forEachIndexed { idx, entry ->
                sb.appendLine(
                    "${idx + 1}. ${entry.customerName} | ${entry.deliveryRef} | Paid: Rs.${entry.amount.toInt()} (${entry.mode})"
                )
            }
            sb.appendLine("Total Old Recovery: Rs.${oldDeliveryPayments.sumOf { it.amount }.toInt()}")
            sb.appendLine("--------------------------------")
        }

        // 3. Expenses
        sb.appendLine("EXPENSES:")
        if (periodExpenses.isEmpty()) {
            sb.appendLine("  No expenses recorded.")
        } else {
            periodExpenses.forEachIndexed { idx, exp ->
                val descPart = if (exp.description.isNotBlank()) " (${exp.description})" else ""
                val srcTag = if (exp.paymentSource == PaymentSource.PAY_FROM_INVESTMENT) "Investment" else "From Sale"
                sb.appendLine("${idx + 1}. ${exp.categoryName}$descPart — Rs. ${exp.amount.toInt()} [$srcTag]")
            }
        }
        sb.appendLine("Total Expenses: Rs. ${totalExpenseAmount.toInt()}")

        // 4. Daily Cash Closing Summary (when included for Daily Report)
        if (cashClosingSummary != null) {
            fun fmtRs(value: Double): String {
                val rounded = kotlin.math.round(kotlin.math.abs(value)).toLong()
                return if (value < -0.01) "-Rs. $rounded" else "Rs. $rounded"
            }
            val cashInTotal = cashClosingSummary.customerCashCollected + cashClosingSummary.otherCashIncome
            val cashExpTotal = cashClosingSummary.liveAllCashExpenses + cashClosingSummary.cashRefunds
            val expBreakdown = if (cashClosingSummary.liveCapexCashExpenses > 0.0) {
                " (OPEX: Rs. ${kotlin.math.round(cashClosingSummary.liveOpexCashExpenses).toLong()}, CAPEX: Rs. ${kotlin.math.round(cashClosingSummary.liveCapexCashExpenses).toLong()})"
            } else ""

            sb.appendLine("--------------------------------")
            sb.appendLine("CASH CLOSING:")
            sb.appendLine("Last Day Cash in Hand: ${fmtRs(cashClosingSummary.openingCash)}")
            sb.appendLine("Today Cash Collected: +Rs. ${kotlin.math.round(cashInTotal).toLong()}")
            sb.appendLine("Today Expenses Minus: -Rs. ${kotlin.math.round(cashExpTotal).toLong()}$expBreakdown")
            sb.appendLine("Cash in Hand: ${fmtRs(cashClosingSummary.liveCashInHand)}")
            if (submittedCashClosing != null) {
                val diffLabel = when {
                    submittedCashClosing.isBalanced -> "Balanced"
                    submittedCashClosing.isShortage -> "Short Rs. ${kotlin.math.round(kotlin.math.abs(submittedCashClosing.difference)).toLong()}"
                    else -> "Extra Rs. ${kotlin.math.round(submittedCashClosing.difference).toLong()}"
                }
                sb.appendLine("Actual Counted Cash: ${fmtRs(submittedCashClosing.actualClosingCash)} ($diffLabel)")
            }
        }

        sb.appendLine("================================")
        return sb.toString()
    }

    fun getMonthVsMonthGrowthReport(
        referenceDate: String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    ): WaterPlantRepository.MonthVsMonthGrowthComparison {
        return repository.getMonthVsMonthGrowthComparison(referenceDate)
    }

    fun formatMonthVsMonthGrowthBlock(
        referenceDate: String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    ): String {
        val cmp = repository.getMonthVsMonthGrowthComparison(referenceDate)
        val salesArrow = if (cmp.salesDiffAmount >= 0.0) "▲ +" else "▼ -"
        val salesPctStr = cmp.salesChangePercent?.let {
            val sign = if (it >= 0.0) "+" else ""
            " (${sign}${String.format(Locale.US, "%.1f", it)}%)"
        } ?: if (cmp.currentMonthSales > 0.0) " (New)" else ""

        return buildString {
            appendLine()
            appendLine("📈 *MONTH-VS-MONTH GROWTH COMPARISON*")
            appendLine("(${cmp.currentMonthLabel} vs ${cmp.previousMonthLabel})")
            appendLine("--------------------------------")
            appendLine("• This Month Sales: Rs. ${cmp.currentMonthSales.toInt()}")
            appendLine("• Last Month Sales: Rs. ${cmp.previousMonthSales.toInt()}")
            appendLine("• Growth / Change: ${salesArrow}Rs. ${kotlin.math.abs(cmp.salesDiffAmount).toInt()}$salesPctStr")
            if (cmp.topAreaName != "N/A" && cmp.topAreaSales > 0.0) {
                val areaDiff = cmp.topAreaSales - cmp.topAreaPrevSales
                val areaSign = if (areaDiff >= 0.0) "+" else "-"
                appendLine("• Top Profitable Area: ${cmp.topAreaName} (Est. Profit Rs. ${cmp.topAreaProfit.toInt()} | Sales Rs. ${cmp.topAreaSales.toInt()}, ${areaSign}Rs. ${kotlin.math.abs(areaDiff).toInt()} vs last mo)")
            } else {
                appendLine("• Top Profitable Area: No area sales recorded yet")
            }
            if (cmp.spikeDiffAmount > 0.0 && cmp.topSpikeExpenseCategory != "None") {
                val spikePctText = cmp.spikePercent?.let { " (+${String.format(Locale.US, "%.0f", it)}%)" } ?: " (New)"
                appendLine("• Expense Spike Alert: ${cmp.topSpikeExpenseCategory} — Rs. ${cmp.spikeCurrentAmount.toInt()} vs Rs. ${cmp.spikePreviousAmount.toInt()} (+Rs. ${cmp.spikeDiffAmount.toInt()}$spikePctText)")
            } else {
                appendLine("• Expense Spike Alert: Expenses well controlled vs last month")
            }
            appendLine("================================")
        }
    }

    // 1. Daily Text Report (Customer-wise Deliveries, Customer-wise Payments, Expenses, Cash Closing + Month-vs-Month Growth)
    fun generateDailyReportSummary(): String {
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val dateDisplay = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date())
        val todayDeliveries = deliveries.value.filter { it.date == today }
        val todayPayments = payments.value.filter { it.date == today }
        val todayExpenses = expenses.value.filter { it.date == today }
        val todayCashSummary = repository.getDailyCashSummary(today)
        val todaySubmittedClosing = cashClosings.value
            .filter { it.date == today }
            .maxByOrNull { it.closedAt }
        val baseReport = generatePeriodTextReport(
            periodLabel = "Daily Report",
            dateLabel = dateDisplay,
            periodDeliveries = todayDeliveries,
            periodPayments = todayPayments,
            periodExpenses = todayExpenses,
            cashClosingSummary = todayCashSummary,
            submittedCashClosing = todaySubmittedClosing
        )
        return baseReport + formatMonthVsMonthGrowthBlock(today)
    }

    // 2. Weekly Text Report (Last 7 Days — Customer-wise Deliveries, Customer-wise Payments, Expenses)
    fun generateWeeklyReportSummary(): String {
        val isoFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val displayFormat = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
        val endCal = Calendar.getInstance()
        val endIso = isoFormat.format(endCal.time)
        val endLabel = displayFormat.format(endCal.time)
        val startCal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -6) }
        val startIso = isoFormat.format(startCal.time)
        val startLabel = displayFormat.format(startCal.time)

        val weekDeliveries = deliveries.value.filter { it.date in startIso..endIso }
        val weekPayments = payments.value.filter { it.date in startIso..endIso }
        val weekExpenses = expenses.value.filter { it.date in startIso..endIso }
        return generatePeriodTextReport(
            periodLabel = "Weekly Report",
            dateLabel = "$startLabel - $endLabel",
            periodDeliveries = weekDeliveries,
            periodPayments = weekPayments,
            periodExpenses = weekExpenses
        )
    }

    // 3. Monthly Text Report (Current Month — Customer-wise Deliveries, Customer-wise Payments, Expenses)
    fun generateMonthlyReportSummary(): String {
        val monthPrefix = SimpleDateFormat("yyyy-MM", Locale.US).format(Date())
        val monthDisplay = SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(Date())
        val monthDeliveries = deliveries.value.filter { it.date.startsWith(monthPrefix) }
        val monthPayments = payments.value.filter { it.date.startsWith(monthPrefix) }
        val monthExpenses = expenses.value.filter { it.date.startsWith(monthPrefix) }
        return generatePeriodTextReport(
            periodLabel = "Monthly Report",
            dateLabel = monthDisplay,
            periodDeliveries = monthDeliveries,
            periodPayments = monthPayments,
            periodExpenses = monthExpenses
        )
    }

    // ==========================================
    // BACKUP & RESTORE OPERATIONS
    // ==========================================

    fun backupNow(notes: String = "", onResult: (Boolean, String) -> Unit = { _, _ -> }) {
        repository.backupNow(notes) { success, msg ->
            _userFeedbackMessage.value = msg
            onResult(success, msg)
        }
    }

    fun toggleAutoBackup(enabled: Boolean) {
        repository.toggleAutoBackup(enabled)
    }

    fun verifyBackupJson(jsonString: String): BackupVerificationReport {
        return repository.verifyBackupPayload(jsonString)
    }

    fun restoreFromVerifiedBackup(
        backupData: PlantBackupData,
        requireSafety: Boolean = true,
        onComplete: (Boolean, String) -> Unit
    ) {
        repository.restoreFromBackup(backupData, requireSafety) { success, msg ->
            _userFeedbackMessage.value = msg
            onComplete(success, msg)
        }
    }

    fun fetchCloudBackups(onResult: (List<BackupMetadata>) -> Unit) {
        repository.fetchCloudBackups(onResult)
    }

    fun fetchCloudBackupData(backupId: String, onResult: (PlantBackupData?) -> Unit) {
        repository.fetchCloudBackupData(backupId, onResult)
    }

    fun computeSparkStorageHealthReport(): com.example.util.SparkStorageHealthReport {
        return repository.computeSparkStorageHealthReport()
    }

    fun optimizeCloudStorageSafely(onResult: (com.example.util.CloudOptimizationResult) -> Unit) {
        repository.optimizeCloudStorageSafely { result ->
            _userFeedbackMessage.value = result.message
            onResult(result)
        }
    }

    fun exportBackupFile(backupId: String): java.io.File? {
        return repository.exportLocalBackupFile(backupId)
    }

    fun generateCsvExport(collectionType: String): java.io.File? {
        return repository.generateCsvExport(collectionType)
    }

    fun generateCompleteExcelExport(
        fromDate: String? = null,
        toDate: String? = null
    ): java.io.File? {
        return repository.generateCompleteExcelExport(fromDate = fromDate, toDate = toDate)
    }

    fun markDeliveryAsPaid(
        deliveryId: String,
        amountPaid: Double? = null,
        method: PaymentMethod = PaymentMethod.CASH,
        paymentDate: String? = null,
        discount: Double = 0.0
    ): Boolean {
        val success = repository.markDeliveryAsPaid(deliveryId, amountPaid, method, paymentDate, discount)
        if (success) {
            _userFeedbackMessage.value = if (discount > 0.0) {
                "Payment marked as paid (Discount Rs. ${discount.toInt()})."
            } else {
                "Payment marked as paid for delivery."
            }
            speakIfVoiceEnabled { speakPaymentReceived(amountPaid ?: 0.0) }
        }
        return success
    }

    fun recordDailyPlantExpense(
        categoryId: String,
        categoryName: String,
        description: String,
        amount: Double,
        paymentMethod: PaymentMethod = PaymentMethod.CASH,
        payee: String = "",
        notes: String = "",
        date: String? = null
    ): Expense {
        val exp = repository.recordDailyPlantExpense(
            categoryId = categoryId,
            categoryName = categoryName,
            description = description,
            amount = amount,
            paymentMethod = paymentMethod,
            payee = payee,
            notes = notes,
            date = date
        )
        _userFeedbackMessage.value = "Recorded $categoryName: Rs. ${amount.toInt()}"
        speakIfVoiceEnabled { speakExpenseSaved(amount) }
        return exp
    }

    fun editBottleStock(
        bottleSizeId: String,
        full: Int,
        empty: Int,
        damaged: Int,
        withStaff: Int = 0,
        withCustomers: Int = 0,
        reason: String = "Manual Edit"
    ): Boolean {
        val success = repository.editBottleStock(bottleSizeId, full, empty, damaged, withStaff, withCustomers, reason)
        if (success) {
            _userFeedbackMessage.value = "Stock updated successfully."
        }
        return success
    }

    fun deleteBottleStock(bottleSizeId: String): Boolean {
        val success = repository.deleteBottleStock(bottleSizeId)
        if (success) {
            _userFeedbackMessage.value = "Stock record deleted."
        }
        return success
    }

    fun editRoPlantItem(item: RoPlantItem): Boolean {
        val success = repository.editRoPlantItem(item)
        if (success) {
            _userFeedbackMessage.value = "RO item updated."
        }
        return success
    }

    fun clearAllStock(): Boolean {
        val success = repository.clearAllStock()
        if (success) {
            _userFeedbackMessage.value = "All warehouse stock reset to 0."
        }
        return success
    }

    fun clearAllDeliveriesAndExpenses(): Boolean {
        val success = repository.clearAllDeliveriesAndExpenses()
        if (success) {
            _userFeedbackMessage.value = "Deliveries and expenses cleared."
        }
        return success
    }

    // =============================================================
    // COMPLETE REBUILT STOCK & COST VIEWMODEL METHODS
    // =============================================================

    fun addNewBottleSize(
        name: String,
        purchaseRate: Double,
        packQty: Int,
        uom: String,
        openingStock: Int,
        usageType: BottleUsageType,
        defaultRefillPrice: Double,
        salePrice: Double,
        customUsageType: String = "",
        capacityLitres: Double? = null,
        depositAmount: Double = 0.0,
        categoryName: String = "Bottle Purchase",
        onSuccess: (() -> Unit)? = null
    ): String {
        val newId = repository.addNewBottleSize(
            name = name,
            purchaseRate = purchaseRate,
            packQty = packQty,
            uom = uom,
            openingStock = openingStock,
            usageType = usageType,
            defaultRefillPrice = defaultRefillPrice,
            salePrice = salePrice,
            customUsageType = customUsageType,
            capacityLitres = capacityLitres,
            depositAmount = depositAmount,
            categoryName = categoryName
        )
        if (newId.isNotBlank()) {
            _userFeedbackMessage.value = "New bottle size added successfully."
            onSuccess?.invoke()
        }
        return newId
    }

    fun updateBottleSizeDetails(
        bottleSizeId: String,
        name: String,
        capacityLitres: Double,
        usageType: BottleUsageType,
        defaultRefillPrice: Double,
        purchaseCost: Double,
        depositAmount: Double,
        uom: String,
        categoryName: String? = null,
        onResult: ((Boolean, String) -> Unit)? = null
    ) {
        val (success, message) = repository.updateBottleSizeDetails(
            bottleSizeId = bottleSizeId,
            name = name,
            capacityLitres = capacityLitres,
            usageType = usageType,
            defaultRefillPrice = defaultRefillPrice,
            purchaseCost = purchaseCost,
            depositAmount = depositAmount,
            uom = uom,
            categoryName = categoryName
        )
        _userFeedbackMessage.value = message
        onResult?.invoke(success, message)
    }

    fun refillBottleStock(
        bottleSizeId: String,
        quantity: Int,
        purchaseDate: String,
        supplierName: String,
        unitPurchaseRate: Double,
        notes: String,
        paymentSource: PaymentSource = PaymentSource.PAY_FROM_SALE,
        paymentMode: StockPaymentMode = StockPaymentMode.CASH,
        onResult: ((Boolean, String) -> Unit)? = null
    ) {
        val (success, message) = repository.refillBottleStock(
            bottleSizeId = bottleSizeId,
            quantity = quantity,
            purchaseDate = purchaseDate,
            supplierName = supplierName,
            unitPurchaseRate = unitPurchaseRate,
            notes = notes,
            paymentSource = paymentSource,
            paymentMode = paymentMode
        )
        _userFeedbackMessage.value = message
        onResult?.invoke(success, message)
    }

    fun refillSingleUseBatch(
        bottleSizeId: String,
        quantity: Int,
        date: String,
        notes: String,
        onResult: ((Boolean, String) -> Unit)? = null
    ) {
        val (success, message) = repository.refillSingleUseBatch(bottleSizeId, quantity, date, notes)
        _userFeedbackMessage.value = message
        onResult?.invoke(success, message)
    }

    fun refillSingleUseBatchWithConversion(
        bottleSizeId: String,
        refillQuantity: Int,
        packetSize: Int,
        damagedQuantity: Int,
        date: String,
        notes: String,
        containerType: PackContainerType = PackContainerType.PACKET,
        returnLooseToInUse: Boolean = false,
        onResult: ((Boolean, String) -> Unit)? = null
    ) {
        val (success, message) = repository.refillSingleUseBatchWithConversion(
            bottleSizeId = bottleSizeId,
            refillQuantity = refillQuantity,
            packetSize = packetSize,
            damagedQuantity = damagedQuantity,
            date = date,
            notes = notes,
            containerType = containerType,
            returnLooseToInUse = returnLooseToInUse
        )
        _userFeedbackMessage.value = message
        onResult?.invoke(success, message)
    }

    fun recordBottleLossOrDamage(
        source: BottleLossSource,
        bottleSizeId: String,
        quantity: Int,
        date: String,
        remarks: String,
        customerId: String? = null,
        onResult: ((Boolean, String) -> Unit)? = null
    ) {
        val (success, message) = repository.recordBottleLossOrDamage(
            source = source,
            bottleSizeId = bottleSizeId,
            quantity = quantity,
            date = date,
            remarks = remarks,
            customerId = customerId
        )
        _userFeedbackMessage.value = message
        onResult?.invoke(success, message)
    }

    fun issueBottleStock(
        bottleSizeId: String,
        target: BottleIssueTarget,
        customerId: String?,
        quantity: Int,
        issueDate: String,
        deposit: Double,
        notes: String,
        onResult: ((Boolean, String) -> Unit)? = null
    ) {
        val (success, message) = repository.issueBottleStock(bottleSizeId, target, customerId, quantity, issueDate, deposit, notes)
        _userFeedbackMessage.value = message
        onResult?.invoke(success, message)
    }

    fun returnCustomerBottleStock(
        customerId: String,
        bottleSizeId: String,
        quantity: Int,
        returnDate: String,
        notes: String,
        onResult: ((Boolean, String) -> Unit)? = null
    ) {
        val (success, message) = repository.returnCustomerBottleStock(customerId, bottleSizeId, quantity, returnDate, notes)
        _userFeedbackMessage.value = message
        onResult?.invoke(success, message)
    }

    fun recordCustomerDamageStock(
        customerId: String,
        bottleSizeId: String,
        damagedQuantity: Int,
        date: String,
        remarks: String,
        onResult: ((Boolean, String) -> Unit)? = null
    ) {
        val (success, message) = repository.recordCustomerDamageStock(customerId, bottleSizeId, damagedQuantity, date, remarks)
        _userFeedbackMessage.value = message
        onResult?.invoke(success, message)
    }

    fun consumeOneTimeBottles(
        bottleSizeId: String,
        quantity: Int,
        date: String,
        notes: String,
        onResult: ((Boolean, String) -> Unit)? = null
    ) {
        val (success, message) = repository.consumeOneTimeBottles(bottleSizeId, quantity, date, notes)
        _userFeedbackMessage.value = message
        onResult?.invoke(success, message)
    }

    fun deleteOrArchiveBottleSize(
        bottleSizeId: String,
        onResult: ((Boolean, String) -> Unit)? = null
    ) {
        val (success, message) = repository.deleteOrArchiveBottleSize(bottleSizeId)
        _userFeedbackMessage.value = message
        onResult?.invoke(success, message)
    }

    fun forceDeleteBottleSize(
        bottleSizeId: String,
        onResult: ((Boolean, String) -> Unit)? = null
    ) {
        val (success, message) = repository.forceDeleteBottleSize(bottleSizeId)
        _userFeedbackMessage.value = message
        onResult?.invoke(success, message)
    }

    fun deleteBottleMovement(movementId: String): Boolean {
        val success = repository.deleteBottleMovement(movementId)
        if (success) _userFeedbackMessage.value = "Movement record deleted."
        return success
    }

    fun clearAllBottleMovements(): Boolean {
        val success = repository.clearAllBottleMovements()
        if (success) _userFeedbackMessage.value = "All stock movement logs cleared."
        return success
    }

    fun deleteMaterialTransaction(txId: String): Boolean {
        val success = repository.deleteMaterialTransaction(txId)
        if (success) _userFeedbackMessage.value = "Material transaction record deleted."
        return success
    }

    fun clearAllMaterialTransactions(): Boolean {
        val success = repository.clearAllMaterialTransactions()
        if (success) _userFeedbackMessage.value = "All material transfer records cleared."
        return success
    }

    fun addFactoryMaterial(
        material: FactoryMaterial,
        onSuccess: (() -> Unit)? = null
    ): String {
        val id = repository.addFactoryMaterial(material)
        if (id.isNotBlank()) {
            _userFeedbackMessage.value = "Material added successfully."
            onSuccess?.invoke()
        }
        return id
    }

    fun updateFactoryMaterial(
        material: FactoryMaterial,
        onSuccess: (() -> Unit)? = null
    ) {
        repository.updateFactoryMaterial(material)
        _userFeedbackMessage.value = "Material updated."
        onSuccess?.invoke()
    }

    fun issueFactoryMaterial(
        materialId: String,
        category: MaterialIssueCategory,
        quantity: Double,
        date: String,
        responsiblePerson: String,
        remarks: String,
        onResult: ((Boolean, String) -> Unit)? = null
    ) {
        val (success, message) = repository.issueFactoryMaterial(materialId, category, quantity, date, responsiblePerson, remarks)
        _userFeedbackMessage.value = message
        onResult?.invoke(success, message)
    }

    fun refillFactoryMaterial(
        materialId: String,
        quantity: Double,
        purchaseRate: Double,
        date: String,
        supplierName: String,
        invoiceNo: String,
        notes: String,
        paymentSource: PaymentSource = PaymentSource.PAY_FROM_SALE,
        paymentMode: StockPaymentMode = StockPaymentMode.CASH,
        onResult: ((Boolean, String) -> Unit)? = null
    ) {
        val (success, message) = repository.refillFactoryMaterial(
            materialId = materialId,
            quantity = quantity,
            purchaseRate = purchaseRate,
            date = date,
            supplierName = supplierName,
            invoiceNo = invoiceNo,
            notes = notes,
            paymentSource = paymentSource,
            paymentMode = paymentMode
        )
        _userFeedbackMessage.value = message
        onResult?.invoke(success, message)
    }

    fun recordMaterialDamageOrMalfunction(
        materialId: String,
        actionType: MaterialActionType,
        quantity: Double,
        date: String,
        remarks: String,
        onResult: ((Boolean, String) -> Unit)? = null
    ) {
        val (success, message) = repository.recordMaterialDamageOrMalfunction(
            materialId = materialId,
            actionType = actionType,
            quantity = quantity,
            date = date,
            remarks = remarks
        )
        _userFeedbackMessage.value = message
        onResult?.invoke(success, message)
    }

    fun deleteOrArchiveFactoryMaterial(
        materialId: String,
        onResult: ((Boolean, String) -> Unit)? = null
    ) {
        val (success, message) = repository.deleteOrArchiveFactoryMaterial(materialId)
        _userFeedbackMessage.value = message
        onResult?.invoke(success, message)
    }

    fun saveBottleCosting(
        record: BottleCostingRecord,
        onResult: ((Boolean, String) -> Unit)? = null
    ) {
        val (success, message) = repository.saveBottleCosting(record)
        _userFeedbackMessage.value = message
        onResult?.invoke(success, message)
    }

    fun deleteBottleCosting(
        costingId: String,
        onResult: ((Boolean, String) -> Unit)? = null
    ) {
        val (success, message) = repository.deleteBottleCosting(costingId)
        _userFeedbackMessage.value = message
        onResult?.invoke(success, message)
    }

    fun addMonthlyRecurringExpense(
        expense: MonthlyRecurringExpense,
        onResult: ((Boolean, String) -> Unit)? = null
    ) {
        val (success, message) = repository.addMonthlyRecurringExpense(expense)
        _userFeedbackMessage.value = message
        onResult?.invoke(success, message)
    }

    fun deleteMonthlyRecurringExpense(
        expenseId: String,
        onResult: ((Boolean, String) -> Unit)? = null
    ) {
        val (success, message) = repository.deleteMonthlyRecurringExpense(expenseId)
        _userFeedbackMessage.value = message
        onResult?.invoke(success, message)
    }

    fun getMonthlyFinancialSummary(month: String): MonthlyFinancialSummary {
        return repository.getMonthlyFinancialSummary(month)
    }

    fun getMonthlyOperationalCostForMonth(month: String): MonthlyOperationalCostRecord {
        return repository.getMonthlyOperationalCostForMonth(month)
    }

    fun getMonthlyOperationalCategorySummary(month: String): List<MonthlyOperationalCategoryRow> {
        return repository.getMonthlyOperationalCategorySummary(month)
    }

    fun saveMonthlyCategoryBudgets(
        month: String,
        categoryBudgets: Map<String, Double>,
        onResult: ((Boolean, String) -> Unit)? = null
    ) {
        val (success, message) = repository.saveMonthlyCategoryBudgets(month, categoryBudgets)
        _userFeedbackMessage.value = message
        onResult?.invoke(success, message)
    }

    fun saveMonthlyOperationalCost(
        record: MonthlyOperationalCostRecord,
        onResult: ((Boolean, String) -> Unit)? = null
    ) {
        val (success, message) = repository.saveMonthlyOperationalCost(record)
        _userFeedbackMessage.value = message
        onResult?.invoke(success, message)
    }

    fun getCostingProfitLossReport(
        period: CostingReportPeriod,
        referenceDate: String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    ): CostingProfitLossReport {
        return repository.getCostingProfitLossReport(period, referenceDate)
    }

    fun syncNotificationUserContext() {
        repository.syncNotificationUserContext()
    }

    // =========================================================================
    // HYBRID AI ENGINE CONTROLS & ONLINE ANALYSIS
    // =========================================================================

    fun updateAiSettings(transform: (AiSettings) -> AiSettings) {
        repository.updateAiSettings(transform)
    }

    fun toggleAiLanguage() {
        repository.updateAiSettings { cur ->
            cur.copy(language = if (cur.language == AiLanguage.ROMAN_URDU) AiLanguage.ENGLISH else AiLanguage.ROMAN_URDU)
        }
    }

    fun addAiKeywordRule(keyword: String, targetCategory: String) {
        if (repository.addAiKeywordRule(keyword, targetCategory)) {
            _userFeedbackMessage.value = "AI rule saved: \"$keyword\" → $targetCategory"
        }
    }

    fun deleteAiKeywordRule(ruleId: String) {
        repository.deleteAiKeywordRule(ruleId)
        _userFeedbackMessage.value = "AI rule removed"
    }

    fun upsertAiCustomerCycleOverride(customerId: String, customerName: String, cycleDays: Int) {
        if (repository.upsertAiCustomerCycleOverride(customerId, customerName, cycleDays)) {
            _userFeedbackMessage.value = "Saved ${cycleDays}-day payment cycle for $customerName"
        }
    }

    fun deleteAiCustomerCycleOverride(overrideId: String) {
        repository.deleteAiCustomerCycleOverride(overrideId)
        _userFeedbackMessage.value = "Customer cycle override removed"
    }

    fun ignoreAiAlertException(
        alert: AiAlertItem,
        scope: AiExceptionScope = AiExceptionScope.ONE_TIME
    ) {
        repository.ignoreAiAlertException(alert, scope)
        val lang = aiSettings.value.language
        _userFeedbackMessage.value = when (scope) {
            AiExceptionScope.ONE_TIME -> if (lang == AiLanguage.ROMAN_URDU) {
                "Sirf is record ke liye ijazat de di gayi. Baqi records normal check honge."
            } else {
                "Allowed for this record only. Other records remain monitored."
            }
            AiExceptionScope.ALWAYS_RULE -> if (lang == AiLanguage.ROMAN_URDU) {
                "AI ne hamesha ke liye rule seekh liya: is qisam ka alert dobara nahi aayega."
            } else {
                "Learned as permanent rule: similar alerts will be ignored."
            }
        }
    }

    fun removeAiIgnoredException(exceptionId: String) {
        repository.removeAiIgnoredException(exceptionId)
        _userFeedbackMessage.value = "Exception restored to AI monitoring"
    }

    fun applyAiAlertFix(alert: AiAlertItem): Boolean {
        val (ok, msg) = repository.applyAiAlertFix(alert)
        if (msg.isNotBlank()) _userFeedbackMessage.value = msg
        return ok
    }

    fun clearAiChat() {
        _aiChatMessages.value = emptyList()
    }

    private var aiUsageDayKey: String = ""
    private var aiRequestsTodayCount: Int = 0
    private var lastAiRequestTimestampMs: Long = 0L

    fun canUseAiAdvisor(): Boolean {
        val user = currentUser.value
        return user.isSuperAdmin ||
            user.role == UserRole.ADMIN ||
            hasPermission(AppModule.AI_ASSISTANT, PermissionAction.VIEW)
    }

    private fun checkAndRecordAiQuota(language: AiLanguage): String? {
        if (!canUseAiAdvisor()) {
            return if (language == AiLanguage.ROMAN_URDU) {
                "AI Assistant use karne ke liye Admin se AI Assistant permission zaroori hai."
            } else {
                "AI Assistant permission is required to use AI Advisor."
            }
        }
        val nowMs = System.currentTimeMillis()
        if (nowMs - lastAiRequestTimestampMs in 0L..3_000L) {
            return if (language == AiLanguage.ROMAN_URDU) {
                "Barae meharbani 3 seconds intezar kar ke agla sawal poochain."
            } else {
                "Please wait a few seconds before sending another AI request."
            }
        }
        val todayKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(nowMs))
        if (aiUsageDayKey != todayKey) {
            aiUsageDayKey = todayKey
            aiRequestsTodayCount = 0
        }
        val dailyLimit = if (currentUser.value.isSuperAdmin || currentUser.value.role == UserRole.ADMIN) 100 else 40
        if (aiRequestsTodayCount >= dailyLimit) {
            return if (language == AiLanguage.ROMAN_URDU) {
                "Aaj ki AI usage limit ($dailyLimit sawalat) mukammal ho chuki hai. Kal dobara try karein."
            } else {
                "Daily AI request limit ($dailyLimit) reached. Please try again tomorrow."
            }
        }
        lastAiRequestTimestampMs = nowMs
        aiRequestsTodayCount += 1
        return null
    }

    private fun buildAuthorizedAiSnapshot(today: String, settings: AiSettings): String {
        val isAdminUser = currentUser.value.isSuperAdmin || currentUser.value.role == UserRole.ADMIN
        val includeCustomers = isAdminUser || hasPermission(AppModule.CUSTOMERS, PermissionAction.VIEW)
        val includeDeliveries = isAdminUser || hasPermission(AppModule.DELIVERIES, PermissionAction.VIEW)
        val includePaymentsAndCash = isAdminUser ||
            hasPermission(AppModule.PAYMENTS_BALANCES, PermissionAction.VIEW) ||
            hasPermission(AppModule.REPORTS, PermissionAction.VIEW)
        val includeExpenses = isAdminUser || hasPermission(AppModule.EXPENSES, PermissionAction.VIEW)
        val includeInventory = isAdminUser ||
            hasPermission(AppModule.BOTTLE_STOCK, PermissionAction.VIEW) ||
            hasPermission(AppModule.FACTORY_MATERIALS, PermissionAction.VIEW)

        val nowCal = Calendar.getInstance()
        val currentTimeLabel = com.example.ai.OfflineAiRulesEngine.formatHourMinute12h(
            nowCal.get(Calendar.HOUR_OF_DAY),
            nowCal.get(Calendar.MINUTE)
        )
        val closingTimeLabel = com.example.ai.OfflineAiRulesEngine.formatHourMinute12h(
            settings.dailyClosingReminderHour,
            settings.dailyClosingReminderMinute
        )
        val isTodayClosed = repository.cashClosings.value.any { it.date == today }
        val pendingOrders = repository.customerOrders.value.count {
            it.status == CustomerOrderStatus.PENDING || it.status == CustomerOrderStatus.PARTIAL
        }

        return com.example.ai.OnlineAiAdvisorService.buildCompactSnapshot(
            todayDateStr = today,
            customers = if (includeCustomers) repository.customers.value else emptyList(),
            deliveries = if (includeDeliveries) repository.deliveries.value else emptyList(),
            payments = if (includePaymentsAndCash) repository.payments.value else emptyList(),
            expenses = if (includeExpenses) repository.expenses.value else emptyList(),
            todayCashSummary = if (includePaymentsAndCash) repository.getDailyCashSummary(today) else CashClosingSummary(),
            inventory = if (includeInventory) repository.inventory.value else emptyList(),
            factoryMaterials = if (includeInventory) repository.factoryMaterials.value else emptyList(),
            offlineAlerts = offlineAiAlerts.value,
            customRulesCount = settings.customKeywordRules.size + settings.customerCycleOverrides.size + settings.ignoredExceptions.size,
            includeCustomers = includeCustomers,
            includeDeliveries = includeDeliveries,
            includePaymentsAndCash = includePaymentsAndCash,
            includeExpenses = includeExpenses,
            includeInventory = includeInventory,
            currentTimeLabel = currentTimeLabel,
            closingReminderTimeLabel = closingTimeLabel,
            isTodayClosingSubmitted = isTodayClosed,
            pendingOrdersCount = pendingOrders
        )
    }

    fun buildTodaySummaryForShare(
        dateStr: String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    ): String {
        val settings = aiSettings.value
        val isAdminUser = currentUser.value.isSuperAdmin || currentUser.value.role == UserRole.ADMIN
        val includeDeliveries = isAdminUser || hasPermission(AppModule.DELIVERIES, PermissionAction.VIEW)
        val includePaymentsAndCash = isAdminUser ||
            hasPermission(AppModule.PAYMENTS_BALANCES, PermissionAction.VIEW) ||
            hasPermission(AppModule.REPORTS, PermissionAction.VIEW)
        val includeExpenses = isAdminUser || hasPermission(AppModule.EXPENSES, PermissionAction.VIEW)
        val pendingOrders = repository.customerOrders.value.count {
            it.status == CustomerOrderStatus.PENDING || it.status == CustomerOrderStatus.PARTIAL
        }
        return com.example.ai.OfflineAiRulesEngine.buildDailySummaryText(
            dateStr = dateStr,
            language = settings.language,
            settings = settings,
            deliveries = if (includeDeliveries) repository.deliveries.value else emptyList(),
            payments = if (includePaymentsAndCash) repository.payments.value else emptyList(),
            expenses = if (includeExpenses) repository.expenses.value else emptyList(),
            customers = if (includePaymentsAndCash) repository.customers.value else emptyList(),
            cashClosings = if (includePaymentsAndCash) repository.cashClosings.value else emptyList(),
            todayCashSummary = if (includePaymentsAndCash) repository.getDailyCashSummary(dateStr) else CashClosingSummary(),
            pendingOrdersCount = pendingOrders,
            alerts = allAiAlerts.value,
            includeDeliveries = includeDeliveries,
            includePaymentsAndCash = includePaymentsAndCash,
            includeExpenses = includeExpenses
        )
    }

    private fun buildOfflineAssistantAnswer(question: String, today: String, settings: AiSettings): String {
        val isAdminUser = currentUser.value.isSuperAdmin || currentUser.value.role == UserRole.ADMIN
        val includeCustomers = isAdminUser || hasPermission(AppModule.CUSTOMERS, PermissionAction.VIEW)
        val includeDeliveries = isAdminUser || hasPermission(AppModule.DELIVERIES, PermissionAction.VIEW)
        val includePaymentsAndCash = isAdminUser ||
            hasPermission(AppModule.PAYMENTS_BALANCES, PermissionAction.VIEW) ||
            hasPermission(AppModule.REPORTS, PermissionAction.VIEW)
        val includeExpenses = isAdminUser || hasPermission(AppModule.EXPENSES, PermissionAction.VIEW)
        val includeInventory = isAdminUser ||
            hasPermission(AppModule.BOTTLE_STOCK, PermissionAction.VIEW) ||
            hasPermission(AppModule.FACTORY_MATERIALS, PermissionAction.VIEW)
        val pendingOrders = repository.customerOrders.value.count {
            it.status == CustomerOrderStatus.PENDING || it.status == CustomerOrderStatus.PARTIAL
        }
        return com.example.ai.OfflineAiRulesEngine.answerOfflineAssistantQuery(
            question = question,
            dateStr = today,
            language = settings.language,
            settings = settings,
            deliveries = if (includeDeliveries) repository.deliveries.value else emptyList(),
            payments = if (includePaymentsAndCash) repository.payments.value else emptyList(),
            expenses = if (includeExpenses) repository.expenses.value else emptyList(),
            customers = if (includeCustomers) repository.customers.value else emptyList(),
            inventory = if (includeInventory) repository.inventory.value else emptyList(),
            factoryMaterials = if (includeInventory) repository.factoryMaterials.value else emptyList(),
            cashClosings = if (includePaymentsAndCash) repository.cashClosings.value else emptyList(),
            todayCashSummary = if (includePaymentsAndCash) repository.getDailyCashSummary(today) else CashClosingSummary(),
            pendingOrdersCount = pendingOrders,
            alerts = allAiAlerts.value,
            includeCustomers = includeCustomers,
            includeDeliveries = includeDeliveries,
            includePaymentsAndCash = includePaymentsAndCash,
            includeExpenses = includeExpenses,
            includeInventory = includeInventory
        )
    }

    fun sendAiChatMessage(question: String) {
        val trimmed = com.example.ai.OnlineAiAdvisorService.sanitizePromptInput(question)
        if (trimmed.isBlank() || _isAiChatStreaming.value) return
        val settings = aiSettings.value
        if (!canUseAiAdvisor()) {
            _userFeedbackMessage.value = if (settings.language == AiLanguage.ROMAN_URDU) {
                "AI Assistant use karne ke liye Admin se permission zaroori hai."
            } else {
                "AI Assistant permission is required."
            }
            return
        }
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val userMsg = AiChatMessage(
            id = "u_${System.currentTimeMillis()}",
            isUser = true,
            text = trimmed
        )
        val assistantId = "a_${System.currentTimeMillis() + 1}"
        val priorHistory = _aiChatMessages.value

        // Fast, 100% mathematically exact Today's Summary (works both online & offline, ready for 1-tap Share)
        if (com.example.ai.OfflineAiRulesEngine.isDailySummaryQuery(trimmed)) {
            val summaryText = buildTodaySummaryForShare(today)
            _aiChatMessages.value = priorHistory + userMsg + AiChatMessage(
                id = assistantId,
                isUser = false,
                text = summaryText,
                isStreaming = false,
                isError = false
            )
            return
        }

        // Offline Mode: answer immediately with live local Plant Assistant instead of failing
        if (!settings.enabled || settings.mode != AiMode.HYBRID_ONLINE) {
            val offlineReply = buildOfflineAssistantAnswer(trimmed, today, settings)
            _aiChatMessages.value = priorHistory + userMsg + AiChatMessage(
                id = assistantId,
                isUser = false,
                text = offlineReply,
                isStreaming = false,
                isError = false
            )
            return
        }

        val quotaError = checkAndRecordAiQuota(settings.language)
        if (quotaError != null) {
            _userFeedbackMessage.value = quotaError
            return
        }
        _aiChatMessages.value = priorHistory + userMsg + AiChatMessage(
            id = assistantId,
            isUser = false,
            text = "",
            isStreaming = true
        )
        _isAiChatStreaming.value = true

        viewModelScope.launch {
            try {
                val snapshot = buildAuthorizedAiSnapshot(today, settings)
                val result = onlineAiAdvisor.streamChatReply(
                    settings = settings,
                    businessSnapshot = snapshot,
                    history = priorHistory,
                    userQuestion = trimmed,
                    onChunk = { accumulated ->
                        _aiChatMessages.value = _aiChatMessages.value.map { msg ->
                            if (msg.id == assistantId) msg.copy(text = accumulated, isStreaming = true) else msg
                        }
                    }
                )
                result.fold(
                    onSuccess = { finalText ->
                        _aiChatMessages.value = _aiChatMessages.value.map { msg ->
                            if (msg.id == assistantId) msg.copy(text = finalText, isStreaming = false, isError = false) else msg
                        }
                    },
                    onFailure = {
                        // Graceful live offline assistant fallback so owner always gets real plant numbers
                        val localFallback = buildOfflineAssistantAnswer(trimmed, today, settings)
                        _aiChatMessages.value = _aiChatMessages.value.map { msg ->
                            if (msg.id == assistantId) msg.copy(text = localFallback, isStreaming = false, isError = false) else msg
                        }
                    }
                )
            } finally {
                _isAiChatStreaming.value = false
            }
        }
    }

    fun runOnlineAiAnalysis() {
        val settings = aiSettings.value
        if (!settings.enabled || settings.mode != AiMode.HYBRID_ONLINE) {
            _onlineAiState.value = OnlineAiState.Error(
                if (settings.language == AiLanguage.ROMAN_URDU) {
                    "Hybrid Online AI band hai. Settings > AI mein ja kar Hybrid Mode chalu karein."
                } else {
                    "Hybrid Online AI is turned off. Enable Hybrid Mode in Settings > AI."
                }
            )
            return
        }
        val quotaError = checkAndRecordAiQuota(settings.language)
        if (quotaError != null) {
            _onlineAiState.value = OnlineAiState.Error(quotaError)
            return
        }
        viewModelScope.launch {
            _onlineAiState.value = OnlineAiState.Loading
            val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            val snapshot = buildAuthorizedAiSnapshot(today, settings)
            _onlineAiState.value = onlineAiAdvisor.runDeepAnalysis(settings, snapshot)
        }
    }
}

data class DashboardStats(
    val todaySales: Double = 0.0,
    val todayCashCollected: Double = 0.0,
    val todayDigitalCollected: Double = 0.0,
    val todayTotalCollected: Double = 0.0,
    val todayExpenses: Double = 0.0,
    val estimatedProfit: Double = 0.0,
    val deliveryCount: Int = 0,
    val delivered19L: Int = 0,
    val deliveredOther: Int = 0,
    val emptyBottlesCollected: Int = 0,
    val totalReceivables: Double = 0.0,
    val activeCustomers: Int = 0,
    val bottlesAtPlant: Int = 0,
    val bottlesWithCustomers: Int = 0,
    val totalDamagedBottles: Int = 0
)
