// Powered by ALWAYS POSSIBLE — Material 3 + Soft Glass Theme
package com.manas.livingpet.ui.theme

import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

private val LivingPetColorScheme =
  darkColorScheme(
    primary = CyanGlow,
    onPrimary = AmoledBlack,
    secondary = AmberGlow,
    onSecondary = AmoledBlack,
    tertiary = MintGlow,
    onTertiary = AmoledBlack,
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
fun LivingPetTheme(
  useDynamicAccent: Boolean = true,
  content: @Composable () -> Unit,
) {
  val context = LocalContext.current
  val scheme =
    if (useDynamicAccent && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      val dyn = dynamicDarkColorScheme(context)
      LivingPetColorScheme.copy(
        primaryContainer = dyn.primaryContainer,
        onPrimaryContainer = dyn.onPrimaryContainer,
        secondaryContainer = dyn.secondaryContainer,
        onSecondaryContainer = dyn.onSecondaryContainer,
      )
    } else {
      LivingPetColorScheme
    }

  MaterialTheme(
    colorScheme = scheme,
    typography = LivingPetTypography,
    content = content,
  )
}
