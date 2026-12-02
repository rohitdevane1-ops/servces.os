package com.serviceos.app.data.repository

import com.serviceos.app.data.model.*
import com.serviceos.app.data.network.ApiClient
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

/**
 * Unified repository backing the 112-screen ServicePro OS mobile experience.
 * Loads data strictly from the active Fastify API / 2nd Demo Sandbox DB (no hardcoded fake users).
 */
object MobileFeatureRepository {
    private val _addresses = MutableStateFlow<List<MobileAddress>>(emptyList())
    val addresses: StateFlow<List<MobileAddress>> = _addresses.asStateFlow()

    private val _familyMembers = MutableStateFlow<List<FamilyMember>>(emptyList())
    val familyMembers: StateFlow<List<FamilyMember>> = _familyMembers.asStateFlow()

    private val _emergencyContacts = MutableStateFlow<List<EmergencyContact>>(emptyList())
    val emergencyContacts: StateFlow<List<EmergencyContact>> = _emergencyContacts.asStateFlow()

    private val _offers = MutableStateFlow<List<PromoOffer>>(emptyList())
    val offers: StateFlow<List<PromoOffer>> = _offers.asStateFlow()

    private val _amcPlans = MutableStateFlow<List<AmcPlan>>(emptyList())
    val amcPlans: StateFlow<List<AmcPlan>> = _amcPlans.asStateFlow()

    private val _amcSubscriptions = MutableStateFlow<List<AmcSubscription>>(emptyList())
    val amcSubscriptions: StateFlow<List<AmcSubscription>> = _amcSubscriptions.asStateFlow()

    private val _technicians = MutableStateFlow<List<DirectoryTechnician>>(emptyList())
    val technicians: StateFlow<List<DirectoryTechnician>> = _technicians.asStateFlow()

    private val _favTechnicians = MutableStateFlow<List<DirectoryTechnician>>(emptyList())
    val favTechnicians: StateFlow<List<DirectoryTechnician>> = _favTechnicians.asStateFlow()

    private val _notifications = MutableStateFlow<List<MobileNotification>>(emptyList())
    val notifications: StateFlow<List<MobileNotification>> = _notifications.asStateFlow()

    private val _referrals = MutableStateFlow<List<ReferralRecord>>(emptyList())
    val referrals: StateFlow<List<ReferralRecord>> = _referrals.asStateFlow()

    private val _referralCode = MutableStateFlow("")
    val referralCode: StateFlow<String> = _referralCode.asStateFlow()

    private val _walletBalanceCents = MutableStateFlow(0L)
    val walletBalanceCents: StateFlow<Long> = _walletBalanceCents.asStateFlow()

    private val _walletTransactions = MutableStateFlow<List<WalletTransactionItem>>(emptyList())
    val walletTransactions: StateFlow<List<WalletTransactionItem>> = _walletTransactions.asStateFlow()

    private val _galleryProjects = MutableStateFlow<List<TechGalleryProject>>(emptyList())
    val galleryProjects: StateFlow<List<TechGalleryProject>> = _galleryProjects.asStateFlow()

    private val _techDocuments = MutableStateFlow<List<TechDocumentItem>>(emptyList())
    val techDocuments: StateFlow<List<TechDocumentItem>> = _techDocuments.asStateFlow()

    private val _leaveRequests = MutableStateFlow<List<TechLeaveItem>>(emptyList())
    val leaveRequests: StateFlow<List<TechLeaveItem>> = _leaveRequests.asStateFlow()

    private val _warrantyClaims = MutableStateFlow<List<TechWarrantyClaim>>(emptyList())
    val warrantyClaims: StateFlow<List<TechWarrantyClaim>> = _warrantyClaims.asStateFlow()

    private val _incentives = MutableStateFlow<List<TechIncentiveCampaign>>(emptyList())
    val incentives: StateFlow<List<TechIncentiveCampaign>> = _incentives.asStateFlow()

    private val _leaderboard = MutableStateFlow<List<LeaderboardEntry>>(emptyList())
    val leaderboard: StateFlow<List<LeaderboardEntry>> = _leaderboard.asStateFlow()

    private val _weeklyReport = MutableStateFlow(WeeklyReportSummary())
    val weeklyReport: StateFlow<WeeklyReportSummary> = _weeklyReport.asStateFlow()

    private val _cmsCache = MutableStateFlow<Map<String, List<CmsContentItem>>>(emptyMap())
    val cmsCache: StateFlow<Map<String, List<CmsContentItem>>> = _cmsCache.asStateFlow()

    private val _selectedTech = MutableStateFlow<DirectoryTechnician?>(null)
    val selectedTech: StateFlow<DirectoryTechnician?> = _selectedTech.asStateFlow()

    private val _selectedOffer = MutableStateFlow<PromoOffer?>(null)
    val selectedOffer: StateFlow<PromoOffer?> = _selectedOffer.asStateFlow()

    private val _selectedAmcPlan = MutableStateFlow<AmcPlan?>(null)
    val selectedAmcPlan: StateFlow<AmcPlan?> = _selectedAmcPlan.asStateFlow()

    private val _selectedBlog = MutableStateFlow<CmsContentItem?>(null)
    val selectedBlog: StateFlow<CmsContentItem?> = _selectedBlog.asStateFlow()

    private val _selectedCareer = MutableStateFlow<CmsContentItem?>(null)
    val selectedCareer: StateFlow<CmsContentItem?> = _selectedCareer.asStateFlow()

    private val _selectedLanguage = MutableStateFlow("en")
    val selectedLanguage: StateFlow<String> = _selectedLanguage.asStateFlow()

    fun selectTech(t: DirectoryTechnician) { _selectedTech.value = t }
    fun selectOffer(o: PromoOffer) { _selectedOffer.value = o }
    fun selectAmcPlan(p: AmcPlan) { _selectedAmcPlan.value = p }
    fun selectBlog(c: CmsContentItem) { _selectedBlog.value = c }
    fun selectCareer(c: CmsContentItem) { _selectedCareer.value = c }
    fun setLanguage(code: String) { _selectedLanguage.value = code }

    fun clear() {
        _addresses.value = emptyList()
        _familyMembers.value = emptyList()
        _emergencyContacts.value = emptyList()
        _amcSubscriptions.value = emptyList()
        _favTechnicians.value = emptyList()
        _notifications.value = emptyList()
        _referrals.value = emptyList()
        _referralCode.value = ""
        _walletBalanceCents.value = 0L
        _walletTransactions.value = emptyList()
        _galleryProjects.value = emptyList()
        _techDocuments.value = emptyList()
        _leaveRequests.value = emptyList()
        _warrantyClaims.value = emptyList()
        _leaderboard.value = emptyList()
        _weeklyReport.value = WeeklyReportSummary()
        _selectedTech.value = null
        _selectedOffer.value = null
        _selectedAmcPlan.value = null
    }

    private fun JSONObject.optSafeString(key: String, fallback: String = ""): String {
        if (isNull(key)) return fallback
        val v = optString(key, fallback)
        return if (v == "null") fallback else v
    }

    private fun JSONArray?.toStringList(): List<String> {
        if (this == null) return emptyList()
        return List(length()) { i -> optString(i) }.filter { it.isNotBlank() && it != "null" }
    }

    suspend fun refreshAddresses() {
        ApiClient.mobileGet("/addresses").onSuccess { root ->
            val arr = root.optJSONObject("data")?.optJSONArray("addresses") ?: JSONArray()
            _addresses.value = List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                MobileAddress(
                    id = o.optString("id"),
                    label = o.optString("label", "Home"),
                    addressLine1 = o.optString("addressLine1"),
                    addressLine2 = o.optString("addressLine2"),
                    landmark = o.optString("landmark"),
                    city = o.optString("city"),
                    stateProvince = o.optString("stateProvince"),
                    postalCode = o.optString("postalCode"),
                    isDefault = o.optBoolean("isDefault", false)
                )
            }
        }
    }

    suspend fun addAddress(
        label: String,
        line1: String,
        line2: String,
        landmark: String,
        city: String,
        state: String,
        postal: String,
        isDefault: Boolean
    ): Result<Unit> {
        val body = JSONObject().apply {
            put("label", label)
            put("addressLine1", line1)
            put("addressLine2", line2)
            put("landmark", landmark)
            put("city", city)
            put("stateProvince", state)
            put("postalCode", postal)
            put("isDefault", isDefault)
        }
        return ApiClient.mobilePost("/addresses", body).map { refreshAddresses() }
    }

    suspend fun setDefaultAddress(id: String): Result<Unit> =
        ApiClient.mobilePut("/addresses/$id/default").map { refreshAddresses() }

    suspend fun deleteAddress(id: String): Result<Unit> =
        ApiClient.mobileDelete("/addresses/$id").map { refreshAddresses() }

    suspend fun refreshFamilyMembers() {
        ApiClient.mobileGet("/family-members").onSuccess { root ->
            val arr = root.optJSONObject("data")?.optJSONArray("members") ?: JSONArray()
            _familyMembers.value = List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                FamilyMember(
                    id = o.optString("id"),
                    fullName = o.optString("fullName"),
                    relationship = o.optString("relationship"),
                    phone = o.optString("phone"),
                    email = o.optString("email"),
                    isDefault = o.optBoolean("isDefault", false)
                )
            }
        }
    }

    suspend fun addFamilyMember(name: String, rel: String, phone: String, email: String, isDefault: Boolean): Result<Unit> {
        val body = JSONObject().apply {
            put("fullName", name)
            put("relationship", rel)
            put("phone", phone)
            if (email.isNotBlank()) put("email", email)
            put("isDefault", isDefault)
        }
        return ApiClient.mobilePost("/family-members", body).map { refreshFamilyMembers() }
    }

    suspend fun refreshEmergencyContacts() {
        ApiClient.mobileGet("/emergency-contacts").onSuccess { root ->
            val arr = root.optJSONObject("data")?.optJSONArray("contacts") ?: JSONArray()
            _emergencyContacts.value = List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                EmergencyContact(
                    id = o.optString("id"),
                    contactName = o.optString("contactName"),
                    relationship = o.optString("relationship"),
                    phone = o.optString("phone"),
                    altPhone = o.optString("altPhone")
                )
            }
        }
    }

    suspend fun saveEmergencyContact(name: String, rel: String, phone: String, altPhone: String): Result<Unit> {
        val body = JSONObject().apply {
            put("contactName", name)
            put("relationship", rel)
            put("phone", phone)
            if (altPhone.isNotBlank()) put("altPhone", altPhone)
        }
        return ApiClient.mobilePost("/emergency-contacts", body).map { refreshEmergencyContacts() }
    }

    suspend fun refreshOffers() {
        ApiClient.mobileGet("/offers").onSuccess { root ->
            val arr = root.optJSONObject("data")?.optJSONArray("offers") ?: JSONArray()
            _offers.value = List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                PromoOffer(
                    id = o.optString("id"),
                    code = o.optString("code"),
                    title = o.optString("title"),
                    subtitle = o.optString("subtitle"),
                    discountType = o.optString("discountType"),
                    discountValue = o.optInt("discountValue"),
                    maxDiscountCents = o.optLong("maxDiscountCents"),
                    minOrderCents = o.optLong("minOrderCents"),
                    validUntil = o.optString("validUntil"),
                    terms = o.optJSONArray("terms").toStringList()
                )
            }
        }
    }

    suspend fun validatePromoCode(code: String, orderCents: Long): Result<Long> {
        val body = JSONObject().apply {
            put("code", code)
            put("orderCents", orderCents)
        }
        return ApiClient.mobilePost("/offers/validate", body).map { root ->
            root.optJSONObject("data")?.optLong("discountCents", 0L) ?: 0L
        }
    }

    suspend fun refreshAmcPlans() {
        ApiClient.mobileGet("/amc-plans").onSuccess { root ->
            val arr = root.optJSONObject("data")?.optJSONArray("plans") ?: JSONArray()
            _amcPlans.value = List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                AmcPlan(
                    id = o.optString("id"),
                    slug = o.optString("slug"),
                    name = o.optString("name"),
                    category = o.optString("category"),
                    priceCents = o.optLong("priceCents"),
                    originalPriceCents = o.optLong("originalPriceCents"),
                    durationMonths = o.optInt("durationMonths", 12),
                    totalVisits = o.optInt("totalVisits", 4),
                    inclusions = o.optJSONArray("inclusions").toStringList(),
                    benefits = o.optJSONArray("benefits").toStringList(),
                    exclusions = o.optJSONArray("exclusions").toStringList(),
                    isPopular = o.optBoolean("isPopular", false)
                )
            }
        }
    }

    suspend fun subscribeAmcPlan(planId: String): Result<Unit> {
        val body = JSONObject().apply { put("planId", planId) }
        return ApiClient.mobilePost("/amc-subscriptions", body).map { Unit }
    }

    suspend fun refreshTechnicians(search: String = "", minRating: Double = 0.0) {
        val q = buildString {
            append("/technicians?minRating=$minRating")
            if (search.isNotBlank()) append("&search=${java.net.URLEncoder.encode(search, "UTF-8")}")
        }
        ApiClient.mobileGet(q).onSuccess { root ->
            val arr = root.optJSONObject("data")?.optJSONArray("technicians") ?: JSONArray()
            _technicians.value = List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                DirectoryTechnician(
                    id = o.optString("id"),
                    fullName = o.optString("fullName"),
                    tradeCategory = o.optString("tradeCategory"),
                    isVerified = o.optBoolean("isVerified", false),
                    hourlyRateCents = o.optLong("hourlyRateCents"),
                    bio = o.optString("bio"),
                    skills = o.optJSONArray("skills").toStringList(),
                    serviceAreas = o.optJSONArray("serviceAreas").toStringList(),
                    dutyStatus = o.optString("dutyStatus", "OFFLINE"),
                    avgRating = o.optDouble("avgRating", 4.8),
                    jobsCompleted = o.optInt("jobsCompleted", 0),
                    experienceYears = o.optInt("experienceYears", 1)
                )
            }
        }
    }

    suspend fun refreshFavourites() {
        ApiClient.mobileGet("/favourites").onSuccess { root ->
            val arr = root.optJSONObject("data")?.optJSONArray("favourites") ?: JSONArray()
            _favTechnicians.value = List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                DirectoryTechnician(
                    id = o.optString("id"),
                    fullName = o.optString("fullName"),
                    tradeCategory = o.optString("tradeCategory"),
                    isVerified = o.optBoolean("isVerified", false),
                    hourlyRateCents = o.optLong("hourlyRateCents"),
                    dutyStatus = o.optString("dutyStatus", "OFFLINE")
                )
            }
        }
    }

    suspend fun toggleFavouriteTech(techId: String, currentlyFav: Boolean) {
        if (currentlyFav) ApiClient.mobileDelete("/favourites/$techId")
        else ApiClient.mobilePost("/favourites/$techId")
        refreshFavourites()
    }

    suspend fun refreshNotifications() {
        ApiClient.mobileGet("/notifications").onSuccess { root ->
            val arr = root.optJSONObject("data")?.optJSONArray("notifications") ?: JSONArray()
            _notifications.value = List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                MobileNotification(
                    id = o.optString("id"),
                    category = o.optString("category"),
                    title = o.optString("title"),
                    body = o.optString("body"),
                    isUrgent = o.optBoolean("isUrgent", false),
                    isRead = o.optBoolean("isRead", false),
                    createdAt = o.optString("createdAt")
                )
            }
        }
    }

    suspend fun markNotificationsRead(id: String? = null) {
        val body = JSONObject().apply { if (id != null) put("id", id) }
        ApiClient.mobilePost("/notifications/mark-read", body)
        refreshNotifications()
    }

    suspend fun refreshReferrals() {
        ApiClient.mobileGet("/referrals").onSuccess { root ->
            val data = root.optJSONObject("data")
            _referralCode.value = data?.optString("referralCode") ?: ""
            val arr = data?.optJSONArray("records") ?: JSONArray()
            _referrals.value = List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                ReferralRecord(
                    id = o.optString("id"),
                    referredName = o.optString("referredName"),
                    status = o.optString("status"),
                    rewardCents = o.optLong("rewardCents"),
                    createdAt = o.optString("createdAt")
                )
            }
        }
    }

    suspend fun refreshWallet() {
        ApiClient.mobileGet("/wallet").onSuccess { root ->
            val data = root.optJSONObject("data")
            _walletBalanceCents.value = data?.optLong("balanceCents", 0L) ?: 0L
            val arr = data?.optJSONArray("transactions") ?: JSONArray()
            _walletTransactions.value = List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                WalletTransactionItem(
                    id = o.optString("id"),
                    type = o.optString("type"),
                    status = o.optString("status"),
                    amountCents = o.optLong("amountCents"),
                    serviceName = o.optString("serviceName"),
                    bookingReference = o.optString("bookingReference"),
                    createdAt = o.optString("createdAt")
                )
            }
        }
    }

    suspend fun refreshTechTools() = coroutineScope {
        launch {
            ApiClient.mobileGet("/tech/gallery").onSuccess { root ->
                val arr = root.optJSONObject("data")?.optJSONArray("projects") ?: JSONArray()
                _galleryProjects.value = List(arr.length()) { i ->
                    val o = arr.getJSONObject(i)
                    TechGalleryProject(
                        id = o.optSafeString("id"),
                        title = o.optSafeString("title"),
                        category = o.optSafeString("category"),
                        locationLabel = o.optSafeString("locationLabel"),
                        description = o.optSafeString("description"),
                        isPublic = o.optBoolean("isPublic", true),
                        viewsCount = o.optInt("viewsCount"),
                        likesCount = o.optInt("likesCount")
                    )
                }
            }
        }
        launch {
            ApiClient.mobileGet("/tech/documents").onSuccess { root ->
                val arr = root.optJSONObject("data")?.optJSONArray("documents") ?: JSONArray()
                _techDocuments.value = List(arr.length()) { i ->
                    val o = arr.getJSONObject(i)
                    TechDocumentItem(
                        id = o.optSafeString("id"),
                        docGroup = o.optSafeString("docGroup"),
                        docType = o.optSafeString("docType"),
                        status = o.optSafeString("status"),
                        expiresAt = o.optSafeString("expiresAt")
                    )
                }
            }
        }
        launch {
            ApiClient.mobileGet("/tech/leave").onSuccess { root ->
                val arr = root.optJSONObject("data")?.optJSONArray("requests") ?: JSONArray()
                _leaveRequests.value = List(arr.length()) { i ->
                    val o = arr.getJSONObject(i)
                    TechLeaveItem(
                        id = o.optSafeString("id"),
                        leaveType = o.optSafeString("leaveType"),
                        startDate = o.optSafeString("startDate"),
                        endDate = o.optSafeString("endDate"),
                        reason = o.optSafeString("reason"),
                        status = o.optSafeString("status")
                    )
                }
            }
        }
        launch {
            ApiClient.mobileGet("/tech/warranty-claims").onSuccess { root ->
                val arr = root.optJSONObject("data")?.optJSONArray("claims") ?: JSONArray()
                _warrantyClaims.value = List(arr.length()) { i ->
                    val o = arr.getJSONObject(i)
                    TechWarrantyClaim(
                        id = o.optSafeString("id"),
                        issueSummary = o.optSafeString("issueSummary"),
                        description = o.optSafeString("description"),
                        status = o.optSafeString("status"),
                        warrantyDays = o.optInt("warrantyDays", 30),
                        createdAt = o.optSafeString("createdAt")
                    )
                }
            }
        }
        launch {
            ApiClient.mobileGet("/tech/incentives").onSuccess { root ->
                val arr = root.optJSONObject("data")?.optJSONArray("campaigns") ?: JSONArray()
                _incentives.value = List(arr.length()) { i ->
                    val o = arr.getJSONObject(i)
                    TechIncentiveCampaign(
                        id = o.optSafeString("id"),
                        title = o.optSafeString("title"),
                        targetJobs = o.optInt("targetJobs"),
                        bonusCents = o.optLong("bonusCents"),
                        minRating = o.optDouble("minRating", 4.7),
                        periodLabel = o.optSafeString("periodLabel")
                    )
                }
            }
        }
        launch {
            ApiClient.mobileGet("/tech/leaderboard").onSuccess { root ->
                val arr = root.optJSONObject("data")?.optJSONArray("rankings") ?: JSONArray()
                _leaderboard.value = List(arr.length()) { i ->
                    val o = arr.getJSONObject(i)
                    LeaderboardEntry(
                        id = o.optSafeString("id"),
                        fullName = o.optSafeString("fullName"),
                        tradeCategory = o.optSafeString("tradeCategory"),
                        jobsCompleted = o.optInt("jobsCompleted"),
                        avgRating = o.optDouble("avgRating", 4.8)
                    )
                }
            }
        }
        launch {
            ApiClient.mobileGet("/tech/weekly-report").onSuccess { root ->
                val d = root.optJSONObject("data")
                if (d != null) {
                    _weeklyReport.value = WeeklyReportSummary(
                        jobsCompleted = d.optInt("jobsCompleted"),
                        jobsCancelled = d.optInt("jobsCancelled"),
                        jobsTotal = d.optInt("jobsTotal"),
                        grossCents = d.optLong("grossCents")
                    )
                }
            }
        }
    }

    suspend fun refreshCmsContent(type: String) {
        ApiClient.mobileGet("/content/$type").onSuccess { root ->
            val arr = root.optJSONObject("data")?.optJSONArray("items") ?: JSONArray()
            val list = List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                CmsContentItem(
                    id = o.optString("id"),
                    contentType = o.optString("contentType"),
                    slug = o.optString("slug"),
                    category = o.optString("category"),
                    title = o.optString("title"),
                    subtitle = o.optString("subtitle"),
                    body = o.optString("body")
                )
            }
            _cmsCache.value = _cmsCache.value + (type to list)
        }
    }

    suspend fun submitPublicForm(
        submissionType: String,
        fullName: String,
        email: String,
        phone: String,
        location: String,
        subjectOrRole: String,
        message: String
    ): Result<Unit> {
        val body = JSONObject().apply {
            put("submissionType", submissionType)
            put("fullName", fullName)
            if (email.isNotBlank()) put("email", email)
            if (phone.isNotBlank()) put("phone", phone)
            if (location.isNotBlank()) put("location", location)
            if (subjectOrRole.isNotBlank()) put("subjectOrRole", subjectOrRole)
            if (message.isNotBlank()) put("message", message)
        }
        return ApiClient.mobilePost("/submissions", body).map { Unit }
    }
}
