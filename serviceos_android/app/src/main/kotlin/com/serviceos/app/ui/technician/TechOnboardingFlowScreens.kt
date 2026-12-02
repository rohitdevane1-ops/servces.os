package com.serviceos.app.ui.technician

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.serviceos.app.core.theme.LocalExtraColors
import com.serviceos.app.data.repository.MobileFeatureRepository
import com.serviceos.app.ui.components.*

/** Page 68 — Technician Onboarding 1 */
@Composable
fun TechOnboardingIntroScreen(onNext: () -> Unit, onSkip: () -> Unit, onBack: () -> Unit) {
    val extra = LocalExtraColors.current
    Scaffold(
        topBar = {
            NavyEmeraldHeader(
                title = "Partner With ServicePro OS",
                subtitle = "Step 1 of 3 • Technician Onboarding",
                onBack = onBack,
                actions = { TextButton(onClick = onSkip) { Text("Skip", color = Color.White) } }
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(20.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SoHeroCard(
                    eyebrow = "PRO PARTNER NETWORK",
                    title = "Turn Your Skills Into Reliable Service Work",
                    body = "Receive nearby job requests, manage your own schedule, and track every payout transparently.",
                    icon = Icons.Default.Engineering
                )
                SoListRow(Icons.Default.LocationOn, "Nearby Job Requests", "Get matched with customers in your preferred radius", extra.alertOrange)
                SoListRow(Icons.Default.Schedule, "Flexible Working Hours", "Switch availability ON or OFF anytime", MaterialTheme.colorScheme.primary)
                SoListRow(Icons.Default.AccountBalanceWallet, "Transparent Earnings", "Itemized ledger & payout history in your wallet", extra.freshGreen)
            }
            SoPrimaryButton(text = "Get Started  →", onClick = onNext)
        }
    }
}

/** Page 69 — Technician Onboarding 2 */
@Composable
fun TechOnboardingEarningsScreen(onNext: () -> Unit, onBack: () -> Unit, onSkip: () -> Unit) {
    val extra = LocalExtraColors.current
    Scaffold(
        topBar = {
            NavyEmeraldHeader(
                title = "Work Your Way",
                subtitle = "Step 2 of 3 • How Jobs & Payouts Work",
                onBack = onBack,
                actions = { TextButton(onClick = onSkip) { Text("Skip", color = Color.White) } }
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(20.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                listOf(
                    Triple("1. Complete Your Profile", "Add your trade skills, service areas, and verification documents.", Icons.Default.Person),
                    Triple("2. Receive Local Dispatches", "Review customer issue details and respond within the dispatch window.", Icons.Default.NotificationsActive),
                    Triple("3. Execute & Upload Proof", "Verify arrival, complete checklist, and capture work photos.", Icons.Default.CameraAlt),
                    Triple("4. Track Payouts", "Monitor available balance and bank transfers in Earnings Wallet.", Icons.Default.Payments)
                ).forEach { (title, sub, icon) ->
                    SoListRow(icon = icon, title = title, subtitle = sub)
                }
            }
            SoPrimaryButton(text = "Continue  →", onClick = onNext)
        }
    }
}

/** Page 70 — Technician Language Selection */
@Composable
fun TechLanguageSelectionScreen(onBack: () -> Unit, onContinue: () -> Unit) {
    val extra = LocalExtraColors.current
    val selectedLang by MobileFeatureRepository.selectedLanguage.collectAsState()
    val languages = listOf(
        Triple("en", "English", "Widely supported default language"),
        Triple("hi", "हिन्दी (Hindi)", "अपनी पसंदीदा भाषा में ऐप चलाएं"),
        Triple("mr", "मराठी (Marathi)", "तुमच्या सोयीच्या भाषेत वापरा"),
        Triple("ar", "العربية (Arabic)", "استخدم التطبيق باللغة العربية")
    )

    SoScreen(title = "Choose Your Language", subtitle = "Step 3 of 3 • App Language", onBack = onBack) {
        items(languages.size) { idx ->
            val (code, label, desc) = languages[idx]
            val selected = selectedLang == code
            Surface(
                color = if (selected) extra.softMint else MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else extra.border),
                modifier = Modifier.fillMaxWidth().clickable { MobileFeatureRepository.setLanguage(code) }
            ) {
                Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) { Text(code.uppercase(), fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.primary, fontSize = 12.sp) }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(label, fontWeight = FontWeight.ExtraBold)
                        Text(desc, style = MaterialTheme.typography.labelSmall, color = extra.textSecondary)
                    }
                    RadioButton(selected = selected, onClick = { MobileFeatureRepository.setLanguage(code) })
                }
            }
        }
        item { Spacer(Modifier.height(6.dp)) }
        item { SoPrimaryButton(text = "Continue to Onboarding  →", onClick = onContinue) }
    }
}
