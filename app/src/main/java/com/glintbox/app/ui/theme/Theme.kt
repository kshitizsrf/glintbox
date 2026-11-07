package com.glintbox.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.glintbox.app.data.model.AccentPalette
import com.glintbox.app.data.model.AppSettings
import com.glintbox.app.data.model.ThemeMode

/** The few colours Material's scheme doesn't cover. */
@Immutable
data class GlintColors(
    val isDark: Boolean,
    /** "Saved" confirmation. */
    val success: Color,
    val onSuccess: Color,
)

val LocalGlint = staticCompositionLocalOf {
    GlintColors(isDark = false, success = Color(0xFF1B7F4B), onSuccess = Color.White)
}

private val GlintShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

private fun onColorFor(c: Color): Color = if (c.luminance() > 0.4f) Color(0xFF111316) else Color.White

private fun lightScheme(p: PaletteSpec): ColorScheme {
    val accent = p.light
    return lightColorScheme(
        primary = accent,
        onPrimary = onColorFor(accent),
        primaryContainer = lerp(Color.White, accent, 0.12f),
        onPrimaryContainer = lerp(accent, Color.Black, 0.45f),
        secondary = Color(0xFF4A4F57),
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFE9EBEF),
        onSecondaryContainer = Color(0xFF1B1E23),
        tertiary = accent,
        onTertiary = onColorFor(accent),
        background = Color(0xFFF5F6F8),
        onBackground = Color(0xFF16181C),
        surface = Color(0xFFF5F6F8),
        onSurface = Color(0xFF16181C),
        surfaceVariant = Color(0xFFE9EBEF),
        onSurfaceVariant = Color(0xFF5B616B),
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = Color.White,
        surfaceContainer = Color(0xFFEEF0F3),
        surfaceContainerHigh = Color(0xFFE8EAEE),
        surfaceContainerHighest = Color(0xFFE1E4E9),
        outline = Color(0xFFC3C8D0),
        outlineVariant = Color(0xFFE2E5EA),
        error = Color(0xFFC62828),
        onError = Color.White,
        inverseSurface = Color(0xFF26292E),
        inverseOnSurface = Color(0xFFF1F2F4),
        inversePrimary = p.dark,
        scrim = Color.Black,
    )
}

private fun darkScheme(p: PaletteSpec, amoled: Boolean): ColorScheme {
    val accent = p.dark
    val bg = if (amoled) Color.Black else Color(0xFF111214)
    val card = if (amoled) Color(0xFF0E0F11) else Color(0xFF1B1D20)
    return darkColorScheme(
        primary = accent,
        onPrimary = onColorFor(accent),
        primaryContainer = lerp(card, accent, 0.22f),
        onPrimaryContainer = lerp(accent, Color.White, 0.6f),
        secondary = Color(0xFFB9BEC7),
        onSecondary = Color(0xFF1B1E23),
        secondaryContainer = Color(0xFF2A2D32),
        onSecondaryContainer = Color(0xFFE3E5E9),
        tertiary = accent,
        onTertiary = onColorFor(accent),
        background = bg,
        onBackground = Color(0xFFE8EAED),
        surface = bg,
        onSurface = Color(0xFFE8EAED),
        surfaceVariant = Color(0xFF2A2D32),
        onSurfaceVariant = Color(0xFFA3A9B3),
        surfaceContainerLowest = bg,
        surfaceContainerLow = card,
        surfaceContainer = if (amoled) Color(0xFF141518) else Color(0xFF222428),
        surfaceContainerHigh = if (amoled) Color(0xFF1B1C1F) else Color(0xFF2A2C31),
        surfaceContainerHighest = if (amoled) Color(0xFF232428) else Color(0xFF33363B),
        outline = Color(0xFF50555E),
        outlineVariant = if (amoled) Color(0xFF1F2124) else Color(0xFF2C2F34),
        error = Color(0xFFFF8A80),
        onError = Color(0xFF3B0A0A),
        inverseSurface = Color(0xFFE8EAED),
        inverseOnSurface = Color(0xFF1B1D20),
        inversePrimary = p.light,
        scrim = Color.Black,
    )
}

@Composable
fun isAppInDarkTheme(settings: AppSettings?): Boolean = when (settings?.themeMode ?: ThemeMode.SYSTEM) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

@Composable
fun GlintboxTheme(settings: AppSettings?, content: @Composable () -> Unit) {
    val dark = isAppInDarkTheme(settings)
    val palette = (settings?.palette ?: AccentPalette.AURORA).spec()
    val amoled = settings?.amoled == true
    val dynamic = settings?.dynamicColor == true && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val context = LocalContext.current

    val scheme = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && dynamic && dark -> dynamicDarkColorScheme(context).let {
            if (amoled) it.copy(background = Color.Black, surface = Color.Black, surfaceContainerLow = Color(0xFF0E0F11)) else it
        }
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && dynamic -> dynamicLightColorScheme(context)
        dark -> darkScheme(palette, amoled)
        else -> lightScheme(palette)
    }

    val glint = GlintColors(
        isDark = dark,
        success = if (dark) Color(0xFF5FD49A) else Color(0xFF1B7F4B),
        onSuccess = if (dark) Color(0xFF07210F) else Color.White,
    )

    CompositionLocalProvider(LocalGlint provides glint) {
        MaterialTheme(
            colorScheme = scheme,
            typography = GlintTypography,
            shapes = GlintShapes,
        ) {
            // No Surface/Scaffold at the root, so set the default text/icon color explicitly.
            CompositionLocalProvider(LocalContentColor provides scheme.onBackground, content = content)
        }
    }
}
