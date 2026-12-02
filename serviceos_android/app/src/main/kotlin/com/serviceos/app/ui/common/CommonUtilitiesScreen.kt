package com.serviceos.app.ui.common

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.serviceos.app.BuildConfig
import com.serviceos.app.core.theme.LocalExtraColors
import com.serviceos.app.data.network.ApiClient
import com.serviceos.app.ui.components.*
import kotlinx.coroutines.launch

/** Page 5 — System Utilities (Grouped Settings, Permissions, Legal, Logout Confirmation) */
@Composable
fun CommonUtilitiesScreen(
    initialTab: Int = 0,
    onBack: () -> Unit = {},
    onThemeToggle: () -> Unit = {},
    onOpenRoute: (String) -> Unit = {},
    onLogout: () -> Unit = {}
) {
    val coroutineScope = rememberCoroutineScope()
    val extra = LocalExtraColors.current
    var isHealthy by remember { mutableStateOf<Boolean?>(null) }
    var serverVersion by remember { mutableStateOf("1.0.0") }
    var networkMessage by remember { mutableStateOf("Checking connection...") }
    var showLogoutDialog by remember { mutableStateOf(false) }

    fun checkHealthNow() {
        coroutineScope.launch {
            ApiClient.fetchHealth().onSuccess { json ->
                val data = json.optJSONObject("data") ?: json
                isHealthy = data.optString("status") == "pass"
                serverVersion = data.optString("version", "1.0.0")
                networkMessage = "API Online (v$serverVersion) • DB: ${data.optString("database", "healthy")}"
            }.onFailure {
                isHealthy = false
                networkMessage = it.message ?: "Unable to reach ${BuildConfig.API_BASE_URL}"
            }
        }
    }

    LaunchedEffect(Unit) { checkHealthNow() }

    if (showLogoutDialog) {
        AlertDialog(
            onDismissRequest = { showLogoutDialog = false },
            title = { Text("Sign Out?", fontWeight = FontWeight.ExtraBold) },
            text = { Text("You will need to sign in again to access bookings, dispatch, or wallet history.") },
            confirmButton = {
                Button(
                    onClick = { showLogoutDialog = false; onLogout() },
                    colors = ButtonDefaults.buttonColors(containerColor = extra.errorRed)
                ) { Text("Sign Out") }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutDialog = false }) { Text("Cancel") }
            }
        )
    }

    SoScreen(title = "System Utilities", subtitle = "Preferences, security, legal & app tools", onBack = onBack) {
        item { SoSectionHeader("Account & Appearance") }
        item {
            SoListRow(
                icon = Icons.Default.DarkMode,
                title = "Day / Night Vision Theme",
                subtitle = "Toggle between Navy Emerald Light & OLED Dark mode",
                onClick = onThemeToggle,
                trailing = { SoStatusPill("SWITCH", MaterialTheme.colorScheme.primary) }
            )
        }
        if (com.serviceos.app.BuildConfig.DEBUG) {
            item {
                SoListRow(
                    icon = Icons.Default.Apps,
                    title = "All 112 Screens Directory",
                    subtitle = "Browse & jump to any Customer, Technician or Info screen",
                    accent = extra.alertOrange,
                    onClick = { onOpenRoute("screen_directory") }
                )
            }
        }
        item { SoSectionHeader("Connectivity & Permissions") }
        item {
            SoCard {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(
                        if (isHealthy == true) Icons.Default.CloudDone else Icons.Default.WifiOff,
                        null,
                        tint = if (isHealthy == true) extra.freshGreen else extra.errorRed
                    )
                    Column(Modifier.weight(1f)) {
                        Text("Backend API & Database", fontWeight = FontWeight.Bold)
                        Text(networkMessage, style = MaterialTheme.typography.labelSmall, color = extra.textSecondary)
                    }
                    TextButton(onClick = { checkHealthNow() }) { Text("Retry") }
                }
            }
        }
        item { SoSectionHeader("Help & Legal") }
        item {
            SoListRow(Icons.Default.HelpOutline, "FAQ & Help Centre", "Common customer & technician questions", onClick = { onOpenRoute("info_faq") })
        }
        item {
            SoListRow(Icons.Default.Gavel, "Terms & Conditions", "Platform service terms", onClick = { onOpenRoute("info_terms") })
        }
        item {
            SoListRow(Icons.Default.PrivacyTip, "Privacy Policy", "How personal data is handled", onClick = { onOpenRoute("info_privacy") })
        }
        item {
            SoListRow(Icons.Default.ContactSupport, "Contact Us", "Reach ServicePro OS team", onClick = { onOpenRoute("info_contact") })
        }
        item {
            SoListRow(Icons.Default.Info, "App Version", "v${BuildConfig.VERSION_NAME} (API v$serverVersion)", accent = extra.textSecondary)
        }
        item {
            Spacer(Modifier.height(6.dp))
            OutlinedButton(
                onClick = { showLogoutDialog = true },
                shape = androidx.compose.foundation.shape.RoundedCornerShape(50),
                border = androidx.compose.foundation.BorderStroke(1.5.dp, extra.errorRed),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Icon(Icons.Default.Logout, null, tint = extra.errorRed)
                Spacer(Modifier.width(8.dp))
                Text("Sign Out", color = extra.errorRed, fontWeight = FontWeight.ExtraBold)
            }
        }
    }
}
