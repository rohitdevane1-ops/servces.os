package com.serviceos.app.ui.technician

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.serviceos.app.core.theme.LocalExtraColors
import com.serviceos.app.data.model.BookingStatus
import com.serviceos.app.data.network.ApiClient
import com.serviceos.app.data.repository.BookingRepository
import com.serviceos.app.ui.components.*
import kotlinx.coroutines.launch

/** Page 71 — New Job Request Detail */
@Composable
fun NewJobRequestDetailScreen(
    onBack: () -> Unit,
    onRespond: () -> Unit,
    onChat: () -> Unit
) {
    val active = BookingRepository.activeBooking
    val extra = LocalExtraColors.current

    SoScreen(title = "New Job Request", subtitle = active?.reference ?: "Dispatch Opportunity", onBack = onBack) {
        if (active == null) {
            item { SoEmptyState(Icons.Default.WorkOutline, "No pending job selected", "Available dispatch requests appear on Pro Radar.") }
        } else {
            item {
                Surface(color = extra.softOrange, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Timer, null, tint = extra.alertOrange)
                        Spacer(Modifier.width(10.dp))
                        Text("Respond promptly while broadcast window is active.", fontWeight = FontWeight.Bold, color = extra.alertOrange)
                    }
                }
            }
            item {
                SoCard {
                    Text(active.serviceTitle, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black))
                    Spacer(Modifier.height(6.dp))
                    Text("Order: ${active.reference}", style = MaterialTheme.typography.bodySmall)
                    Text("Location: ${active.customerAddress}", style = MaterialTheme.typography.bodySmall, color = extra.textSecondary)
                    Spacer(Modifier.height(10.dp))
                    Text("Estimated Total: ${ApiClient.formatCurrency(active.totalAmount)}", fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.primary)
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = onChat, shape = RoundedCornerShape(50), modifier = Modifier.weight(1f).height(48.dp)) {
                        Text("Message")
                    }
                    Box(Modifier.weight(1f)) {
                        SoPrimaryButton(text = "Respond  →", onClick = onRespond)
                    }
                }
            }
        }
    }
}

/** Page 72 — Accept / Reject Job */
@Composable
fun AcceptRejectJobScreen(
    onBack: () -> Unit,
    onAccepted: () -> Unit,
    onRejected: () -> Unit
) {
    val active = BookingRepository.activeBooking
    val scope = rememberCoroutineScope()
    val extra = LocalExtraColors.current
    val reasons = listOf("Too Far Away", "Not Available", "Outside My Skill Set", "Schedule Conflict", "Other")
    var selectedReason by remember { mutableStateOf(reasons.first()) }
    var statusMsg by remember { mutableStateOf<String?>(null) }

    SoScreen(title = "Respond to Job Request", subtitle = active?.reference ?: "", onBack = onBack) {
        item {
            SoCard {
                Text(active?.serviceTitle ?: "Job Request", fontWeight = FontWeight.Black)
                Text(active?.customerAddress ?: "", style = MaterialTheme.typography.bodySmall, color = extra.textSecondary)
                Spacer(Modifier.height(8.dp))
                Text("Estimated Order Value: ${ApiClient.formatCurrency(active?.totalAmount ?: 0.0)}", color = extra.freshGreen, fontWeight = FontWeight.Black)
            }
        }
        item {
            SoCard {
                Text("Reject Reason (If Declining)", fontWeight = FontWeight.ExtraBold)
                reasons.forEach { r ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = selectedReason == r, onClick = { selectedReason = r })
                        Text(r)
                    }
                }
                if (statusMsg != null) Text(statusMsg!!, color = extra.errorRed)
            }
        }
        item {
            SoPrimaryButton(text = "✓ Accept Job", onClick = {
                scope.launch {
                    val broadcasts = ApiClient.fetchPendingBroadcasts().getOrNull()
                    var broadcastId: String? = null
                    if (broadcasts != null) {
                        for (i in 0 until broadcasts.length()) {
                            val item = broadcasts.optJSONObject(i) ?: continue
                            if (active == null || item.optString("bookingId") == active.id) {
                                broadcastId = item.optString("broadcastId").ifBlank { item.optString("id") }
                                break
                            }
                        }
                    }
                    if (!broadcastId.isNullOrBlank()) {
                        ApiClient.acceptBroadcast(broadcastId)
                            .onSuccess { onAccepted() }
                            .onFailure { statusMsg = it.message ?: "Unable to accept job." }
                    } else {
                        statusMsg = "No pending dispatch offer found for this booking."
                    }
                }
            })
        }
        item {
            OutlinedButton(
                onClick = {
                    scope.launch {
                        val broadcasts = ApiClient.fetchPendingBroadcasts().getOrNull()
                        var broadcastId: String? = null
                        if (broadcasts != null) {
                            for (i in 0 until broadcasts.length()) {
                                val item = broadcasts.optJSONObject(i) ?: continue
                                if (active == null || item.optString("bookingId") == active.id) {
                                    broadcastId = item.optString("broadcastId").ifBlank { item.optString("id") }
                                    break
                                }
                            }
                        }
                        val resolvedBroadcastId = broadcastId
                        if (!resolvedBroadcastId.isNullOrBlank()) {
                            ApiClient.declineBroadcast(resolvedBroadcastId, selectedReason)
                                .onSuccess { onRejected() }
                                .onFailure { statusMsg = it.message ?: "Unable to decline job." }
                        } else {
                            onRejected()
                        }
                    }
                },
                shape = RoundedCornerShape(50),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) { Text("✕ Reject Job", color = extra.errorRed, fontWeight = FontWeight.Bold) }
        }
    }
}

/** Page 73 — Navigate To Customer - Map */
@Composable
fun NavigateToCustomerMapScreen(
    onBack: () -> Unit,
    onArrivedStartJob: () -> Unit,
    onChat: () -> Unit
) {
    val active = BookingRepository.activeBooking
    val context = LocalContext.current
    val extra = LocalExtraColors.current

    SoScreen(title = "Navigate to Customer", subtitle = active?.reference ?: "En Route", onBack = onBack) {
        item {
            SoCard {
                Text(active?.serviceTitle ?: "Active Dispatch", fontWeight = FontWeight.Black)
                Text("Order: ${active?.reference ?: "Assigned Booking"}", style = MaterialTheme.typography.bodySmall)
                Text("Destination: ${active?.customerAddress ?: "Service Address"}", style = MaterialTheme.typography.bodySmall, color = extra.textSecondary)
                Spacer(Modifier.height(12.dp))
                Box(
                    modifier = Modifier.fillMaxWidth().height(160.dp).clip(RoundedCornerShape(16.dp)).background(extra.softMint),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.Navigation, null, tint = extra.alertOrange, modifier = Modifier.size(38.dp))
                        Text("Open External Maps for Turn-by-Turn Routing", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = {
                        val addr = Uri.encode(active?.customerAddress ?: "")
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=$addr")))
                        }
                    },
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.weight(1f).height(48.dp)
                ) { Text("Open Maps") }
                OutlinedButton(onClick = onChat, shape = RoundedCornerShape(50), modifier = Modifier.weight(1f).height(48.dp)) {
                    Text("Chat")
                }
            }
        }
        item { SoPrimaryButton(text = "Mark Arrived & Start Job  →", onClick = onArrivedStartJob) }
    }
}

/** Page 74 — Job In Progress */
@Composable
fun JobInProgressScreen(
    onBack: () -> Unit,
    onAddExtraCharges: () -> Unit,
    onProofAndPhotos: () -> Unit,
    onCompleteSignature: () -> Unit,
    onChatSupport: () -> Unit
) {
    val active = BookingRepository.activeBooking
    val extra = LocalExtraColors.current
    val tasks = listOf("Inspect unit / site", "Diagnose issue", "Perform service work", "Safety & quality test")
    val checked = remember { mutableStateListOf<String>() }
    var workNotes by remember { mutableStateOf("") }

    SoScreen(title = "Job In Progress", subtitle = active?.reference ?: "Active Workspace", onBack = onBack) {
        item {
            SoCard {
                StepProgressHeader(4, 2, listOf("Inspect", "Diagnose", "Repair", "Complete"))
                Spacer(Modifier.height(10.dp))
                Text(active?.serviceTitle ?: "Active Work Order", fontWeight = FontWeight.Black)
                Text("Address: ${active?.customerAddress ?: ""}", style = MaterialTheme.typography.bodySmall, color = extra.textSecondary)
            }
        }
        item { SoSectionHeader("Service Checklist") }
        items(tasks) { t ->
            SoCheckRow(t, t in checked) {
                if (t in checked) checked.remove(t) else checked.add(t)
            }
        }
        item {
            SoCard {
                OutlinedTextField(value = workNotes, onValueChange = { workNotes = it }, label = { Text("Work Notes") }, minLines = 2, modifier = Modifier.fillMaxWidth())
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onProofAndPhotos, modifier = Modifier.weight(1f)) { Text("Photos") }
                OutlinedButton(onClick = onAddExtraCharges, modifier = Modifier.weight(1f)) { Text("+ Material") }
                OutlinedButton(onClick = onChatSupport, modifier = Modifier.weight(1f)) { Text("Support") }
            }
        }
        item { SoPrimaryButton(text = "Proceed to Complete Job  →", onClick = onCompleteSignature) }
    }
}

/** Page 75 — Add Extra Charges / Material */
@Composable
fun AddExtraChargesScreen(onBack: () -> Unit, onSubmitted: () -> Unit) {
    val active = BookingRepository.activeBooking
    val extra = LocalExtraColors.current
    var itemName by remember { mutableStateOf("") }
    var qty by remember { mutableStateOf("1") }
    var unitPrice by remember { mutableStateOf("") }
    var reason by remember { mutableStateOf("") }
    val itemsAdded = remember { mutableStateListOf<Triple<String, Int, Double>>() }

    val baseFee = active?.baseAmount ?: 0.0
    val extraTotal = itemsAdded.sumOf { it.second * it.third }

    SoScreen(title = "Add Extra Charges", subtitle = active?.reference ?: "Materials & Parts", onBack = onBack) {
        item {
            SoCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = itemName, onValueChange = { itemName = it }, label = { Text("Material / Item Name") }, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = qty, onValueChange = { qty = it.filter { c -> c.isDigit() } }, label = { Text("Qty") }, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = unitPrice, onValueChange = { unitPrice = it }, label = { Text("Unit Price") }, modifier = Modifier.weight(2f))
                    }
                    OutlinedTextField(value = reason, onValueChange = { reason = it }, label = { Text("Reason / Notes") }, modifier = Modifier.fillMaxWidth())
                    OutlinedButton(onClick = {
                        val q = qty.toIntOrNull() ?: 1
                        val p = unitPrice.toDoubleOrNull() ?: 0.0
                        if (itemName.isNotBlank() && p > 0) {
                            itemsAdded.add(Triple(itemName, q, p))
                            itemName = ""; unitPrice = ""
                        }
                    }, modifier = Modifier.fillMaxWidth()) { Text("+ Add Material Line") }
                }
            }
        }
        items(itemsAdded.size) { idx ->
            val (n, q, p) = itemsAdded[idx]
            SoListRow(
                icon = Icons.Default.Build,
                title = "$n (x$q)",
                subtitle = ApiClient.formatCurrency(q * p),
                trailing = {
                    IconButton(onClick = { itemsAdded.removeAt(idx) }) {
                        Icon(Icons.Default.Delete, null, tint = extra.errorRed)
                    }
                }
            )
        }
        item {
            Surface(color = extra.softOrange, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                Text(
                    "Additional charges require customer approval before inclusion in final invoice. Updated Total: ${ApiClient.formatCurrency(baseFee + extraTotal)}",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }
        item { SoPrimaryButton(text = "Submit for Customer Approval  →", onClick = onSubmitted) }
    }
}

/** Page 76 — Complete Job - Signature */
@Composable
fun CompleteJobSignatureScreen(onBack: () -> Unit, onCompleted: () -> Unit) {
    val active = BookingRepository.activeBooking
    val scope = rememberCoroutineScope()
    val extra = LocalExtraColors.current
    val customerStrokes = remember { mutableStateListOf<List<Offset>>() }
    val techStrokes = remember { mutableStateListOf<List<Offset>>() }
    var summary by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    SoScreen(title = "Complete Service", subtitle = active?.reference ?: "Final Sign-Off", onBack = onBack) {
        item {
            SoCard {
                Text("Work Summary", fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(value = summary, onValueChange = { summary = it }, label = { Text("Completed work summary") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(12.dp))
                SignatureCapturePad("Customer Signature", customerStrokes, onClear = { customerStrokes.clear() })
                Spacer(Modifier.height(10.dp))
                SignatureCapturePad("Technician Signature", techStrokes, onClear = { techStrokes.clear() })
                if (errorMsg != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(errorMsg!!, color = extra.errorRed)
                }
            }
        }
        item {
            SoPrimaryButton(text = "✓ Submit Job Completion", onClick = {
                val bid = active?.id
                if (bid != null) {
                    scope.launch {
                        var sigUrl: String? = null
                        if (customerStrokes.isNotEmpty()) {
                            val sigBytes = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                                val bmp = android.graphics.Bitmap.createBitmap(640, 240, android.graphics.Bitmap.Config.ARGB_8888)
                                try {
                                    val c = android.graphics.Canvas(bmp)
                                    c.drawColor(android.graphics.Color.WHITE)
                                    val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                                        color = android.graphics.Color.rgb(8, 44, 59)
                                        strokeWidth = 5f
                                        style = android.graphics.Paint.Style.STROKE
                                    }
                                    customerStrokes.forEach { pts ->
                                        for (i in 0 until pts.size - 1) {
                                            c.drawLine(pts[i].x, pts[i].y, pts[i + 1].x, pts[i + 1].y, p)
                                        }
                                    }
                                    java.io.ByteArrayOutputStream().also { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
                                } finally {
                                    bmp.recycle()
                                }
                            }
                            sigUrl = ApiClient.uploadProofImage(sigBytes, "customer_signature.png", "image/png").getOrNull()
                        }
                        ApiClient.completeWorkOrder(bid, emptyList(), emptyList(), sigUrl, summary.ifBlank { "Service completed" })
                            .onSuccess { onCompleted() }
                            .onFailure { errorMsg = it.message ?: "Unable to submit completion." }
                    }
                } else onCompleted()
            })
        }
    }
}

/** Page 77 — My Jobs - Upcoming List */
@Composable
fun TechUpcomingJobsScreen(
    onBack: () -> Unit,
    onNavigate: () -> Unit,
    onOpenDetail: () -> Unit,
    onCompletedTab: () -> Unit,
    onCancelledTab: () -> Unit
) {
    val bookings by BookingRepository.bookingsFlow.collectAsState()
    val upcoming = bookings.filter { it.status != BookingStatus.COMPLETED && it.status != BookingStatus.CANCELLED }
    val extra = LocalExtraColors.current

    SoScreen(title = "My Jobs — Upcoming", subtitle = "${upcoming.size} scheduled jobs", onBack = onBack) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SoChip("Upcoming", true) {}
                SoChip("Completed", false) { onCompletedTab() }
                SoChip("Cancelled", false) { onCancelledTab() }
            }
        }
        if (upcoming.isEmpty()) {
            item { SoEmptyState(Icons.Default.EventAvailable, "No upcoming jobs", "Accepted jobs appear here.") }
        } else {
            items(upcoming, key = { it.id }) { b ->
                SoCard(onClick = { BookingRepository.selectBooking(b); onOpenDetail() }) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(b.serviceTitle, fontWeight = FontWeight.Black)
                        SoStatusPill(b.status.label, extra.freshGreen)
                    }
                    Text("${b.reference} • ${b.customerAddress}", style = MaterialTheme.typography.bodySmall, color = extra.textSecondary)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { BookingRepository.selectBooking(b); onOpenDetail() }, modifier = Modifier.weight(1f)) { Text("Details") }
                        Button(onClick = { BookingRepository.selectBooking(b); onNavigate() }, modifier = Modifier.weight(1f)) { Text("Navigate") }
                    }
                }
            }
        }
    }
}

/** Page 78 — My Jobs - Completed List */
@Composable
fun TechCompletedJobsScreen(onBack: () -> Unit, onOpenScorecard: () -> Unit, onUpcomingTab: () -> Unit, onCancelledTab: () -> Unit) {
    val bookings by BookingRepository.bookingsFlow.collectAsState()
    val completed = bookings.filter { it.status == BookingStatus.COMPLETED }
    val extra = LocalExtraColors.current

    SoScreen(title = "Completed Jobs", subtitle = "${completed.size} finished orders", onBack = onBack) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SoChip("Upcoming", false) { onUpcomingTab() }
                SoChip("Completed", true) {}
                SoChip("Cancelled", false) { onCancelledTab() }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                SoStatTile("Completed", "${completed.size}", extra.freshGreen, Modifier.weight(1f), Icons.Default.CheckCircle)
                SoStatTile("Total Value", ApiClient.formatCurrency(completed.sumOf { it.totalAmount }), MaterialTheme.colorScheme.primary, Modifier.weight(1f), Icons.Default.Payments)
            }
        }
        if (completed.isEmpty()) {
            item { SoEmptyState(Icons.Default.DoneAll, "No completed jobs yet", "Finished jobs and ratings appear here.") }
        } else {
            items(completed, key = { it.id }) { b ->
                SoListRow(
                    icon = Icons.Default.Verified,
                    title = b.serviceTitle,
                    subtitle = "${b.reference} • ${b.customerAddress}",
                    accent = extra.freshGreen,
                    onClick = onOpenScorecard,
                    trailing = { Text(ApiClient.formatCurrency(b.totalAmount), fontWeight = FontWeight.Black) }
                )
            }
        }
    }
}

/** Page 79 — My Jobs - Cancelled List */
@Composable
fun TechCancelledJobsScreen(onBack: () -> Unit, onSupport: () -> Unit, onUpcomingTab: () -> Unit, onCompletedTab: () -> Unit) {
    val bookings by BookingRepository.bookingsFlow.collectAsState()
    val cancelled = bookings.filter { it.status == BookingStatus.CANCELLED }
    val extra = LocalExtraColors.current

    SoScreen(title = "Cancelled Jobs", subtitle = "${cancelled.size} cancelled", onBack = onBack) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SoChip("Upcoming", false) { onUpcomingTab() }
                SoChip("Completed", false) { onCompletedTab() }
                SoChip("Cancelled", true) {}
            }
        }
        if (cancelled.isEmpty()) {
            item { SoEmptyState(Icons.Default.Cancel, "No cancelled jobs", "Cancelled dispatches and reasons appear here.") }
        } else {
            items(cancelled, key = { it.id }) { b ->
                SoCard {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(b.serviceTitle, fontWeight = FontWeight.Black)
                        SoStatusPill("Cancelled", extra.errorRed)
                    }
                    Text("${b.reference} • ${b.customerAddress}", style = MaterialTheme.typography.bodySmall, color = extra.textSecondary)
                    Spacer(Modifier.height(6.dp))
                    TextButton(onClick = onSupport) { Text("Contact Support") }
                }
            }
        }
    }
}
