package com.serviceos.app.ui.info

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.serviceos.app.core.theme.LocalExtraColors
import com.serviceos.app.data.model.CmsContentItem
import com.serviceos.app.data.repository.MobileFeatureRepository
import com.serviceos.app.ui.components.*
import kotlinx.coroutines.launch

/** Page 100 — Jobs / Careers List */
@Composable
fun JobsCareersListScreen(onBack: () -> Unit, onSelectRole: (CmsContentItem) -> Unit) {
    val cache by MobileFeatureRepository.cmsCache.collectAsState()
    val roles = cache["CAREER"] ?: emptyList()
    var query by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { MobileFeatureRepository.refreshCmsContent("CAREER") }

    val filtered = roles.filter { query.isBlank() || it.title.contains(query, true) || it.category.contains(query, true) }

    SoScreen(title = "Build Your Career With Us", subtitle = "Open roles at ServicePro OS", onBack = onBack) {
        item {
            OutlinedTextField(value = query, onValueChange = { query = it }, label = { Text("Search by role or department...") }, leadingIcon = { Icon(Icons.Default.Search, null) }, modifier = Modifier.fillMaxWidth())
        }
        if (filtered.isEmpty()) {
            item { SoEmptyState(Icons.Default.WorkOutline, "No open positions right now", "Check back later or contact us for future openings.") }
        } else {
            items(filtered, key = { it.id }) { role ->
                SoListRow(Icons.Default.Work, role.title, "${role.category} • ${role.subtitle}", onClick = { onSelectRole(role) })
            }
        }
    }
}

/** Page 101 — Job Detail - Apply For Job */
@Composable
fun JobDetailApplyScreen(onBack: () -> Unit) {
    val role by MobileFeatureRepository.selectedCareer.collectAsState()
    val scope = rememberCoroutineScope()
    val extra = LocalExtraColors.current
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var location by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var feedback by remember { mutableStateOf<String?>(null) }

    SoScreen(title = role?.title ?: "Role Details", subtitle = role?.subtitle ?: "Career Application", onBack = onBack) {
        if (role != null) {
            item {
                SoCard {
                    Text(role!!.title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black))
                    Text("${role!!.category} • ${role!!.subtitle}", color = extra.textSecondary, style = MaterialTheme.typography.labelSmall)
                    Spacer(Modifier.height(8.dp))
                    Text(role!!.body, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        item {
            SoCard {
                Text("Apply Now", fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Full Name *") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Email Address *") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Mobile Number") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = location, onValueChange = { location = it }, label = { Text("Current Location") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Experience Summary") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                    if (feedback != null) Text(feedback!!, color = extra.freshGreen, fontWeight = FontWeight.Bold)
                }
            }
        }
        item {
            SoPrimaryButton(text = "Submit Application  →", onClick = {
                if (name.isBlank() || email.isBlank()) {
                    feedback = "Please enter your name and email."
                    return@SoPrimaryButton
                }
                scope.launch {
                    MobileFeatureRepository.submitPublicForm("CAREER_APPLY", name, email, phone, location, role?.title ?: "Open Role", note)
                        .onSuccess { feedback = "Application submitted successfully." }
                        .onFailure { feedback = it.message ?: "Submission failed." }
                }
            })
        }
    }
}

/** Page 102 — Become A Technician - Join Us */
@Composable
fun BecomeTechnicianJoinScreen(onBack: () -> Unit, onApplyForm: () -> Unit, onHowItWorks: () -> Unit) {
    SoScreen(title = "Join as a Professional", subtitle = "Grow your service business", onBack = onBack) {
        item {
            SoHeroCard(
                eyebrow = "TECHNICIAN NETWORK",
                title = "Turn Your Trade Skills Into Local Opportunities",
                body = "Flexible working hours, nearby requests, transparent payouts, and verified pro credentials.",
                icon = Icons.Default.Engineering,
                ctaLabel = "Apply Now",
                onCta = onApplyForm
            )
        }
        item { SoListRow(Icons.Default.Badge, "Verification Checklist", "Government ID, trade certification, and payout bank details", onClick = onApplyForm) }
        item { SoListRow(Icons.Default.HelpOutline, "How Joining Works", "See step-by-step technician onboarding", onClick = onHowItWorks) }
        item { SoPrimaryButton(text = "Start Technician Application  →", onClick = onApplyForm) }
    }
}

/** Page 103 — Technician Application Form */
@Composable
fun TechnicianApplicationFormScreen(onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val extra = LocalExtraColors.current
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var location by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("AC & HVAC Maintenance") }
    var experience by remember { mutableStateOf("") }
    var feedback by remember { mutableStateOf<String?>(null) }

    SoScreen(title = "Technician Application", subtitle = "Apply to join the verified pro network", onBack = onBack) {
        item {
            SoCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Full Name *") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Mobile Number *") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Email Address") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = location, onValueChange = { location = it }, label = { Text("Service Area / City *") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("Primary Trade Category *") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = experience, onValueChange = { experience = it }, label = { Text("Years of Experience & Notes") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                    if (feedback != null) Text(feedback!!, color = extra.freshGreen, fontWeight = FontWeight.Bold)
                }
            }
        }
        item {
            SoPrimaryButton(text = "Submit Application", onClick = {
                if (name.isBlank() || phone.isBlank() || location.isBlank()) {
                    feedback = "Name, mobile number, and service area are required."
                    return@SoPrimaryButton
                }
                scope.launch {
                    MobileFeatureRepository.submitPublicForm("TECHNICIAN_APPLY", name, email, phone, location, category, experience)
                        .onSuccess { feedback = "Application received for review." }
                        .onFailure { feedback = it.message ?: "Unable to submit right now." }
                }
            })
        }
    }
}
