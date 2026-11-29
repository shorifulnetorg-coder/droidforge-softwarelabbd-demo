package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.TelecomRepository
import com.example.data.model.AppSettings
import com.example.data.model.BonusCampaign
import com.example.data.model.CampaignMatch
import com.example.data.model.LedgerEntry
import com.example.data.model.PromoBanner
import com.example.data.model.ReferralRecord
import com.example.data.model.StatementItem
import com.example.data.model.TelecomOffer
import com.example.data.model.TelecomOperator
import com.example.data.model.TelecomOrder
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.model.WalletDeposit
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

class TelecomViewModel(
    private val repository: TelecomRepository,
    val currentUserId: String,
    val userEmail: String,
    val displayName: String
) : ViewModel() {

    val isAdmin: Boolean = userEmail.equals("shoriful.net.org@gmail.com", ignoreCase = true)

    private val _darkTheme = MutableStateFlow(false)
    val darkTheme: StateFlow<Boolean> = _darkTheme.asStateFlow()

    private val _balanceVisible = MutableStateFlow(false)
    val balanceVisible: StateFlow<Boolean> = _balanceVisible.asStateFlow()

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    val settingsState: StateFlow<UiState<AppSettings>> = repository.observeAppSettings()
        .asUiState("AppSettings")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    val userProfileState: StateFlow<UiState<UserProfile?>> = repository.observeUserProfile(currentUserId)
        .asUiState("UserProfile")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    val operatorsState: StateFlow<UiState<List<TelecomOperator>>> = repository.observeOperators()
        .asUiState("Operators")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    val offersState: StateFlow<UiState<List<TelecomOffer>>> = repository.observeOffers()
        .asUiState("Offers")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    val bannersState: StateFlow<UiState<List<PromoBanner>>> = repository.observeBanners()
        .asUiState("Banners")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    val campaignsState: StateFlow<UiState<List<BonusCampaign>>> = repository.observeCampaigns()
        .asUiState("Campaigns")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    val referralsState: StateFlow<UiState<List<ReferralRecord>>> = repository.observeUserReferrals(currentUserId)
        .asUiState("Referrals")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    val ledgerState: StateFlow<UiState<List<LedgerEntry>>> = repository.observeUserLedger(currentUserId)
        .asUiState("Ledger")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    val statementState: StateFlow<UiState<List<StatementItem>>> = combine(
        repository.observeUserOrders(currentUserId),
        repository.observeUserDeposits(currentUserId),
        repository.observeUserLedger(currentUserId)
    ) { orders, deposits, ledger ->
        buildStatement(orders, deposits, ledger)
    }
        .asUiState("Statement")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    val adminOrdersState: StateFlow<UiState<List<TelecomOrder>>> =
        if (isAdmin) {
            repository.observeAllPendingOrders()
                .asUiState("AdminOrders")
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)
        } else {
            MutableStateFlow(UiState.Success(emptyList()))
        }

    val adminDepositsState: StateFlow<UiState<List<WalletDeposit>>> =
        if (isAdmin) {
            repository.observeAllPendingDeposits()
                .asUiState("AdminDeposits")
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)
        } else {
            MutableStateFlow(UiState.Success(emptyList()))
        }

    init {
        viewModelScope.launch {
            repository.ensureUserProfile(
                defaultName = displayName,
                email = userEmail
            )
        }
    }

    private fun <T> Flow<T>.asUiState(label: String): Flow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing $label", rootError)
                emit(UiState.Error(rootError.message ?: "ডাটা লোড করতে সমস্যা হয়েছে"))
            }

    fun toggleDarkTheme() {
        _darkTheme.value = !_darkTheme.value
    }

    fun toggleBalanceVisibility() {
        _balanceVisible.value = !_balanceVisible.value
    }

    fun clearActionMessage() {
        _actionMessage.value = null
    }

    fun completeOnboarding(name: String, phone: String, refByCode: String, onDone: () -> Unit) {
        viewModelScope.launch {
            val res = repository.ensureUserProfile(name, userEmail, phone, refByCode)
            if (res.isSuccess) {
                onDone()
            } else {
                _actionMessage.value = res.exceptionOrNull()?.localizedMessage ?: "প্রোফাইল তৈরি ব্যর্থ"
            }
        }
    }

    suspend fun updateProfile(name: String, phone: String): Result<Unit> {
        return repository.updateUserProfile(name, phone)
    }

    suspend fun placeOrder(
        profile: UserProfile,
        type: String,
        title: String,
        number: String,
        amount: Double,
        fee: Double = 0.0,
        operatorName: String? = null,
        method: String? = null,
        sub: String? = null,
        note: String? = null,
        offerId: String? = null
    ): Result<String> {
        return repository.placeOrderAtomic(
            profile = profile,
            type = type,
            title = title,
            number = number,
            amount = amount,
            fee = fee,
            operatorName = operatorName,
            method = method,
            sub = sub,
            note = note,
            offerId = offerId
        )
    }

    suspend fun submitDeposit(
        amount: Double,
        method: String,
        fromNumber: String,
        trxId: String
    ): Result<String> {
        return repository.submitDeposit(amount, method, fromNumber, trxId)
    }

    // --- Admin Actions ---
    suspend fun seedDefaultCatalog(): Result<Unit> = repository.seedDefaultCatalog()
    suspend fun saveAppSettings(settings: AppSettings): Result<Unit> = repository.saveAppSettings(settings)
    suspend fun approveDeposit(deposit: WalletDeposit): Result<Unit> = repository.approveDeposit(deposit)
    suspend fun rejectDeposit(deposit: WalletDeposit): Result<Unit> = repository.rejectDeposit(deposit)
    suspend fun approveOrder(order: TelecomOrder): Result<Unit> = repository.approveOrder(order)
    suspend fun rejectOrderWithRefund(order: TelecomOrder): Result<Unit> = repository.rejectOrderWithRefund(order)

    fun calculateFee(settings: AppSettings, isCashOut: Boolean, amount: Double): Double {
        if (amount <= 0.0) return 0.0
        val pct = if (isCashOut) settings.cashFeePercent else settings.sendFeePercent
        val minFee = if (isCashOut) settings.cashFeeMin else settings.sendFeeMin
        return max(minFee, ceil(amount * pct / 100.0))
    }

    fun bestCampaign(
        campaigns: List<BonusCampaign>,
        type: String,
        amount: Double,
        method: String? = null,
        operatorId: String? = null
    ): CampaignMatch? {
        var best: BonusCampaign? = null
        var bestVal = 0.0
        campaigns.filter { it.active && it.type == type }.forEach { camp ->
            if (camp.minAmount > 0 && amount < camp.minAmount) return@forEach
            if (camp.method.isNotBlank() && camp.method != "any" && method != null && camp.method != method) return@forEach
            if (camp.operatorId.isNotBlank() && camp.operatorId != "any" && operatorId != null && camp.operatorId != operatorId) return@forEach
            var bonus = if (camp.valueType == "fixed") camp.value else (amount * camp.value / 100.0)
            if (camp.maxBonus > 0) bonus = min(bonus, camp.maxBonus)
            bonus = floor(bonus)
            if (bonus > bestVal) {
                bestVal = bonus
                best = camp
            }
        }
        return best?.let { CampaignMatch(it, bestVal) }
    }

    private fun buildStatement(
        orders: List<TelecomOrder>,
        deposits: List<WalletDeposit>,
        ledger: List<LedgerEntry>
    ): List<StatementItem> {
        val items = mutableListOf<StatementItem>()
        orders.forEach { o ->
            items.add(
                StatementItem(
                    id = "ord_${o.id}",
                    kind = "order",
                    subType = o.type,
                    title = o.title.ifBlank { "অর্ডার" },
                    subtitle = listOfNotNull(
                        o.number.takeIf { it.isNotBlank() },
                        o.method.takeIf { it.isNotBlank() }
                    ).joinToString(" • "),
                    amount = -o.total,
                    status = o.status,
                    timestamp = o.createdAt
                )
            )
        }
        deposits.forEach { d ->
            items.add(
                StatementItem(
                    id = "dep_${d.id}",
                    kind = "deposit",
                    subType = "deposit",
                    title = "অ্যাড মানি",
                    subtitle = listOfNotNull(
                        d.method.takeIf { it.isNotBlank() },
                        d.trxId.takeIf { it.isNotBlank() }
                    ).joinToString(" • "),
                    amount = d.amount,
                    status = d.status,
                    timestamp = d.createdAt
                )
            )
        }
        ledger.forEach { l ->
            val typeLabel = when (l.type) {
                "bonus" -> "বোনাস"
                "refund" -> "রিফান্ড"
                "referral" -> "রেফারেল কমিশন"
                "adjust" -> "ব্যালেন্স অ্যাডজাস্ট"
                "cashback" -> "ক্যাশব্যাক"
                else -> l.type
            }
            items.add(
                StatementItem(
                    id = "led_${l.id}",
                    kind = "ledger",
                    subType = l.type,
                    title = l.note.ifBlank { typeLabel },
                    subtitle = typeLabel,
                    amount = l.amount,
                    status = "done",
                    timestamp = l.createdAt
                )
            )
        }
        return items.sortedByDescending { it.timestamp?.toDate()?.time ?: 0L }
    }

    private companion object {
        const val TAG = "TelecomVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
