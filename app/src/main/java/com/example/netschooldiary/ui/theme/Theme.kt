package com.example.netschooldiary.ui.theme

import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import io.github.suqi8.coui.kmp.theme.COUITheme
import io.github.suqi8.coui.kmp.theme.ColorSchemeMode
import io.github.suqi8.coui.kmp.theme.ThemeController
import io.github.suqi8.coui.kmp.theme.ThemePaletteStyle

private fun isNeutralLightForDark(color: Color): Boolean {
    val maxC = maxOf(color.red, color.green, color.blue)
    val minC = minOf(color.red, color.green, color.blue)
    val chroma = maxC - minC
    return color.luminance() > 0.70f || (chroma < 0.12f && color.luminance() > 0.45f)
}

@Composable
fun resolveAccentColor(
    themeMode: AppThemeMode,
    accentMode: AppAccentMode,
): Pair<Color, Color> {
    val isDark = themeMode != AppThemeMode.Light
    val context = LocalContext.current
    val accent = when (accentMode) {
        AppAccentMode.MaterialYou -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val dyn = if (isDark) dynamicDarkColorScheme(context).primary else dynamicLightColorScheme(context).primary
                if (isDark && isNeutralLightForDark(dyn)) Color(0xFF2F73F6) else dyn
            } else {
                if (isDark) AppAccentMode.Blue.darkColor!! else AppAccentMode.Blue.lightColor!!
            }
        }
        AppAccentMode.Monochrome -> if (isDark) DarkPalette.ink else LightPalette.ink
        else -> (if (isDark) accentMode.darkColor else accentMode.lightColor) ?: Color(0xFF2F73F6)
    }
    val onAccent = if (accent.luminance() > 0.48f) Color(0xFF101115) else Color.White
    return accent to onAccent
}

@Composable
fun NetSchoolTheme(
    themeMode: AppThemeMode = AppThemeMode.Dark,
    accentMode: AppAccentMode = AppAccentMode.Blue,
    content: @Composable () -> Unit,
) {
    val isDark = themeMode != AppThemeMode.Light
    val (resolvedAccent, resolvedOnAccent) = resolveAccentColor(themeMode, accentMode)

    val controller = remember(themeMode, accentMode, resolvedAccent) {
        when (accentMode) {
            AppAccentMode.MaterialYou -> ThemeController(
                colorSchemeMode = if (isDark) ColorSchemeMode.MonetDark else ColorSchemeMode.MonetLight,
                paletteStyle = ThemePaletteStyle.TonalSpot,
            )
            AppAccentMode.Monochrome -> ThemeController(
                colorSchemeMode = if (isDark) ColorSchemeMode.MonetDark else ColorSchemeMode.MonetLight,
                keyColor = if (isDark) Color(0xFF8E9099) else Color(0xFF525660),
                paletteStyle = ThemePaletteStyle.Monochrome,
            )
            else -> ThemeController(
                colorSchemeMode = if (isDark) ColorSchemeMode.MonetDark else ColorSchemeMode.MonetLight,
                keyColor = resolvedAccent,
                paletteStyle = ThemePaletteStyle.TonalSpot,
            )
        }
    }

    val rawCouiColors = controller.currentColors()

    val effectiveAccent = when (accentMode) {
        AppAccentMode.MaterialYou -> {
            val couiPrimary = rawCouiColors.primary
            if (isDark && isNeutralLightForDark(couiPrimary)) resolvedAccent else couiPrimary
        }
        AppAccentMode.Monochrome -> if (isDark) Color(0xFF8E9099) else Color(0xFF525660)
        else -> resolvedAccent
    }
    val effectiveOnAccent = if (effectiveAccent.luminance() > 0.48f) Color(0xFF101115) else Color.White

    val base = when (themeMode) {
        AppThemeMode.Light -> LightPalette.copy(
            background = rawCouiColors.backgroundWithCard,
            card = rawCouiColors.card,
            item = rawCouiColors.container4,
            pill = rawCouiColors.container8,
            divider = rawCouiColors.divider,
            bottomBarTint = rawCouiColors.bottomBar,
            bottomBarTopTint = rawCouiColors.surface,
            bottomBarBottomTint = rawCouiColors.bottomBar,
            bottomBarBorder = Color.Black.copy(alpha = 0.08f),
        )
        AppThemeMode.Dark -> {
            val safeCard = if (rawCouiColors.card.luminance() < 0.25f) rawCouiColors.card else Color(0xFF1B1C22)
            val safeItem = if (rawCouiColors.container8.luminance() < 0.30f) rawCouiColors.container8 else Color(0xFF24252D)
            val safePill = if (rawCouiColors.container12.luminance() < 0.35f) rawCouiColors.container12 else Color(0xFF2D2E38)
            val safeBar = if (rawCouiColors.bar.luminance() < 0.22f) rawCouiColors.bar else Color(0xFF1D1E23)
            DarkPalette.copy(
                background = if (rawCouiColors.background.luminance() < 0.20f) rawCouiColors.background else Color(0xFF101114),
                card = safeCard,
                item = safeItem,
                pill = safePill,
                divider = if (rawCouiColors.divider.luminance() < 0.30f) rawCouiColors.divider else Color(0xFF272832),
                bottomBarTint = safeBar,
                bottomBarTopTint = if (rawCouiColors.surface.luminance() < 0.25f) rawCouiColors.surface else Color(0xFF24252B),
                bottomBarBottomTint = Color(0xFF141519),
                bottomBarBorder = Color.White.copy(alpha = 0.14f),
            )
        }
        AppThemeMode.PureBlack -> PureBlackPalette.copy(
            item = Color(0xFF18191E),
            pill = Color(0xFF202128),
            divider = Color(0xFF22232B),
            bottomBarBorder = Color.White.copy(alpha = 0.16f),
        )
    }

    val couiColors = when (themeMode) {
        AppThemeMode.PureBlack -> rawCouiColors.copy(
            primary = effectiveAccent,
            onPrimary = effectiveOnAccent,
            labelTheme = effectiveAccent,
            containerTheme = effectiveAccent.copy(alpha = 0.22f),
            background = Color.Black,
            backgroundTop = Color.Black,
            backgroundWithCard = Color.Black,
            backgroundElevated = Color(0xFF0A0A0E),
            backgroundElevatedWithCard = Color(0xFF0A0A0E),
            surface = Color(0xFF121317),
            surfaceTop = Color(0xFF121317),
            surfaceWithCard = Color(0xFF121317),
            card = Color(0xFF111216),
            cardBackground = Color(0xFF111216),
            cardPressed = Color(0xFF1D1E26),
            container4 = Color(0xFF14151B),
            container8 = Color(0xFF18191E),
            container12 = Color(0xFF202128),
            bottomBar = base.bottomBarTint,
            bar = base.bottomBarTint,
            divider = Color(0xFF22232B),
        )
        AppThemeMode.Dark -> rawCouiColors.copy(
            primary = effectiveAccent,
            onPrimary = effectiveOnAccent,
            labelTheme = effectiveAccent,
            containerTheme = effectiveAccent.copy(alpha = 0.22f),
            background = base.background,
            card = base.card,
            cardBackground = base.card,
            container8 = base.item,
            container12 = base.pill,
            bottomBar = base.bottomBarTint,
            bar = base.bottomBarTint,
            divider = base.divider,
        )
        AppThemeMode.Light -> rawCouiColors.copy(
            primary = effectiveAccent,
            onPrimary = effectiveOnAccent,
            labelTheme = effectiveAccent,
            containerTheme = effectiveAccent.copy(alpha = 0.14f),
            bottomBar = base.bottomBarTint,
            bar = base.bottomBarTint,
        )
    }

    val palette = base.copy(
        accent = effectiveAccent,
        onAccent = effectiveOnAccent,
        accentSoft = effectiveAccent.copy(alpha = if (base.isDark) 0.22f else 0.14f),
        avatarBlue = effectiveAccent,
    )

    val m3Scheme = if (palette.isDark) {
        darkColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            secondary = palette.accent,
            onSecondary = palette.onAccent,
            background = palette.background,
            onBackground = palette.textPrimary,
            surface = palette.card,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.item,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.divider,
        )
    } else {
        lightColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            secondary = palette.accent,
            onSecondary = palette.onAccent,
            background = palette.background,
            onBackground = palette.textPrimary,
            surface = palette.card,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.item,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.divider,
        )
    }

    COUITheme(colors = couiColors) {
        CompositionLocalProvider(LocalAppColors provides palette) {
            MaterialTheme(
                colorScheme = m3Scheme,
                typography = buildAppTypography(),
                content = content,
            )
        }
    }
}
