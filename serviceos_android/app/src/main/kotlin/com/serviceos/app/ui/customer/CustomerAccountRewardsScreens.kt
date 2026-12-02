package com.serviceos.app.ui.customer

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
import com.serviceos.app.data.model.PromoOffer
import com.serviceos.app.data.network.ApiClient
import com.serviceos.app.data.repository.MobileFeatureRepository
import com.serviceos.app.ui.components.*
import kotlinx.coroutines.launch

/** Page 46 — Favourite Technicians */
@Composable
fun FavouriteTechniciansScreen(onBack: () -> Unit, onExplore: () -> Unit, onBook: () -> Unit) {
    val favs by MobileFeatureRepository.favTechnicians.collectAsState()
    val scope = rememberCoroutineScope()
    val extra = LocalExtraColors.current
    LaunchedEffect(Unit) { MobileFeatureRepository.refreshFavourites() }

    SoScreen(title = "Favourite Technicians", subtitle = "${favs.size} saved professionals", onBack = onBack) {
        if (favs.isEmpty()) {
            item {
                SoEmptyState(
                    Icons.Default.FavoriteBorder,
                    "No Favourite Technicians Yet",
                    "Save technicians from their profile for quicker booking.",
                    ctaLabel = "Explore Professionals",
                    onCta = onExplore
                )
            }
        } else {
            items(favs, key = { it.id }) { tech ->
                SoCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(tech.fullName, fontWeight = FontWeight.ExtraBold)
                            Text(tech.tradeCategory, style = MaterialTheme.typography.bodySmall, color = extra.textSecondary)
                        }
                        IconButton(onClick = { scope.launch { MobileFeatureRepository.toggleFavouriteTech(tech.id, true) } }) {
                            Icon(Icons.Default.Favorite, null, tint = extra.errorRed)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    SoPrimaryButton(text = "Book Now", onClick = onBook)
                }
            }
        }
    }
}

/** Page 47 — Wallet & Transaction History */
@Composable
fun CustomerWalletScreen(onBack: () -> Unit) {
    val balanceCents by MobileFeatureRepository.walletBalanceCents.collectAsState()
    val txns by MobileFeatureRepository.walletTransactions.collectAsState()
    val extra = LocalExtraColors.current
    var filter by remember { mutableStateOf("All") }

    LaunchedEffect(Unit) { MobileFeatureRepository.refreshWallet() }

    SoScreen(title = "My Wallet", subtitle = "Balance & payment activity", onBack = onBack) {
        item {
            SoHeroCard(
                eyebrow = "AVAILABLE BALANCE",
                title = ApiClient.formatCurrency(balanceCents / 100.0),
                body = "Credits & eligible refunds appear automatically here.",
                icon = Icons.Default.AccountBalanceWallet
            )
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("All", "Credits", "Debits").forEach { f -> SoChip(f, filter == f) { filter = f } }
            }
        }
        if (txns.isEmpty()) {
            item { SoEmptyState(Icons.Default.ReceiptLong, "No wallet transactions", "Completed bookings and refunds will appear here.") }
        } else {
            items(txns, key = { it.id }) { tx ->
                SoListRow(
                    icon = Icons.Default.Payments,
                    title = tx.serviceName,
                    subtitle = "${tx.bookingReference} • ${tx.type} • ${tx.status}",
                    accent = if (tx.type.contains("REFUND")) extra.freshGreen else extra.alertOrange,
                    trailing = { Text(ApiClient.formatCurrency(tx.amountCents / 100.0), fontWeight = FontWeight.Black) }
                )
            }
        }
    }
}

/** Page 48 — Customer Notification Screen */
@Composable
fun CustomerNotificationsScreen(onBack: () -> Unit) {
    val itemsList by MobileFeatureRepository.notifications.collectAsState()
    val scope = rememberCoroutineScope()
    val extra = LocalExtraColors.current
    var filter by remember { mutableStateOf("All") }

    LaunchedEffect(Unit) { MobileFeatureRepository.refreshNotifications() }
    val filtered = itemsList.filter { filter == "All" || it.category.equals(filter, ignoreCase = true) }

    SoScreen(
        title = "Notifications",
        subtitle = "${itemsList.count { !it.isRead }} unread",
        onBack = onBack,
        actions = {
            TextButton(onClick = { scope.launch { MobileFeatureRepository.markNotificationsRead() } }) {
                Text("Mark Read", color = Color.White, fontWeight = FontWeight.Bold)
            }
        }
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("All", "Bookings", "Payments", "Offers").forEach { f -> SoChip(f, filter == f) { filter = f } }
            }
        }
        if (filtered.isEmpty()) {
            item { SoEmptyState(Icons.Default.NotificationsNone, "You're all caught up!", "Booking, payment and offer updates appear here.") }
        } else {
            items(filtered, key = { it.id }) { n ->
                SoListRow(
                    icon = if (n.isUrgent) Icons.Default.NotificationImportant else Icons.Default.Notifications,
                    title = n.title,
                    subtitle = n.body,
                    accent = if (!n.isRead) extra.alertOrange else extra.freshGreen,
                    onClick = { scope.launch { MobileFeatureRepository.markNotificationsRead(n.id) } },
                    trailing = { if (!n.isRead) SoStatusPill("NEW", extra.alertOrange) }
                )
            }
        }
    }
}

/** Page 49 — Edit Profile */
@Composable
fun EditProfileScreen(onBack: () -> Unit, onChangeMobile: () -> Unit) {
    val scope = rememberCoroutineScope()
    val extra = LocalExtraColors.current
    var fullName by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var statusMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        ApiClient.validateSession().onSuccess { json ->
            val u = json.optJSONObject("data")?.optJSONObject("user")
            if (u != null) {
                fullName = u.optString("fullName", "")
                email = u.optString("email", "")
                phone = u.optString("phone", "")
            }
        }
    }

    SoScreen(title = "Edit Profile", subtitle = "Update your personal details", onBack = onBack) {
        item {
            SoCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = fullName, onValueChange = { fullName = it }, label = { Text("Full Name") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = email, onValueChange = {}, enabled = false, label = { Text("Email Address") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = phone, onValueChange = {}, enabled = false, label = { Text("Mobile Number") }, modifier = Modifier.fillMaxWidth())
                    TextButton(onClick = onChangeMobile) { Text("Change Mobile Number →") }
                    if (statusMsg != null) Text(statusMsg!!, color = extra.freshGreen, fontWeight = FontWeight.Bold)
                }
            }
        }
        item {
            SoPrimaryButton(text = "Save Changes", onClick = {
                scope.launch {
                    ApiClient.updateProfile(fullName = fullName.trim()).onSuccess {
                        statusMsg = "Profile saved."
                    }.onFailure { statusMsg = it.message ?: "Update failed." }
                }
            })
        }
    }
}

/** Page 50 — Change Mobile Number */
@Composable
fun ChangeMobileNumberScreen(onBack: () -> Unit, onUpdated: () -> Unit) {
    val scope = rememberCoroutineScope()
    val extra = LocalExtraColors.current
    var newPhone by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf<String?>(null) }

    SoScreen(title = "Change Mobile Number", subtitle = "Verify and update your login phone", onBack = onBack) {
        item {
            SoCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = newPhone, onValueChange = { newPhone = it }, label = { Text("New Mobile Number (with country code)") }, modifier = Modifier.fillMaxWidth())
                    if (msg != null) Text(msg!!, color = extra.freshGreen)
                }
            }
        }
        item {
            SoPrimaryButton(text = "Update Mobile Number", onClick = {
                if (newPhone.trim().length < 7) {
                    msg = "Enter a valid mobile number."
                    return@SoPrimaryButton
                }
                scope.launch {
                    ApiClient.updateProfile(phone = newPhone.trim()).onSuccess { onUpdated() }
                        .onFailure { msg = it.message ?: "Unable to update phone." }
                }
            })
        }
    }
}

/** Page 51 — My Addresses - Edit / Delete */
@Composable
fun ManageAddressesScreen(onBack: () -> Unit, onAddNew: () -> Unit) {
    val addresses by MobileFeatureRepository.addresses.collectAsState()
    val scope = rememberCoroutineScope()
    val extra = LocalExtraColors.current
    LaunchedEffect(Unit) { MobileFeatureRepository.refreshAddresses() }

    SoScreen(title = "Manage Addresses", subtitle = "${addresses.size} saved locations", onBack = onBack) {
        if (addresses.isEmpty()) {
            item { SoEmptyState(Icons.Default.Home, "No saved addresses", "Add your first service location.", "+ Add Address", onAddNew) }
        } else {
            items(addresses, key = { it.id }) { addr ->
                SoCard(highlighted = addr.isDefault) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(addr.label, fontWeight = FontWeight.Black)
                        if (addr.isDefault) SoStatusPill("Default", extra.freshGreen)
                    }
                    Text("${addr.addressLine1}, ${addr.city}, ${addr.stateProvince} ${addr.postalCode}", style = MaterialTheme.typography.bodySmall, color = extra.textSecondary)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!addr.isDefault) {
                            OutlinedButton(onClick = { scope.launch { MobileFeatureRepository.setDefaultAddress(addr.id) } }, modifier = Modifier.weight(1f)) {
                                Text("Set Default")
                            }
                        }
                        OutlinedButton(onClick = { scope.launch { MobileFeatureRepository.deleteAddress(addr.id) } }, modifier = Modifier.weight(1f)) {
                            Text("Delete", color = extra.errorRed)
                        }
                    }
                }
            }
        }
        item { SoPrimaryButton(text = "+ Add New Address", onClick = onAddNew) }
    }
}

/** Page 54 — Share App - Refer & Earn */
@Composable
fun ReferAndEarnScreen(onBack: () -> Unit, onViewEarnings: () -> Unit) {
    val code by MobileFeatureRepository.referralCode.collectAsState()
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val extra = LocalExtraColors.current
    LaunchedEffect(Unit) { MobileFeatureRepository.refreshReferrals() }

    SoScreen(title = "Refer & Earn", subtitle = "Invite friends to ServicePro OS", onBack = onBack) {
        item {
            SoHeroCard(
                eyebrow = "YOUR REFERRAL CODE",
                title = code.ifBlank { "Generate on Sign In" },
                body = "Share your code with friends. Reward eligibility applies per active program terms.",
                icon = Icons.Default.CardGiftcard
            )
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = { if (code.isNotBlank()) clipboard.setText(AnnotatedString(code)) },
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.weight(1f).height(48.dp)
                ) { Text("Copy Code") }
                Box(Modifier.weight(1f)) {
                    SoPrimaryButton(text = "Share Invite", onClick = {
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, "Join ServicePro OS using my referral code $code")
                        }
                        context.startActivity(Intent.createChooser(intent, "Invite Friends"))
                    })
                }
            }
        }
        item {
            SoListRow(Icons.Default.Payments, "Referral Earnings", "Track credited & pending rewards", accent = extra.freshGreen, onClick = onViewEarnings)
        }
    }
}

/** Page 55 — Referral Earnings Screen */
@Composable
fun ReferralEarningsScreen(onBack: () -> Unit, onInviteMore: () -> Unit) {
    val records by MobileFeatureRepository.referrals.collectAsState()
    val extra = LocalExtraColors.current
    LaunchedEffect(Unit) { MobileFeatureRepository.refreshReferrals() }

    val credited = records.filter { it.status == "CREDITED" }.sumOf { it.rewardCents }
    val pending = records.filter { it.status != "CREDITED" }.sumOf { it.rewardCents }

    SoScreen(title = "My Referral Earnings", subtitle = "${records.size} referrals", onBack = onBack) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                SoStatTile("Credited", ApiClient.formatCurrency(credited / 100.0), extra.freshGreen, Modifier.weight(1f), Icons.Default.CheckCircle)
                SoStatTile("Pending", ApiClient.formatCurrency(pending / 100.0), extra.alertOrange, Modifier.weight(1f), Icons.Default.Schedule)
            }
        }
        if (records.isEmpty()) {
            item { SoEmptyState(Icons.Default.GroupAdd, "No referrals yet", "Invite friends to start tracking referral rewards.", "Invite Friends", onInviteMore) }
        } else {
            items(records, key = { it.id }) { r ->
                SoListRow(
                    icon = Icons.Default.Person,
                    title = r.referredName,
                    subtitle = r.status,
                    accent = if (r.status == "CREDITED") extra.freshGreen else extra.alertOrange,
                    trailing = { Text(ApiClient.formatCurrency(r.rewardCents / 100.0), fontWeight = FontWeight.Black) }
                )
            }
        }
    }
}

/** Page 56 — Offers & Coupons List */
@Composable
fun OffersCouponsListScreen(onBack: () -> Unit, onSelectOffer: (PromoOffer) -> Unit) {
    val offers by MobileFeatureRepository.offers.collectAsState()
    val extra = LocalExtraColors.current
    LaunchedEffect(Unit) { MobileFeatureRepository.refreshOffers() }

    SoScreen(title = "Offers & Coupons", subtitle = "${offers.size} active promotions", onBack = onBack) {
        if (offers.isEmpty()) {
            item { SoEmptyState(Icons.Default.LocalOffer, "No offers available", "Promotions configured by the provider will appear here.") }
        } else {
            items(offers, key = { it.id }) { offer ->
                SoCard(onClick = { onSelectOffer(offer) }) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        SoStatusPill(offer.code, extra.alertOrange)
                        Text("View Terms →", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(offer.title, fontWeight = FontWeight.Black)
                    Text(offer.subtitle, style = MaterialTheme.typography.bodySmall, color = extra.textSecondary)
                }
            }
        }
    }
}

/** Page 57 — Offer Detail Screen */
@Composable
fun OfferDetailScreen(onBack: () -> Unit, onApplyToBooking: () -> Unit) {
    val offer by MobileFeatureRepository.selectedOffer.collectAsState()
    val clipboard = LocalClipboardManager.current
    val extra = LocalExtraColors.current

    SoScreen(title = "Offer Details", subtitle = offer?.code ?: "Promotion", onBack = onBack) {
        if (offer == null) {
            item { SoEmptyState(Icons.Default.LocalOffer, "No offer selected", "Select an offer from the Offers list.") }
        } else {
            val o = offer!!
            item {
                SoCard {
                    SoStatusPill("COUPON: ${o.code}", extra.alertOrange)
                    Spacer(Modifier.height(8.dp))
                    Text(o.title, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black))
                    Text(o.subtitle, style = MaterialTheme.typography.bodySmall, color = extra.textSecondary)
                    Spacer(Modifier.height(10.dp))
                    Text("Minimum order: ${ApiClient.formatCurrency(o.minOrderCents / 100.0)}", fontWeight = FontWeight.Bold)
                    if (o.terms.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        o.terms.forEach { t -> Text("• $t", style = MaterialTheme.typography.bodySmall, color = extra.textSecondary) }
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = { clipboard.setText(AnnotatedString(o.code)) }, shape = RoundedCornerShape(50), modifier = Modifier.weight(1f).height(48.dp)) {
                        Text("Copy Code")
                    }
                    Box(Modifier.weight(1f)) {
                        SoPrimaryButton(text = "Apply Offer", onClick = onApplyToBooking)
                    }
                }
            }
        }
    }
}
