package com.serviceos.app.ui.common

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.serviceos.app.core.theme.LocalExtraColors
import com.serviceos.app.ui.components.NavyEmeraldHeader
import com.serviceos.app.ui.components.SoPrimaryButton

/** Page 3 — Role Gateway (Solid UI Surfaces) */
@Composable
fun RoleGatewayScreen(
    onSelectCustomer: () -> Unit = {},
    onSelectTechnician: () -> Unit = {}
) {
    val extra = LocalExtraColors.current
    var selectedRole by remember { mutableStateOf("CUSTOMER") }

    Scaffold(
        topBar = {
            NavyEmeraldHeader(
                title = "Choose Your Role",
                subtitle = "ServicePro OS • Customer & Technician Experiences"
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(20.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(
                    text = "Continue as:",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black)
                )

                RoleCard(
                    title = "Customer",
                    subtitle = "Book verified home services, track technicians live, manage addresses & invoices.",
                    badge = "HOMEOWNER EXPERIENCE",
                    icon = Icons.Default.Home,
                    accentColor = MaterialTheme.colorScheme.primary,
                    selected = selectedRole == "CUSTOMER",
                    onClick = { selectedRole = "CUSTOMER" }
                )

                RoleCard(
                    title = "Technician",
                    subtitle = "Accept nearby 60-second job dispatches, navigate to sites, upload proof & track earnings.",
                    badge = "SERVICE PROFESSIONAL",
                    icon = Icons.Default.Build,
                    accentColor = extra.alertOrange,
                    selected = selectedRole == "TECHNICIAN",
                    onClick = { selectedRole = "TECHNICIAN" }
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SoPrimaryButton(
                    text = "Continue as ${if (selectedRole == "CUSTOMER") "Customer" else "Technician"}  →",
                    onClick = {
                        if (selectedRole == "CUSTOMER") onSelectCustomer() else onSelectTechnician()
                    }
                )
                Text(
                    text = "Business administration & dispatch operations run via the Admin Web Control Portal.",
                    style = MaterialTheme.typography.labelSmall,
                    color = extra.textSecondary,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
            }
        }
    }
}

@Composable
private fun RoleCard(
    title: String,
    subtitle: String,
    badge: String,
    icon: ImageVector,
    accentColor: Color,
    selected: Boolean,
    onClick: () -> Unit
) {
    val extra = LocalExtraColors.current
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(20.dp),
        shadowElevation = if (selected) 4.dp else 1.dp,
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) accentColor else extra.border),
        modifier = Modifier.fillMaxWidth().clickable { onClick() }
    ) {
        Row(
            modifier = Modifier.padding(18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = accentColor.copy(alpha = 0.14f),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.size(54.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = accentColor, modifier = Modifier.size(28.dp))
                }
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    badge,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = 0.8.sp),
                    color = accentColor
                )
                Text(title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black))
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = extra.textSecondary)
            }
            RadioButton(
                selected = selected,
                onClick = onClick,
                colors = RadioButtonDefaults.colors(selectedColor = accentColor)
            )
        }
    }
}
