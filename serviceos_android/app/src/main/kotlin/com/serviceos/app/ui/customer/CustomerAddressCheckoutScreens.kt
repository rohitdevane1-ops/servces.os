package com.serviceos.app.ui.customer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.serviceos.app.core.theme.LocalExtraColors
import com.serviceos.app.data.network.ApiClient
import com.serviceos.app.data.repository.BookingRepository
import com.serviceos.app.data.repository.MobileFeatureRepository
import com.serviceos.app.data.repository.ServiceRepository
import com.serviceos.app.ui.components.*
import kotlinx.coroutines.launch

/** Page 30 — Saved Address List */
@Composable
fun SavedAddressListScreen(
    onBack: () -> Unit,
    onAddAddress: () -> Unit,
    onAddressSelected: () -> Unit
) {
    val addresses by MobileFeatureRepository.addresses.collectAsState()
    val scope = rememberCoroutineScope()
    val extra = LocalExtraColors.current

    LaunchedEffect(Unit) { MobileFeatureRepository.refreshAddresses() }

    SoScreen(title = "Saved Addresses", subtitle = "Select your service location", onBack = onBack) {
        if (addresses.isEmpty()) {
            item {
                SoEmptyState(
                    Icons.Default.LocationOn,
                    "No saved addresses",
                    "Add your home or office address so technicians can reach you accurately.",
                    ctaLabel = "+ Add New Address",
                    onCta = onAddAddress
                )
            }
        } else {
            items(addresses, key = { it.id }) { addr ->
                SoCard(highlighted = addr.isDefault, onClick = {
                    scope.launch {
                        MobileFeatureRepository.setDefaultAddress(addr.id)
                        onAddressSelected()
                    }
                }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Home, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(addr.label, fontWeight = FontWeight.ExtraBold)
                                if (addr.isDefault) SoStatusPill("Default", extra.freshGreen)
                            }
                            Text("${addr.addressLine1}, ${addr.city} ${addr.postalCode}", style = MaterialTheme.typography.bodySmall, color = extra.textSecondary)
                        }
                    }
                }
            }
        }
        item { SoPrimaryButton(text = "+ Add New Address", onClick = onAddAddress) }
    }
}

/** Page 31 — Add New Address */
@Composable
fun AddNewAddressScreen(onBack: () -> Unit, onSaved: () -> Unit) {
    val scope = rememberCoroutineScope()
    val extra = LocalExtraColors.current
    var label by remember { mutableStateOf("Home") }
    var line1 by remember { mutableStateOf("") }
    var line2 by remember { mutableStateOf("") }
    var landmark by remember { mutableStateOf("") }
    var city by remember { mutableStateOf("") }
    var state by remember { mutableStateOf("") }
    var postal by remember { mutableStateOf("") }
    var isDefault by remember { mutableStateOf(true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }

    SoScreen(title = "Add Service Address", subtitle = "Accurate address helps technicians arrive on time", onBack = onBack) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Home", "Office", "Other").forEach { tag ->
                    SoChip(tag, label == tag) { label = tag }
                }
            }
        }
        item {
            SoCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = line1, onValueChange = { line1 = it }, label = { Text("House / Flat / Street *") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = line2, onValueChange = { line2 = it }, label = { Text("Building / Apartment") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = landmark, onValueChange = { landmark = it }, label = { Text("Landmark (Optional)") }, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = city, onValueChange = { city = it }, label = { Text("City *") }, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = state, onValueChange = { state = it }, label = { Text("State *") }, modifier = Modifier.weight(1f))
                    }
                    OutlinedTextField(value = postal, onValueChange = { postal = it }, label = { Text("Postal / PIN Code *") }, modifier = Modifier.fillMaxWidth())
                }
            }
        }
        item {
            SoToggleRow("Set as default address", "Use automatically for future bookings", isDefault) { isDefault = it }
        }
        if (errorMsg != null) {
            item { Text(errorMsg!!, color = extra.errorRed, style = MaterialTheme.typography.bodySmall) }
        }
        item {
            SoPrimaryButton(
                text = if (saving) "Saving..." else "Save Address",
                enabled = !saving,
                onClick = {
                    if (line1.isBlank() || city.isBlank() || state.isBlank() || postal.isBlank()) {
                        errorMsg = "Please complete all required address fields."
                        return@SoPrimaryButton
                    }
                    saving = true
                    scope.launch {
                        val res = MobileFeatureRepository.addAddress(label, line1, line2, landmark, city, state, postal, isDefault)
                        saving = false
                        res.onSuccess { onSaved() }.onFailure { errorMsg = it.message ?: "Unable to save address." }
                    }
                }
            )
        }
    }
}

/** Page 32 — Booking Summary */
@Composable
fun BookingSummaryScreen(
    onBack: () -> Unit,
    onApplyPromo: () -> Unit,
    onContinueToPayment: () -> Unit
) {
    val svc = ServiceRepository.selectedService
    val addresses by MobileFeatureRepository.addresses.collectAsState()
    val defAddr = addresses.firstOrNull { it.isDefault } ?: addresses.firstOrNull()
    val basePrice = svc?.basePrice ?: 0.0
    val visitFee = 20.0
    val total = basePrice + visitFee
    val extra = LocalExtraColors.current

    SoScreen(title = "Review Your Booking", subtitle = "Verify details and pricing before payment", onBack = onBack) {
        item {
            SoCard {
                Text(svc?.title ?: "Selected Service", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black))
                Spacer(Modifier.height(4.dp))
                Text("${svc?.durationMinutes ?: 60} mins • Verified Professional", style = MaterialTheme.typography.bodySmall, color = extra.textSecondary)
            }
        }
        item {
            SoListRow(
                icon = Icons.Default.LocationOn,
                title = defAddr?.label ?: "Service Address",
                subtitle = defAddr?.let { "${it.addressLine1}, ${it.city}" } ?: "Address configured during booking",
                accent = extra.alertOrange
            )
        }
        item {
            SoListRow(
                icon = Icons.Default.LocalOffer,
                title = "Apply Promo Code",
                subtitle = "View eligible discounts & coupons",
                accent = extra.alertOrange,
                onClick = onApplyPromo
            )
        }
        item {
            SoCard {
                Text("Price Details", fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.height(8.dp))
                SummaryRow("Service Fee", ApiClient.formatCurrency(basePrice))
                SummaryRow("Dispatch / Visit Fee", ApiClient.formatCurrency(visitFee))
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                SummaryRow("Total Payable", ApiClient.formatCurrency(total), bold = true)
            }
        }
        item {
            SoPrimaryButton(text = "Continue to Payment  →", onClick = onContinueToPayment)
        }
    }
}

/** Page 33 — Promo Code Apply */
@Composable
fun PromoCodeApplyScreen(onBack: () -> Unit, onApplied: () -> Unit) {
    val offers by MobileFeatureRepository.offers.collectAsState()
    val scope = rememberCoroutineScope()
    val extra = LocalExtraColors.current
    var code by remember { mutableStateOf("") }
    var feedback by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) { MobileFeatureRepository.refreshOffers() }

    SoScreen(title = "Offers & Promo Codes", subtitle = "Apply an eligible discount code", onBack = onBack) {
        item {
            SoCard {
                OutlinedTextField(value = code, onValueChange = { code = it.uppercase() }, label = { Text("Enter promo code") }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(10.dp))
                SoPrimaryButton(text = "Apply Code", onClick = {
                    val orderCents = ((ServiceRepository.selectedService?.basePrice ?: 100.0) * 100).toLong()
                    scope.launch {
                        MobileFeatureRepository.validatePromoCode(code, orderCents).onSuccess { disc ->
                            feedback = "Discount applied: ${ApiClient.formatCurrency(disc / 100.0)}"
                            onApplied()
                        }.onFailure { feedback = it.message ?: "Invalid promo code." }
                    }
                })
                if (feedback != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(feedback!!, color = extra.alertOrange, fontWeight = FontWeight.Bold)
                }
            }
        }
        item { SoSectionHeader("Available Offers") }
        if (offers.isEmpty()) {
            item { SoEmptyState(Icons.Default.LocalOffer, "No active offers", "Promotional offers appear when published by the provider.") }
        } else {
            items(offers, key = { it.id }) { offer ->
                SoCard(onClick = { code = offer.code }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(offer.code, fontWeight = FontWeight.Black, color = extra.alertOrange)
                            Text(offer.title, fontWeight = FontWeight.Bold)
                            Text(offer.subtitle, style = MaterialTheme.typography.labelSmall, color = extra.textSecondary)
                        }
                        SoStatusPill("TAP TO USE", MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}

/** Page 34 — Payment Method Selection */
@Composable
fun PaymentMethodSelectionScreen(
    onBack: () -> Unit,
    onUpi: () -> Unit,
    onCard: () -> Unit,
    onCashConfirmed: () -> Unit
) {
    var method by remember { mutableStateOf("UPI") }
    val amount = (ServiceRepository.selectedService?.basePrice ?: 0.0) + 20.0
    val extra = LocalExtraColors.current

    SoScreen(title = "Choose Payment Method", subtitle = "Encrypted payment processing", onBack = onBack) {
        item {
            SoCard {
                Text("Amount Payable", color = extra.textSecondary, style = MaterialTheme.typography.labelSmall)
                Text(ApiClient.formatCurrency(amount), style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Black), color = MaterialTheme.colorScheme.primary)
            }
        }
        listOf(
            Triple("UPI", "UPI Instant Pay", "Pay via supported UPI handle or app"),
            Triple("CARD", "Debit / Credit Card", "Visa, Mastercard, RuPay with 3-D Secure"),
            Triple("CASH", "Cash After Service", "Pay technician directly after job completion")
        ).forEach { (id, title, sub) ->
            item {
                SoCard(highlighted = method == id, onClick = { method = id }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(title, fontWeight = FontWeight.ExtraBold)
                            Text(sub, style = MaterialTheme.typography.labelSmall, color = extra.textSecondary)
                        }
                        RadioButton(selected = method == id, onClick = { method = id })
                    }
                }
            }
        }
        item {
            SoPrimaryButton(
                text = "Continue to Pay ${ApiClient.formatCurrency(amount)}",
                onClick = {
                    when (method) {
                        "UPI" -> onUpi()
                        "CARD" -> onCard()
                        else -> onCashConfirmed()
                    }
                }
            )
        }
    }
}

/** Page 35 — Instant Pay / Wallet Handoff (PCI-Safe) */
@Composable
fun UpiPaymentScreen(onBack: () -> Unit, onSuccess: () -> Unit, onFailure: () -> Unit) {
    val amount = (ServiceRepository.selectedService?.basePrice ?: 0.0) + 20.0
    val extra = LocalExtraColors.current

    SoScreen(title = "Instant Payment / Wallet", subtitle = "Authorized via server payment intent", onBack = onBack) {
        item {
            SoHeroCard(
                eyebrow = "PCI-COMPLIANT CHECKOUT",
                title = "Gateway Payment Authorization",
                body = "Use Booking Wizard Checkout to create a real order and authorize ${ApiClient.formatCurrency(amount)} through the tenant payment gateway.",
                icon = Icons.Default.Lock
            )
        }
        item { SoPrimaryButton(text = "Proceed to Booking Checkout", onClick = onBack) }
    }
}

/** Page 36 — Card Payment (PCI-Safe Hosted Gateway Notice) */
@Composable
fun CardPaymentScreen(onBack: () -> Unit, onSuccess: () -> Unit, onFailure: () -> Unit) {
    val amount = (ServiceRepository.selectedService?.basePrice ?: 0.0) + 20.0

    SoScreen(title = "Card Payment", subtitle = "Tokenized gateway checkout", onBack = onBack) {
        item {
            SoHeroCard(
                eyebrow = "TOKENIZED CARD CHECKOUT",
                title = "Hosted Gateway Authorization",
                body = "Card numbers and CVV are never stored in app memory. Authorize ${ApiClient.formatCurrency(amount)} securely via Booking Wizard payment intent.",
                icon = Icons.Default.CreditCard
            )
        }
        item { SoPrimaryButton(text = "Open Booking Checkout", onClick = onBack) }
    }
}

/** Page 37 — Payment Failed */
@Composable
fun PaymentFailedScreen(onBack: () -> Unit, onRetry: () -> Unit, onChooseAnother: () -> Unit, onSupport: () -> Unit) {
    val extra = LocalExtraColors.current
    SoScreen(title = "Payment Unsuccessful", subtitle = "Your booking details are preserved", onBack = onBack) {
        item {
            SoCard {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Box(Modifier.size(64.dp).clip(CircleShape).background(extra.softError), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.ErrorOutline, null, tint = extra.errorRed, modifier = Modifier.size(34.dp))
                    }
                    Text("Payment Could Not Be Completed", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black))
                    Text("No duplicate charge was applied. Retry or choose another payment method.", style = MaterialTheme.typography.bodySmall, color = extra.textSecondary)
                }
            }
        }
        item { SoOrangeButton(text = "Retry Payment", onClick = onRetry) }
        item { SoSecondaryButton(text = "Choose Another Method", onClick = onChooseAnother) }
        item { TextButton(onClick = onSupport, modifier = Modifier.fillMaxWidth()) { Text("Contact Support") } }
    }
}

/** Page 38 — Booking Confirmation */
@Composable
fun BookingConfirmationScreen(
    onTrackBooking: () -> Unit,
    onViewDetails: () -> Unit,
    onShareWhatsApp: () -> Unit,
    onHome: () -> Unit
) {
    val booking = BookingRepository.activeBooking
    val extra = LocalExtraColors.current

    SoScreen(title = "Booking Confirmed", subtitle = booking?.reference ?: "Order Submitted", onBack = onHome) {
        item {
            SoCard {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Box(Modifier.size(68.dp).clip(CircleShape).background(extra.softMint), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.CheckCircle, null, tint = extra.freshGreen, modifier = Modifier.size(40.dp))
                    }
                    Text("Booking Confirmed!", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black))
                    Text(booking?.serviceTitle ?: "Home Service Order", fontWeight = FontWeight.Bold)
                    Text(booking?.customerAddress ?: "", style = MaterialTheme.typography.bodySmall, color = extra.textSecondary)
                }
            }
        }
        item { SoPrimaryButton(text = "Track Booking Live  →", onClick = onTrackBooking) }
        item { SoSecondaryButton(text = "View Booking Details", onClick = onViewDetails) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onShareWhatsApp, modifier = Modifier.weight(1f)) { Text("Share") }
                OutlinedButton(onClick = onHome, modifier = Modifier.weight(1f)) { Text("Home") }
            }
        }
    }
}

/** Page 39 — Booking Detail - Full Status */
@Composable
fun BookingDetailFullScreen(
    onBack: () -> Unit,
    onTrackLive: () -> Unit,
    onChat: () -> Unit,
    onVoiceCall: () -> Unit,
    onVideoCall: () -> Unit,
    onCancel: () -> Unit,
    onInvoice: () -> Unit,
    onComplaint: () -> Unit
) {
    val b = BookingRepository.activeBooking
    val extra = LocalExtraColors.current

    SoScreen(title = "Booking Details", subtitle = b?.reference ?: "Order Status", onBack = onBack) {
        if (b == null) {
            item { SoEmptyState(Icons.Default.Receipt, "No booking selected", "Select a booking from My Bookings to inspect its timeline.") }
        } else {
            item {
                SoCard {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(b.serviceTitle, fontWeight = FontWeight.Black)
                        SoStatusPill(b.status.label, extra.freshGreen)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text("Booking ID: ${b.reference} • ${b.customerAddress}", style = MaterialTheme.typography.bodySmall, color = extra.textSecondary)
                    Text("Technician: ${b.technicianName}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                }
            }
            item {
                SoCard {
                    Text("Booking Progress", fontWeight = FontWeight.ExtraBold)
                    Spacer(Modifier.height(10.dp))
                    val activeIdx = when (b.status.name) {
                        "REQUESTED", "BROADCASTING" -> 1
                        "DISPATCHED" -> 2
                        "EN_ROUTE" -> 3
                        "ON_SITE", "IN_PROGRESS" -> 4
                        "COMPLETED" -> 6
                        else -> 1
                    }
                    VerticalStatusTimeline(
                        listOf(
                            "Booking Confirmed" to if (activeIdx >= 1) 2 else 0,
                            "Technician Assigned" to if (activeIdx > 2) 2 else if (activeIdx == 2) 1 else 0,
                            "Technician On The Way" to if (activeIdx > 3) 2 else if (activeIdx == 3) 1 else 0,
                            "Service In Progress" to if (activeIdx > 4) 2 else if (activeIdx == 4) 1 else 0,
                            "Service Completed" to if (activeIdx >= 6) 2 else 0
                        )
                    )
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onVoiceCall, modifier = Modifier.weight(1f)) { Text("Call") }
                    OutlinedButton(onClick = onVideoCall, modifier = Modifier.weight(1f)) { Text("Video") }
                    OutlinedButton(onClick = onChat, modifier = Modifier.weight(1f)) { Text("Chat") }
                }
            }
            item { SoPrimaryButton(text = "Live Dispatch Radar  →", onClick = onTrackLive) }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onInvoice, modifier = Modifier.weight(1f)) { Text("Invoice") }
                    OutlinedButton(onClick = onComplaint, modifier = Modifier.weight(1f)) { Text("Report") }
                    OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f)) { Text("Cancel", color = extra.errorRed) }
                }
            }
        }
    }
}

@Composable
private fun SummaryRow(label: String, value: String, bold: Boolean = false) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, fontWeight = if (bold) FontWeight.ExtraBold else FontWeight.Normal)
        Text(value, fontWeight = if (bold) FontWeight.Black else FontWeight.Bold)
    }
}
