package com.serviceos.app.ui.customer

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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.serviceos.app.core.theme.LocalExtraColors
import com.serviceos.app.data.model.Booking
import com.serviceos.app.data.model.DirectoryTechnician
import com.serviceos.app.data.network.ApiClient
import com.serviceos.app.data.repository.BookingRepository
import com.serviceos.app.data.repository.MobileFeatureRepository
import com.serviceos.app.data.repository.ServiceRepository
import com.serviceos.app.ui.components.*
import kotlinx.coroutines.launch

/** Page 27 — Top Rated Technicians */
@Composable
fun TopRatedTechniciansScreen(
    onBack: () -> Unit,
    onOpenProfile: (DirectoryTechnician) -> Unit,
    onOpenFilter: () -> Unit,
    onBookNow: () -> Unit
) {
    val techs by MobileFeatureRepository.technicians.collectAsState()
    val extra = LocalExtraColors.current
    LaunchedEffect(Unit) { MobileFeatureRepository.refreshTechnicians(minRating = 4.5) }

    SoScreen(
        title = "Top Rated Technicians",
        subtitle = "Verified professionals sorted by customer ratings",
        onBack = onBack,
        actions = {
            IconButton(onClick = onOpenFilter) {
                Icon(Icons.Default.Tune, contentDescription = "Filter", tint = Color.White)
            }
        }
    ) {
        if (techs.isEmpty()) {
            item {
                SoEmptyState(
                    Icons.Default.Engineering,
                    "No technicians listed yet",
                    "Verified professionals for your organization will appear here once active."
                )
            }
        } else {
            items(techs, key = { it.id }) { tech ->
                DirectoryTechCard(tech = tech, onProfile = { onOpenProfile(tech) }, onBook = onBookNow)
            }
        }
    }
}

/** Page 28 — Emergency Booking */
@Composable
fun EmergencyBookingScreen(
    onBack: () -> Unit,
    onContinueToSummary: () -> Unit,
    onSelectAddress: () -> Unit
) {
    val services by ServiceRepository.featuredServicesFlow.collectAsState()
    val addresses by MobileFeatureRepository.addresses.collectAsState()
    val extra = LocalExtraColors.current
    var selectedServiceIdx by remember { mutableStateOf(0) }
    var issueNotes by remember { mutableStateOf("") }

    LaunchedEffect(Unit) { MobileFeatureRepository.refreshAddresses() }

    SoScreen(title = "Emergency Service", subtitle = "Priority same-day dispatch request", onBack = onBack) {
        item {
            Surface(
                color = extra.softOrange,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.WarningAmber, null, tint = extra.alertOrange)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "Urgent dispatch prioritizes nearest online professionals. Final pricing & any priority fee are shown before payment.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
        item { SoSectionHeader("Select Urgent Service") }
        if (services.isEmpty()) {
            item { SoEmptyState(Icons.Default.Build, "No services loaded", "Catalogue loads from your active tenant.") }
        } else {
            items(services.take(5).indices.toList()) { idx ->
                val svc = services[idx]
                SoCard(highlighted = selectedServiceIdx == idx, onClick = {
                    selectedServiceIdx = idx
                    ServiceRepository.selectService(svc)
                }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(svc.title, fontWeight = FontWeight.ExtraBold)
                            Text(ApiClient.formatCurrency(svc.basePrice), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                        }
                        RadioButton(selected = selectedServiceIdx == idx, onClick = {
                            selectedServiceIdx = idx
                            ServiceRepository.selectService(svc)
                        })
                    }
                }
            }
        }
        item { SoSectionHeader("Service Location") }
        item {
            val defAddr = addresses.firstOrNull { it.isDefault } ?: addresses.firstOrNull()
            SoListRow(
                icon = Icons.Default.LocationOn,
                title = defAddr?.label ?: "Select Service Address",
                subtitle = defAddr?.let { "${it.addressLine1}, ${it.city}" } ?: "Tap to choose or add a service address",
                accent = extra.alertOrange,
                onClick = onSelectAddress
            )
        }
        item {
            SoCard {
                Text("Describe the Urgent Issue", fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = issueNotes,
                    onValueChange = { issueNotes = it },
                    placeholder = { Text("E.g. water leak under kitchen sink, breaker tripping...") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
        item {
            SoOrangeButton(text = "Review & Continue Urgent Booking  →", onClick = onContinueToSummary)
        }
    }
}

/** Page 29 — Service History / Re-book */
@Composable
fun ServiceHistoryRebookScreen(
    onBack: () -> Unit,
    onRebook: (Booking) -> Unit,
    onScheduleLater: () -> Unit,
    onRepeatBooking: () -> Unit
) {
    val bookings by BookingRepository.bookingsFlow.collectAsState()
    val completed = bookings.filter { it.status.name == "COMPLETED" }
    val extra = LocalExtraColors.current

    SoScreen(title = "Service History & Re-book", subtitle = "Quickly repeat a past service", onBack = onBack) {
        if (completed.isEmpty()) {
            item {
                SoEmptyState(
                    Icons.Default.History,
                    "No completed services yet",
                    "Completed bookings will appear here for one-tap rebooking."
                )
            }
        } else {
            items(completed, key = { it.id }) { b ->
                SoCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(b.serviceTitle, fontWeight = FontWeight.ExtraBold)
                            Text("${b.reference} • ${b.technicianName}", style = MaterialTheme.typography.labelSmall, color = extra.textSecondary)
                            Text(b.customerAddress, style = MaterialTheme.typography.labelSmall, color = extra.textSecondary)
                        }
                        Text(ApiClient.formatCurrency(b.totalAmount), fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.primary)
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onScheduleLater, modifier = Modifier.weight(1f)) { Text("Schedule") }
                        OutlinedButton(onClick = onRepeatBooking, modifier = Modifier.weight(1f)) { Text("Repeat") }
                        Button(onClick = { onRebook(b) }, modifier = Modifier.weight(1f)) { Text("Rebook") }
                    }
                }
            }
        }
    }
}

/** Page 58 — Search Filter & Sort */
@Composable
fun SearchFilterSortScreen(
    onBack: () -> Unit,
    onApply: (minRating: Double) -> Unit
) {
    val extra = LocalExtraColors.current
    var sortBy by remember { mutableStateOf("Recommended") }
    var minRating by remember { mutableStateOf(4.0) }
    var maxDistanceKm by remember { mutableStateOf(10) }
    var verifiedOnly by remember { mutableStateOf(true) }

    SoScreen(
        title = "Filter & Sort",
        subtitle = "Refine services and professionals",
        onBack = onBack,
        actions = {
            TextButton(onClick = { sortBy = "Recommended"; minRating = 0.0; maxDistanceKm = 20; verifiedOnly = false }) {
                Text("Reset", color = Color.White)
            }
        }
    ) {
        item {
            SoCard {
                Text("Sort By", fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Recommended", "Highest Rated", "Nearest").forEach { opt ->
                        SoChip(opt, sortBy == opt) { sortBy = opt }
                    }
                }
            }
        }
        item {
            SoCard {
                Text("Minimum Rating", fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(3.0, 3.5, 4.0, 4.5).forEach { r ->
                        SoChip("${r}★+", minRating == r) { minRating = r }
                    }
                }
            }
        }
        item {
            SoCard {
                Text("Distance Radius", fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(5, 10, 20, 50).forEach { d ->
                        SoChip("Within $d km", maxDistanceKm == d) { maxDistanceKm = d }
                    }
                }
            }
        }
        item {
            SoToggleRow("Verified Professionals Only", "Show only identity-verified pros", verifiedOnly) { verifiedOnly = it }
        }
        item {
            SoPrimaryButton(text = "Apply Filters  →", onClick = { onApply(minRating) })
        }
    }
}

/** Page 59 — Technician List - Near You */
@Composable
fun TechniciansNearYouScreen(
    onBack: () -> Unit,
    onOpenFilter: () -> Unit,
    onOpenProfile: (DirectoryTechnician) -> Unit,
    onBookNow: () -> Unit
) {
    val techs by MobileFeatureRepository.technicians.collectAsState()
    val extra = LocalExtraColors.current
    var searchQuery by remember { mutableStateOf("") }
    var mapMode by remember { mutableStateOf(false) }

    LaunchedEffect(searchQuery) { MobileFeatureRepository.refreshTechnicians(search = searchQuery) }

    SoScreen(
        title = "Technicians Near You",
        subtitle = "${techs.size} professionals available",
        onBack = onBack,
        actions = {
            IconButton(onClick = onOpenFilter) { Icon(Icons.Default.Tune, null, tint = Color.White) }
        }
    ) {
        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search technician or speciality...") },
                leadingIcon = { Icon(Icons.Default.Search, null) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SoChip("List View", !mapMode) { mapMode = false }
                SoChip("Map Overview", mapMode) { mapMode = true }
            }
        }
        if (mapMode) {
            item {
                SoCard {
                    Box(
                        modifier = Modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(14.dp)).background(extra.softMint),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Default.Map, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(40.dp))
                            Spacer(Modifier.height(6.dp))
                            Text("${techs.count { it.dutyStatus == "ONLINE" }} pros currently online nearby", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
        if (techs.isEmpty()) {
            item {
                SoEmptyState(Icons.Default.PersonSearch, "No matching technicians", "Try clearing filters or refreshing.")
            }
        } else {
            items(techs, key = { it.id }) { tech ->
                DirectoryTechCard(tech = tech, onProfile = { onOpenProfile(tech) }, onBook = onBookNow)
            }
        }
    }
}

/** Page 60 — Technician Profile - Full View */
@Composable
fun TechnicianProfileFullScreen(
    onBack: () -> Unit,
    onBookNow: () -> Unit
) {
    val tech by MobileFeatureRepository.selectedTech.collectAsState()
    val favs by MobileFeatureRepository.favTechnicians.collectAsState()
    val scope = rememberCoroutineScope()
    val extra = LocalExtraColors.current

    SoScreen(title = "Technician Profile", subtitle = tech?.tradeCategory ?: "Specialist", onBack = onBack) {
        if (tech == null) {
            item {
                SoEmptyState(Icons.Default.Person, "No technician selected", "Choose a technician from the directory to view full details.")
            }
        } else {
            val t = tech!!
            val isFav = favs.any { it.id == t.id }
            item {
                SoCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier.size(64.dp).clip(CircleShape).background(extra.softMint),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(t.fullName.take(2).uppercase(), fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.primary)
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(t.fullName, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black))
                            Text(t.tradeCategory, color = extra.textSecondary, style = MaterialTheme.typography.bodySmall)
                            Spacer(Modifier.height(4.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                SoStatusPill("★ ${t.avgRating}", extra.rating)
                                if (t.isVerified) SoStatusPill("Verified Pro", extra.freshGreen)
                            }
                        }
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    SoStatTile("Jobs Done", "${t.jobsCompleted}", MaterialTheme.colorScheme.primary, Modifier.weight(1f), Icons.Default.WorkHistory)
                    SoStatTile("Experience", "${t.experienceYears} yrs", extra.alertOrange, Modifier.weight(1f), Icons.Default.Verified)
                    SoStatTile("Rate", ApiClient.formatCurrency(t.hourlyRateCents / 100.0), extra.freshGreen, Modifier.weight(1f), Icons.Default.Payments)
                }
            }
            if (t.bio.isNotBlank()) {
                item {
                    SoCard {
                        Text("About", fontWeight = FontWeight.ExtraBold)
                        Spacer(Modifier.height(4.dp))
                        Text(t.bio, style = MaterialTheme.typography.bodySmall, color = extra.textSecondary)
                    }
                }
            }
            if (t.skills.isNotEmpty()) {
                item {
                    SoCard {
                        Text("Skills & Expertise", fontWeight = FontWeight.ExtraBold)
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            t.skills.take(3).forEach { s -> SoStatusPill(s, MaterialTheme.colorScheme.primary) }
                        }
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = { scope.launch { MobileFeatureRepository.toggleFavouriteTech(t.id, isFav) } },
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.weight(1f).height(50.dp)
                    ) {
                        Icon(if (isFav) Icons.Default.Favorite else Icons.Default.FavoriteBorder, null, tint = extra.errorRed)
                        Spacer(Modifier.width(6.dp))
                        Text(if (isFav) "Saved" else "Favourite")
                    }
                    Box(Modifier.weight(1f)) {
                        SoPrimaryButton(text = "Book Now  →", onClick = onBookNow)
                    }
                }
            }
        }
    }
}

@Composable
private fun DirectoryTechCard(
    tech: DirectoryTechnician,
    onProfile: () -> Unit,
    onBook: () -> Unit
) {
    val extra = LocalExtraColors.current
    SoCard(onClick = onProfile) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier.size(50.dp).clip(CircleShape).background(extra.softMint),
                contentAlignment = Alignment.Center
            ) {
                Text(tech.fullName.take(2).uppercase(), fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.primary)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(tech.fullName, fontWeight = FontWeight.ExtraBold)
                Text("${tech.tradeCategory} • ★ ${tech.avgRating} (${tech.jobsCompleted} jobs)", style = MaterialTheme.typography.labelSmall, color = extra.textSecondary)
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (tech.isVerified) SoStatusPill("Verified", extra.freshGreen)
                    SoStatusPill(tech.dutyStatus, if (tech.dutyStatus == "ONLINE") extra.freshGreen else extra.textSecondary)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onProfile, shape = RoundedCornerShape(50), modifier = Modifier.weight(1f)) {
                Text("View Profile")
            }
            Button(onClick = onBook, shape = RoundedCornerShape(50), modifier = Modifier.weight(1f)) {
                Text("Book Now")
            }
        }
    }
}
