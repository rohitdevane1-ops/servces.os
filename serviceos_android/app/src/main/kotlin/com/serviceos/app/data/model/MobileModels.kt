package com.serviceos.app.data.model

data class MobileAddress(
    val id: String,
    val label: String,
    val addressLine1: String,
    val addressLine2: String = "",
    val landmark: String = "",
    val city: String,
    val stateProvince: String,
    val postalCode: String,
    val isDefault: Boolean = false
)

data class FamilyMember(
    val id: String,
    val fullName: String,
    val relationship: String,
    val phone: String,
    val email: String = "",
    val isDefault: Boolean = false
)

data class EmergencyContact(
    val id: String,
    val contactName: String,
    val relationship: String,
    val phone: String,
    val altPhone: String = ""
)

data class PromoOffer(
    val id: String,
    val code: String,
    val title: String,
    val subtitle: String,
    val discountType: String,
    val discountValue: Int,
    val maxDiscountCents: Long,
    val minOrderCents: Long,
    val validUntil: String = "",
    val terms: List<String> = emptyList()
)

data class AmcPlan(
    val id: String,
    val slug: String,
    val name: String,
    val category: String,
    val priceCents: Long,
    val originalPriceCents: Long,
    val durationMonths: Int,
    val totalVisits: Int,
    val inclusions: List<String> = emptyList(),
    val benefits: List<String> = emptyList(),
    val exclusions: List<String> = emptyList(),
    val isPopular: Boolean = false
)

data class AmcSubscription(
    val id: String,
    val planName: String,
    val category: String,
    val status: String,
    val remainingVisits: Int,
    val expiresAt: String
)

data class DirectoryTechnician(
    val id: String,
    val fullName: String,
    val tradeCategory: String,
    val isVerified: Boolean,
    val hourlyRateCents: Long,
    val bio: String = "",
    val skills: List<String> = emptyList(),
    val serviceAreas: List<String> = emptyList(),
    val dutyStatus: String = "OFFLINE",
    val avgRating: Double = 4.8,
    val jobsCompleted: Int = 0,
    val experienceYears: Int = 1
)

data class MobileNotification(
    val id: String,
    val category: String,
    val title: String,
    val body: String,
    val isUrgent: Boolean = false,
    val isRead: Boolean = false,
    val createdAt: String = ""
)

data class ReferralRecord(
    val id: String,
    val referredName: String,
    val status: String,
    val rewardCents: Long,
    val createdAt: String = ""
)

data class WalletTransactionItem(
    val id: String,
    val type: String,
    val status: String,
    val amountCents: Long,
    val serviceName: String,
    val bookingReference: String,
    val createdAt: String
)

data class TechGalleryProject(
    val id: String,
    val title: String,
    val category: String,
    val locationLabel: String = "",
    val description: String = "",
    val isPublic: Boolean = true,
    val viewsCount: Int = 0,
    val likesCount: Int = 0
)

data class TechDocumentItem(
    val id: String,
    val docGroup: String,
    val docType: String,
    val status: String,
    val expiresAt: String = ""
)

data class TechLeaveItem(
    val id: String,
    val leaveType: String,
    val startDate: String,
    val endDate: String,
    val reason: String,
    val status: String
)

data class TechWarrantyClaim(
    val id: String,
    val issueSummary: String,
    val description: String,
    val status: String,
    val warrantyDays: Int,
    val createdAt: String = ""
)

data class TechIncentiveCampaign(
    val id: String,
    val title: String,
    val targetJobs: Int,
    val bonusCents: Long,
    val minRating: Double,
    val periodLabel: String
)

data class LeaderboardEntry(
    val id: String,
    val fullName: String,
    val tradeCategory: String,
    val jobsCompleted: Int,
    val avgRating: Double
)

data class CmsContentItem(
    val id: String,
    val contentType: String,
    val slug: String,
    val category: String,
    val title: String,
    val subtitle: String = "",
    val body: String = ""
)

data class WeeklyReportSummary(
    val jobsCompleted: Int = 0,
    val jobsCancelled: Int = 0,
    val jobsTotal: Int = 0,
    val grossCents: Long = 0L
)
