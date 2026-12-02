package com.electrolab.simulator.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

data class ElectroLabPalette(
    val isDark: Boolean,
    val canvasBg: Color,
    val gridMinor: Color,
    val gridMajor: Color,
    val surfaceElevated: Color,
    val panelBorder: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val cyan: Color,
    val amber: Color,
    val emerald: Color,
    val rose: Color,
    val blue: Color,
    val violet: Color,
    val wireDefault: Color,
    val wirePositive: Color,
    val wireNegative: Color,
    val wireGround: Color,
    val terminalRing: Color
)

val DarkElectroPalette = ElectroLabPalette(
    isDark = true,
    canvasBg = Color(0xFF07090E),
    gridMinor = Color(0xFF131926),
    gridMajor = Color(0xFF1E293B),
    surfaceElevated = Color(0xFF0D111A),
    panelBorder = Color(0xFF1E293B),
    textPrimary = Color(0xFFF1F5F9),
    textSecondary = Color(0xFF94A3B8),
    textMuted = Color(0xFF64748B),
    cyan = Color(0xFF22D3EE),
    amber = Color(0xFFF59E0B),
    emerald = Color(0xFF10B981),
    rose = Color(0xFFF43F5E),
    blue = Color(0xFF38BDF8),
    violet = Color(0xFFA78BFA),
    wireDefault = Color(0xFF94A3B8),
    wirePositive = Color(0xFFF43F5E),
    wireNegative = Color(0xFF38BDF8),
    wireGround = Color(0xFF10B981),
    terminalRing = Color(0xFF06B6D4)
)

val LightElectroPalette = ElectroLabPalette(
    isDark = false,
    canvasBg = Color(0xFFF8FAFC),
    gridMinor = Color(0xFFE2E8F0),
    gridMajor = Color(0xFFCBD5E1),
    surfaceElevated = Color(0xFFFFFFFF),
    panelBorder = Color(0xFFCBD5E1),
    textPrimary = Color(0xFF0F172A),
    textSecondary = Color(0xFF475569),
    textMuted = Color(0xFF64748B),
    cyan = Color(0xFF0284C7),
    amber = Color(0xFFD97706),
    emerald = Color(0xFF059669),
    rose = Color(0xFFE11D48),
    blue = Color(0xFF0369A1),
    violet = Color(0xFF7C3AED),
    wireDefault = Color(0xFF475569),
    wirePositive = Color(0xFFE11D48),
    wireNegative = Color(0xFF0284C7),
    wireGround = Color(0xFF059669),
    terminalRing = Color(0xFF0284C7)
)

val LocalElectroPalette = staticCompositionLocalOf { DarkElectroPalette }

private val DarkMaterialScheme = darkColorScheme(
    primary = Color(0xFF22D3EE),
    onPrimary = Color(0xFF042F2E),
    secondary = Color(0xFFF59E0B),
    onSecondary = Color(0xFF1C1917),
    tertiary = Color(0xFF10B981),
    background = Color(0xFF07090E),
    onBackground = Color(0xFFF1F5F9),
    surface = Color(0xFF0D111A),
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = Color(0xFF131926),
    onSurfaceVariant = Color(0xFF94A3B8),
    outline = Color(0xFF1E293B),
    error = Color(0xFFF43F5E)
)

private val LightMaterialScheme = lightColorScheme(
    primary = Color(0xFF0284C7),
    onPrimary = Color.White,
    secondary = Color(0xFFD97706),
    onSecondary = Color.White,
    tertiary = Color(0xFF059669),
    background = Color(0xFFF8FAFC),
    onBackground = Color(0xFF0F172A),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFF1F5F9),
    onSurfaceVariant = Color(0xFF475569),
    outline = Color(0xFFCBD5E1),
    error = Color(0xFFE11D48)
)

@Composable
fun ElectroLabTheme(
    isDark: Boolean,
    content: @Composable () -> Unit
) {
    val palette = if (isDark) DarkElectroPalette else LightElectroPalette
    val colorScheme = if (isDark) DarkMaterialScheme else LightMaterialScheme

    CompositionLocalProvider(LocalElectroPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            content = content
        )
    }
}
