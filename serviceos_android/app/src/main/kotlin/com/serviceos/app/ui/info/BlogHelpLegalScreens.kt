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
import com.serviceos.app.data.network.ApiClient
import com.serviceos.app.data.repository.MobileFeatureRepository
import com.serviceos.app.ui.components.*
import kotlinx.coroutines.launch

/** Page 107 — Blog / Tips List */
@Composable
fun BlogTipsListScreen(onBack: () -> Unit, onSelectArticle: (CmsContentItem) -> Unit) {
    val cache by MobileFeatureRepository.cmsCache.collectAsState()
    val articles = cache["BLOG"] ?: emptyList()
    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("All") }
    LaunchedEffect(Unit) { MobileFeatureRepository.refreshCmsContent("BLOG") }

    val visible = articles.filter {
        (category == "All" || it.category.equals(category, true)) &&
            (query.isBlank() || it.title.contains(query, true))
    }

    SoScreen(title = "Home Care Tips & Advice", subtitle = "Maintenance guides & insights", onBack = onBack) {
        item {
            OutlinedTextField(value = query, onValueChange = { query = it }, label = { Text("Search articles and tips...") }, leadingIcon = { Icon(Icons.Default.Search, null) }, modifier = Modifier.fillMaxWidth())
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("All", "AC Care", "Electrical Safety", "Plumbing").forEach { c -> SoChip(c, category == c) { category = c } }
            }
        }
        if (visible.isEmpty()) {
            item { SoEmptyState(Icons.Default.Article, "No articles found", "Published maintenance tips appear here.") }
        } else {
            items(visible, key = { it.id }) { a ->
                SoCard(onClick = { onSelectArticle(a) }) {
                    SoStatusPill(a.category, MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(6.dp))
                    Text(a.title, fontWeight = FontWeight.Black)
                    if (a.subtitle.isNotBlank()) Text(a.subtitle, style = MaterialTheme.typography.bodySmall, color = LocalExtraColors.current.textSecondary)
                    Spacer(Modifier.height(6.dp))
                    Text("Read Article →", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/** Page 108 — Blog Detail Page */
@Composable
fun BlogDetailScreen(onBack: () -> Unit, onMoreTips: () -> Unit) {
    val article by MobileFeatureRepository.selectedBlog.collectAsState()
    val extra = LocalExtraColors.current

    SoScreen(title = "Article Details", subtitle = article?.category ?: "Home Care", onBack = onBack) {
        if (article == null) {
            item { SoEmptyState(Icons.Default.Article, "No article selected", "Select an article from the Tips list.") }
        } else {
            val a = article!!
            item {
                SoCard {
                    SoStatusPill(a.category, MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(8.dp))
                    Text(a.title, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black))
                    if (a.subtitle.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(a.subtitle, style = MaterialTheme.typography.bodySmall, color = extra.textSecondary)
                    }
                    HorizontalDivider(Modifier.padding(vertical = 12.dp))
                    Text(a.body, style = MaterialTheme.typography.bodyMedium)
                }
            }
            item { SoPrimaryButton(text = "Explore More Tips  →", onClick = onMoreTips) }
        }
    }
}

/** Page 109 — FAQ */
@Composable
fun FaqScreen(onBack: () -> Unit, onContactSupport: () -> Unit) {
    val cache by MobileFeatureRepository.cmsCache.collectAsState()
    val faqs = cache["FAQ"] ?: emptyList()
    var query by remember { mutableStateOf("") }
    var expandedId by remember { mutableStateOf<String?>(null) }
    val extra = LocalExtraColors.current

    LaunchedEffect(Unit) { MobileFeatureRepository.refreshCmsContent("FAQ") }
    val visible = faqs.filter { query.isBlank() || it.title.contains(query, true) || it.body.contains(query, true) }

    SoScreen(title = "How Can We Help You?", subtitle = "Frequently Asked Questions", onBack = onBack) {
        item {
            OutlinedTextField(value = query, onValueChange = { query = it }, label = { Text("Search questions or keywords...") }, leadingIcon = { Icon(Icons.Default.Search, null) }, modifier = Modifier.fillMaxWidth())
        }
        if (visible.isEmpty()) {
            item { SoEmptyState(Icons.Default.HelpOutline, "No matching FAQs", "Try another keyword or contact support directly.", "Contact Support", onContactSupport) }
        } else {
            items(visible, key = { it.id }) { item ->
                val isOpen = expandedId == item.id
                SoCard(onClick = { expandedId = if (isOpen) null else item.id }) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(item.title, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                        Icon(if (isOpen) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null)
                    }
                    if (isOpen) {
                        Spacer(Modifier.height(8.dp))
                        Text(item.body, style = MaterialTheme.typography.bodySmall, color = extra.textSecondary)
                    }
                }
            }
        }
        item { SoPrimaryButton(text = "Contact Support", onClick = onContactSupport) }
    }
}

/** Page 110 — Terms & Conditions */
@Composable
fun TermsConditionsScreen(onBack: () -> Unit, onPrivacy: () -> Unit) {
    val cache by MobileFeatureRepository.cmsCache.collectAsState()
    val sections = cache["LEGAL_TERMS"] ?: emptyList()
    var tab by remember { mutableStateOf("All") }
    LaunchedEffect(Unit) { MobileFeatureRepository.refreshCmsContent("LEGAL_TERMS") }

    val visible = sections.filter { tab == "All" || it.category.equals(tab, true) }

    SoScreen(title = "Terms & Conditions", subtitle = "Platform rules & service terms", onBack = onBack) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("All", "Overview", "Payments").forEach { t -> SoChip(t, tab == t) { tab = t } }
            }
        }
        if (visible.isEmpty()) {
            item { SoEmptyState(Icons.Default.Gavel, "Terms document unavailable", "Published legal terms appear here once configured.") }
        } else {
            items(visible, key = { it.id }) { sec ->
                SoCard {
                    Text(sec.title, fontWeight = FontWeight.Black)
                    Spacer(Modifier.height(6.dp))
                    Text(sec.body, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        item { SoSecondaryButton(text = "View Privacy Policy", onClick = onPrivacy) }
    }
}

/** Page 111 — Privacy Policy */
@Composable
fun PrivacyPolicyScreen(onBack: () -> Unit, onContact: () -> Unit) {
    val cache by MobileFeatureRepository.cmsCache.collectAsState()
    val sections = cache["LEGAL_PRIVACY"] ?: emptyList()
    var tab by remember { mutableStateOf("All") }
    LaunchedEffect(Unit) { MobileFeatureRepository.refreshCmsContent("LEGAL_PRIVACY") }

    val visible = sections.filter { tab == "All" || it.category.equals(tab, true) }

    SoScreen(title = "Privacy Policy", subtitle = "How personal data is handled & protected", onBack = onBack) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("All", "Overview", "Your Rights").forEach { t -> SoChip(t, tab == t) { tab = t } }
            }
        }
        if (visible.isEmpty()) {
            item { SoEmptyState(Icons.Default.PrivacyTip, "Privacy policy unavailable", "Published privacy documentation appears here once configured.") }
        } else {
            items(visible, key = { it.id }) { sec ->
                SoCard {
                    Text(sec.title, fontWeight = FontWeight.Black)
                    Spacer(Modifier.height(6.dp))
                    Text(sec.body, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        item { SoSecondaryButton(text = "Contact Privacy Support", onClick = onContact) }
    }
}

/** Page 112 — Contact Us */
@Composable
fun ContactUsScreen(onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val extra = LocalExtraColors.current
    var topic by remember { mutableStateOf("Customer Support") }
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var feedback by remember { mutableStateOf<String?>(null) }

    SoScreen(title = "Contact Us", subtitle = "We are ready to assist you", onBack = onBack) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Customer Support", "Technician Support", "Partnerships").forEach { t -> SoChip(t, topic == t) { topic = t } }
            }
        }
        item {
            SoCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Full Name *") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Email Address") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Mobile Number") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = message, onValueChange = { message = it }, label = { Text("Your Message *") }, minLines = 3, modifier = Modifier.fillMaxWidth())
                    if (feedback != null) Text(feedback!!, color = extra.freshGreen, fontWeight = FontWeight.Bold)
                }
            }
        }
        if (!ApiClient.supportPhone.isNullOrBlank()) {
            item {
                SoListRow(Icons.Default.Phone, "Support Phone", ApiClient.supportPhone!!, accent = extra.freshGreen)
            }
        }
        item {
            SoPrimaryButton(text = "Send Message  →", onClick = {
                if (name.isBlank() || message.isBlank()) {
                    feedback = "Please enter your name and message."
                    return@SoPrimaryButton
                }
                scope.launch {
                    MobileFeatureRepository.submitPublicForm("CONTACT", name, email, phone, "", topic, message)
                        .onSuccess {
                            feedback = "Message sent! Our team will respond shortly."
                            message = ""
                        }.onFailure { feedback = it.message ?: "Unable to send message." }
                }
            })
        }
    }
}
