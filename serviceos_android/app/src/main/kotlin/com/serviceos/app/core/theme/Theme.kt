package com.serviceos.app.core.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color

data class ServiceOSExtraColors(
    val border: Color,
    val rating: Color,
    val verified: Color,
    val warning: Color,
    val headerNavy: Color,
    val headerNavyLight: Color,
    val freshGreen: Color,
    val softMint: Color,
    val alertOrange: Color,
    val softOrange: Color,
    val errorRed: Color,
    val softError: Color,
    val textSecondary: Color,
    val heroGradientStart: Color,
    val heroGradientEnd: Color
)

val LocalExtraColors = compositionLocalOf {
    ServiceOSExtraColors(
        border = DayBorder,
        rating = RatingAmber,
        verified = VerifiedEmerald,
        warning = WarningOrange,
        headerNavy = DeepNavyTeal,
        headerNavyLight = DeepNavyTealLight,
        freshGreen = FreshGreen,
        softMint = SoftMint,
        alertOrange = VibrantOrange,
        softOrange = SoftOrange,
        errorRed = ErrorRed,
        softError = SoftErrorBg,
        textSecondary = DayTextSecondary,
        heroGradientStart = DeepNavyTeal,
        heroGradientEnd = DeepNavyTealLight
    )
}

@Composable
fun ServiceOSTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val animSpec = tween<Color>(durationMillis = 260)
    val primary by animateColorAsState(if (darkTheme) NightPrimary else DayPrimary, animSpec, label = "primary")
    val secondary by animateColorAsState(if (darkTheme) NightAccent else DayAccent, animSpec, label = "secondary")
    val background by animateColorAsState(if (darkTheme) NightCanvas else DayCanvas, animSpec, label = "background")
    val surface by animateColorAsState(if (darkTheme) NightSurface else DaySurface, animSpec, label = "surface")
    val onBackground by animateColorAsState(if (darkTheme) NightTextPrimary else DayTextPrimary, animSpec, label = "onBackground")
    val outline by animateColorAsState(if (darkTheme) NightBorder else DayBorder, animSpec, label = "outline")

    val colorScheme = if (darkTheme) {
        darkColorScheme(
            primary = primary,
            secondary = secondary,
            background = background,
            surface = surface,
            onPrimary = Color.White,
            onSecondary = Color.White,
            onBackground = onBackground,
            onSurface = onBackground,
            outline = outline,
            error = Color(0xFFF87171)
        )
    } else {
        lightColorScheme(
            primary = primary,
            secondary = secondary,
            background = background,
            surface = surface,
            onPrimary = Color.White,
            onSecondary = Color.White,
            onBackground = onBackground,
            onSurface = onBackground,
            outline = outline,
            error = ErrorRed
        )
    }

    val extraColors = ServiceOSExtraColors(
        border = outline,
        rating = RatingAmber,
        verified = VerifiedEmerald,
        warning = WarningOrange,
        headerNavy = if (darkTheme) NightHeader else DeepNavyTeal,
        headerNavyLight = if (darkTheme) Color(0xFF0C2D3D) else DeepNavyTealLight,
        freshGreen = FreshGreen,
        softMint = if (darkTheme) Color(0xFF0A2E23) else SoftMint,
        alertOrange = if (darkTheme) NightAccent else VibrantOrange,
        softOrange = if (darkTheme) Color(0xFF2B180B) else SoftOrange,
        errorRed = if (darkTheme) Color(0xFFF87171) else ErrorRed,
        softError = if (darkTheme) Color(0xFF2B1215) else SoftErrorBg,
        textSecondary = if (darkTheme) NightTextSecondary else DayTextSecondary,
        heroGradientStart = if (darkTheme) NightHeader else DeepNavyTeal,
        heroGradientEnd = if (darkTheme) Color(0xFF0C2D3D) else DeepNavyTealLight
    )

    CompositionLocalProvider(LocalExtraColors provides extraColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}
