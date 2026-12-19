package com.kuo.wearbrowser

import android.content.Context
import androidx.annotation.ColorRes
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.ColorScheme
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.MotionScheme
import androidx.wear.compose.material3.Shapes
import androidx.wear.compose.material3.Typography
import androidx.wear.compose.material3.dynamicColorScheme

private val BrandColorScheme = ColorScheme(
    primary = Color(0xFFA8C7FA),
    primaryDim = Color(0xFF8AB4F8),
    primaryContainer = Color(0xFF0842A0),
    onPrimary = Color(0xFF062E6F),
    onPrimaryContainer = Color(0xFFD3E3FD),
    secondary = Color(0xFFC4EED0),
    secondaryDim = Color(0xFFA8DAB5),
    secondaryContainer = Color(0xFF0F5223),
    onSecondary = Color(0xFF073B16),
    onSecondaryContainer = Color(0xFFC4EED0),
    tertiary = Color(0xFFFDD663),
    tertiaryDim = Color(0xFFF9AB00),
    tertiaryContainer = Color(0xFF594300),
    onTertiary = Color(0xFF3D2E00),
    onTertiaryContainer = Color(0xFFFFE58F),
    surfaceContainerLow = Color(0xFF111827),
    surfaceContainer = Color(0xFF1B2436),
    surfaceContainerHigh = Color(0xFF273349),
    onSurface = Color(0xFFF2F5FF),
    onSurfaceVariant = Color(0xFFC3CADB),
    outline = Color(0xFF8E99B3),
    outlineVariant = Color(0xFF46536D),
    background = Color(0xFF05070D),
    onBackground = Color(0xFFF2F5FF),
    error = Color(0xFFF2B8B5),
    errorDim = Color(0xFFE46962),
    errorContainer = Color(0xFF8C1D18),
    onError = Color(0xFF601410),
    onErrorContainer = Color(0xFFF9DEDC),
)

// Material 3 Expressive: oversized corner radii echo the round display and
// make cards/buttons read as soft pills rather than phone-style rectangles.
private val BrowserShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(16.dp),
    medium = RoundedCornerShape(24.dp),
    large = RoundedCornerShape(32.dp),
    extraLarge = RoundedCornerShape(40.dp),
)

/**
 * System dynamic colour scheme, read directly from the platform colour
 * resources (the same role mapping Wear Compose's dynamicColorScheme
 * uses).
 *
 * Why not dynamicColorScheme(context) alone: it returns null unless
 * Settings.Global "dynamic theming" is 1, which is off by default on
 * Wear OS — so the app silently fell back to the brand scheme and
 * never actually followed the watch face. The system_* colour
 * resources themselves always carry the current watch-face palette on
 * Wear OS 6 (API 36, our minSdk), so reading them directly honours
 * the user's in-app dynamic-colour toggle. Returns null only if the
 * resources are genuinely unavailable.
 */
fun systemDynamicColorScheme(context: Context): ColorScheme? = runCatching {
    fun color(@ColorRes id: Int) = Color(context.getColor(id))
    ColorScheme(
        primary = color(android.R.color.system_primary_fixed),
        primaryDim = color(android.R.color.system_primary_fixed_dim),
        primaryContainer = color(android.R.color.system_primary_container_dark),
        onPrimary = color(android.R.color.system_on_primary_fixed),
        onPrimaryContainer = color(android.R.color.system_on_primary_container_dark),
        secondary = color(android.R.color.system_secondary_fixed),
        secondaryDim = color(android.R.color.system_secondary_fixed_dim),
        secondaryContainer = color(android.R.color.system_secondary_container_dark),
        onSecondary = color(android.R.color.system_on_secondary_fixed),
        onSecondaryContainer = color(android.R.color.system_on_secondary_container_dark),
        tertiary = color(android.R.color.system_tertiary_fixed),
        tertiaryDim = color(android.R.color.system_tertiary_fixed_dim),
        tertiaryContainer = color(android.R.color.system_tertiary_container_dark),
        onTertiary = color(android.R.color.system_on_tertiary_fixed),
        onTertiaryContainer = color(android.R.color.system_on_tertiary_container_dark),
        surfaceContainerLow = color(android.R.color.system_surface_container_low_dark),
        surfaceContainer = color(android.R.color.system_surface_container_dark),
        surfaceContainerHigh = color(android.R.color.system_surface_container_high_dark),
        onSurface = color(android.R.color.system_on_surface_dark),
        onSurfaceVariant = color(android.R.color.system_on_surface_variant_dark),
        outline = color(android.R.color.system_outline_dark),
        outlineVariant = color(android.R.color.system_outline_variant_dark),
        background = color(android.R.color.system_background_dark),
        onBackground = color(android.R.color.system_on_background_dark),
        error = color(android.R.color.system_error_dark),
        errorDim = color(android.R.color.system_error_container_dark),
        errorContainer = color(android.R.color.system_error_container_dark),
        onError = color(android.R.color.system_on_error_dark),
        onErrorContainer = color(android.R.color.system_on_error_container_dark),
    )
}.getOrNull() ?: dynamicColorScheme(context)

/** True when the platform dynamic palette can actually be read. */
fun isSystemDynamicColorAvailable(context: Context): Boolean =
    systemDynamicColorScheme(context) != null

/**
 * Dynamic color (Material You from the watch face) is the default;
 * [dynamicColorEnabled] off, or a device without the system palette,
 * falls back to the brand scheme. [refreshKey] changes when the app
 * returns to the foreground so a watch-face color change made while
 * the app was in the background is picked up without a restart.
 */
@Composable
fun WearBrowserTheme(
    dynamicColorEnabled: Boolean = true,
    refreshKey: Long = 0L,
    reduceMotion: Boolean = false,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val dynamicScheme = remember(refreshKey, dynamicColorEnabled) {
        if (dynamicColorEnabled) systemDynamicColorScheme(context) else null
    }
    val colorScheme = if (shouldUseDynamicColor(dynamicColorEnabled, dynamicScheme != null)) {
        dynamicScheme!!
    } else {
        BrandColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography(),
        shapes = BrowserShapes,
        // Expressive motion: springier, slightly overshooting spatial specs
        // for presses, dialogs and list transformations (Wear M3 1.7+).
        // Power saving: calmer standard motion instead of expressive springs.
        motionScheme = if (reduceMotion) MotionScheme.standard() else MotionScheme.expressive(),
        content = content,
    )
}
