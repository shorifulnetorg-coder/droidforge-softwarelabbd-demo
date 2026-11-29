package com.example.data.firebase

import android.content.Context
import com.example.R
import com.example.data.model.AppSettings
import com.example.data.model.BonusCampaign
import com.example.data.model.LedgerEntry
import com.example.data.model.PromoBanner
import com.example.data.model.ReferralRecord
import com.example.data.model.TelecomOffer
import com.example.data.model.TelecomOperator
import com.example.data.model.TelecomOrder
import com.example.data.model.UserProfile
import com.example.data.model.WalletDeposit
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlin.math.min
import kotlin.math.roundToLong
import kotlin.random.Random

class TelecomRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("ব্যবহারকারী লগইন করা নেই। আগে Google দিয়ে সাইন-ইন করুন।")
    }

    private fun round2(value: Double): Double = (value * 100.0).roundToLong() / 100.0

    fun observeAppSettings(): Flow<AppSettings> = flow {
        requireUserId()
        val path = "settings/app"
        db.collection("settings").document("app")
            .snapshots()
            .map { snapshot ->
                snapshot.toObject(AppSettings::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: AppSettings()
            }
            .catch { error ->
                handleFlowError(error, OperationType.GET, path)
            }
            .collect { emit(it) }
    }

    fun observeOperators(): Flow<List<TelecomOperator>> = flow {
        requireUserId()
        val path = "operators"
        db.collection(path)
            .whereEqualTo("active", true)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(TelecomOperator::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedBy { it.order }
            }
            .catch { error -> handleFlowError(error, OperationType.LIST, path) }
            .collect { emit(it) }
    }

    fun observeOffers(): Flow<List<TelecomOffer>> = flow {
        requireUserId()
        val path = "offers"
        db.collection(path)
            .whereEqualTo("active", true)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(TelecomOffer::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedBy { it.order }
            }
            .catch { error -> handleFlowError(error, OperationType.LIST, path) }
            .collect { emit(it) }
    }

    fun observeBanners(): Flow<List<PromoBanner>> = flow {
        requireUserId()
        val path = "banners"
        db.collection(path)
            .whereEqualTo("active", true)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(PromoBanner::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedBy { it.order }
            }
            .catch { error -> handleFlowError(error, OperationType.LIST, path) }
            .collect { emit(it) }
    }

    fun observeCampaigns(): Flow<List<BonusCampaign>> = flow {
        requireUserId()
        val path = "campaigns"
        db.collection(path)
            .whereEqualTo("active", true)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(BonusCampaign::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error -> handleFlowError(error, OperationType.LIST, path) }
            .collect { emit(it) }
    }

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        requireUserId()
        val path = "users/$userId"
        db.collection("users").document(userId)
            .snapshots()
            .map { snapshot ->
                if (snapshot.exists()) {
                    snapshot.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                } else {
                    null
                }
            }
            .catch { error -> handleFlowError(error, OperationType.GET, path) }
            .collect { emit(it) }
    }

    fun observeUserOrders(userId: String): Flow<List<TelecomOrder>> = flow {
        requireUserId()
        val path = "orders"
        db.collection(path)
            .whereEqualTo("userId", userId)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(TelecomOrder::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }
            .catch { error -> handleFlowError(error, OperationType.LIST, path) }
            .collect { emit(it) }
    }

    fun observeUserDeposits(userId: String): Flow<List<WalletDeposit>> = flow {
        requireUserId()
        val path = "deposits"
        db.collection(path)
            .whereEqualTo("userId", userId)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(WalletDeposit::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }
            .catch { error -> handleFlowError(error, OperationType.LIST, path) }
            .collect { emit(it) }
    }

    fun observeUserLedger(userId: String): Flow<List<LedgerEntry>> = flow {
        requireUserId()
        val path = "ledger"
        db.collection(path)
            .whereEqualTo("userId", userId)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(LedgerEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }
            .catch { error -> handleFlowError(error, OperationType.LIST, path) }
            .collect { emit(it) }
    }

    fun observeUserReferrals(userId: String): Flow<List<ReferralRecord>> = flow {
        requireUserId()
        val path = "referrals"
        db.collection(path)
            .whereEqualTo("referrerUserId", userId)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(ReferralRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }
            .catch { error -> handleFlowError(error, OperationType.LIST, path) }
            .collect { emit(it) }
    }

    // Admin streams (only collected when signed-in user is verified admin)
    fun observeAllPendingOrders(): Flow<List<TelecomOrder>> = flow {
        requireUserId()
        val path = "orders"
        db.collection(path)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(TelecomOrder::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }
            .catch { error -> handleFlowError(error, OperationType.LIST, path) }
            .collect { emit(it) }
    }

    fun observeAllPendingDeposits(): Flow<List<WalletDeposit>> = flow {
        requireUserId()
        val path = "deposits"
        db.collection(path)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(WalletDeposit::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }
            .catch { error -> handleFlowError(error, OperationType.LIST, path) }
            .collect { emit(it) }
    }

    private suspend fun handleFlowError(error: Throwable, op: OperationType, path: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser != null) {
            handleFirestoreError(exceptionToLog, op, path)
        }
        throw error
    }

    suspend fun ensureUserProfile(
        defaultName: String,
        email: String,
        phone: String = "",
        refByCode: String = ""
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val userPath = "users/$uid"
        return try {
            val userRef = db.collection("users").document(uid)
            val existingSnap = userRef.get().await()
            if (existingSnap.exists()) {
                return Result.success(Unit)
            }

            val settingsSnap = try {
                db.collection("settings").document("app").get().await()
            } catch (_: Exception) {
                null
            }
            val signupBonus = round2((settingsSnap?.getDouble("signupBonus") ?: 0.0).coerceIn(0.0, 1000.0))

            val cleanName = defaultName.trim().ifBlank { "MyTelecom ইউজার" }.take(60)
            val cleanPhone = phone.trim().take(20)
            val cleanEmail = email.trim().take(120)
            val normalizedRefBy = refByCode.trim().uppercase().take(12)

            var validRefCodeUsed = ""
            var validReferrerUid: String? = null
            if (normalizedRefBy.matches(Regex("^[a-zA-Z0-9_\\-]{4,12}$"))) {
                val refCodeSnap = try {
                    db.collection("refCodes").document(normalizedRefBy).get().await()
                } catch (_: Exception) {
                    null
                }
                val ownerUid = refCodeSnap?.getString("ownerUid")
                if (!ownerUid.isNullOrBlank() && ownerUid != uid) {
                    validRefCodeUsed = normalizedRefBy
                    validReferrerUid = ownerUid
                }
            }

            val generatedCode = generateRefCode()
            val batch = db.batch()
            val userPayload = mapOf(
                "userId" to uid,
                "name" to cleanName,
                "phone" to cleanPhone,
                "email" to cleanEmail,
                "balance" to 0.0,
                "bonus" to signupBonus,
                "refCode" to generatedCode,
                "refBy" to validRefCodeUsed,
                "blocked" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            batch.set(userRef, userPayload)
            batch.set(
                db.collection("refCodes").document(generatedCode),
                mapOf(
                    "refCode" to generatedCode,
                    "ownerUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            if (validReferrerUid != null) {
                batch.set(
                    db.collection("referrals").document(uid),
                    mapOf(
                        "referrerUserId" to validReferrerUid,
                        "referrerCode" to validRefCodeUsed,
                        "referredUserId" to uid,
                        "name" to cleanName,
                        "maskedPhone" to maskPhoneOrEmail(cleanPhone, cleanEmail),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, userPath)
            Result.failure(e)
        }
    }

    suspend fun updateUserProfile(name: String, phone: String): Result<Unit> {
        var docPath = "users"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim()
            val cleanPhone = phone.trim()
            require(cleanName.isNotEmpty() && cleanName.length <= 60) { "নাম ১ থেকে ৬০ অক্ষরের মধ্যে হতে হবে" }
            require(cleanPhone.length <= 20) { "মোবাইল নম্বর সঠিক নয়" }
            val userRef = db.collection("users").document(uid)
            docPath = userRef.path
            userRef.update(
                mapOf(
                    "name" to cleanName,
                    "phone" to cleanPhone,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun placeOrderAtomic(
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
        var docPath = "orders"
        return try {
            val uid = requireUserId()
            check(!profile.blocked) { "আপনার অ্যাকাউন্ট ব্লক করা আছে" }
            val cleanAmount = round2(amount)
            val cleanFee = round2(fee)
            val total = round2(cleanAmount + cleanFee)
            require(cleanAmount > 0 && cleanAmount <= 500000) { "সঠিক পরিমাণ দিন" }
            require(cleanFee >= 0 && cleanFee <= 50000) { "ফি সঠিক নয়" }
            require(number.trim().length in 3..60) { "সঠিক নম্বর বা আইডি দিন" }

            val available = round2(profile.balance + profile.bonus)
            require(available >= total) { "ব্যালেন্স যথেষ্ট নয়। আগে অ্যাড মানি করুন।" }

            val paidBonus = round2(min(profile.bonus, total))
            val paidMain = round2(total - paidBonus)
            val newBalance = round2((profile.balance - paidMain).coerceAtLeast(0.0))
            val newBonus = round2((profile.bonus - paidBonus).coerceAtLeast(0.0))

            val orderRef = db.collection("orders").document()
            val orderId = orderRef.id
            docPath = orderRef.path
            val userRef = db.collection("users").document(uid)

            val orderPayload = mapOf(
                "userId" to uid,
                "type" to type,
                "sub" to sub?.trim()?.take(60)?.takeIf { it.isNotEmpty() },
                "title" to title.trim().take(140),
                "operatorName" to operatorName?.trim()?.take(60)?.takeIf { it.isNotEmpty() },
                "number" to number.trim().take(60),
                "method" to method?.trim()?.take(30)?.takeIf { it.isNotEmpty() },
                "note" to note?.trim()?.take(240)?.takeIf { it.isNotEmpty() },
                "offerId" to offerId?.trim()?.take(128)?.takeIf { it.isNotEmpty() },
                "amount" to cleanAmount,
                "fee" to cleanFee,
                "total" to total,
                "paidBonus" to paidBonus,
                "paidMain" to paidMain,
                "status" to "pending",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            val batch = db.batch()
            batch.set(orderRef, orderPayload)
            batch.update(
                userRef,
                mapOf(
                    "balance" to newBalance,
                    "bonus" to newBonus,
                    "lastTx" to orderId,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(orderId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun submitDeposit(
        amount: Double,
        method: String,
        fromNumber: String,
        trxId: String
    ): Result<String> {
        var docPath = "deposits"
        return try {
            val uid = requireUserId()
            val cleanAmount = round2(amount)
            val cleanFrom = fromNumber.trim()
            val cleanTrx = trxId.trim().uppercase()
            require(cleanAmount > 0 && cleanAmount <= 500000) { "সঠিক পরিমাণ দিন" }
            require(cleanFrom.length in 6..24) { "সঠিক প্রেরক নম্বর দিন" }
            require(cleanTrx.length in 4..60) { "সঠিক ট্রানজ্যাকশন আইডি দিন" }

            val depRef = db.collection("deposits").document()
            docPath = depRef.path
            val payload = mapOf(
                "userId" to uid,
                "amount" to cleanAmount,
                "method" to method,
                "fromNumber" to cleanFrom,
                "trxId" to cleanTrx,
                "status" to "pending",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            depRef.set(payload).await()
            Result.success(depRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    // --- Admin Operations ---

    suspend fun seedDefaultCatalog(): Result<Unit> {
        return try {
            requireUserId()
            val batch = db.batch()

            val settingsRef = db.collection("settings").document("app")
            batch.set(
                settingsRef,
                mapOf(
                    "siteName" to "MyTelecom",
                    "tagline" to "রিচার্জ • অফার • আর্ন",
                    "noticeText" to "স্বাগতম MyTelecom-এ! সেরা ডিসকাউন্ট অফারে রিচার্জ করুন নিমেষেই।",
                    "primaryColor" to "#e5126f",
                    "secondaryColor" to "#ff4d94",
                    "minDeposit" to 50.0,
                    "minRecharge" to 10.0,
                    "minSend" to 50.0,
                    "minCash" to 100.0,
                    "sendFeePercent" to 1.5,
                    "sendFeeMin" to 5.0,
                    "cashFeePercent" to 1.85,
                    "cashFeeMin" to 10.0,
                    "signupBonus" to 10.0,
                    "refCommissionPercent" to 1.0,
                    "payBkash" to "01700000000",
                    "payNagad" to "01700000000",
                    "payRocket" to "01700000000",
                    "payBank" to "Islami Bank • A/C: 205000000000",
                    "supportPhone" to "01700000000",
                    "supportText" to "যেকোনো প্রয়োজনে আমাদের সাপোর্ট টিমের সাথে যোগাযোগ করুন।",
                    "maintenance" to false,
                    "maintenanceMsg" to "সাইট রক্ষণাবেক্ষণের কাজ চলছে। কিছুক্ষণ পর আবার চেষ্টা করুন।",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            val operators = listOf(
                Triple("op_gp", "Grameenphone", "#0EA5E9"),
                Triple("op_robi", "Robi", "#E11D48"),
                Triple("op_bl", "Banglalink", "#F97316"),
                Triple("op_airtel", "Airtel", "#DC2626"),
                Triple("op_tt", "Teletalk", "#16A34A"),
                Triple("op_skitto", "Skitto", "#7C3AED")
            )
            operators.forEachIndexed { idx, (id, name, color) ->
                batch.set(
                    db.collection("operators").document(id),
                    mapOf(
                        "name" to name,
                        "shortName" to name.take(6),
                        "colorHex" to color,
                        "active" to true,
                        "order" to (idx + 1).toLong(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            val sampleOffers = listOf(
                mapOf(
                    "id" to "of_gp_1",
                    "operatorId" to "op_gp",
                    "title" to "৩০ জিবি + ৫০০ মিনিট (৩০ দিন)",
                    "category" to "bundle",
                    "validityLabel" to "৩০ দিন",
                    "price" to 499.0,
                    "regularPrice" to 599.0,
                    "tag" to "সেরা ডিল",
                    "note" to "সকল প্রিপেইড নম্বরে প্রযোজ্য।"
                ),
                mapOf(
                    "id" to "of_gp_2",
                    "operatorId" to "op_gp",
                    "title" to "১৫ জিবি ইন্টারনেট (৩০ দিন)",
                    "category" to "internet",
                    "validityLabel" to "৩০ দিন",
                    "price" to 265.0,
                    "regularPrice" to 329.0,
                    "tag" to "হট অফার",
                    "note" to "২৪ ঘণ্টা ব্যবহারযোগ্য।"
                ),
                mapOf(
                    "id" to "of_robi_1",
                    "operatorId" to "op_robi",
                    "title" to "২৫ জিবি + ৪০০ মিনিট (৩০ দিন)",
                    "category" to "bundle",
                    "validityLabel" to "৩০ দিন",
                    "price" to 449.0,
                    "regularPrice" to 548.0,
                    "tag" to "ডিসকাউন্ট",
                    "note" to "সারা বাংলাদেশে ব্যবহারযোগ্য।"
                ),
                mapOf(
                    "id" to "of_bl_1",
                    "operatorId" to "op_bl",
                    "title" to "৩০০ মিনিট টকটাইম (৩০ দিন)",
                    "category" to "minute",
                    "validityLabel" to "৩০ দিন",
                    "price" to 179.0,
                    "regularPrice" to 207.0,
                    "tag" to "সেভার প্যাক",
                    "note" to "যেকোনো লোকাল নম্বরে।"
                )
            )
            sampleOffers.forEachIndexed { idx, o ->
                val docId = o["id"] as String
                batch.set(
                    db.collection("offers").document(docId),
                    mapOf(
                        "operatorId" to o["operatorId"],
                        "title" to o["title"],
                        "category" to o["category"],
                        "validityLabel" to o["validityLabel"],
                        "price" to o["price"],
                        "regularPrice" to o["regularPrice"],
                        "tag" to o["tag"],
                        "note" to o["note"],
                        "active" to true,
                        "order" to (idx + 1).toLong(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            batch.set(
                db.collection("banners").document("bn_welcome"),
                mapOf(
                    "title" to "সুপার রিচার্জ ধামাকা!",
                    "subtitle" to "প্রতিটি স্পেশাল অফারে পান আকর্ষণীয় ডিসকাউন্ট",
                    "buttonText" to "অফার দেখুন",
                    "bg1" to "#E5126F",
                    "bg2" to "#FF4D94",
                    "linkType" to "offers",
                    "linkValue" to "",
                    "active" to true,
                    "order" to 1L,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("banners").document("bn_refer"),
                mapOf(
                    "title" to "পার্টনার হয়ে আয় করুন",
                    "subtitle" to "বন্ধুদের রেফার করে প্রতিটি রিচার্জে কমিশন পান",
                    "buttonText" to "রেফার করুন",
                    "bg1" to "#4F46E5",
                    "bg2" to "#7C3AED",
                    "linkType" to "refer",
                    "linkValue" to "",
                    "active" to true,
                    "order" to 2L,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )

            batch.set(
                db.collection("campaigns").document("cmp_deposit_bonus"),
                mapOf(
                    "name" to "অ্যাড মানি ২% বোনাস",
                    "type" to "deposit",
                    "valueType" to "percent",
                    "value" to 2.0,
                    "minAmount" to 500.0,
                    "maxBonus" to 100.0,
                    "method" to "any",
                    "operatorId" to "any",
                    "active" to true,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "settings/app")
            Result.failure(e)
        }
    }

    suspend fun saveAppSettings(settings: AppSettings): Result<Unit> {
        val path = "settings/app"
        return try {
            requireUserId()
            db.collection("settings").document("app").set(
                mapOf(
                    "siteName" to settings.siteName.trim().ifBlank { "MyTelecom" }.take(60),
                    "tagline" to settings.tagline.trim().take(120),
                    "noticeText" to settings.noticeText.trim().take(400),
                    "primaryColor" to settings.primaryColor,
                    "secondaryColor" to settings.secondaryColor,
                    "minDeposit" to settings.minDeposit.coerceAtLeast(1.0),
                    "minRecharge" to settings.minRecharge.coerceAtLeast(1.0),
                    "minSend" to settings.minSend.coerceAtLeast(1.0),
                    "minCash" to settings.minCash.coerceAtLeast(1.0),
                    "sendFeePercent" to settings.sendFeePercent.coerceIn(0.0, 50.0),
                    "sendFeeMin" to settings.sendFeeMin.coerceAtLeast(0.0),
                    "cashFeePercent" to settings.cashFeePercent.coerceIn(0.0, 50.0),
                    "cashFeeMin" to settings.cashFeeMin.coerceAtLeast(0.0),
                    "signupBonus" to settings.signupBonus.coerceIn(0.0, 1000.0),
                    "refCommissionPercent" to settings.refCommissionPercent.coerceIn(0.0, 50.0),
                    "payBkash" to settings.payBkash.trim().take(40),
                    "payNagad" to settings.payNagad.trim().take(40),
                    "payRocket" to settings.payRocket.trim().take(40),
                    "payBank" to settings.payBank.trim().take(160),
                    "linkFacebook" to settings.linkFacebook.trim().take(300),
                    "linkWebsite" to settings.linkWebsite.trim().take(300),
                    "linkAgent" to settings.linkAgent.trim().take(300),
                    "linkTelegram" to settings.linkTelegram.trim().take(300),
                    "linkWhatsapp" to settings.linkWhatsapp.trim().take(300),
                    "supportPhone" to settings.supportPhone.trim().take(30),
                    "supportText" to settings.supportText.trim().take(300),
                    "maintenance" to settings.maintenance,
                    "maintenanceMsg" to settings.maintenanceMsg.trim().take(300),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun approveDeposit(deposit: WalletDeposit): Result<Unit> {
        val path = "deposits/${deposit.id}"
        return try {
            requireUserId()
            val depRef = db.collection("deposits").document(deposit.id)
            val userRef = db.collection("users").document(deposit.userId)
            val userSnap = userRef.get().await()
            val currentBal = userSnap.getDouble("balance") ?: 0.0
            val newBal = round2(currentBal + deposit.amount)

            val batch = db.batch()
            batch.update(
                depRef,
                mapOf("status" to "done", "updatedAt" to FieldValue.serverTimestamp())
            )
            batch.update(
                userRef,
                mapOf("balance" to newBal, "updatedAt" to FieldValue.serverTimestamp())
            )
            batch.set(
                db.collection("ledger").document(),
                mapOf(
                    "userId" to deposit.userId,
                    "type" to "adjust",
                    "amount" to round2(deposit.amount),
                    "note" to "অ্যাড মানি অনুমোদিত (${deposit.method} • ${deposit.trxId})",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun rejectDeposit(deposit: WalletDeposit): Result<Unit> {
        val path = "deposits/${deposit.id}"
        return try {
            requireUserId()
            db.collection("deposits").document(deposit.id).update(
                mapOf("status" to "rejected", "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun approveOrder(order: TelecomOrder): Result<Unit> {
        val path = "orders/${order.id}"
        return try {
            requireUserId()
            db.collection("orders").document(order.id).update(
                mapOf("status" to "done", "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun rejectOrderWithRefund(order: TelecomOrder): Result<Unit> {
        val path = "orders/${order.id}"
        return try {
            requireUserId()
            val userRef = db.collection("users").document(order.userId)
            val userSnap = userRef.get().await()
            val currentBal = userSnap.getDouble("balance") ?: 0.0
            val currentBonus = userSnap.getDouble("bonus") ?: 0.0

            val batch = db.batch()
            batch.update(
                db.collection("orders").document(order.id),
                mapOf("status" to "rejected", "updatedAt" to FieldValue.serverTimestamp())
            )
            batch.update(
                userRef,
                mapOf(
                    "balance" to round2(currentBal + order.paidMain),
                    "bonus" to round2(currentBonus + order.paidBonus),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("ledger").document(),
                mapOf(
                    "userId" to order.userId,
                    "type" to "refund",
                    "amount" to round2(order.total),
                    "note" to "অর্ডার বাতিল রিফান্ড (${order.title})",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    private fun generateRefCode(): String {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        return (1..6).map { chars[Random.nextInt(chars.length)] }.joinToString("")
    }

    private fun maskPhoneOrEmail(phone: String, email: String): String {
        if (phone.length >= 7) {
            return phone.take(3) + "****" + phone.takeLast(3)
        }
        val local = email.substringBefore("@")
        return if (local.length >= 4) local.take(2) + "***" + local.takeLast(2) else "ব্যবহারকারী"
    }
}
