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
import com.serviceos.app.data.repository.MobileFeatureRepository
import com.serviceos.app.data.repository.ServiceRepository
import com.serviceos.app.ui.components.*

/** Page 98 — About Us */
@Composable
fun AboutUsScreen(onBack: () -> Unit, onExploreServices: () -> Unit, onContact: () -> Unit) {
    SoScreen(title = "About ServicePro OS", subtitle = "Trusted home services platform", onBack = onBack) {
        item {
            SoHeroCard(
                eyebrow = "OUR STORY",
                title = "Making Home Services Simple, Reliable & Transparent",
                body = "ServicePro OS connects homeowners with vetted trade professionals through transparent scheduling, live dispatch visibility, and clear receipts.",
                icon = Icons.Default.HomeRepairService,
                ctaLabel = "Explore Services",
                onCta = onExploreServices
            )
        }
        item {
            SoCard {
                Text("Mission & Values", fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.height(6.dp))
                Text("• Verified Identity & Skill Onboarding\n• Transparent Upfront Quotes\n• Customer-First Quality Assurance", style = MaterialTheme.typography.bodySmall)
            }
        }
        item { SoSecondaryButton(text = "Contact Us", onClick = onContact) }
    }
}

/** Page 99 — How It Works */
@Composable
fun HowItWorksScreen(onBack: () -> Unit, onStartCustomer: () -> Unit, onJoinTechnician: () -> Unit) {
    var mode by remember { mutableStateOf("Customer") }
    SoScreen(title = "How ServicePro OS Works", subtitle = "End-to-end service journeys", onBack = onBack) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SoChip("For Customers", mode == "Customer") { mode = "Customer" }
                SoChip("For Technicians", mode == "Technician") { mode = "Technician" }
            }
        }
        val steps = if (mode == "Customer") {
            listOf(
                "1. Explore Services" to "Browse categories and compare verified professionals.",
                "2. Book Your Slot" to "Choose your address, schedule, and review itemized pricing.",
                "3. Live Tracking" to "Follow technician dispatch and verify arrival safely.",
                "4. Confirm & Receipt" to "Review proof of work, rate your pro, and download your invoice."
            )
        } else {
            listOf(
                "1. Complete Onboarding" to "Submit skills, service area, and verification documents.",
                "2. Receive Job Alerts" to "Inspect nearby job details and accept eligible requests.",
                "3. Execute With Proof" to "Navigate to site, follow checklist, and upload work photos.",
                "4. Track Payouts" to "Monitor earnings and request withdrawals transparently."
            )
        }
        items(steps) { (title, body) ->
            SoListRow(icon = Icons.Default.CheckCircle, title = title, subtitle = body)
        }
        item {
            SoPrimaryButton(
                text = if (mode == "Customer") "Book a Service  →" else "Join as Technician  →",
                onClick = if (mode == "Customer") onStartCustomer else onJoinTechnician
            )
        }
    }
}

/** Page 104 — Our Services Info Page */
@Composable
fun OurServicesInfoScreen(onBack: () -> Unit, onExploreHome: () -> Unit, onJoinPro: () -> Unit) {
    val categories by ServiceRepository.categoriesFlow.collectAsState()
    val extra = LocalExtraColors.current

    SoScreen(title = "Our Services", subtitle = "Available home-service categories", onBack = onBack) {
        if (categories.isEmpty()) {
            item { SoEmptyState(Icons.Default.Category, "Loading categories", "Active service categories appear here once published.") }
        } else {
            items(categories, key = { it.id }) { cat ->
                SoListRow(
                    icon = Icons.Default.Build,
                    title = cat.name,
                    subtitle = "Professional home maintenance & repair",
                    accent = extra.freshGreen,
                    onClick = onExploreHome
                )
            }
        }
        item { SoPrimaryButton(text = "Book a Service  →", onClick = onExploreHome) }
        item { SoSecondaryButton(text = "Join as Technician", onClick = onJoinPro) }
    }
}

/** Page 105 — Why Choose Us */
@Composable
fun WhyChooseUsScreen(onBack: () -> Unit, onTestimonials: () -> Unit, onBook: () -> Unit) {
    val extra = LocalExtraColors.current
    SoScreen(title = "Why Choose ServicePro OS", subtitle = "Platform trust & convenience", onBack = onBack) {
        listOf(
            Triple("Verified Professionals", "Structured onboarding and document verification workflows.", Icons.Default.VerifiedUser),
            Triple("Transparent Pricing", "Clear itemized breakdowns before checkout.", Icons.Default.ReceiptLong),
            Triple("Live Dispatch Tracking", "Follow booking progress from request to sign-off.", Icons.Default.Radar),
            Triple("Dedicated Support", "Structured complaints, warranty follow-up & help desk.", Icons.Default.HeadsetMic)
        ).forEach { (title, sub, icon) ->
            item { SoListRow(icon, title, sub, accent = extra.freshGreen) }
        }
        item { SoPrimaryButton(text = "Read Customer Reviews  →", onClick = onTestimonials) }
        item { SoSecondaryButton(text = "Explore Services", onClick = onBook) }
    }
}

/** Page 106 — Testimonials / Reviews */
@Composable
fun TestimonialsReviewsScreen(onBack: () -> Unit, onExplore: () -> Unit) {
    val cache by MobileFeatureRepository.cmsCache.collectAsState()
    val reviews = cache["TESTIMONIAL"] ?: emptyList()
    val extra = LocalExtraColors.current
    LaunchedEffect(Unit) { MobileFeatureRepository.refreshCmsContent("TESTIMONIAL") }

    SoScreen(title = "Trusted by Customers", subtitle = "Customer experiences", onBack = onBack) {
        if (reviews.isEmpty()) {
            item { SoEmptyState(Icons.Default.RateReview, "No reviews published yet", "Verified customer testimonials appear here once approved.") }
        } else {
            items(reviews, key = { it.id }) { r ->
                SoCard {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(r.title, fontWeight = FontWeight.Black)
                        SoStatusPill(r.category, extra.rating)
                    }
                    if (r.subtitle.isNotBlank()) Text(r.subtitle, style = MaterialTheme.typography.labelSmall, color = extra.freshGreen)
                    Spacer(Modifier.height(6.dp))
                    Text("\"${r.body}\"", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        item { SoPrimaryButton(text = "Explore Services  →", onClick = onExplore) }
    }
}
