/*
 * Powered by ALWAYS POSSIBLE
 * Owner: ALWAYS POSSIBLE
 * Layer: UI / 3-Step Everyday User First-Run Onboarding
 */
package com.manas.livingpet.ui

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.manas.livingpet.R
import com.manas.livingpet.brain.PetReactionEffect
import com.manas.livingpet.core.PetAction
import com.manas.livingpet.core.PetStateVector
import com.manas.livingpet.store.PetStoreManager
import com.manas.livingpet.store.StoredPet
import com.manas.livingpet.ui.theme.AmberGlow
import com.manas.livingpet.ui.theme.AmoledBlack
import com.manas.livingpet.ui.theme.CyanGlow
import com.manas.livingpet.ui.theme.GlassBorder
import com.manas.livingpet.ui.theme.GlassBorderSubtle
import com.manas.livingpet.ui.theme.GlassSurface
import com.manas.livingpet.ui.theme.GlassSurfaceElevated
import com.manas.livingpet.ui.theme.MintGlow
import com.manas.livingpet.ui.theme.SoftBackdropBottom
import com.manas.livingpet.ui.theme.SoftBackdropTop
import com.manas.livingpet.ui.theme.TextMuted
import com.manas.livingpet.ui.theme.TextPrimary
import com.manas.livingpet.ui.theme.TextSecondary
import com.manas.livingpet.widget.WidgetPetRenderer

@Composable
fun OnboardingFlowScreen(
  starterPets: List<StoredPet>,
  activePet: StoredPet,
  petState: PetStateVector,
  moodColor: Color,
  showLauncherFallback: Boolean,
  onSelectStarterPet: (String) -> Unit,
  onPinRecommendedWidget: () -> Unit,
  onPinHabitatWidget: () -> Unit,
  onToggleLauncherFallback: () -> Unit,
  onCompleteOnboarding: () -> Unit,
) {
  var step by rememberSaveable { mutableIntStateOf(0) }

  val curatedStarters =
    remember(starterPets) {
      val preferredIds =
        listOf(
          PetStoreManager.BUILT_IN_PET_ID,
          PetStoreManager.BUILT_IN_CYBER_FOX_ID,
          PetStoreManager.MARVEL_CUTE_ARC_REACTOR_ID,
          PetStoreManager.BUILT_IN_PULSE_BOT_ID,
          PetStoreManager.BUILT_IN_CORE_ORB_ID,
          "ironman_full_mk50_bleeding_edge_winged",
        )
      val chosen = preferredIds.mapNotNull { id -> starterPets.firstOrNull { it.id == id } }
      if (chosen.size >= 4) chosen else starterPets.take(6)
    }

  Column(
    modifier =
      Modifier.fillMaxSize()
        .background(Brush.verticalGradient(listOf(SoftBackdropTop, SoftBackdropBottom)))
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp, vertical = 18.dp)
        .testTag("onboarding_container"),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    // Top step indicator + Skip action
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        for (idx in 0..2) {
          val active = idx == step
          val completed = idx < step
          Box(
            modifier =
              Modifier.height(7.dp)
                .width(if (active) 28.dp else 14.dp)
                .clip(RoundedCornerShape(50))
                .background(
                  when {
                    active -> CyanGlow
                    completed -> MintGlow
                    else -> GlassBorderSubtle
                  },
                ),
          )
        }
        Spacer(modifier = Modifier.width(6.dp))
        Text(
          text = "Step ${step + 1} of 3",
          style = MaterialTheme.typography.labelSmall,
          color = TextSecondary,
        )
      }

      TextButton(
        onClick = onCompleteOnboarding,
        modifier = Modifier.minimumInteractiveComponentSize().testTag("onboarding_skip"),
      ) {
        Text(
          text = "Skip",
          style = MaterialTheme.typography.labelMedium,
          color = TextSecondary,
        )
      }
    }

    when (step) {
      0 -> {
        LiquidGlassCard(accentGlow = CyanGlow) {
          Box(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            contentAlignment = Alignment.Center,
          ) {
            ProceduralPetView(
              petState = petState,
              activeReaction = PetReactionEffect.HEAD_PAT,
              transparentBackground = true,
              petId = activePet.id,
              frameCount = activePet.widgetFrameCount,
              neonSpec = activePet.neonSpec,
              modifier = Modifier.size(164.dp),
            )
          }
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            text = "Meet Your Living Pet",
            style = MaterialTheme.typography.headlineMedium,
            color = TextPrimary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
          )
          Spacer(modifier = Modifier.height(8.dp))
          Text(
            text = "An interactive home-screen companion that reacts to your phone's battery, charging speed, and taps.",
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
          )
          Spacer(modifier = Modifier.height(16.dp))

          OnboardingFeatureRow(
            icon = Icons.Filled.Shield,
            accent = MintGlow,
            title = "Works on Any Android Phone",
            subtitle = "No root access required — uses standard Android battery and device signals safely.",
          )
          Spacer(modifier = Modifier.height(10.dp))
          OnboardingFeatureRow(
            icon = Icons.Filled.BatteryChargingFull,
            accent = CyanGlow,
            title = "Live Mood & Battery Sync",
            subtitle = "Purrs when patted, powers up when charging, and rests peacefully at night.",
          )
          Spacer(modifier = Modifier.height(10.dp))
          OnboardingFeatureRow(
            icon = Icons.Filled.Pets,
            accent = AmberGlow,
            title = "550+ Neon & Hero Pets",
            subtitle = "Optional Gemini or Groq AI keys stay encrypted on your device only.",
          )
        }

        Button(
          onClick = { step = 1 },
          modifier =
            Modifier.fillMaxWidth()
              .minimumInteractiveComponentSize()
              .testTag("onboarding_next_step_1"),
          shape = RoundedCornerShape(16.dp),
          colors = ButtonDefaults.buttonColors(containerColor = CyanGlow, contentColor = AmoledBlack),
        ) {
          Text(
            text = "Choose Your Starter Pet",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
          Spacer(modifier = Modifier.width(8.dp))
          Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null)
        }
      }

      1 -> {
        LiquidGlassCard(accentGlow = moodColor) {
          Text(
            text = "Pick Your Starter Pet",
            style = MaterialTheme.typography.headlineMedium,
            color = TextPrimary,
          )
          Spacer(modifier = Modifier.height(4.dp))
          Text(
            text = "You can switch anytime from over 550 themes in the Theme Store.",
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
          )
          Spacer(modifier = Modifier.height(14.dp))

          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            curatedStarters.chunked(2).forEach { pair ->
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                pair.forEach { starter ->
                  StarterPetTile(
                    pet = starter,
                    selected = starter.id == activePet.id,
                    petState = petState,
                    modifier = Modifier.weight(1f),
                    onClick = { onSelectStarterPet(starter.id) },
                  )
                }
                if (pair.size == 1) {
                  Spacer(modifier = Modifier.weight(1f))
                }
              }
            }
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          OutlinedButton(
            onClick = { step = 0 },
            modifier =
              Modifier.weight(1f)
                .minimumInteractiveComponentSize()
                .testTag("onboarding_back_to_1"),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, GlassBorder),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPrimary),
          ) {
            Text("Back")
          }

          Button(
            onClick = { step = 2 },
            modifier =
              Modifier.weight(1.6f)
                .minimumInteractiveComponentSize()
                .testTag("onboarding_next_step_2"),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = CyanGlow, contentColor = AmoledBlack),
          ) {
            Text(
              text = "Next: Add Widget",
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.Bold,
            )
            Spacer(modifier = Modifier.width(6.dp))
            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
          }
        }
      }

      else -> {
        LiquidGlassCard(accentGlow = CyanGlow) {
          Text(
            text = "Pin to Home Screen",
            style = MaterialTheme.typography.headlineMedium,
            color = TextPrimary,
          )
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            text = "Add ${activePet.name} directly to your home screen with one tap.",
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
          )

          Spacer(modifier = Modifier.height(14.dp))
          Box(
            modifier =
              Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(Color(0x800B111D))
                .border(1.dp, CyanGlow.copy(alpha = 0.45f), RoundedCornerShape(20.dp))
                .padding(14.dp),
            contentAlignment = Alignment.Center,
          ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
              ProceduralPetView(
                petState = petState,
                activeReaction = PetReactionEffect.NONE,
                transparentBackground = true,
                petId = activePet.id,
                frameCount = activePet.widgetFrameCount,
                neonSpec = activePet.neonSpec,
                modifier = Modifier.size(124.dp),
              )
              Spacer(modifier = Modifier.height(6.dp))
              Text(
                text = "${activePet.name} · ${petState.energyPct}% Battery",
                style = MaterialTheme.typography.labelSmall,
                color = CyanGlow,
                fontWeight = FontWeight.Bold,
              )
            }
          }

          Spacer(modifier = Modifier.height(14.dp))
          Button(
            onClick = onPinRecommendedWidget,
            modifier =
              Modifier.fillMaxWidth()
                .minimumInteractiveComponentSize()
                .testTag("onboarding_pin_widget"),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = CyanGlow, contentColor = AmoledBlack),
          ) {
            Icon(Icons.Filled.Widgets, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = "Pin 2x2 Transparent Widget",
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.Bold,
            )
          }

          Spacer(modifier = Modifier.height(8.dp))
          OutlinedButton(
            onClick = onPinHabitatWidget,
            modifier =
              Modifier.fillMaxWidth()
                .minimumInteractiveComponentSize()
                .testTag("onboarding_pin_habitat"),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, GlassBorder),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPrimary),
          ) {
            Text(
              text = "Or Pin 3x2 Habitat Card",
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.SemiBold,
            )
          }

          Spacer(modifier = Modifier.height(10.dp))
          Surface(
            onClick = onToggleLauncherFallback,
            modifier =
              Modifier.fillMaxWidth()
                .minimumInteractiveComponentSize()
                .testTag("onboarding_launcher_fallback_toggle"),
            shape = RoundedCornerShape(14.dp),
            color = GlassSurface,
            border = BorderStroke(1.dp, GlassBorderSubtle),
          ) {
            Column(modifier = Modifier.padding(12.dp)) {
              Text(
                text =
                  if (showLauncherFallback) stringResource(R.string.launcher_fallback_title)
                  else "Widget popup didn't appear? Tap for manual steps",
                style = MaterialTheme.typography.labelSmall,
                color = AmberGlow,
                fontWeight = FontWeight.Bold,
              )
              if (showLauncherFallback) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                  text = stringResource(R.string.launcher_fallback_steps),
                  style = MaterialTheme.typography.bodyMedium,
                  color = TextSecondary,
                )
              }
            }
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          OutlinedButton(
            onClick = { step = 1 },
            modifier =
              Modifier.weight(1f)
                .minimumInteractiveComponentSize()
                .testTag("onboarding_back_to_2"),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, GlassBorder),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPrimary),
          ) {
            Text("Back")
          }

          Button(
            onClick = onCompleteOnboarding,
            modifier =
              Modifier.weight(1.6f)
                .minimumInteractiveComponentSize()
                .testTag("onboarding_finish"),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = MintGlow, contentColor = AmoledBlack),
          ) {
            Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = "Open Living Pet",
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.Bold,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun OnboardingFeatureRow(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  accent: Color,
  title: String,
  subtitle: String,
) {
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .clip(RoundedCornerShape(14.dp))
        .background(GlassSurface)
        .border(1.dp, GlassBorderSubtle, RoundedCornerShape(14.dp))
        .padding(12.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Box(
      modifier =
        Modifier.size(36.dp)
          .clip(CircleShape)
          .background(accent.copy(alpha = 0.16f))
          .border(1.dp, accent.copy(alpha = 0.45f), CircleShape),
      contentAlignment = Alignment.Center,
    ) {
      Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
    }
    Spacer(modifier = Modifier.width(12.dp))
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        color = TextPrimary,
      )
      Text(
        text = subtitle,
        style = MaterialTheme.typography.labelSmall,
        color = TextSecondary,
      )
    }
  }
}

@Composable
private fun StarterPetTile(
  pet: StoredPet,
  selected: Boolean,
  petState: PetStateVector,
  modifier: Modifier = Modifier,
  onClick: () -> Unit,
) {
  val thumb by
    produceState<Bitmap?>(initialValue = null, pet.id) {
      value =
        withContext(Dispatchers.Default) {
          WidgetPetRenderer.getOrRenderStoreThumbnail(pet, petState.copy(currentAction = PetAction.HAPPY), false)
        }
    }

  Column(
    modifier =
      modifier
        .clip(RoundedCornerShape(18.dp))
        .background(if (selected) GlassSurfaceElevated else GlassSurface)
        .border(
          width = if (selected) 1.75.dp else 1.dp,
          color = if (selected) CyanGlow else GlassBorderSubtle,
          shape = RoundedCornerShape(18.dp),
        )
        .clickable(onClick = onClick)
        .padding(10.dp)
        .testTag("starter_pet_${pet.id}"),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Box(
      modifier =
        Modifier.size(72.dp)
          .clip(RoundedCornerShape(14.dp))
          .background(AmoledBlack),
      contentAlignment = Alignment.Center,
    ) {
      val bmp = thumb
      if (bmp != null) {
        Image(
          bitmap = bmp.asImageBitmap(),
          contentDescription = pet.name,
          contentScale = ContentScale.Fit,
          modifier = Modifier.fillMaxSize().padding(4.dp),
        )
      }
    }
    Spacer(modifier = Modifier.height(6.dp))
    Text(
      text = pet.name,
      style = MaterialTheme.typography.labelSmall,
      color = if (selected) CyanGlow else TextPrimary,
      fontWeight = FontWeight.Bold,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      textAlign = TextAlign.Center,
    )
    Text(
      text = if (selected) "Selected" else "Tap to choose",
      style = MaterialTheme.typography.labelSmall,
      color = if (selected) MintGlow else TextMuted,
      maxLines = 1,
    )
  }
}
