package com.serviceos.app.ui.customer

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.serviceos.app.core.theme.DeepNavyTeal
import com.serviceos.app.core.theme.LocalExtraColors
import com.serviceos.app.data.network.ApiClient
import com.serviceos.app.data.repository.BookingRepository
import com.serviceos.app.ui.components.*
import kotlinx.coroutines.launch
import org.json.JSONObject

/** Page 40 — Voice Call UI */
@Composable
fun VoiceCallUiScreen(onBack: () -> Unit, onOpenChat: () -> Unit) {
    val b = BookingRepository.activeBooking
    val extra = LocalExtraColors.current
    var muted by remember { mutableStateOf(false) }
    var speaker by remember { mutableStateOf(false) }

    Scaffold(containerColor = DeepNavyTeal) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Voice Call", color = Color.White, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black))
                Text(b?.reference ?: "Service Call", color = Color.White.copy(alpha = 0.72f))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(104.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Person, null, tint = Color.White, modifier = Modifier.size(54.dp))
                }
                Text(b?.technicianName ?: "Assigned Technician", color = Color.White, style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Black))
                SoStatusPill("Secure Audio Ready", extra.freshGreen)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { muted = !muted }, modifier = Modifier.size(56.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.14f))) {
                    Icon(if (muted) Icons.Default.MicOff else Icons.Default.Mic, null, tint = Color.White)
                }
                IconButton(onClick = { speaker = !speaker }, modifier = Modifier.size(56.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.14f))) {
                    Icon(Icons.Default.VolumeUp, null, tint = if (speaker) extra.freshGreen else Color.White)
                }
                IconButton(onClick = onOpenChat, modifier = Modifier.size(56.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.14f))) {
                    Icon(Icons.Default.Chat, null, tint = Color.White)
                }
                IconButton(onClick = onBack, modifier = Modifier.size(62.dp).clip(CircleShape).background(extra.errorRed)) {
                    Icon(Icons.Default.CallEnd, null, tint = Color.White)
                }
            }
        }
    }
}

/** Page 41 — Video Call UI */
@Composable
fun VideoCallUiScreen(onBack: () -> Unit, onFallbackVoice: () -> Unit, onFallbackChat: () -> Unit) {
    val b = BookingRepository.activeBooking
    val extra = LocalExtraColors.current
    var cameraOn by remember { mutableStateOf(true) }
    var micOn by remember { mutableStateOf(true) }

    Scaffold(containerColor = DeepNavyTeal) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(20.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("Video Diagnostics", color = Color.White, fontWeight = FontWeight.Black)
                    Text(b?.technicianName ?: "Technician", color = Color.White.copy(alpha = 0.72f), style = MaterialTheme.typography.labelSmall)
                }
                SoStatusPill("Encrypted", extra.freshGreen)
            }
            Surface(
                color = Color.Black.copy(alpha = 0.4f),
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth().weight(1f).padding(vertical = 16.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(if (cameraOn) Icons.Default.Videocam else Icons.Default.VideocamOff, null, tint = Color.White, modifier = Modifier.size(48.dp))
                        Text("Show your issue to the technician before arrival", color = Color.White.copy(alpha = 0.8f))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(onClick = onFallbackVoice) { Text("Switch to Voice", color = Color.White) }
                            OutlinedButton(onClick = onFallbackChat) { Text("Chat", color = Color.White) }
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                IconButton(onClick = { micOn = !micOn }, modifier = Modifier.size(52.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.14f))) {
                    Icon(if (micOn) Icons.Default.Mic else Icons.Default.MicOff, null, tint = Color.White)
                }
                IconButton(onClick = { cameraOn = !cameraOn }, modifier = Modifier.size(52.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.14f))) {
                    Icon(if (cameraOn) Icons.Default.Videocam else Icons.Default.VideocamOff, null, tint = Color.White)
                }
                IconButton(onClick = onBack, modifier = Modifier.size(56.dp).clip(CircleShape).background(extra.errorRed)) {
                    Icon(Icons.Default.CallEnd, null, tint = Color.White)
                }
            }
        }
    }
}

/** Page 42 — Tip Technician */
@Composable
fun TipTechnicianScreen(onBack: () -> Unit, onDone: () -> Unit) {
    val b = BookingRepository.activeBooking
    val scope = rememberCoroutineScope()
    val extra = LocalExtraColors.current
    var selectedTip by remember { mutableStateOf(10) }
    var customTip by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf<String?>(null) }

    SoScreen(title = "Thank Your Technician", subtitle = "Optional appreciation tip", onBack = onBack) {
        item {
            SoCard {
                Text(b?.technicianName ?: "Technician", fontWeight = FontWeight.Black)
                Text(b?.serviceTitle ?: "Completed Service", style = MaterialTheme.typography.bodySmall, color = extra.textSecondary)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(5, 10, 20, 30).forEach { amt ->
                        SoChip(ApiClient.formatCurrency(amt.toDouble()), selectedTip == amt && customTip.isBlank()) {
                            selectedTip = amt
                            customTip = ""
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(value = customTip, onValueChange = { customTip = it.filter { c -> c.isDigit() } }, label = { Text("Custom Tip Amount") }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Thank-you note (Optional)") }, modifier = Modifier.fillMaxWidth())
                if (msg != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(msg!!, color = extra.freshGreen, fontWeight = FontWeight.Bold)
                }
            }
        }
        item {
            val tipAmt = customTip.toIntOrNull() ?: selectedTip
            SoPrimaryButton(text = "Send Tip (${ApiClient.formatCurrency(tipAmt.toDouble())})", onClick = {
                val bid = b?.id ?: ""
                if (bid.isNotBlank()) {
                    scope.launch {
                        ApiClient.mobilePost(
                            "/bookings/$bid/review-tip",
                            JSONObject().apply {
                                put("overallRating", 5)
                                put("tipCents", tipAmt * 100L)
                                if (note.isNotBlank()) put("reviewText", note)
                            }
                        )
                        onDone()
                    }
                } else {
                    msg = "Tip preference noted."
                    onDone()
                }
            })
        }
        item { TextButton(onClick = onDone, modifier = Modifier.fillMaxWidth()) { Text("Skip For Now") } }
    }
}

/** Page 43 — Complaint For Booking */
@Composable
fun ComplaintForBookingScreen(onBack: () -> Unit, onSubmitted: () -> Unit) {
    val b = BookingRepository.activeBooking
    val scope = rememberCoroutineScope()
    val extra = LocalExtraColors.current
    val reasons = listOf("Poor Service Quality", "Technician Did Not Arrive", "Incorrect Charges", "Damaged Property", "Other")
    var selectedReason by remember { mutableStateOf(reasons.first()) }
    var details by remember { mutableStateOf("") }
    var statusMsg by remember { mutableStateOf<String?>(null) }

    SoScreen(title = "Report a Complaint", subtitle = b?.reference ?: "Booking Support", onBack = onBack) {
        item {
            SoCard {
                Text("What's the issue?", fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.height(6.dp))
                reasons.forEach { r ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = selectedReason == r, onClick = { selectedReason = r })
                        Text(r)
                    }
                }
                OutlinedTextField(
                    value = details,
                    onValueChange = { if (it.length <= 500) details = it },
                    label = { Text("Describe your concern (${details.length}/500)") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                if (statusMsg != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(statusMsg!!, color = extra.freshGreen, fontWeight = FontWeight.Bold)
                }
            }
        }
        item {
            SoOrangeButton(text = "Submit Complaint", onClick = {
                if (details.isBlank()) {
                    statusMsg = "Please describe what happened."
                    return@SoOrangeButton
                }
                scope.launch {
                    ApiClient.openSupportTicket(
                        subject = "Complaint: $selectedReason",
                        category = "Booking Complaint",
                        priority = "HIGH",
                        initialMessage = details,
                        bookingId = b?.id
                    ).onSuccess { onSubmitted() }.onFailure { statusMsg = it.message ?: "Failed to submit complaint." }
                }
            })
        }
    }
}

/** Page 44 — Refund Request */
@Composable
fun RefundRequestScreen(onBack: () -> Unit, onSubmitted: () -> Unit) {
    val b = BookingRepository.activeBooking
    val scope = rememberCoroutineScope()
    val extra = LocalExtraColors.current
    val reasons = listOf("Service Cancelled", "Service Not Completed", "Duplicate Payment", "Incorrect Charge", "Other")
    var selectedReason by remember { mutableStateOf(reasons.first()) }
    var details by remember { mutableStateOf("") }
    var statusMsg by remember { mutableStateOf<String?>(null) }

    SoScreen(title = "Request a Refund", subtitle = b?.reference ?: "Billing Review", onBack = onBack) {
        item {
            SoCard {
                Text("Refund Eligibility Summary", fontWeight = FontWeight.ExtraBold)
                Text("Amount Paid: ${ApiClient.formatCurrency(b?.totalAmount ?: 0.0)}", color = extra.freshGreen, fontWeight = FontWeight.Black)
                Spacer(Modifier.height(8.dp))
                reasons.forEach { r ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = selectedReason == r, onClick = { selectedReason = r })
                        Text(r)
                    }
                }
                OutlinedTextField(value = details, onValueChange = { details = it }, label = { Text("Additional details") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                if (statusMsg != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(statusMsg!!, color = extra.alertOrange)
                }
            }
        }
        item {
            SoPrimaryButton(text = "Submit Refund Request", onClick = {
                scope.launch {
                    ApiClient.openSupportTicket(
                        subject = "Refund Request: $selectedReason",
                        category = "Billing & Refunds",
                        priority = "HIGH",
                        initialMessage = details.ifBlank { selectedReason },
                        bookingId = b?.id
                    ).onSuccess { onSubmitted() }.onFailure { statusMsg = it.message ?: "Unable to submit request." }
                }
            })
        }
    }
}

/** Page 45 — Cancel Booking Reason */
@Composable
fun CancelBookingReasonScreen(onBack: () -> Unit, onCancelled: () -> Unit) {
    val b = BookingRepository.activeBooking
    val scope = rememberCoroutineScope()
    val extra = LocalExtraColors.current
    val reasons = listOf("Change of Plans", "Technician Delay", "Service No Longer Required", "Incorrect Details", "Other")
    var selected by remember { mutableStateOf(reasons.first()) }
    var notes by remember { mutableStateOf("") }
    var showConfirm by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    if (showConfirm) {
        AlertDialog(
            onDismissRequest = { showConfirm = false },
            title = { Text("Confirm Cancellation?", fontWeight = FontWeight.Black) },
            text = { Text("Cancelling stops technician dispatch according to tenant cancellation rules.") },
            confirmButton = {
                Button(
                    onClick = {
                        showConfirm = false
                        val bid = b?.id ?: return@Button
                        scope.launch {
                            ApiClient.cancelBooking(bid, "$selected ${notes.trim()}".trim())
                                .onSuccess { onCancelled() }
                                .onFailure { errorMsg = it.message ?: "Cannot cancel this booking right now." }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = extra.errorRed)
                ) { Text("Confirm Cancel") }
            },
            dismissButton = { TextButton(onClick = { showConfirm = false }) { Text("Keep Booking") } }
        )
    }

    SoScreen(title = "Cancel Booking", subtitle = b?.reference ?: "", onBack = onBack) {
        item {
            SoCard {
                Text("Why are you cancelling?", fontWeight = FontWeight.ExtraBold)
                reasons.forEach { r ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = selected == r, onClick = { selected = r })
                        Text(r)
                    }
                }
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Optional explanation") }, modifier = Modifier.fillMaxWidth())
                if (errorMsg != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(errorMsg!!, color = extra.errorRed)
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = onBack, shape = RoundedCornerShape(50), modifier = Modifier.weight(1f).height(48.dp)) {
                    Text("Keep Booking")
                }
                Button(
                    onClick = { showConfirm = true },
                    colors = ButtonDefaults.buttonColors(containerColor = extra.errorRed),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.weight(1f).height(48.dp)
                ) { Text("Confirm Cancel", fontWeight = FontWeight.Bold) }
            }
        }
    }
}

/** Page 52 — Rate & Review Technician */
@Composable
fun RateReviewTechnicianScreen(onBack: () -> Unit, onSubmitted: () -> Unit) {
    val b = BookingRepository.activeBooking
    val scope = rememberCoroutineScope()
    var overall by remember { mutableStateOf(5) }
    var quality by remember { mutableStateOf(5) }
    var professionalism by remember { mutableStateOf(5) }
    var punctuality by remember { mutableStateOf(5) }
    var communication by remember { mutableStateOf(5) }
    var review by remember { mutableStateOf("") }

    SoScreen(title = "Rate Your Experience", subtitle = b?.technicianName ?: "Technician Review", onBack = onBack) {
        item {
            SoCard {
                Text("Overall Rating", fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.height(8.dp))
                InteractiveStarRating(overall, { overall = it }, starSize = 36)
                Spacer(Modifier.height(12.dp))
                RatingRow("Service Quality", quality) { quality = it }
                RatingRow("Professionalism", professionalism) { professionalism = it }
                RatingRow("Punctuality", punctuality) { punctuality = it }
                RatingRow("Communication", communication) { communication = it }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(value = review, onValueChange = { review = it }, label = { Text("Write a review (Optional)") }, minLines = 3, modifier = Modifier.fillMaxWidth())
            }
        }
        item {
            SoPrimaryButton(text = "Submit Review", onClick = {
                val bid = b?.id
                if (bid != null) {
                    scope.launch {
                        ApiClient.mobilePost(
                            "/bookings/$bid/review-tip",
                            JSONObject().apply {
                                put("overallRating", overall)
                                put("qualityRating", quality)
                                put("professionalismRating", professionalism)
                                put("punctualityRating", punctuality)
                                put("communicationRating", communication)
                                if (review.isNotBlank()) put("reviewText", review)
                            }
                        )
                        onSubmitted()
                    }
                } else onSubmitted()
            })
        }
    }
}

@Composable
private fun RatingRow(label: String, value: Int, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
        InteractiveStarRating(value, onChange, starSize = 22)
    }
}

/** Page 53 — Share Booking - WhatsApp */
@Composable
fun ShareBookingWhatsAppScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val b = BookingRepository.activeBooking
    val shareText = "ServicePro OS Booking ${b?.reference ?: ""}: ${b?.serviceTitle ?: "Home Service"} at ${b?.customerAddress ?: "your saved address"}."

    SoScreen(title = "Share Booking", subtitle = b?.reference ?: "Share Summary", onBack = onBack) {
        item {
            SoCard {
                Text("Share Preview", fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.height(8.dp))
                Text(shareText, style = MaterialTheme.typography.bodyMedium)
            }
        }
        item {
            SoPrimaryButton(text = "Share via WhatsApp / Apps", onClick = {
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, shareText)
                }
                context.startActivity(Intent.createChooser(intent, "Share Booking"))
            })
        }
        item {
            SoSecondaryButton(text = "Copy Booking Details", onClick = { clipboard.setText(AnnotatedString(shareText)) })
        }
    }
}
