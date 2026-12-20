// Powered by ALWAYS POSSIBLE — ALWAYS POSSIBLE AMOLED Liquid Glass Architecture
package com.manas.livingpet.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val LivingPetColorScheme =
  darkColorScheme(
    primary = CyanGlow,
    onPrimary = AmoledBlack,
    secondary = AmberGlow,
    onSecondary = AmoledBlack,
    tertiary = CrimsonGlow,
    onTertiary = TextPrimary,
    background = AmoledBlack,
    onBackground = TextPrimary,
    surface = ObsidianSurface,
    onSurface = TextPrimary,
    surfaceVariant = GlassSurface,
    onSurfaceVariant = TextSecondary,
    outline = GlassBorder,
    outlineVariant = GlassBorderSubtle,
    error = CrimsonGlow,
    onError = TextPrimary,
  )

@Composable
fun LivingPetTheme(content: @Composable () -> Unit) {
  MaterialTheme(
    colorScheme = LivingPetColorScheme,
    typography = LivingPetTypography,
    content = content,
  )
}
