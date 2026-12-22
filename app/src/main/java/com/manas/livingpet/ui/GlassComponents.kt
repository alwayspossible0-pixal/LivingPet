/*
 * Powered by ALWAYS POSSIBLE
 * Owner: ALWAYS POSSIBLE
 * Layer: UI / AMOLED Dark Liquid Glass Components
 */
package com.manas.livingpet.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.manas.livingpet.R
import com.manas.livingpet.brain.PetReactionEffect
import com.manas.livingpet.core.PetAction
import com.manas.livingpet.core.PetStateVector
import com.manas.livingpet.security.AlwaysPossibleIdentity
import com.manas.livingpet.ui.theme.AmberGlow
import com.manas.livingpet.ui.theme.CrimsonGlow
import com.manas.livingpet.ui.theme.CyanGlow
import com.manas.livingpet.ui.theme.GlassBorderSubtle
import com.manas.livingpet.ui.theme.GlassSurface
import com.manas.livingpet.ui.theme.GlassSurfaceElevated
import com.manas.livingpet.ui.theme.SleepBlueGlow
import com.manas.livingpet.ui.theme.TextMuted
import com.manas.livingpet.ui.theme.TextSecondary

@Composable
fun LiquidGlassCard(
  accentGlow: Color,
  modifier: Modifier = Modifier,
  content: @Composable () -> Unit,
) {
  Box(
    modifier =
      modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(24.dp))
        .clipToBounds()
        .background(
          Brush.verticalGradient(
            listOf(GlassSurfaceElevated, GlassSurface),
          ),
        )
        .border(
          width = 1.dp,
          brush =
            Brush.linearGradient(
              listOf(
                accentGlow.copy(alpha = 0.45f),
                GlassBorderSubtle,
              ),
            ),
          shape = RoundedCornerShape(24.dp),
        )
        .padding(16.dp),
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      content()
    }
  }
}

@Composable
fun SectionTitle(title: String) {
  Text(
    text = title,
    style = MaterialTheme.typography.labelMedium,
    color = TextMuted,
  )
}

@Composable
fun VitalBarRow(label: String, value: Float, color: Color) {
  val animatedProgress by
    animateFloatAsState(
      targetValue = value.coerceIn(0f, 1f),
      animationSpec = spring(stiffness = 280f),
      label = "vital_$label",
    )
  Column(modifier = Modifier.fillMaxWidth()) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = TextSecondary,
      )
      Text(
        text = "${(animatedProgress * 100f).toInt()}%",
        style = MaterialTheme.typography.labelSmall,
        color = color,
      )
    }
    Spacer(modifier = Modifier.height(4.dp))
    Box(
      modifier =
        Modifier.fillMaxWidth()
          .height(8.dp)
          .clip(RoundedCornerShape(50))
          .background(Color.White.copy(alpha = 0.08f)),
    ) {
      Box(
        modifier =
          Modifier.fillMaxWidth(animatedProgress.coerceAtLeast(0.02f))
            .height(8.dp)
            .clip(RoundedCornerShape(50))
            .background(
              Brush.horizontalGradient(
                listOf(color.copy(alpha = 0.55f), color),
              ),
            ),
      )
    }
  }
}

fun moodAccentColor(
  state: PetStateVector,
  reaction: PetReactionEffect = PetReactionEffect.NONE,
): Color {
  return when {
    reaction == PetReactionEffect.HEAD_PAT -> CyanGlow
    reaction == PetReactionEffect.FEED -> AmberGlow
    reaction == PetReactionEffect.BODY_POKE -> CyanGlow
    state.currentAction == PetAction.PANT || state.heatStress >= 0.60f -> CrimsonGlow
    state.currentAction == PetAction.GLARE || state.currentAction == PetAction.CURIOUS -> AmberGlow
    state.currentAction == PetAction.SLEEP -> SleepBlueGlow
    else -> CyanGlow
  }
}

@Composable
fun AlwaysPossibleFooterBadge(
  accentColor: Color,
  modifier: Modifier = Modifier,
) {
  Box(
    modifier = modifier.fillMaxWidth(),
    contentAlignment = Alignment.Center,
  ) {
    Row(
      modifier =
        Modifier.clip(RoundedCornerShape(50))
          .background(GlassSurface)
          .border(0.75.dp, GlassBorderSubtle, RoundedCornerShape(50))
          .padding(horizontal = 14.dp, vertical = 6.dp)
          .testTag("footer_powered_by_always_possible"),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.Center,
    ) {
      Box(
        modifier =
          Modifier.size(6.dp)
            .clip(CircleShape)
            .background(accentColor.copy(alpha = 0.85f)),
      )
      Spacer(modifier = Modifier.width(8.dp))
      Text(
        text = stringResource(R.string.powered_by_always_possible),
        style = MaterialTheme.typography.labelSmall,
        color = TextSecondary,
        fontWeight = FontWeight.Medium,
        maxLines = 1,
      )
    }
  }
  // Consistency assertion tag kept in code for ALWAYS POSSIBLE shared identity
  @Suppress("UNUSED_VARIABLE")
  val identityOwner = AlwaysPossibleIdentity.BRAND_OWNER
}
