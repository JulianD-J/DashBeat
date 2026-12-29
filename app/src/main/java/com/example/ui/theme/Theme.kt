package com.example.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape
import com.example.media.AdaptivePaletteColors

@Immutable
data class CockpitThemeTokens(
    val primaryAccent: Color,
    val secondaryAccent: Color,
    val glowAmbient: Color,
    val deepBackdrop: Color,
    val glassSurface: Color,
    val glassSurfaceElevated: Color,
    val glassBorder: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val nightDimmerActive: Boolean,
    val drivingModeActive: Boolean = false
)

val LocalCockpitTokens = staticCompositionLocalOf {
    CockpitThemeTokens(
        primaryAccent = ElectricCoral,
        secondaryAccent = MintTelemetry,
        glowAmbient = ElectricCoral.copy(alpha = 0.40f),
        deepBackdrop = MidnightObsidian,
        glassSurface = CockpitSlate.copy(alpha = 0.72f),
        glassSurfaceElevated = CockpitSlate.copy(alpha = 0.88f),
        glassBorder = Color.White.copy(alpha = 0.16f),
        textPrimary = Color(0xFFF8FAFC),
        textSecondary = Color(0xFFB6C2D6),
        nightDimmerActive = false,
        drivingModeActive = false
    )
}

private val DashBeatShapes = Shapes(
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

fun resolveCockpitTargetTokens(
    adaptiveColors: AdaptivePaletteColors,
    nightDimmerEnabled: Boolean,
    drivingModeEnabled: Boolean
): CockpitThemeTokens {
    if (drivingModeEnabled) {
        val primary = if (nightDimmerEnabled) Color(0xFFFFCA28) else Color(0xFFFFD60A)
        val secondary = if (nightDimmerEnabled) Color(0xFF38BDF8) else Color(0xFF00E5FF)
        return CockpitThemeTokens(
            primaryAccent = primary,
            secondaryAccent = secondary,
            glowAmbient = primary.copy(alpha = if (nightDimmerEnabled) 0.10f else 0.16f),
            deepBackdrop = Color(0xFF000000),
            glassSurface = Color(0xFF090D14).copy(alpha = 0.96f),
            glassSurfaceElevated = Color(0xFF101622).copy(alpha = 0.99f),
            glassBorder = Color.White.copy(alpha = if (nightDimmerEnabled) 0.56f else 0.72f),
            textPrimary = Color(0xFFFFFFFF),
            textSecondary = Color(0xFFE2E8F0),
            nightDimmerActive = nightDimmerEnabled,
            drivingModeActive = true
        )
    }

    val targetPrimary = if (nightDimmerEnabled) {
        adaptiveColors.primaryAccent.copy(alpha = 0.82f)
    } else {
        adaptiveColors.primaryAccent
    }
    val targetSecondary = if (nightDimmerEnabled) {
        adaptiveColors.secondaryAccent.copy(alpha = 0.78f)
    } else {
        adaptiveColors.secondaryAccent
    }
    val targetBackdrop = if (nightDimmerEnabled) {
        Color(0xFF04060A)
    } else {
        adaptiveColors.deepBackdrop
    }
    val targetGlow = if (nightDimmerEnabled) {
        adaptiveColors.primaryAccent.copy(alpha = 0.22f)
    } else {
        adaptiveColors.glowAmbient
    }
    val targetGlass = if (nightDimmerEnabled) {
        Color(0xFF0A0E16).copy(alpha = 0.86f)
    } else {
        adaptiveColors.cardTint.copy(alpha = 0.68f)
    }
    val targetGlassElevated = if (nightDimmerEnabled) {
        Color(0xFF101624).copy(alpha = 0.94f)
    } else {
        adaptiveColors.cardTint.copy(alpha = 0.86f)
    }
    val textPrimary = if (nightDimmerEnabled) Color(0xFFD6DEEB) else Color(0xFFF8FAFC)
    val textSecondary = if (nightDimmerEnabled) Color(0xFF8896AE) else Color(0xFFBAC7DC)
    val glassBorder = if (nightDimmerEnabled) {
        targetPrimary.copy(alpha = 0.16f)
    } else {
        Color.White.copy(alpha = 0.18f)
    }
    return CockpitThemeTokens(
        primaryAccent = targetPrimary,
        secondaryAccent = targetSecondary,
        glowAmbient = targetGlow,
        deepBackdrop = targetBackdrop,
        glassSurface = targetGlass,
        glassSurfaceElevated = targetGlassElevated,
        glassBorder = glassBorder,
        textPrimary = textPrimary,
        textSecondary = textSecondary,
        nightDimmerActive = nightDimmerEnabled,
        drivingModeActive = false
    )
}

@Composable
fun DashBeatTheme(
    adaptiveColors: AdaptivePaletteColors,
    nightDimmerEnabled: Boolean,
    drivingModeEnabled: Boolean = false,
    content: @Composable () -> Unit
) {
    val animSpec = tween<Color>(durationMillis = if (drivingModeEnabled) 320 else 750)
    val target = resolveCockpitTargetTokens(
        adaptiveColors = adaptiveColors,
        nightDimmerEnabled = nightDimmerEnabled,
        drivingModeEnabled = drivingModeEnabled
    )

    val primary by animateColorAsState(target.primaryAccent, animSpec, label = "primaryAccent")
    val secondary by animateColorAsState(target.secondaryAccent, animSpec, label = "secondaryAccent")
    val glow by animateColorAsState(target.glowAmbient, animSpec, label = "glowAmbient")
    val backdrop by animateColorAsState(target.deepBackdrop, animSpec, label = "deepBackdrop")
    val glass by animateColorAsState(target.glassSurface, animSpec, label = "glassSurface")
    val glassElevated by animateColorAsState(target.glassSurfaceElevated, animSpec, label = "glassElevated")
    val border by animateColorAsState(target.glassBorder, animSpec, label = "glassBorder")

    val tokens = CockpitThemeTokens(
        primaryAccent = primary,
        secondaryAccent = secondary,
        glowAmbient = glow,
        deepBackdrop = backdrop,
        glassSurface = glass,
        glassSurfaceElevated = glassElevated,
        glassBorder = border,
        textPrimary = target.textPrimary,
        textSecondary = target.textSecondary,
        nightDimmerActive = nightDimmerEnabled,
        drivingModeActive = drivingModeEnabled
    )

    val m3Scheme = darkColorScheme(
        primary = primary,
        onPrimary = Color(0xFF000000),
        primaryContainer = glassElevated,
        onPrimaryContainer = target.textPrimary,
        secondary = secondary,
        onSecondary = Color(0xFF000000),
        secondaryContainer = glass,
        onSecondaryContainer = target.textPrimary,
        tertiary = AmberCluster,
        background = backdrop,
        onBackground = target.textPrimary,
        surface = glass,
        onSurface = target.textPrimary,
        surfaceVariant = glassElevated,
        onSurfaceVariant = target.textSecondary,
        outline = border
    )

    CompositionLocalProvider(LocalCockpitTokens provides tokens) {
        MaterialTheme(
            colorScheme = m3Scheme,
            typography = DashBeatTypography,
            shapes = DashBeatShapes,
            content = content
        )
    }
}
