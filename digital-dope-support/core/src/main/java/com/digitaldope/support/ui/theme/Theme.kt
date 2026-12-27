package com.digitaldope.support.ui.theme

import com.digitaldope.support.ui.isTelevision
import com.digitaldope.support.ui.LocalIsTelevision
import androidx.compose.ui.unit.Density
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.remember
import androidx.compose.runtime.CompositionLocalProvider
import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Shapes
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

/** Refined brand palette - modern, high-contrast, readable. */
val BrandBackground = Color(0xFF0B0F17)
val BrandCard = Color(0xFF131B2B)
val BrandPrimary = Color(0xFF7C3AED)
val BrandPrimaryHover = Color(0xFF8B5CF6)
val BrandAccent = Color(0xFF06B6D4)
val BrandAccentHover = Color(0xFF22D3EE)
val BrandText = Color(0xFFF1F5F9)
val BrandTextSecondary = Color(0xFF94A3B8)
val BrandTextMuted = Color(0xFF64748B)
val BrandOnline = Color(0xFF22C55E)
val BrandError = Color(0xFFEF4444)
val BrandWarning = Color(0xFFF59E0B)
val BrandSuccess = Color(0xFF10B981)

/** Gradient helper for headers and accents. */
val GradientPrimary = listOf(BrandPrimary, BrandPrimaryHover)
val GradientAccent = listOf(BrandAccent, BrandAccentHover)

private val DarkColors = darkColorScheme(
    primary = BrandPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF2E1B6E),
    onPrimaryContainer = Color(0xFFE9D5FF),
    secondary = BrandAccent,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF114E5C),
    onSecondaryContainer = Color(0xFF99F6E4),
    tertiary = BrandOnline,
    onTertiary = Color(0xFF0B0F17),
    background = BrandBackground,
    onBackground = BrandText,
    surface = BrandBackground,
    onSurface = BrandText,
    surfaceVariant = BrandCard,
    onSurfaceVariant = BrandTextSecondary,
    surfaceContainerLowest = BrandBackground,
    surfaceContainerLow = Color(0xFF141C2B),
    surfaceContainer = BrandCard,
    surfaceContainerHigh = Color(0xFF1F2A3F),
    surfaceContainerHighest = Color(0xFF26324A),
    outline = Color(0xFF334155),
    outlineVariant = Color(0xFF1E293B),
    inverseSurface = Color(0xFFF1F5F9),
    inverseOnSurface = Color(0xFF0B0F17),
    inversePrimary = BrandPrimaryHover,
    error = BrandError,
    onError = Color.White,
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF6D28D9),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFF3E8FF),
    onPrimaryContainer = Color(0xFF4C1D95),
    secondary = Color(0xFF0891B2),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFCCFBF1),
    onSecondaryContainer = Color(0xFF0C4A6E),
    tertiary = Color(0xFF15803D),
    onTertiary = Color.White,
    background = Color(0xFFFAFBFC),
    onBackground = Color(0xFF0F172A),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFF1F5F9),
    onSurfaceVariant = Color(0xFF64748B),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF8FAFC),
    surfaceContainer = Color(0xFFF1F5F9),
    surfaceContainerHigh = Color(0xFFE2E8F0),
    surfaceContainerHighest = Color(0xFFCBD5E1),
    outline = Color(0xFF94A3B8),
    outlineVariant = Color(0xFFE2E8F0),
    inverseSurface = Color(0xFF0F172A),
    inverseOnSurface = Color(0xFFFFFFFF),
    inversePrimary = Color(0xFF8B5CF6),
    error = Color(0xFFDC2626),
    onError = Color.White,
)

private val DdaTypography = Typography(
    displayLarge = TextStyle(fontWeight = FontWeight.Bold, fontSize = 32.sp, lineHeight = 36.sp, fontFamily = FontFamily.Default),
    headlineMedium = TextStyle(fontWeight = FontWeight.Bold, fontSize = 24.sp, lineHeight = 32.sp),
    titleLarge = TextStyle(fontWeight = FontWeight.Bold, fontSize = 18.sp, lineHeight = 24.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp),
    titleSmall = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 18.sp),
    bodyLarge = TextStyle(fontSize = 15.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontSize = 13.sp, lineHeight = 18.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 18.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp),
    labelSmall = TextStyle(fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 14.sp),
)

private val DdaShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun DdaTheme(darkTheme: Boolean, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val tv = remember(context) { isTelevision(context) }
    val density = LocalDensity.current
    CompositionLocalProvider(
        LocalIsTelevision provides tv,
        LocalDensity provides if (tv) Density(density.density, density.fontScale * 1.2f) else density,
        LocalMinimumInteractiveComponentSize provides 36.dp,
    ) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColors else LightColors,
            typography = DdaTypography,
            shapes = DdaShapes,
            content = content,
        )
    }
}

val accentColor: Color
    @Composable get() = MaterialTheme.colorScheme.secondary

val primaryColor: Color
    @Composable get() = MaterialTheme.colorScheme.primary

@Composable
fun systemDark(): Boolean = isSystemInDarkTheme()
