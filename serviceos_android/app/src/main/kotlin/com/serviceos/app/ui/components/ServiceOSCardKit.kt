package com.serviceos.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.serviceos.app.core.theme.*

/** Navy Emerald Service Pro primary CTA gradient. */
val SoBrandGradient = Brush.linearGradient(listOf(EmeraldGreen, Color(0xFF0A936B), FreshGreen))
val SoNavyGradient = Brush.linearGradient(listOf(DeepNavyTeal, DeepNavyTealLight))
val SoOrangeGradient = Brush.linearGradient(listOf(VibrantOrange, Color(0xFFEA580C)))

/** Standard screen scaffold with Deep Navy Teal curved top header + solid canvas. */
@Composable
fun SoScreen(
    title: String,
    onBack: () -> Unit,
    subtitle: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    headerExtra: (@Composable ColumnScope.() -> Unit)? = null,
    content: LazyListScope.() -> Unit
) {
    val extra = LocalExtraColors.current
    Scaffold(
        topBar = {
            NavyEmeraldHeader(
                title = title,
                subtitle = subtitle,
                onBack = onBack,
                actions = actions,
                headerExtra = headerExtra
            )
        },
        bottomBar = bottomBar,
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content
        )
    }
}

/** Deep Navy Teal (#082C3B) top bar matching all 19 reference sheets. */
@Composable
fun NavyEmeraldHeader(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    headerExtra: (@Composable ColumnScope.() -> Unit)? = null
) {
    val extra = LocalExtraColors.current
    Surface(
        color = extra.headerNavy,
        shape = RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp),
        shadowElevation = 4.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(extra.headerNavy, extra.headerNavyLight)))
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onBack != null) {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = Color.White
                        )
                    }
                } else {
                    Spacer(Modifier.width(8.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 18.sp
                        ),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.78f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, content = actions)
            }
            if (headerExtra != null) {
                Spacer(Modifier.height(10.dp))
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
                    content = headerExtra
                )
            }
        }
    }
}

/**
 * Dark, clear translucent glassmorphism panel — STRICTLY permitted ONLY on
 * Page 2 Authentication screens/states (Sign In, Create Account, OTP Verify,
 * Forgot/Reset Password). Never milky white, never used on non-auth screens.
 */
@Composable
fun AuthDarkGlassCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        color = DeepNavyTeal.copy(alpha = 0.74f),
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.20f)),
        shadowElevation = 12.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content
        )
    }
}

/** Solid white (Day) / Deep Navy (Night) rounded-2xl card. */
@Composable
fun SoCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    highlighted: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val extra = LocalExtraColors.current
    val shape = RoundedCornerShape(20.dp)
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = shape,
        shadowElevation = 2.dp,
        border = BorderStroke(
            if (highlighted) 1.5.dp else 1.dp,
            if (highlighted) MaterialTheme.colorScheme.primary else extra.border
        ),
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
    ) {
        Column(modifier = Modifier.padding(16.dp), content = content)
    }
}

/** Deep Navy Teal gradient hero CTA card with Emerald/Orange accents. */
@Composable
fun SoHeroCard(
    eyebrow: String,
    title: String,
    body: String,
    icon: ImageVector? = null,
    ctaLabel: String? = null,
    onCta: (() -> Unit)? = null
) {
    val extra = LocalExtraColors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(8.dp, RoundedCornerShape(24.dp), ambientColor = extra.headerNavy)
            .clip(RoundedCornerShape(24.dp))
            .background(Brush.linearGradient(listOf(extra.headerNavy, extra.headerNavyLight, EmeraldGreen)))
            .padding(20.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (icon != null) {
                    Box(
                        modifier = Modifier.size(30.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) { Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp)) }
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    eyebrow.uppercase(),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp),
                    color = extra.freshGreen
                )
            }
            Text(title, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black), color = Color.White)
            Text(body, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.88f))
            if (ctaLabel != null && onCta != null) {
                Spacer(Modifier.height(6.dp))
                Button(
                    onClick = onCta,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = extra.alertOrange, contentColor = Color.White)
                ) { Text("$ctaLabel  →", fontWeight = FontWeight.ExtraBold) }
            }
        }
    }
}

/** Compact KPI tile used in 2- or 3-column stat rows. */
@Composable
fun SoStatTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null
) {
    val extra = LocalExtraColors.current
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, extra.border),
        shadowElevation = 1.dp,
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            if (icon != null) {
                Box(
                    modifier = Modifier.size(30.dp).clip(RoundedCornerShape(10.dp)).background(accent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) { Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(17.dp)) }
                Spacer(Modifier.height(8.dp))
            }
            Text(
                label.uppercase(),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 10.sp),
                color = extra.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(value, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black), color = accent)
        }
    }
}

/** Icon + title + subtitle list row inside a card, with optional trailing slot. */
@Composable
fun SoListRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    accent: Color = MaterialTheme.colorScheme.primary,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    val extra = LocalExtraColors.current
    SoCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(accent.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) { Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp)) }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (subtitle != null) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = extra.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            if (trailing != null) trailing()
            else if (onClick != null) Icon(
                Icons.Default.ChevronRight,
                contentDescription = null,
                tint = extra.textSecondary
            )
        }
    }
}

/** Full-width Emerald primary CTA button. */
@Composable
fun SoPrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(50.dp)
            .clip(RoundedCornerShape(50))
            .background(if (enabled) SoBrandGradient else Brush.linearGradient(listOf(Color(0xFF94A3B8), Color(0xFF94A3B8))))
            .clickable(enabled = enabled) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = Color.White, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.ExtraBold))
    }
}

/** Urgent / Highlight Vibrant Orange CTA button. */
@Composable
fun SoOrangeButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(50.dp)
            .clip(RoundedCornerShape(50))
            .background(if (enabled) SoOrangeGradient else Brush.linearGradient(listOf(Color(0xFF94A3B8), Color(0xFF94A3B8))))
            .clickable(enabled = enabled) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = Color.White, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.ExtraBold))
    }
}

/** Deep Navy structural CTA button. */
@Composable
fun SoNavyButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(50.dp)
            .clip(RoundedCornerShape(50))
            .background(SoNavyGradient)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = Color.White, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.ExtraBold))
    }
}

/** Outlined secondary action button. */
@Composable
fun SoSecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
        modifier = modifier.fillMaxWidth().height(48.dp)
    ) { Text(text, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary) }
}

/** Selectable pill chip. */
@Composable
fun SoChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val extra = LocalExtraColors.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface)
            .border(1.dp, if (selected) MaterialTheme.colorScheme.primary else extra.border, RoundedCornerShape(50))
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface
        )
    }
}

/** Small tinted status pill with text + color. */
@Composable
fun SoStatusPill(text: String, color: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(text, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold), color = color)
    }
}

/** Section heading with optional trailing action text. */
@Composable
fun SoSectionHeader(text: String, actionLabel: String? = null, onAction: (() -> Unit)? = null) {
    val extra = LocalExtraColors.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text.uppercase(),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = 0.8.sp),
            color = extra.textSecondary
        )
        if (actionLabel != null && onAction != null) {
            Text(
                actionLabel,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clickable { onAction() }
            )
        }
    }
}

/** Friendly empty state card. */
@Composable
fun SoEmptyState(icon: ImageVector, title: String, body: String, ctaLabel: String? = null, onCta: (() -> Unit)? = null) {
    val extra = LocalExtraColors.current
    SoCard {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier.size(54.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(26.dp)) }
            Text(title, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.ExtraBold), textAlign = TextAlign.Center)
            Text(
                body,
                style = MaterialTheme.typography.bodySmall,
                color = extra.textSecondary,
                textAlign = TextAlign.Center
            )
            if (ctaLabel != null && onCta != null) {
                Spacer(Modifier.height(4.dp))
                Button(
                    onClick = onCta,
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                ) { Text(ctaLabel, fontWeight = FontWeight.Bold) }
            }
        }
    }
}

/** Title + subtitle + switch row inside a card. */
@Composable
fun SoToggleRow(title: String, subtitle: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val extra = LocalExtraColors.current
    SoCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold))
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = extra.textSecondary)
            }
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors = SwitchDefaults.colors(checkedTrackColor = MaterialTheme.colorScheme.primary)
            )
        }
    }
}

/** Horizontal progress card with label and percentage. */
@Composable
fun SoProgressCard(title: String, done: Int, total: Int, accent: Color = MaterialTheme.colorScheme.primary) {
    val fraction = if (total <= 0) 0f else (done.toFloat() / total).coerceIn(0f, 1f)
    SoCard {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold))
            Text(
                "$done / $total",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                color = accent
            )
        }
        Spacer(Modifier.height(10.dp))
        LinearProgressIndicator(
            progress = { fraction },
            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)),
            color = accent,
            trackColor = accent.copy(alpha = 0.15f)
        )
    }
}

/** Checkbox-style checklist row backed by caller state. */
@Composable
fun SoCheckRow(label: String, checked: Boolean, onToggle: () -> Unit) {
    val extra = LocalExtraColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (checked) extra.softMint else MaterialTheme.colorScheme.surface)
            .border(1.dp, if (checked) extra.freshGreen else extra.border, RoundedCornerShape(14.dp))
            .clickable { onToggle() }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = { onToggle() },
            colors = CheckboxDefaults.colors(checkedColor = MaterialTheme.colorScheme.primary)
        )
        Spacer(Modifier.width(4.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = if (checked) FontWeight.Bold else FontWeight.Medium))
    }
}

/** Horizontal step indicator (e.g. 1..6 for Booking Wizard or 1..4 for Job In Progress). */
@Composable
fun StepProgressHeader(totalSteps: Int, currentStep: Int, labels: List<String> = emptyList()) {
    val extra = LocalExtraColors.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            for (step in 1..totalSteps) {
                val active = step == currentStep
                val done = step < currentStep
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                active -> extra.alertOrange
                                done -> MaterialTheme.colorScheme.primary
                                else -> extra.border
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (done) {
                        Icon(Icons.Default.Check, null, tint = Color.White, modifier = Modifier.size(16.dp))
                    } else {
                        Text(
                            "$step",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Black),
                            color = if (active) Color.White else extra.textSecondary
                        )
                    }
                }
                if (step < totalSteps) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(2.dp)
                            .background(if (done) MaterialTheme.colorScheme.primary else extra.border)
                    )
                }
            }
        }
        if (labels.size == totalSteps) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                labels.forEachIndexed { idx, lbl ->
                    Text(
                        lbl,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = if (idx + 1 == currentStep) FontWeight.ExtraBold else FontWeight.Normal
                        ),
                        color = if (idx + 1 == currentStep) MaterialTheme.colorScheme.primary else extra.textSecondary
                    )
                }
            }
        }
    }
}

/** Vertical booking/job status timeline (matching P39). */
@Composable
fun VerticalStatusTimeline(steps: List<Pair<String, Int>>) {
    // Pair(title, state): 2 = done, 1 = active, 0 = pending
    val extra = LocalExtraColors.current
    Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
        steps.forEachIndexed { idx, (label, state) ->
            Row(verticalAlignment = Alignment.Top) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(
                                when (state) {
                                    2 -> extra.freshGreen
                                    1 -> extra.alertOrange
                                    else -> extra.border
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (state == 2) Icon(Icons.Default.Check, null, tint = Color.White, modifier = Modifier.size(13.dp))
                        else if (state == 1) Box(Modifier.size(8.dp).clip(CircleShape).background(Color.White))
                    }
                    if (idx < steps.lastIndex) {
                        Box(
                            modifier = Modifier
                                .width(2.dp)
                                .height(24.dp)
                                .background(if (state == 2) extra.freshGreen else extra.border)
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    label,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = if (state >= 1) FontWeight.Bold else FontWeight.Normal
                    ),
                    color = if (state == 0) extra.textSecondary else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(top = 1.dp)
                )
            }
        }
    }
}

/** Interactive 5-star selector. */
@Composable
fun InteractiveStarRating(rating: Int, onRatingSelected: (Int) -> Unit, starSize: Int = 32) {
    val extra = LocalExtraColors.current
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        for (i in 1..5) {
            Icon(
                imageVector = if (i <= rating) Icons.Default.Star else Icons.Default.StarBorder,
                contentDescription = "$i Stars",
                tint = if (i <= rating) extra.rating else extra.border,
                modifier = Modifier.size(starSize.dp).clickable { onRatingSelected(i) }
            )
        }
    }
}

/** Interactive touch signature capture pad (for P76 Complete Job - Signature). */
@Composable
fun SignatureCapturePad(
    title: String,
    strokes: MutableList<List<Offset>>,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extra = LocalExtraColors.current
    var currentPoints by remember { mutableStateOf<List<Offset>>(emptyList()) }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
            Text(
                "Clear",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = extra.alertOrange,
                modifier = Modifier.clickable {
                    currentPoints = emptyList()
                    onClear()
                }
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(110.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.background)
                .border(1.dp, extra.border, RoundedCornerShape(14.dp))
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { offset -> currentPoints = listOf(offset) },
                        onDrag = { change, _ ->
                            change.consume()
                            currentPoints = currentPoints + change.position
                        },
                        onDragEnd = {
                            if (currentPoints.isNotEmpty()) {
                                strokes.add(currentPoints)
                                currentPoints = emptyList()
                            }
                        }
                    )
                }
        ) {
            val strokeColor = MaterialTheme.colorScheme.onSurface
            Canvas(modifier = Modifier.fillMaxSize()) {
                val drawStroke = { pts: List<Offset> ->
                    if (pts.size > 1) {
                        val path = Path().apply {
                            moveTo(pts.first().x, pts.first().y)
                            pts.drop(1).forEach { lineTo(it.x, it.y) }
                        }
                        drawPath(path, color = strokeColor, style = Stroke(width = 4f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                    }
                }
                strokes.forEach { drawStroke(it) }
                drawStroke(currentPoints)
            }
            if (strokes.isEmpty() && currentPoints.isEmpty()) {
                Text(
                    "Sign here",
                    style = MaterialTheme.typography.labelSmall,
                    color = extra.textSecondary,
                    modifier = Modifier.align(Alignment.Center)
                )
            }
        }
    }
}

/** Simple bar chart for Weekly Report / Payout History / Performance. */
@Composable
fun MiniBarChart(values: List<Pair<String, Float>>, accent: Color = MaterialTheme.colorScheme.primary) {
    val maxVal = (values.maxOfOrNull { it.second } ?: 1f).coerceAtLeast(1f)
    val extra = LocalExtraColors.current
    Row(
        modifier = Modifier.fillMaxWidth().height(110.dp).padding(top = 8.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.Bottom
    ) {
        values.forEach { (label, v) ->
            val ratio = (v / maxVal).coerceIn(0.08f, 1f)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Bottom,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .width(18.dp)
                        .height((76 * ratio).dp)
                        .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                        .background(accent)
                )
                Spacer(Modifier.height(4.dp))
                Text(label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = extra.textSecondary)
            }
        }
    }
}

/** Standardized Customer bottom navigation bar (5 tabs with Emerald active state). */
@Composable
fun CustomerBottomNavBar(
    selectedTab: Int,
    onHome: () -> Unit,
    onServices: () -> Unit,
    onBookings: () -> Unit,
    onSupport: () -> Unit,
    onProfile: () -> Unit
) {
    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
        val items = listOf(
            Triple("Home", Icons.Default.Home, onHome),
            Triple("Services", Icons.Default.GridView, onServices),
            Triple("Bookings", Icons.Default.CalendarMonth, onBookings),
            Triple("Support", Icons.Default.HeadsetMic, onSupport),
            Triple("Profile", Icons.Default.Person, onProfile)
        )
        items.forEachIndexed { idx, (label, icon, action) ->
            NavigationBarItem(
                selected = selectedTab == idx,
                onClick = action,
                icon = { Icon(icon, contentDescription = label) },
                label = { Text(label, maxLines = 1) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.primary,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                    indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                )
            )
        }
    }
}

/** Standardized Technician bottom navigation bar (4 tabs with Emerald active state). */
@Composable
fun TechBottomNavBar(
    selectedTab: Int,
    onHome: () -> Unit,
    onJobs: () -> Unit,
    onEarnings: () -> Unit,
    onProfile: () -> Unit
) {
    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
        val items = listOf(
            Triple("Radar", Icons.Default.Radar, onHome),
            Triple("Jobs", Icons.Default.WorkOutline, onJobs),
            Triple("Earnings", Icons.Default.AccountBalanceWallet, onEarnings),
            Triple("Profile", Icons.Default.Person, onProfile)
        )
        items.forEachIndexed { idx, (label, icon, action) ->
            NavigationBarItem(
                selected = selectedTab == idx,
                onClick = action,
                icon = { Icon(icon, contentDescription = label) },
                label = { Text(label, maxLines = 1) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.primary,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                    indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                )
            )
        }
    }
}
