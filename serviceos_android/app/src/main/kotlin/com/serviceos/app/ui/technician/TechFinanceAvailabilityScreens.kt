package com.serviceos.app.ui.technician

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
import com.serviceos.app.data.network.ApiClient
import com.serviceos.app.data.repository.MobileFeatureRepository
import com.serviceos.app.ui.components.*
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

/** Page 80 — Withdraw Money */
@Composable
fun TechWithdrawMoneyScreen(onBack: () -> Unit, onPayoutHistory: () -> Unit) {
    val extra = LocalExtraColors.current
    var availableCents by remember { mutableStateOf(0L) }
    var pendingCents by remember { mutableStateOf(0L) }
    var amountInput by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf<String?>(null) }
    var showConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        ApiClient.fetchTechnicianEarnings().onSuccess { json ->
            val d = json.optJSONObject("data")
            availableCents = d?.optLong("unpaidBalanceCents", d.optLong("availableBalanceCents", 0L)) ?: 0L
            pendingCents = d?.optLong("totalDisbursedCents", d.optLong("pendingPayoutCents", 0L)) ?: 0L
        }
    }

    if (showConfirm) {
        AlertDialog(
            onDismissRequest = { showConfirm = false },
            title = { Text("Settlement Schedule", fontWeight = FontWeight.Black) },
            text = { Text("Verified payouts are settled to your bank account by Admin Finance via the payout ledger.") },
            confirmButton = {
                Button(onClick = { showConfirm = false; msg = "Review payout transfers under Payout History." }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showConfirm = false }) { Text("Close") } }
        )
    }

    SoScreen(title = "Withdraw Money", subtitle = "Available payout balance", onBack = onBack) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                SoStatTile("Unpaid Balance", ApiClient.formatCurrency(availableCents / 100.0), extra.freshGreen, Modifier.weight(1f), Icons.Default.AccountBalanceWallet)
                SoStatTile("Disbursed", ApiClient.formatCurrency(pendingCents / 100.0), extra.alertOrange, Modifier.weight(1f), Icons.Default.Schedule)
            }
        }
        item {
            SoCard {
                Text("Withdrawal Amount", fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = amountInput, onValueChange = { amountInput = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("Enter Amount") }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("50", "100", "250").forEach { q -> SoChip(q, amountInput == q) { amountInput = q } }
                }
                if (msg != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(msg!!, color = extra.freshGreen, fontWeight = FontWeight.Bold)
                }
            }
        }
        item { SoPrimaryButton(text = "Request Withdrawal", onClick = { showConfirm = true }) }
        item { SoSecondaryButton(text = "View Payout History", onClick = onPayoutHistory) }
    }
}

/** Page 81 — Payout History */
@Composable
fun TechPayoutHistoryScreen(onBack: () -> Unit, onSupport: () -> Unit) {
    val extra = LocalExtraColors.current
    var filter by remember { mutableStateOf("All") }
    var payouts by remember { mutableStateOf<List<Triple<String, String, Long>>>(emptyList()) }

    LaunchedEffect(Unit) {
        ApiClient.fetchTechnicianEarnings().onSuccess { json ->
            val d = json.optJSONObject("data")
            val arr = d?.optJSONArray("recentPayouts") ?: d?.optJSONArray("payouts") ?: JSONArray()
            payouts = List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                val amt = o.optString("amountCents")
                    .ifBlank { o.optString("amount_cents", "0") }
                    .toLongOrNull() ?: o.optLong("amountCents", o.optLong("amount_cents", 0L))
                Triple(o.optString("id"), o.optString("status", "PAID"), amt)
            }
        }
    }

    SoScreen(title = "Payout History", subtitle = "Transfers & settlement status", onBack = onBack) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("All", "PAID", "PROCESSING", "FAILED").forEach { f -> SoChip(f, filter == f) { filter = f } }
            }
        }
        if (payouts.isNotEmpty()) {
            item {
                val trend = payouts.take(4).reversed().mapIndexed { idx, p -> "P${idx + 1}" to (p.third / 100f).coerceAtLeast(1f) }
                SoCard {
                    Text("Recent Payout Trend", fontWeight = FontWeight.ExtraBold)
                    MiniBarChart(trend, extra.freshGreen)
                }
            }
        }
        val visible = payouts.filter { filter == "All" || it.second.equals(filter, true) }
        if (visible.isEmpty()) {
            item { SoEmptyState(Icons.Default.AccountBalance, "No payouts yet", "Completed payouts will appear here.", "Contact Support", onSupport) }
        } else {
            items(visible) { (id, st, amt) ->
                SoListRow(
                    icon = Icons.Default.Receipt,
                    title = ApiClient.formatCurrency(amt / 100.0),
                    subtitle = "Ref: ${id.take(8)} • $st",
                    accent = if (st == "PAID") extra.freshGreen else extra.alertOrange
                )
            }
        }
    }
}

/** Page 82 — Availability ON / OFF */
@Composable
fun TechAvailabilityScreen(onBack: () -> Unit, onSaved: () -> Unit) {
    val scope = rememberCoroutineScope()
    val extra = LocalExtraColors.current
    var isOnline by remember { mutableStateOf(true) }
    var radiusKm by remember { mutableStateOf(15) }
    var nearbyAlerts by remember { mutableStateOf(true) }
    var emergencyAlerts by remember { mutableStateOf(true) }
    var msg by remember { mutableStateOf<String?>(null) }

    SoScreen(title = "Work Availability", subtitle = "Control incoming job dispatches", onBack = onBack) {
        item {
            SoCard(highlighted = isOnline) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text(if (isOnline) "Online — Accepting Jobs" else "Offline — Paused", fontWeight = FontWeight.Black)
                        Text("Turning availability off stops new alerts without affecting accepted jobs.", style = MaterialTheme.typography.labelSmall, color = extra.textSecondary)
                    }
                    Switch(checked = isOnline, onCheckedChange = { isOnline = it })
                }
            }
        }
        item {
            SoCard {
                Text("Preferred Service Radius", fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(10, 15, 25, 40).forEach { r -> SoChip("$r km", radiusKm == r) { radiusKm = r } }
                }
            }
        }
        item { SoToggleRow("Nearby Job Alerts", "Receive standard local requests", nearbyAlerts) { nearbyAlerts = it } }
        item { SoToggleRow("Emergency Dispatch Alerts", "Priority urgent dispatches", emergencyAlerts) { emergencyAlerts = it } }
        if (msg != null) item { Text(msg!!, color = extra.freshGreen, fontWeight = FontWeight.Bold) }
        item {
            SoPrimaryButton(text = "Save Availability", onClick = {
                scope.launch {
                    ApiClient.updateDutyStatus(if (isOnline) "ONLINE" else "OFFLINE")
                    ApiClient.mobilePut("/tech/profile", JSONObject().apply {
                        put("preferredRadiusKm", radiusKm)
                        put("emergencyAlertsEnabled", emergencyAlerts)
                    })
                    msg = "Availability updated."
                    onSaved()
                }
            })
        }
    }
}

/** Page 83 — Skills & Services Edit */
@Composable
fun TechSkillsServicesEditScreen(onBack: () -> Unit, onSaved: () -> Unit) {
    val scope = rememberCoroutineScope()
    val extra = LocalExtraColors.current
    val allSkills = listOf("AC Repair", "AC Installation", "Plumbing", "Electrical Wiring", "Appliance Repair", "Deep Cleaning")
    val selected = remember { mutableStateListOf("AC Repair") }
    var bio by remember { mutableStateOf("") }

    SoScreen(title = "My Skills & Services", subtitle = "Manage approved service capabilities", onBack = onBack) {
        item {
            SoCard {
                Text("Select Trade Skills", fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.height(8.dp))
                allSkills.forEach { sk ->
                    SoCheckRow(sk, sk in selected) {
                        if (sk in selected) selected.remove(sk) else selected.add(sk)
                    }
                    Spacer(Modifier.height(6.dp))
                }
                OutlinedTextField(value = bio, onValueChange = { bio = it }, label = { Text("About Your Experience") }, minLines = 3, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(6.dp))
                Text("Updated skills may require review before appearing to customers.", style = MaterialTheme.typography.labelSmall, color = extra.textSecondary)
            }
        }
        item {
            SoPrimaryButton(text = "Save Changes", onClick = {
                scope.launch {
                    ApiClient.mobilePut("/tech/profile", JSONObject().apply {
                        put("skills", JSONArray(selected.toList()))
                        if (bio.isNotBlank()) put("bio", bio)
                    })
                    onSaved()
                }
            })
        }
    }
}

/** Page 84 — Service Warranty Claim */
@Composable
fun TechWarrantyClaimScreen(onBack: () -> Unit, onChatSupport: () -> Unit) {
    val claims by MobileFeatureRepository.warrantyClaims.collectAsState()
    val scope = rememberCoroutineScope()
    val extra = LocalExtraColors.current
    var summary by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }

    LaunchedEffect(Unit) { MobileFeatureRepository.refreshTechTools() }

    SoScreen(title = "Service Warranty Claims", subtitle = "${claims.size} tracked claims", onBack = onBack) {
        if (claims.isEmpty()) {
            item { SoEmptyState(Icons.Default.VerifiedUser, "No active warranty claims", "Warranty follow-ups linked to your completed jobs appear here.") }
        } else {
            items(claims, key = { it.id }) { c ->
                SoCard {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(c.issueSummary, fontWeight = FontWeight.Black)
                        SoStatusPill(c.status, extra.alertOrange)
                    }
                    Text(c.description, style = MaterialTheme.typography.bodySmall, color = extra.textSecondary)
                    Text("${c.warrantyDays}-day coverage", style = MaterialTheme.typography.labelSmall, color = extra.freshGreen)
                }
            }
        }
        item {
            SoCard {
                Text("Submit Warranty Follow-Up", fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = summary, onValueChange = { summary = it }, label = { Text("Issue Summary") }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(10.dp))
                SoPrimaryButton(text = "Submit Claim", onClick = {
                    if (summary.isNotBlank() && desc.isNotBlank()) {
                        scope.launch {
                            ApiClient.mobilePost("/tech/warranty-claims", JSONObject().apply {
                                put("issueSummary", summary)
                                put("description", desc)
                            })
                            summary = ""; desc = ""
                            MobileFeatureRepository.refreshTechTools()
                        }
                    }
                })
            }
        }
        item { SoSecondaryButton(text = "Chat with Support", onClick = onChatSupport) }
    }
}
