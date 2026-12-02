package com.serviceos.app.ui.technician

import android.content.Intent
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.serviceos.app.core.theme.LocalExtraColors
import com.serviceos.app.data.network.ApiClient
import com.serviceos.app.data.repository.MobileFeatureRepository
import com.serviceos.app.ui.components.*
import kotlinx.coroutines.launch
import org.json.JSONObject

/** Page 85 — Work Photo Gallery */
@Composable
fun TechWorkPhotoGalleryScreen(onBack: () -> Unit) {
    val projects by MobileFeatureRepository.galleryProjects.collectAsState()
    val scope = rememberCoroutineScope()
    val extra = LocalExtraColors.current
    var newTitle by remember { mutableStateOf("") }
    var newCat by remember { mutableStateOf("AC & HVAC Maintenance") }

    LaunchedEffect(Unit) { MobileFeatureRepository.refreshTechTools() }

    SoScreen(title = "My Work Gallery", subtitle = "${projects.size} documented projects", onBack = onBack) {
        if (projects.isEmpty()) {
            item { SoEmptyState(Icons.Default.PhotoLibrary, "No gallery projects yet", "Add completed work photos and notes to build customer trust.") }
        } else {
            items(projects, key = { it.id }) { p ->
                SoCard {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(p.title, fontWeight = FontWeight.Black)
                        SoStatusPill(if (p.isPublic) "Public" else "Private", extra.freshGreen)
                    }
                    Text("${p.category} • ${p.locationLabel}", style = MaterialTheme.typography.labelSmall, color = extra.textSecondary)
                    if (p.description.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(p.description, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        item {
            SoCard {
                Text("Add Work Showcase Project", fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = newTitle, onValueChange = { newTitle = it }, label = { Text("Project Title") }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = newCat, onValueChange = { newCat = it }, label = { Text("Category") }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                SoPrimaryButton(text = "+ Add Project", onClick = {
                    if (newTitle.isNotBlank()) {
                        scope.launch {
                            ApiClient.mobilePost("/tech/gallery", JSONObject().apply {
                                put("title", newTitle)
                                put("category", newCat)
                                put("isPublic", true)
                            })
                            newTitle = ""
                            MobileFeatureRepository.refreshTechTools()
                        }
                    }
                })
            }
        }
    }
}

/** Page 86 — Leaderboard - Top Technician */
@Composable
fun TechLeaderboardScreen(onBack: () -> Unit, onWeeklyReport: () -> Unit) {
    val rankings by MobileFeatureRepository.leaderboard.collectAsState()
    val extra = LocalExtraColors.current
    var period by remember { mutableStateOf("This Week") }
    LaunchedEffect(Unit) { MobileFeatureRepository.refreshTechTools() }

    SoScreen(title = "Top Technicians", subtitle = "Performance ranking across verified pros", onBack = onBack) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("This Week", "This Month", "All Time").forEach { p -> SoChip(p, period == p) { period = p } }
            }
        }
        if (rankings.isEmpty()) {
            item { SoEmptyState(Icons.Default.EmojiEvents, "Leaderboard updating", "Completed jobs and verified ratings build rankings here.") }
        } else {
            items(rankings.indices.toList()) { idx ->
                val r = rankings[idx]
                SoListRow(
                    icon = Icons.Default.EmojiEvents,
                    title = "#${idx + 1} ${r.fullName}",
                    subtitle = "${r.tradeCategory} • ${r.jobsCompleted} jobs",
                    accent = if (idx < 3) extra.alertOrange else MaterialTheme.colorScheme.primary,
                    trailing = { SoStatusPill("★ ${r.avgRating}", extra.rating) }
                )
            }
        }
        item { SoSecondaryButton(text = "View My Weekly Report", onClick = onWeeklyReport) }
    }
}

/** Page 87 — Technician Documents Upload */
@Composable
fun TechDocumentsUploadScreen(onBack: () -> Unit) {
    val docs by MobileFeatureRepository.techDocuments.collectAsState()
    val scope = rememberCoroutineScope()
    val extra = LocalExtraColors.current
    var docType by remember { mutableStateOf("Trade License") }

    LaunchedEffect(Unit) { MobileFeatureRepository.refreshTechTools() }

    SoScreen(title = "My Documents", subtitle = "Identity, trade & payout verification", onBack = onBack) {
        if (docs.isEmpty()) {
            item { SoEmptyState(Icons.Default.Description, "No documents submitted", "Submit government ID, trade certificate, or bank verification below.") }
        } else {
            items(docs, key = { it.id }) { d ->
                SoListRow(
                    icon = Icons.Default.VerifiedUser,
                    title = d.docType,
                    subtitle = d.docGroup,
                    accent = if (d.status == "VERIFIED") extra.freshGreen else extra.alertOrange,
                    trailing = { SoStatusPill(d.status, if (d.status == "VERIFIED") extra.freshGreen else extra.alertOrange) }
                )
            }
        }
        item {
            SoCard {
                Text("Upload Verification Document", fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Government ID", "Trade License", "Bank Proof").forEach { t -> SoChip(t, docType == t) { docType = t } }
                }
                Spacer(Modifier.height(10.dp))
                SoPrimaryButton(text = "Submit for Verification", onClick = {
                    scope.launch {
                        ApiClient.mobilePost("/tech/documents", JSONObject().apply {
                            put("docGroup", "Verification")
                            put("docType", docType)
                        })
                        MobileFeatureRepository.refreshTechTools()
                    }
                })
            }
        }
    }
}

/** Page 88 — Technician Profile Edit */
@Composable
fun TechProfileEditScreen(onBack: () -> Unit, onIdCard: () -> Unit, onSkills: () -> Unit, onDocs: () -> Unit) {
    val scope = rememberCoroutineScope()
    val extra = LocalExtraColors.current
    var fullName by remember { mutableStateOf("") }
    var trade by remember { mutableStateOf("") }
    var bio by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        ApiClient.mobileGet("/tech/profile").onSuccess { root ->
            val d = root.optJSONObject("data")
            if (d != null) {
                fullName = d.optString("fullName", "")
                trade = d.optString("tradeCategory", "")
                bio = d.optString("bio", "")
            }
        }
    }

    SoScreen(title = "Edit Professional Profile", subtitle = "Public & account details", onBack = onBack) {
        item {
            SoCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = fullName, onValueChange = { fullName = it }, label = { Text("Display Name") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = trade, onValueChange = { trade = it }, label = { Text("Primary Trade") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = bio, onValueChange = { bio = it }, label = { Text("Professional Bio") }, minLines = 3, modifier = Modifier.fillMaxWidth())
                    if (msg != null) Text(msg!!, color = extra.freshGreen, fontWeight = FontWeight.Bold)
                }
            }
        }
        item {
            SoPrimaryButton(text = "Save Profile Changes", onClick = {
                scope.launch {
                    ApiClient.mobilePut("/tech/profile", JSONObject().apply {
                        if (fullName.isNotBlank()) put("fullName", fullName)
                        if (trade.isNotBlank()) put("tradeCategory", trade)
                        if (bio.isNotBlank()) put("bio", bio)
                    }).onSuccess { msg = "Profile updated." }
                }
            })
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onIdCard, modifier = Modifier.weight(1f)) { Text("ID Card") }
                OutlinedButton(onClick = onSkills, modifier = Modifier.weight(1f)) { Text("Skills") }
                OutlinedButton(onClick = onDocs, modifier = Modifier.weight(1f)) { Text("Docs") }
            }
        }
    }
}

/** Page 89 — Technician ID Card View */
@Composable
fun TechIdCardViewScreen(onBack: () -> Unit, onSupport: () -> Unit) {
    val extra = LocalExtraColors.current
    var name by remember { mutableStateOf("Technician") }
    var trade by remember { mutableStateOf("Service Specialist") }
    var techId by remember { mutableStateOf("") }
    var verified by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        ApiClient.mobileGet("/tech/profile").onSuccess { root ->
            val d = root.optJSONObject("data")
            if (d != null) {
                name = d.optString("fullName", "Technician")
                trade = d.optString("tradeCategory", "Service Specialist")
                techId = d.optString("id", "").take(8).uppercase()
                verified = d.optBoolean("isVerified", false)
            }
        }
    }

    SoScreen(title = "My Professional ID", subtitle = "Digital ServicePro OS credential", onBack = onBack) {
        item {
            SoHeroCard(
                eyebrow = if (verified) "VERIFIED PROFESSIONAL" else "PENDING VERIFICATION",
                title = name,
                body = "$trade • ID: SP-${techId.ifBlank { "PENDING" }}",
                icon = Icons.Default.Badge
            )
        }
        item {
            SoCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text("Verification Status", fontWeight = FontWeight.ExtraBold)
                        Text(if (verified) "Approved for field service" else "Awaiting compliance review", style = MaterialTheme.typography.bodySmall, color = extra.textSecondary)
                    }
                    Icon(Icons.Default.QrCode2, null, modifier = Modifier.size(64.dp), tint = MaterialTheme.colorScheme.onSurface)
                }
            }
        }
        item { SoSecondaryButton(text = "Report Incorrect Details", onClick = onSupport) }
    }
}

/** Page 90 — Technician Settings */
@Composable
fun TechSettingsScreen(
    onBack: () -> Unit,
    onThemeToggle: () -> Unit,
    onLanguage: () -> Unit,
    onAvailability: () -> Unit,
    onWithdraw: () -> Unit,
    onUtilities: () -> Unit,
    onLogout: () -> Unit
) {
    val extra = LocalExtraColors.current
    var emergencyAlerts by remember { mutableStateOf(true) }

    SoScreen(title = "Technician Settings", subtitle = "Preferences & work controls", onBack = onBack) {
        item { SoListRow(Icons.Default.DarkMode, "Day / Night Vision", "Switch light & OLED dark themes", onClick = onThemeToggle) }
        item { SoListRow(Icons.Default.Language, "App Language", "Choose preferred technician language", onClick = onLanguage) }
        item { SoListRow(Icons.Default.ToggleOn, "Availability & Radius", "Online schedule and service radius", onClick = onAvailability) }
        item { SoListRow(Icons.Default.AccountBalance, "Payout Settings", "Manage withdrawals & bank account", onClick = onWithdraw) }
        item { SoToggleRow("Emergency Job Alerts", "Receive urgent priority requests", emergencyAlerts) { emergencyAlerts = it } }
        item { SoListRow(Icons.Default.Settings, "System Utilities & Legal", "App version, diagnostics & policies", onClick = onUtilities) }
        item {
            OutlinedButton(
                onClick = onLogout,
                shape = RoundedCornerShape(50),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) { Text("Sign Out", color = extra.errorRed, fontWeight = FontWeight.Bold) }
        }
    }
}

/** Page 91 — Technician Notification Screen */
@Composable
fun TechNotificationsScreen(onBack: () -> Unit) {
    val list by MobileFeatureRepository.notifications.collectAsState()
    val scope = rememberCoroutineScope()
    val extra = LocalExtraColors.current
    var filter by remember { mutableStateOf("All") }
    LaunchedEffect(Unit) { MobileFeatureRepository.refreshNotifications() }

    val visible = list.filter { filter == "All" || it.category.equals(filter, true) }

    SoScreen(
        title = "Notifications",
        subtitle = "${list.count { !it.isRead }} unread alerts",
        onBack = onBack,
        actions = {
            TextButton(onClick = { scope.launch { MobileFeatureRepository.markNotificationsRead() } }) {
                Text("Mark Read", color = Color.White)
            }
        }
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("All", "Jobs", "Payments", "Account").forEach { f -> SoChip(f, filter == f) { filter = f } }
            }
        }
        if (visible.isEmpty()) {
            item { SoEmptyState(Icons.Default.NotificationsNone, "No notifications yet", "Job dispatches, payouts, and bonus alerts appear here.") }
        } else {
            items(visible, key = { it.id }) { n ->
                SoListRow(
                    icon = if (n.isUrgent) Icons.Default.FlashOn else Icons.Default.Notifications,
                    title = n.title,
                    subtitle = n.body,
                    accent = if (n.isUrgent) extra.alertOrange else extra.freshGreen,
                    onClick = { scope.launch { MobileFeatureRepository.markNotificationsRead(n.id) } }
                )
            }
        }
    }
}

/** Page 92 — Technician Help & Support */
@Composable
fun TechHelpSupportScreen(onBack: () -> Unit, onChatSupport: () -> Unit, onFaq: () -> Unit, onContact: () -> Unit) {
    val extra = LocalExtraColors.current
    var search by remember { mutableStateOf("") }

    SoScreen(title = "Help & Support", subtitle = "Technician assistance & safety", onBack = onBack) {
        item {
            OutlinedTextField(value = search, onValueChange = { search = it }, label = { Text("Search technician help topics...") }, leadingIcon = { Icon(Icons.Default.Search, null) }, modifier = Modifier.fillMaxWidth())
        }
        item { SoListRow(Icons.Default.Work, "Job Requests & Bookings", "Dispatch windows, cancellations & arrival verification", onClick = onFaq) }
        item { SoListRow(Icons.Default.AccountBalanceWallet, "Payments & Withdrawals", "Payout schedules & settlement timelines", onClick = onFaq) }
        item { SoListRow(Icons.Default.VerifiedUser, "Profile & Documents", "Verification reviews & ID credentials", onClick = onFaq) }
        item { SoPrimaryButton(text = "Chat With Support", onClick = onChatSupport) }
        item { SoSecondaryButton(text = "Contact Company", onClick = onContact) }
    }
}

/** Page 93 — Technician Chat With Support */
@Composable
fun TechSupportChatScreen(onBack: () -> Unit) {
    var msg by remember { mutableStateOf("") }
    val messages = remember { mutableStateListOf<Pair<Boolean, String>>() }
    val extra = LocalExtraColors.current

    SoScreen(title = "Support Chat", subtitle = "Partner Support Desk", onBack = onBack) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Payout Issue", "Job Dispute", "Document Review").forEach { topic ->
                    SoChip(topic, false) { messages.add(true to "Support request regarding: $topic") }
                }
            }
        }
        if (messages.isEmpty()) {
            item { SoEmptyState(Icons.Default.SupportAgent, "Start a support conversation", "Tap a quick topic or enter your question below.") }
        } else {
            items(messages.size) { idx ->
                val (isMe, text) = messages[idx]
                Surface(
                    color = if (isMe) extra.softMint else MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) { Text(text, modifier = Modifier.padding(12.dp)) }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(value = msg, onValueChange = { msg = it }, placeholder = { Text("Type a message...") }, modifier = Modifier.weight(1f))
                Button(onClick = { if (msg.isNotBlank()) { messages.add(true to msg.trim()); msg = "" } }) {
                    Icon(Icons.Default.Send, null)
                }
            }
        }
    }
}

/** Page 94 — Technician Referral */
@Composable
fun TechReferralScreen(onBack: () -> Unit, onIncentives: () -> Unit) {
    val code by MobileFeatureRepository.referralCode.collectAsState()
    val records by MobileFeatureRepository.referrals.collectAsState()
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    LaunchedEffect(Unit) { MobileFeatureRepository.refreshReferrals() }

    SoScreen(title = "Refer & Earn", subtitle = "Invite skilled technicians", onBack = onBack) {
        item {
            SoHeroCard(
                eyebrow = "TECHNICIAN REFERRAL CODE",
                title = code.ifBlank { "Sign in to view code" },
                body = "Share with qualified pros. Conditional rewards apply once referred professionals complete eligibility milestones.",
                icon = Icons.Default.GroupAdd
            )
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = { if (code.isNotBlank()) clipboard.setText(AnnotatedString(code)) }, shape = RoundedCornerShape(50), modifier = Modifier.weight(1f).height(48.dp)) {
                    Text("Copy Code")
                }
                Box(Modifier.weight(1f)) {
                    SoPrimaryButton(text = "Share Invite", onClick = {
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, "Join ServicePro OS as a technician with referral code $code")
                        }
                        context.startActivity(Intent.createChooser(intent, "Invite Technician"))
                    })
                }
            }
        }
        item { Text("Referred Professionals: ${records.size}", fontWeight = FontWeight.Bold) }
        item { SoSecondaryButton(text = "View Incentives & Bonuses", onClick = onIncentives) }
    }
}

/** Page 95 — Technician Incentive / Bonus */
@Composable
fun TechIncentiveBonusScreen(onBack: () -> Unit) {
    val campaigns by MobileFeatureRepository.incentives.collectAsState()
    val extra = LocalExtraColors.current
    LaunchedEffect(Unit) { MobileFeatureRepository.refreshTechTools() }

    SoScreen(title = "Incentives & Bonuses", subtitle = "Eligible performance campaigns", onBack = onBack) {
        if (campaigns.isEmpty()) {
            item { SoEmptyState(Icons.Default.EmojiEvents, "No active bonus campaigns", "Performance incentives configured by your organization appear here.") }
        } else {
            items(campaigns, key = { it.id }) { c ->
                SoCard {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(c.title, fontWeight = FontWeight.Black)
                        SoStatusPill(ApiClient.formatCurrency(c.bonusCents / 100.0), extra.freshGreen)
                    }
                    Text("${c.periodLabel} • Target: ${c.targetJobs} jobs • Min Rating: ${c.minRating}★", style = MaterialTheme.typography.bodySmall, color = extra.textSecondary)
                }
            }
        }
    }
}

/** Page 96 — Technician Weekly Report */
@Composable
fun TechWeeklyReportScreen(onBack: () -> Unit) {
    val rep by MobileFeatureRepository.weeklyReport.collectAsState()
    val extra = LocalExtraColors.current
    LaunchedEffect(Unit) { MobileFeatureRepository.refreshTechTools() }

    SoScreen(title = "Weekly Performance Report", subtitle = "Recent jobs & gross earnings summary", onBack = onBack) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                SoStatTile("Completed", "${rep.jobsCompleted}", extra.freshGreen, Modifier.weight(1f), Icons.Default.CheckCircle)
                SoStatTile("Cancelled", "${rep.jobsCancelled}", extra.errorRed, Modifier.weight(1f), Icons.Default.Cancel)
                SoStatTile("Gross", ApiClient.formatCurrency(rep.grossCents / 100.0), MaterialTheme.colorScheme.primary, Modifier.weight(1f), Icons.Default.Payments)
            }
        }
        item {
            SoCard {
                Text("Weekly Activity Chart", fontWeight = FontWeight.ExtraBold)
                MiniBarChart(listOf("Mon" to 2f, "Tue" to 3f, "Wed" to 4f, "Thu" to 3f, "Fri" to 5f, "Sat" to 4f, "Sun" to 2f), extra.freshGreen)
            }
        }
    }
}

/** Page 97 — Technician Leave / Holiday */
@Composable
fun TechLeaveHolidayScreen(onBack: () -> Unit) {
    val requests by MobileFeatureRepository.leaveRequests.collectAsState()
    val scope = rememberCoroutineScope()
    val extra = LocalExtraColors.current
    var leaveType by remember { mutableStateOf("FULL_DAY") }
    var startDate by remember { mutableStateOf("2026-12-20") }
    var endDate by remember { mutableStateOf("2026-12-20") }
    var reason by remember { mutableStateOf("Personal Work") }
    var statusMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) { MobileFeatureRepository.refreshTechTools() }

    SoScreen(title = "Leave & Holiday Management", subtitle = "Schedule unavailable periods", onBack = onBack) {
        item {
            SoCard {
                Text("Leave Type", fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("FULL_DAY" to "Full Day", "MULTIPLE_DAYS" to "Multi-Day", "TEMPORARY_BREAK" to "Break").forEach { (k, v) ->
                        SoChip(v, leaveType == k) { leaveType = k }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = startDate, onValueChange = { startDate = it }, label = { Text("Start (YYYY-MM-DD)") }, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = endDate, onValueChange = { endDate = it }, label = { Text("End (YYYY-MM-DD)") }, modifier = Modifier.weight(1f))
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = reason, onValueChange = { reason = it }, label = { Text("Reason") }, modifier = Modifier.fillMaxWidth())
                if (statusMsg != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(statusMsg!!, color = extra.freshGreen, fontWeight = FontWeight.Bold)
                }
            }
        }
        item {
            Surface(color = extra.softOrange, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                Text("Accepted appointments must be completed or coordinated before leave begins.", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(12.dp))
            }
        }
        item {
            SoPrimaryButton(text = "Submit Leave Request", onClick = {
                scope.launch {
                    ApiClient.mobilePost("/tech/leave", JSONObject().apply {
                        put("leaveType", leaveType)
                        put("startDate", startDate)
                        put("endDate", endDate)
                        put("reason", reason)
                    }).onSuccess {
                        statusMsg = "Leave request submitted."
                        MobileFeatureRepository.refreshTechTools()
                    }.onFailure { statusMsg = it.message ?: "Unable to submit leave request." }
                }
            })
        }
        if (requests.isNotEmpty()) {
            item { SoSectionHeader("Leave History") }
            items(requests, key = { it.id }) { req ->
                SoListRow(Icons.Default.DateRange, "${req.startDate} → ${req.endDate}", "${req.leaveType} • ${req.reason}", trailing = { SoStatusPill(req.status, extra.freshGreen) })
            }
        }
    }
}
