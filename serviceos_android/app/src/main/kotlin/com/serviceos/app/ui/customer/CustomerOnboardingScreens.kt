package com.serviceos.app.ui.customer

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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.serviceos.app.core.theme.LocalExtraColors
import com.serviceos.app.data.repository.MobileFeatureRepository
import com.serviceos.app.ui.components.*

@Composable
private fun CustomerOnboardingTemplate(
    step: Int,
    icon: ImageVector,
    badge: String,
    title: String,
    body: String,
    primaryLabel: String,
    onPrimary: () -> Unit,
    onSkip: () -> Unit,
    onBack: (() -> Unit)? = null
) {
    val extra = LocalExtraColors.current
    Scaffold(
        topBar = {
            NavyEmeraldHeader(
                title = "Welcome to ServicePro OS",
                subtitle = "Step $step of 3",
                onBack = onBack,
                actions = {
                    TextButton(onClick = onSkip) {
                        Text("Skip", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(20.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(8.dp))
            SoCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier.size(96.dp).clip(CircleShape).background(extra.softMint),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(48.dp))
                    }
                    SoStatusPill(badge, extra.alertOrange)
                    Text(
                        title,
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Black),
                        textAlign = TextAlign.Center
                    )
                    Text(
                        body,
                        style = MaterialTheme.typography.bodyMedium,
                        color = extra.textSecondary,
                        textAlign = TextAlign.Center
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                StepProgressHeader(totalSteps = 3, currentStep = step)
                SoPrimaryButton(text = primaryLabel, onClick = onPrimary)
            }
        }
    }
}

/** Page 23 — Onboarding 1 - Find Technician */
@Composable
fun OnboardingFindTechScreen(onNext: () -> Unit, onSkip: () -> Unit) {
    CustomerOnboardingTemplate(
        step = 1,
        icon = Icons.Default.Search,
        badge = "DISCOVER PROS",
        title = "Find Skilled Technicians Near You",
        body = "Browse verified home-service categories, compare ratings, and choose trusted specialists for AC, plumbing, electrical, and cleaning.",
        primaryLabel = "Next  →",
        onPrimary = onNext,
        onSkip = onSkip
    )
}

/** Page 24 — Onboarding 2 - Book In 1 Minute */
@Composable
fun OnboardingFastBookScreen(onNext: () -> Unit, onBack: () -> Unit, onSkip: () -> Unit) {
    CustomerOnboardingTemplate(
        step = 2,
        icon = Icons.Default.EventAvailable,
        badge = "FAST SCHEDULING",
        title = "Book a Service in 1 Minute",
        body = "Pick your service, select a saved address, choose a convenient slot or urgent dispatch, and review transparent pricing before paying.",
        primaryLabel = "Next  →",
        onPrimary = onNext,
        onSkip = onSkip,
        onBack = onBack
    )
}

/** Page 25 — Onboarding 3 - Trusted Verified */
@Composable
fun OnboardingVerifiedScreen(onFinish: () -> Unit, onBack: () -> Unit) {
    CustomerOnboardingTemplate(
        step = 3,
        icon = Icons.Default.VerifiedUser,
        badge = "TRUST & SAFETY",
        title = "Verified Pros & Transparent Receipts",
        body = "Track technician dispatch live on the map, verify arrival securely, review work proof photos, and download itemized receipts anytime.",
        primaryLabel = "Start Exploring  →",
        onPrimary = onFinish,
        onSkip = onFinish,
        onBack = onBack
    )
}

/** Page 26 — Customer Language Selection */
@Composable
fun CustomerLanguageScreen(onBack: () -> Unit, onSaved: () -> Unit) {
    val extra = LocalExtraColors.current
    val selectedLang by MobileFeatureRepository.selectedLanguage.collectAsState()
    val languages = listOf(
        Triple("en", "English", "Primary application language"),
        Triple("hi", "हिन्दी (Hindi)", "अपनी पसंदीदा भाषा चुनें"),
        Triple("ar", "العربية (Arabic)", "اختر لغتك المفضلة"),
        Triple("es", "Español (Spanish)", "Selecciona tu idioma preferido")
    )

    SoScreen(title = "Choose Your Language", subtitle = "Personalize your customer experience", onBack = onBack) {
        item {
            SoCard {
                Text("Select Language", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black))
                Spacer(Modifier.height(4.dp))
                Text(
                    "Changes apply to labels and regional formatting preferences.",
                    style = MaterialTheme.typography.bodySmall,
                    color = extra.textSecondary
                )
            }
        }
        items(languages.size) { idx ->
            val (code, nativeLabel, desc) = languages[idx]
            val selected = selectedLang == code
            Surface(
                color = if (selected) extra.softMint else MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else extra.border),
                modifier = Modifier.fillMaxWidth().clickable { MobileFeatureRepository.setLanguage(code) }
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(code.uppercase(), fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.primary, fontSize = 12.sp)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(nativeLabel, fontWeight = FontWeight.ExtraBold)
                        Text(desc, style = MaterialTheme.typography.labelSmall, color = extra.textSecondary)
                    }
                    RadioButton(selected = selected, onClick = { MobileFeatureRepository.setLanguage(code) })
                }
            }
        }
        item {
            Spacer(Modifier.height(8.dp))
            SoPrimaryButton(text = "Save & Continue  →", onClick = onSaved)
        }
    }
}
