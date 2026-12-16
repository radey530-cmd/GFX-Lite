package com.example.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.max

enum class AppLanguage(val code: String, val layoutDirection: LayoutDirection) {
    ARABIC("ar", LayoutDirection.Rtl),
    ENGLISH("en", LayoutDirection.Ltr)
}

val LocalAppLanguage = staticCompositionLocalOf { AppLanguage.ARABIC }

private val GfxDarkColorScheme = darkColorScheme(
    primary = GfxColors.AccentSky,
    onPrimary = GfxColors.OnAccentDark,
    primaryContainer = GfxColors.SurfaceSecondary,
    onPrimaryContainer = GfxColors.AccentSky,
    secondary = GfxColors.SurfaceSecondary,
    onSecondary = GfxColors.TextPrimary,
    tertiary = GfxColors.PremiumGold,
    onTertiary = GfxColors.OnAccentDark,
    background = GfxColors.BgPrimary,
    onBackground = GfxColors.TextPrimary,
    surface = GfxColors.SurfacePrimary,
    onSurface = GfxColors.TextPrimary,
    surfaceVariant = GfxColors.SurfaceSecondary,
    onSurfaceVariant = GfxColors.TextSecondary,
    outline = GfxColors.BorderSubtle,
    outlineVariant = GfxColors.SwitchOffTrack,
    error = GfxColors.StatusFailed,
    onError = GfxColors.OnAccentDark
)

@Composable
fun GfxLiteTheme(
    language: AppLanguage = AppLanguage.ARABIC,
    content: @Composable () -> Unit
) {
    val localizedResources = rememberLocalizedResources(language)
    CompositionLocalProvider(
        LocalLayoutDirection provides language.layoutDirection,
        LocalAppLanguage provides language,
        LocalGfxResources provides localizedResources
    ) {
        MaterialTheme(
            colorScheme = GfxDarkColorScheme,
            typography = GfxTypography,
            shapes = GfxShapes,
            content = content
        )
    }
}

@Composable
fun GfxBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    Box(modifier = modifier.fillMaxSize()) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRect(color = GfxColors.BgPrimary)
            val radius = max(size.width, size.height) * 0.65f
            // Top-right soft radial blue glow (~12% alpha)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(GfxColors.RadialGlowBlue, Color.Transparent),
                    center = Offset(size.width * 0.92f, size.height * 0.08f),
                    radius = radius
                ),
                radius = radius,
                center = Offset(size.width * 0.92f, size.height * 0.08f)
            )
            // Bottom-left soft radial blue glow (~12% alpha)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(GfxColors.RadialGlowBlue, Color.Transparent),
                    center = Offset(size.width * 0.08f, size.height * 0.92f),
                    radius = radius
                ),
                radius = radius,
                center = Offset(size.width * 0.08f, size.height * 0.92f)
            )
        }
        content()
    }
}
