package com.serviceos.app.data.repository

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.serviceos.app.data.model.Booking
import com.serviceos.app.data.model.BookingStatus
import com.serviceos.app.data.network.ApiClient
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject

object BookingRepository {
    private const val PREFS_NAME = "serviceos_bookings_prefs"
    private const val KEY_BOOKINGS_JSON = "saved_bookings_v1"

    private var prefs: SharedPreferences? = null
    private val _bookings = MutableStateFlow<List<Booking>>(emptyList())
    val bookingsFlow: StateFlow<List<Booking>> = _bookings.asStateFlow()

    private val _selectedBooking = MutableStateFlow<Booking?>(null)
    val selectedBookingFlow: StateFlow<Booking?> = _selectedBooking.asStateFlow()

    val sampleBookings: List<Booking>
        get() = _bookings.value

    val activeBooking: Booking?
        get() = _selectedBooking.value ?: _bookings.value.firstOrNull()

    fun selectBooking(booking: Booking) {
        _selectedBooking.value = booking
    }

    @Synchronized
    fun init(context: Context) {
        if (prefs == null) {
            val appCtx = context.applicationContext
            prefs = try {
                val masterKey = MasterKey.Builder(appCtx)
                    .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                    .build()
                EncryptedSharedPreferences.create(
                    appCtx,
                    PREFS_NAME,
                    masterKey,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
                )
            } catch (_: Exception) {
                appCtx.deleteSharedPreferences(PREFS_NAME)
                val masterKey = MasterKey.Builder(appCtx)
                    .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                    .build()
                EncryptedSharedPreferences.create(
                    appCtx,
                    PREFS_NAME,
                    masterKey,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
                )
            }
            loadFromPreferences()
        }
    }

    @Synchronized
    fun clear() {
        _bookings.value = emptyList()
        _selectedBooking.value = null
        prefs?.edit()?.clear()?.apply()
    }

    private fun JSONObject.optSafeString(key: String, fallback: String = ""): String {
        if (isNull(key)) return fallback
        val v = optString(key, fallback)
        return if (v == "null" || v.isBlank()) fallback else v
    }

    fun parseServerBookingsJson(arr: JSONArray): List<Booking> {
        val list = mutableListOf<Booking>()
        for (i in 0 until arr.length()) {
            val row = arr.optJSONObject(i) ?: continue
            list.add(parseServerBookingObject(row))
        }
        return list
    }

    fun parseServerBookingObject(row: JSONObject): Booking {
        val quotedCents = row.optSafeString("base_price_cents")
            .ifBlank { row.optSafeString("quotedPriceCents") }
            .ifBlank { row.optSafeString("quoted_price_cents", "0") }
            .toDoubleOrNull()
            ?: row.optDouble("base_price_cents", row.optDouble("quotedPriceCents", 0.0))
        val finalCents = row.optSafeString("total_amount_cents")
            .ifBlank { row.optSafeString("finalPriceCents") }
            .ifBlank { row.optSafeString("final_price_cents", "0") }
            .toDoubleOrNull()
            ?: row.optDouble("total_amount_cents", quotedCents)

        val baseAmount = if (quotedCents > 0.0) quotedCents / 100.0 else row.optDouble("baseAmount", 0.0)
        val totalAmount = if (finalCents > 0.0) finalCents / 100.0 else row.optDouble("totalAmount", baseAmount)
        val taxAmount = if (row.has("taxAmount")) {
            row.optDouble("taxAmount", 0.0)
        } else {
            (totalAmount - baseAmount).coerceAtLeast(0.0)
        }
        val statusRaw = row.optSafeString("status", "REQUESTED").uppercase()
        val parsedStatus = runCatching { BookingStatus.valueOf(statusRaw) }.getOrDefault(BookingStatus.REQUESTED)

        return Booking(
            id = row.optSafeString("id").ifBlank { row.optSafeString("bookingId", "") },
            reference = row.optSafeString("booking_reference").ifBlank { row.optSafeString("bookingReference", "") },
            serviceTitle = row.optSafeString("service_name")
                .ifBlank { row.optSafeString("serviceName") }
                .ifBlank { row.optSafeString("serviceTitle", "Service Order") },
            categoryName = row.optSafeString("category_name")
                .ifBlank { row.optSafeString("categoryName", "Home Service") },
            technicianName = row.optSafeString("technician_name")
                .ifBlank { row.optSafeString("providerName") }
                .ifBlank { row.optSafeString("technicianName", "Awaiting Pro") },
            technicianAvatar = row.optSafeString("technicianAvatar", ""),
            technicianRating = row.optDouble("technicianRating", row.optDouble("providerRating", 0.0)),
            customerAddress = row.optSafeString("customer_address")
                .ifBlank { row.optSafeString("addressText") }
                .ifBlank { row.optSafeString("customerAddress", "") },
            scheduledTime = row.optSafeString("scheduled_start")
                .ifBlank { row.optSafeString("scheduledStart") }
                .ifBlank { row.optSafeString("scheduledTime", "Scheduled") },
            baseAmount = baseAmount,
            extraPartsAmount = row.optDouble("extraPartsAmount", 0.0),
            taxAmount = taxAmount,
            totalAmount = totalAmount,
            status = parsedStatus,
            safetyPin = row.optSafeString("customer_safety_pin")
                .ifBlank { row.optSafeString("customerSafetyPin") }
                .ifBlank { row.optSafeString("safetyPin", "") }
        )
    }

    private fun loadFromPreferences() {
        val raw = prefs?.getString(KEY_BOOKINGS_JSON, null) ?: return
        try {
            val arr = JSONArray(raw)
            val parsed = parseServerBookingsJson(arr)
            _bookings.value = parsed
            if (_selectedBooking.value == null && parsed.isNotEmpty()) {
                _selectedBooking.value = parsed.first()
            }
        } catch (_: Exception) {
            _bookings.value = emptyList()
        }
    }

    @Synchronized
    private fun saveToPreferences() {
        val current = _bookings.value
        val arr = JSONArray()
        for (b in current) {
            val obj = JSONObject()
            obj.put("id", b.id)
            obj.put("bookingReference", b.reference)
            obj.put("serviceTitle", b.serviceTitle)
            obj.put("categoryName", b.categoryName)
            obj.put("technicianName", b.technicianName)
            obj.put("technicianAvatar", b.technicianAvatar)
            obj.put("technicianRating", b.technicianRating)
            obj.put("customerAddress", b.customerAddress)
            obj.put("scheduledTime", b.scheduledTime)
            obj.put("baseAmount", b.baseAmount)
            obj.put("extraPartsAmount", b.extraPartsAmount)
            obj.put("taxAmount", b.taxAmount)
            obj.put("totalAmount", b.totalAmount)
            obj.put("status", b.status.name)
            obj.put("safetyPin", b.safetyPin)
            arr.put(obj)
        }
        prefs?.edit()?.putString(KEY_BOOKINGS_JSON, arr.toString())?.apply()
    }

    fun addBooking(booking: Booking) {
        _bookings.update { listOf(booking) + it }
        _selectedBooking.value = booking
        saveToPreferences()
    }

    fun updateStatus(bookingId: String, newStatus: BookingStatus) {
        _bookings.update { list ->
            list.map {
                if (it.id == bookingId || it.reference == bookingId) it.copy(status = newStatus) else it
            }
        }
        _selectedBooking.value = _bookings.value.firstOrNull { it.id == bookingId || it.reference == bookingId }
            ?: _selectedBooking.value
        saveToPreferences()
    }

    suspend fun syncFromBackend(): Boolean {
        val res = ApiClient.fetchBookings()
        val arr = res.getOrNull() ?: return false
        val parsed = parseServerBookingsJson(arr)
        _bookings.value = parsed
        if (parsed.isNotEmpty()) {
            _selectedBooking.value = parsed.first()
        }
        saveToPreferences()
        return true
    }

    suspend fun fetchBookingDetail(bookingId: String): Result<JSONObject> {
        val res = ApiClient.fetchBookingDetails(bookingId)
        res.onSuccess { json ->
            val data = json.optJSONObject("data") ?: json
            val bookingObj = data.optJSONObject("booking") ?: data
            val parsed = parseServerBookingObject(bookingObj)
            if (parsed.id.isNotBlank()) {
                _bookings.update { list ->
                    val replaced = list.map { if (it.id == parsed.id) parsed else it }
                    if (replaced.any { it.id == parsed.id }) replaced else listOf(parsed) + replaced
                }
                if (_selectedBooking.value?.id == parsed.id || _selectedBooking.value == null) {
                    _selectedBooking.value = parsed
                }
                saveToPreferences()
            }
        }
        return res
    }

    suspend fun cancelBooking(bookingId: String, reason: String): Result<Unit> {
        val res = ApiClient.cancelBooking(bookingId, reason)
        return res.fold(
            onSuccess = {
                updateStatus(bookingId, BookingStatus.CANCELLED)
                syncFromBackend()
                Result.success(Unit)
            },
            onFailure = { Result.failure(it) }
        )
    }

    suspend fun rescheduleBooking(
        bookingId: String,
        scheduledStart: String,
        reason: String? = null
    ): Result<Unit> {
        val res = ApiClient.rescheduleBooking(bookingId, scheduledStart, reason)
        return res.fold(
            onSuccess = {
                syncFromBackend()
                Result.success(Unit)
            },
            onFailure = { Result.failure(it) }
        )
    }

    suspend fun createAndAuthorizeBooking(
        serviceId: String,
        serviceTitle: String,
        categoryName: String,
        addressText: String,
        baseAmount: Double,
        isEmergency: Boolean,
        accessInstructions: String? = null,
        scheduledStart: String? = null
    ): Result<Booking> {
        val payload = JSONObject().apply {
            put("serviceId", serviceId)
            put("addressText", addressText)
            put("latitude", ApiClient.defaultMapLat)
            put("longitude", ApiClient.defaultMapLng)
            put("priority", if (isEmergency) "EMERGENCY" else "STANDARD")
            if (!accessInstructions.isNullOrBlank()) put("accessInstructions", accessInstructions)
            if (!scheduledStart.isNullOrBlank()) put("scheduledStart", scheduledStart)
        }
        val createRes = ApiClient.createBooking(payload)
        val resJson = createRes.getOrElse { return Result.failure(it) }
        val data = resJson.optJSONObject("data") ?: resJson
        val bookingId = data.optString("bookingId", data.optString("id", ""))
        if (bookingId.isBlank()) {
            return Result.failure(Exception("Server did not return a valid booking ID."))
        }
        val confirmRes = ApiClient.waitForPaymentIntentAndConfirm(bookingId)
        val confirmJson = confirmRes.getOrElse {
            return Result.failure(it)
        }
        val confirmData = confirmJson.optJSONObject("data") ?: confirmJson
        val requiresClientAction = confirmData.optBoolean("requiresClientAction", false)
        val checkoutRedirectUrl = confirmData.optString("checkoutRedirectUrl", "").ifBlank { null }
        val tax = baseAmount * (ApiClient.vatPercent / 100.0)
        val created = Booking(
            id = bookingId,
            reference = data.optString("bookingReference", bookingId),
            serviceTitle = serviceTitle,
            categoryName = categoryName,
            technicianName = "Awaiting Assigned Pro",
            technicianAvatar = "",
            technicianRating = 0.0,
            customerAddress = addressText,
            scheduledTime = scheduledStart ?: "Today",
            baseAmount = baseAmount,
            extraPartsAmount = 0.0,
            taxAmount = tax,
            totalAmount = baseAmount + tax,
            status = BookingStatus.REQUESTED,
            safetyPin = data.optString("customerSafetyPin", data.optString("safetyPin", "")),
            requiresClientAction = requiresClientAction,
            checkoutRedirectUrl = checkoutRedirectUrl
        )
        addBooking(created)
        return Result.success(created)
    }
}
