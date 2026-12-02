package com.local.carchivexp.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.local.carchivexp.data.settings.AccentPalette
import com.local.carchivexp.data.settings.AppSettings
import com.local.carchivexp.data.settings.ThemeMode

/** Cores semânticas fixas (funcionam em claro e escuro). */
object StatusColors {
    val Ok = Color(0xFF2EAD5B)
    val Warn = Color(0xFFE09A00)
}

private fun mix(a: Color, b: Color, t: Float) = lerp(a, b, t)

private fun darkScheme(seed: Color, amoled: Boolean): ColorScheme {
    val base = if (amoled) Color(0xFF000000) else Color(0xFF121317)
    val tint = if (amoled) 0.025f else 0.04f
    fun surface(lift: Float) = mix(mix(base, Color.White, lift), seed, tint)
    val primary = mix(seed, Color.White, 0.25f)
    return darkColorScheme(
        primary = primary,
        onPrimary = mix(seed, Color.Black, 0.75f),
        primaryContainer = mix(seed, base, 0.62f),
        onPrimaryContainer = mix(seed, Color.White, 0.78f),
        secondary = mix(primary, Color(0xFFB0B4BE), 0.5f),
        onSecondary = Color(0xFF1A1C20),
        secondaryContainer = mix(seed, base, 0.78f),
        onSecondaryContainer = mix(seed, Color.White, 0.82f),
        tertiary = mix(primary, Color(0xFFE8B4F8), 0.35f),
        background = base,
        onBackground = Color(0xFFE4E5EA),
        surface = base,
        onSurface = Color(0xFFE4E5EA),
        surfaceVariant = surface(0.08f),
        onSurfaceVariant = Color(0xFFA5A9B4),
        surfaceContainerLowest = base,
        surfaceContainerLow = surface(0.03f),
        surfaceContainer = surface(0.05f),
        surfaceContainerHigh = surface(0.08f),
        surfaceContainerHighest = surface(0.11f),
        surfaceBright = surface(0.14f),
        surfaceDim = base,
        inverseSurface = Color(0xFFE4E5EA),
        inverseOnSurface = Color(0xFF1A1C20),
        outline = Color(0xFF5C606B),
        outlineVariant = surface(0.13f),
        error = Color(0xFFFF8A80),
        onError = Color(0xFF4A0905),
        errorContainer = Color(0xFF5C1A15),
        onErrorContainer = Color(0xFFFFDAD5),
        scrim = Color.Black,
    )
}

private fun lightScheme(seed: Color): ColorScheme {
    val base = mix(Color(0xFFFAFAFC), seed, 0.02f)
    fun surface(drop: Float) = mix(mix(base, Color(0xFF1A1C20), drop), seed, 0.03f)
    val primary = mix(seed, Color.Black, 0.18f)
    return lightColorScheme(
        primary = primary,
        onPrimary = Color.White,
        primaryContainer = mix(seed, Color.White, 0.8f),
        onPrimaryContainer = mix(seed, Color.Black, 0.6f),
        secondary = mix(primary, Color(0xFF5B5F6A), 0.5f),
        onSecondary = Color.White,
        secondaryContainer = mix(seed, Color.White, 0.88f),
        onSecondaryContainer = mix(seed, Color.Black, 0.65f),
        background = base,
        onBackground = Color(0xFF1A1C20),
        surface = base,
        onSurface = Color(0xFF1A1C20),
        surfaceVariant = surface(0.06f),
        onSurfaceVariant = Color(0xFF575B66),
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = surface(0.02f),
        surfaceContainer = surface(0.04f),
        surfaceContainerHigh = surface(0.06f),
        surfaceContainerHighest = surface(0.09f),
        outline = Color(0xFF8A8E99),
        outlineVariant = surface(0.12f),
        error = Color(0xFFC62828),
    )
}

@Composable
fun isDarkTheme(settings: AppSettings): Boolean = when (settings.themeMode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK, ThemeMode.AMOLED -> true
}

@Composable
fun AppTheme(settings: AppSettings, content: @Composable () -> Unit) {
    val dark = isDarkTheme(settings)
    val amoled = settings.themeMode == ThemeMode.AMOLED
    val context = LocalContext.current
    val scheme = remember(dark, amoled, settings.palette) {
        if (settings.palette == AccentPalette.DYNAMIC && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val dyn = if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            if (amoled) dyn.copy(
                background = Color.Black, surface = Color.Black,
                surfaceContainerLowest = Color.Black, surfaceDim = Color.Black,
            ) else dyn
        } else {
            val seed = Color(settings.palette.seed)
            if (dark) darkScheme(seed, amoled) else lightScheme(seed)
        }
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }

    MaterialTheme(colorScheme = scheme, content = content)
}
