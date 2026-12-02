package com.serviceos.app.ui.customer

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.serviceos.app.core.theme.LocalExtraColors
import com.serviceos.app.data.model.AmcPlan
import com.serviceos.app.data.network.ApiClient
import com.serviceos.app.data.repository.MobileFeatureRepository
import com.serviceos.app.data.repository.ServiceRepository
import com.serviceos.app.ui.components.*
import kotlinx.coroutines.launch

/** Page 61 — Service Packages / AMC Plans */
@Composable
fun ServicePackagesAmcScreen(onBack: () -> Unit, onSelectPlan: (AmcPlan) -> Unit) {
    val plans by MobileFeatureRepository.amcPlans.collectAsState()
    val extra = LocalExtraColors.current
    LaunchedEffect(Unit) { MobileFeatureRepository.refreshAmcPlans() }

    SoScreen(title = "Service Packages & AMC", subtitle = "Year-round preventive maintenance plans", onBack = onBack) {
        if (plans.isEmpty()) {
            item { SoEmptyState(Icons.Default.WorkspacePremium, "No AMC plans available", "Annual maintenance plans appear here when published.") }
        } else {
            items(plans, key = { it.id }) { plan ->
                SoCard(highlighted = plan.isPopular, onClick = { onSelectPlan(plan) }) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(plan.name, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black))
                        if (plan.isPopular) SoStatusPill("MOST POPULAR", extra.alertOrange)
                    }
                    Text("${plan.durationMonths} Months • ${plan.totalVisits} Scheduled Visits", style = MaterialTheme.typography.bodySmall, color = extra.textSecondary)
                    Spacer(Modifier.height(8.dp))
                    plan.inclusions.take(3).forEach { inc ->
                        Text("✓ $inc", style = MaterialTheme.typography.bodySmall, color = extra.freshGreen, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(ApiClient.formatCurrency(plan.priceCents / 100.0), style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black), color = MaterialTheme.colorScheme.primary)
                        Button(onClick = { onSelectPlan(plan) }, shape = RoundedCornerShape(50)) { Text("View Plan →") }
                    }
                }
            }
        }
    }
}

/** Page 62 — AMC Plan Detail & Buy */
@Composable
fun AmcPlanDetailBuyScreen(onBack: () -> Unit, onPurchased: () -> Unit) {
    val plan by MobileFeatureRepository.selectedAmcPlan.collectAsState()
    val scope = rememberCoroutineScope()
    val extra = LocalExtraColors.current
    var accepted by remember { mutableStateOf(true) }
    var statusMsg by remember { mutableStateOf<String?>(null) }

    SoScreen(title = "Plan Details", subtitle = plan?.name ?: "AMC Package", onBack = onBack) {
        if (plan == null) {
            item { SoEmptyState(Icons.Default.WorkspacePremium, "No plan selected", "Select an AMC package from the plans list.") }
        } else {
            val p = plan!!
            item {
                SoHeroCard(
                    eyebrow = p.category,
                    title = "${p.name} • ${ApiClient.formatCurrency(p.priceCents / 100.0)}",
                    body = "${p.durationMonths} months coverage • ${p.totalVisits} visits included",
                    icon = Icons.Default.VerifiedUser
                )
            }
            item {
                SoCard {
                    Text("What's Included", fontWeight = FontWeight.ExtraBold)
                    Spacer(Modifier.height(6.dp))
                    p.inclusions.forEach { Text("✓ $it", style = MaterialTheme.typography.bodySmall) }
                    if (p.exclusions.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        Text("Exclusions", fontWeight = FontWeight.Bold, color = extra.textSecondary)
                        p.exclusions.forEach { Text("• $it", style = MaterialTheme.typography.labelSmall, color = extra.textSecondary) }
                    }
                }
            }
            item {
                SoCheckRow("I accept the AMC plan terms and coverage schedule", accepted) { accepted = !accepted }
            }
            if (statusMsg != null) item { Text(statusMsg!!, color = extra.freshGreen, fontWeight = FontWeight.Bold) }
            item {
                SoPrimaryButton(text = "Buy Plan (${ApiClient.formatCurrency(p.priceCents / 100.0)})", enabled = accepted, onClick = {
                    scope.launch {
                        MobileFeatureRepository.subscribeAmcPlan(p.id).onSuccess {
                            statusMsg = "AMC subscription activated."
                            onPurchased()
                        }.onFailure { statusMsg = it.message ?: "Sign in to purchase plan." }
                    }
                })
            }
        }
    }
}

/** Page 63 — Schedule For Later Booking */
@Composable
fun ScheduleForLaterScreen(onBack: () -> Unit, onConfirmed: () -> Unit) {
    val svc = ServiceRepository.selectedService
    val extra = LocalExtraColors.current
    var selectedDate by remember { mutableStateOf("Tomorrow") }
    var selectedSlot by remember { mutableStateOf("09:00 AM - 11:00 AM") }
    var instructions by remember { mutableStateOf("") }

    SoScreen(title = "Schedule Your Service", subtitle = svc?.title ?: "Select future slot", onBack = onBack) {
        item {
            SoCard {
                Text("Choose Date", fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Tomorrow", "In 2 Days", "This Weekend").forEach { d -> SoChip(d, selectedDate == d) { selectedDate = d } }
                }
                Spacer(Modifier.height(14.dp))
                Text("Available Time Slots (Local Time)", fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.height(8.dp))
                listOf("09:00 AM - 11:00 AM", "11:00 AM - 01:00 PM", "02:00 PM - 04:00 PM", "04:00 PM - 06:00 PM").forEach { slot ->
                    SoCheckRow(slot, selectedSlot == slot) { selectedSlot = slot }
                    Spacer(Modifier.height(6.dp))
                }
                OutlinedTextField(
                    value = instructions,
                    onValueChange = { instructions = it },
                    label = { Text("Special Instructions (Optional)") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
        item { SoPrimaryButton(text = "Confirm Schedule  →", onClick = onConfirmed) }
    }
}

/** Page 64 — Repeat Booking */
@Composable
fun RepeatBookingScreen(onBack: () -> Unit, onConfirmed: () -> Unit) {
    val svc = ServiceRepository.selectedService
    var frequency by remember { mutableStateOf("Every Month") }
    var visits by remember { mutableStateOf(4) }
    val unitPrice = svc?.basePrice ?: 0.0

    SoScreen(title = "Repeat Your Service", subtitle = svc?.title ?: "Recurring Maintenance", onBack = onBack) {
        item {
            SoCard {
                Text("Repeat Frequency", fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Weekly", "Every 2 Weeks", "Every Month", "Quarterly").forEach { f ->
                        SoChip(f, frequency == f) { frequency = f }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Number of Visits", fontWeight = FontWeight.Bold)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = { if (visits > 2) visits-- }) { Text("-") }
                        Text("$visits", fontWeight = FontWeight.Black)
                        OutlinedButton(onClick = { if (visits < 12) visits++ }) { Text("+") }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text("Estimated Total: ${ApiClient.formatCurrency(unitPrice * visits)}", fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.primary)
            }
        }
        item { SoPrimaryButton(text = "Set Recurring Schedule  →", onClick = onConfirmed) }
    }
}

/** Page 65 — Booking For Someone Else */
@Composable
fun BookForSomeoneElseScreen(onBack: () -> Unit, onAddFamily: () -> Unit, onContinue: () -> Unit) {
    val members by MobileFeatureRepository.familyMembers.collectAsState()
    val extra = LocalExtraColors.current
    var recipientName by remember { mutableStateOf("") }
    var recipientPhone by remember { mutableStateOf("") }
    var relationship by remember { mutableStateOf("Family Member") }

    LaunchedEffect(Unit) { MobileFeatureRepository.refreshFamilyMembers() }

    SoScreen(title = "Book for Someone Else", subtitle = "Arrange service for family or friends", onBack = onBack) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Family Member", "Friend", "Other").forEach { r -> SoChip(r, relationship == r) { relationship = r } }
            }
        }
        if (members.isNotEmpty()) {
            item { SoSectionHeader("Saved Family Profiles") }
            items(members, key = { it.id }) { m ->
                SoListRow(
                    icon = Icons.Default.Person,
                    title = m.fullName,
                    subtitle = "${m.relationship} • ${m.phone}",
                    onClick = { recipientName = m.fullName; recipientPhone = m.phone }
                )
            }
        }
        item {
            SoCard {
                OutlinedTextField(value = recipientName, onValueChange = { recipientName = it }, label = { Text("Recipient Name") }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = recipientPhone, onValueChange = { recipientPhone = it }, label = { Text("Recipient Mobile Number") }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = onAddFamily) { Text("+ Add Saved Family Member") }
            }
        }
        item { SoPrimaryButton(text = "Continue to Booking  →", onClick = onContinue) }
    }
}

/** Page 66 — Add Family Member Profile */
@Composable
fun AddFamilyMemberScreen(onBack: () -> Unit, onSaved: () -> Unit) {
    val scope = rememberCoroutineScope()
    val extra = LocalExtraColors.current
    var name by remember { mutableStateOf("") }
    var rel by remember { mutableStateOf("Father") }
    var phone by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var isDefault by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }

    SoScreen(title = "Add Family Member", subtitle = "Save details for faster family bookings", onBack = onBack) {
        item {
            SoCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Full Name *") }, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Father", "Mother", "Spouse", "Other").forEach { r -> SoChip(r, rel == r) { rel = r } }
                    }
                    OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Mobile Number *") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Email (Optional)") }, modifier = Modifier.fillMaxWidth())
                    if (err != null) Text(err!!, color = extra.errorRed)
                }
            }
        }
        item { SoToggleRow("Set as default family member", "Preselect for family bookings", isDefault) { isDefault = it } }
        item {
            SoPrimaryButton(text = "Save Family Member", onClick = {
                if (name.isBlank() || phone.isBlank()) {
                    err = "Name and mobile number are required."
                    return@SoPrimaryButton
                }
                scope.launch {
                    MobileFeatureRepository.addFamilyMember(name, rel, phone, email, isDefault)
                        .onSuccess { onSaved() }
                        .onFailure { err = it.message ?: "Unable to save family member." }
                }
            })
        }
    }
}

/** Page 67 — Emergency Contact Screen */
@Composable
fun EmergencyContactScreen(onBack: () -> Unit, onSaved: () -> Unit) {
    val contacts by MobileFeatureRepository.emergencyContacts.collectAsState()
    val scope = rememberCoroutineScope()
    val extra = LocalExtraColors.current
    var name by remember { mutableStateOf("") }
    var rel by remember { mutableStateOf("Spouse") }
    var phone by remember { mutableStateOf("") }
    var altPhone by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        MobileFeatureRepository.refreshEmergencyContacts()
    }
    LaunchedEffect(contacts) {
        contacts.firstOrNull()?.let { c ->
            if (name.isBlank()) name = c.contactName
            if (phone.isBlank()) phone = c.phone
            if (altPhone.isBlank()) altPhone = c.altPhone
            rel = c.relationship
        }
    }

    SoScreen(title = "Emergency Contact", subtitle = "Safety assistance contact for appointments", onBack = onBack) {
        item {
            SoCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Contact Name *") }, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Spouse", "Father", "Mother", "Friend").forEach { r -> SoChip(r, rel == r) { rel = r } }
                    }
                    OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Primary Mobile *") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = altPhone, onValueChange = { altPhone = it }, label = { Text("Alternate Mobile (Optional)") }, modifier = Modifier.fillMaxWidth())
                    Text(
                        "Used only in safety-related service situations with your consent.",
                        style = MaterialTheme.typography.labelSmall,
                        color = extra.textSecondary
                    )
                    if (err != null) Text(err!!, color = extra.errorRed)
                }
            }
        }
        item {
            SoPrimaryButton(text = "Save Emergency Contact", onClick = {
                if (name.isBlank() || phone.isBlank()) {
                    err = "Contact name and phone are required."
                    return@SoPrimaryButton
                }
                scope.launch {
                    MobileFeatureRepository.saveEmergencyContact(name, rel, phone, altPhone)
                        .onSuccess { onSaved() }
                        .onFailure { err = it.message ?: "Unable to save emergency contact." }
                }
            })
        }
    }
}
