package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

@Keep
@IgnoreExtraProperties
data class AppSettings(
    @DocumentId val id: String = "",
    val siteName: String = "MyTelecom",
    val tagline: String = "রিচার্জ • অফার • আর্ন",
    val noticeText: String = "স্বাগতম! সেরা অফারে রিচার্জ করুন নিমেষেই।",
    val primaryColor: String = "#e5126f",
    val secondaryColor: String = "#ff4d94",
    val minDeposit: Double = 50.0,
    val minRecharge: Double = 10.0,
    val minSend: Double = 50.0,
    val minCash: Double = 100.0,
    val sendFeePercent: Double = 1.5,
    val sendFeeMin: Double = 5.0,
    val cashFeePercent: Double = 1.85,
    val cashFeeMin: Double = 10.0,
    val signupBonus: Double = 0.0,
    val refCommissionPercent: Double = 1.0,
    val payBkash: String = "",
    val payNagad: String = "",
    val payRocket: String = "",
    val payBank: String = "",
    val linkFacebook: String = "",
    val linkWebsite: String = "",
    val linkAgent: String = "",
    val linkTelegram: String = "",
    val linkWhatsapp: String = "",
    val supportPhone: String = "",
    val supportText: String = "যেকোনো সমস্যায় আমাদের সাথে যোগাযোগ করুন।",
    val maintenance: Boolean = false,
    val maintenanceMsg: String = "সাইট রক্ষণাবেক্ষণের কাজ চলছে। কিছুক্ষণ পর আবার চেষ্টা করুন।",
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val phone: String = "",
    val email: String = "",
    val balance: Double = 0.0,
    val bonus: Double = 0.0,
    val refCode: String = "",
    val refBy: String = "",
    val blocked: Boolean = false,
    val lastTx: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class TelecomOperator(
    @DocumentId val id: String = "",
    val name: String = "",
    val shortName: String = "",
    val colorHex: String = "#E5126F",
    val logoUrl: String = "",
    val appLink: String = "",
    val active: Boolean = true,
    val order: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class TelecomOffer(
    @DocumentId val id: String = "",
    val operatorId: String = "",
    val title: String = "",
    val category: String = "internet", // internet | minute | bundle
    val validityLabel: String = "",
    val price: Double = 0.0,
    val regularPrice: Double = 0.0,
    val tag: String = "",
    val note: String = "",
    val active: Boolean = true,
    val order: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PromoBanner(
    @DocumentId val id: String = "",
    val title: String = "",
    val subtitle: String = "",
    val buttonText: String = "",
    val bg1: String = "#E5126F",
    val bg2: String = "#FF4D94",
    val imageUrl: String = "",
    val linkType: String = "none", // none | offers | operator | deposit | refer | recharge
    val linkValue: String = "",
    val active: Boolean = true,
    val order: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BonusCampaign(
    @DocumentId val id: String = "",
    val name: String = "",
    val type: String = "recharge", // deposit | recharge
    val valueType: String = "percent", // percent | fixed
    val value: Double = 0.0,
    val minAmount: Double = 0.0,
    val maxBonus: Double = 0.0,
    val method: String = "any",
    val operatorId: String = "any",
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class TelecomOrder(
    @DocumentId val id: String = "",
    val userId: String = "",
    val type: String = "recharge", // recharge | offer | sendmoney | cashout | service
    val sub: String = "",
    val title: String = "",
    val operatorName: String = "",
    val number: String = "",
    val method: String = "",
    val note: String = "",
    val offerId: String = "",
    val amount: Double = 0.0,
    val fee: Double = 0.0,
    val total: Double = 0.0,
    val paidBonus: Double = 0.0,
    val paidMain: Double = 0.0,
    val status: String = "pending", // pending | done | rejected
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class WalletDeposit(
    @DocumentId val id: String = "",
    val userId: String = "",
    val amount: Double = 0.0,
    val method: String = "bkash", // bkash | nagad | rocket | bank
    val fromNumber: String = "",
    val trxId: String = "",
    val status: String = "pending", // pending | done | rejected
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LedgerEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val type: String = "bonus", // bonus | refund | referral | adjust | cashback
    val amount: Double = 0.0,
    val note: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ReferralRecord(
    @DocumentId val id: String = "",
    val referrerUserId: String = "",
    val referrerCode: String = "",
    val referredUserId: String = "",
    val name: String = "",
    val maskedPhone: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class StatementItem(
    val id: String,
    val kind: String, // order | deposit | ledger
    val subType: String,
    val title: String,
    val subtitle: String,
    val amount: Double, // negative for orders, positive for deposits/credits
    val status: String,
    val timestamp: Timestamp?
)

data class CampaignMatch(
    val campaign: BonusCampaign,
    val bonusAmount: Double
)
