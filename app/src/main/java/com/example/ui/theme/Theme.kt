package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

@Immutable
data class IdeSyntaxColors(
    val isDark: Boolean,
    val editorBg: Color,
    val gutterBg: Color,
    val gutterText: Color,
    val activeLineBg: Color,
    val keyword: Color,
    val stringLiteral: Color,
    val comment: Color,
    val number: Color,
    val typeName: Color,
    val annotation: Color,
    val xmlTag: Color,
    val xmlAttr: Color,
    val smaliOpcode: Color,
    val smaliRegister: Color,
    val searchMatchBg: Color,
    val bracketMatchBg: Color,
    val errorLineBg: Color,
    val success: Color,
    val warning: Color,
    val error: Color,
    val info: Color
)

val DarkSyntaxColors = IdeSyntaxColors(
    isDark = true,
    editorBg = Color(0xFF0A0E14),
    gutterBg = Color(0xFF0F141B),
    gutterText = Color(0xFF566270),
    activeLineBg = Color(0xFF161E29),
    keyword = Color(0xFFFF7B72),
    stringLiteral = Color(0xFFA5D6FF),
    comment = Color(0xFF6E7681),
    number = Color(0xFF79C0FF),
    typeName = Color(0xFFD2A8FF),
    annotation = Color(0xFFFFA657),
    xmlTag = Color(0xFF7EE787),
    xmlAttr = Color(0xFF79C0FF),
    smaliOpcode = Color(0xFF60A5FA),
    smaliRegister = Color(0xFFF59E0B),
    searchMatchBg = Color(0x66F59E0B),
    bracketMatchBg = Color(0x553B82F6),
    errorLineBg = Color(0x33EF4444),
    success = EmeraldSuccess,
    warning = AmberWarning,
    error = CoralError,
    info = CyanInfo
)

val LightSyntaxColors = IdeSyntaxColors(
    isDark = false,
    editorBg = Color(0xFFFBFCFE),
    gutterBg = Color(0xFFF1F5F9),
    gutterText = Color(0xFF94A3B8),
    activeLineBg = Color(0xFFEEF4FF),
    keyword = Color(0xFFCF222E),
    stringLiteral = Color(0xFF0A3069),
    comment = Color(0xFF6E7781),
    number = Color(0xFF0550AE),
    typeName = Color(0xFF6D28D9),
    annotation = Color(0xFF953800),
    xmlTag = Color(0xFF116329),
    xmlAttr = Color(0xFF0550AE),
    smaliOpcode = Color(0xFF1D4ED8),
    smaliRegister = Color(0xFFB45309),
    searchMatchBg = Color(0x66FBBF24),
    bracketMatchBg = Color(0x333B82F6),
    errorLineBg = Color(0x28EF4444),
    success = Color(0xFF059669),
    warning = Color(0xFFD97706),
    error = Color(0xFFDC2626),
    info = Color(0xFF0891B2)
)

val LocalIdeColors = staticCompositionLocalOf { DarkSyntaxColors }

private val DarkColorScheme = darkColorScheme(
    primary = CobaltPrimary,
    onPrimary = Color.White,
    primaryContainer = CobaltContainerDark,
    onPrimaryContainer = CobaltBright,
    secondary = VioletSecondary,
    onSecondary = Color.White,
    secondaryContainer = VioletContainerDark,
    onSecondaryContainer = VioletBright,
    tertiary = CyanInfo,
    onTertiary = Color(0xFF042F2E),
    background = ObsidianBg,
    onBackground = ObsidianTextPrimary,
    surface = ObsidianSurface,
    onSurface = ObsidianTextPrimary,
    surfaceVariant = ObsidianSurfaceHigh,
    onSurfaceVariant = ObsidianTextSecondary,
    surfaceContainerLowest = Color(0xFF090C11),
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceHigh,
    surfaceContainerHigh = ObsidianSurfaceHigher,
    surfaceContainerHighest = Color(0xFF2B3548),
    outline = ObsidianBorder,
    outlineVariant = Color(0xFF212834),
    error = CoralError,
    onError = Color.White,
    errorContainer = CoralContainerDark,
    onErrorContainer = Color(0xFFFCA5A5)
)

private val LightColorScheme = lightColorScheme(
    primary = CobaltDeep,
    onPrimary = Color.White,
    primaryContainer = CobaltContainerLight,
    onPrimaryContainer = Color(0xFF1E3A8A),
    secondary = VioletDeep,
    onSecondary = Color.White,
    secondaryContainer = VioletContainerLight,
    onSecondaryContainer = Color(0xFF4C1D95),
    tertiary = Color(0xFF0E7490),
    onTertiary = Color.White,
    background = DaylightBg,
    onBackground = DaylightTextPrimary,
    surface = DaylightSurface,
    onSurface = DaylightTextPrimary,
    surfaceVariant = DaylightSurfaceHigh,
    onSurfaceVariant = DaylightTextSecondary,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF8FAFC),
    surfaceContainer = DaylightSurfaceHigh,
    surfaceContainerHigh = DaylightSurfaceHigher,
    surfaceContainerHighest = Color(0xFFD3DCE8),
    outline = DaylightBorder,
    outlineVariant = Color(0xFFE2E8F0),
    error = Color(0xFFDC2626),
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF991B1B)
)

private val ApkStudioShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun ApkStudioTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val syntaxColors = if (darkTheme) DarkSyntaxColors else LightSyntaxColors

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    CompositionLocalProvider(LocalIdeColors provides syntaxColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = ApkStudioShapes,
            content = content
        )
    }
}
