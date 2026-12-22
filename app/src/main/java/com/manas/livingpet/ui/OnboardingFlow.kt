/*
 * Powered by ALWAYS POSSIBLE
 * Owner: ALWAYS POSSIBLE
 * Layer: UI / 3-Step Everyday User First-Run Onboarding + Pre-Home Runtime Permission Gate
 */
package com.manas.livingpet.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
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
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.WarningAmber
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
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
import com.manas.livingpet.ui.theme.CrimsonGlow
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

data class RuntimePermissionItem(
  val permission: String,
  val label: String,
  val granted: Boolean,
  val permanentlyDenied: Boolean,
)

data class RuntimePermissionGateState(
  val items: List<RuntimePermissionItem> = emptyList(),
) {
  val ungrantedPermissions: List<String>
    get() = items.filter { !it.granted }.map { it.permission }

  val promptablePermissions: List<String>
    get() = items.filter { !it.granted && !it.permanentlyDenied }.map { it.permission }

  val anyPermanentlyDenied: Boolean
    get() = items.any { !it.granted && it.permanentlyDenied }

  val allGranted: Boolean
    get() = items.all { it.granted }
}

object RuntimePermissionHelper {
  @Suppress("DEPRECATION")
  fun readDeclaredPermissions(context: Context): Set<String> {
    val pkgInfo =
      runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
          context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong()),
          )
        } else {
          context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_PERMISSIONS,
          )
        }
      }.getOrNull() ?: return emptySet()

    return pkgInfo.requestedPermissions?.toSet() ?: emptySet()
  }

  /**
   * Returns ONLY dangerous runtime permissions genuinely declared in AndroidManifest.xml and
   * applicable on the current Android SDK version. Excludes special intents (overlay, usage stats,
   * battery whitelist, install unknown apps) and undeclared permissions.
   */
  fun declaredRuntimePermissions(
    context: Context,
    sdkInt: Int = Build.VERSION.SDK_INT,
  ): List<String> {
    val declared = readDeclaredPermissions(context)
    val result = mutableListOf<String>()
    if (sdkInt >= Build.VERSION_CODES.TIRAMISU &&
      declared.contains(Manifest.permission.POST_NOTIFICATIONS)
    ) {
      result += Manifest.permission.POST_NOTIFICATIONS
    }
    if (sdkInt >= Build.VERSION_CODES.Q &&
      declared.contains(Manifest.permission.ACTIVITY_RECOGNITION)
    ) {
      result += Manifest.permission.ACTIVITY_RECOGNITION
    }
    return result
  }

  fun evaluateGateState(
    context: Context,
    activity: Activity?,
    hasPromptedBefore: Boolean,
    sdkInt: Int = Build.VERSION.SDK_INT,
  ): RuntimePermissionGateState {
    val perms = declaredRuntimePermissions(context, sdkInt)
    val items =
      perms.map { perm ->
        val granted =
          ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
        val permanentlyDenied =
          !granted &&
            hasPromptedBefore &&
            activity != null &&
            !ActivityCompat.shouldShowRequestPermissionRationale(activity, perm)
        RuntimePermissionItem(
          permission = perm,
          label = humanLabelForPermission(perm),
          granted = granted,
          permanentlyDenied = permanentlyDenied,
        )
      }
    return RuntimePermissionGateState(items = items)
  }

  fun humanLabelForPermission(permission: String): String {
    return when (permission) {
      Manifest.permission.POST_NOTIFICATIONS -> "Notifications (Monitor & Alerts)"
      Manifest.permission.ACTIVITY_RECOGNITION -> "Activity Recognition (Steps)"
      else -> permission.substringAfterLast('.')
    }
  }
}

internal fun Context.findActivityOrNull(): Activity? {
  var current: Context? = this
  while (current is ContextWrapper) {
    if (current is Activity) return current
    current = current.baseContext
  }
  return null
}

@Composable
fun OnboardingFlowScreen(
  starterPets: List<StoredPet>,
  activePet: StoredPet,
  petState: PetStateVector,
  moodColor: Color,
  showLauncherFallback: Boolean,
  runtimePermissionState: RuntimePermissionGateState? = null,
  hasPromptedRuntimePermissions: Boolean = false,
  onRequestRuntimePermissions: (List<String>) -> Unit = {},
  onOpenAppSettings: () -> Unit = {},
  onSelectStarterPet: (String) -> Unit,
  onPinRecommendedWidget: () -> Unit,
  onPinHabitatWidget: () -> Unit,
  onToggleLauncherFallback: () -> Unit,
  onCompleteOnboarding: () -> Unit,
) {
  val context = LocalContext.current
  val activity = remember(context) { context.findActivityOrNull() }
  var step by rememberSaveable { mutableIntStateOf(0) }
  var localAutoPromptDispatched by rememberSaveable { mutableStateOf(false) }

  val effectivePermissionGate =
    runtimePermissionState
      ?: remember(context, activity, hasPromptedRuntimePermissions, step) {
        RuntimePermissionHelper.evaluateGateState(
          context = context,
          activity = activity,
          hasPromptedBefore = hasPromptedRuntimePermissions,
        )
      }

  // Auto-request ungranted declared runtime permissions ONCE on Step 1 before entering Home (never loops).
  LaunchedEffect(step, hasPromptedRuntimePermissions, effectivePermissionGate.promptablePermissions) {
    if (step == 0 &&
      !hasPromptedRuntimePermissions &&
      !localAutoPromptDispatched &&
      activity != null &&
      effectivePermissionGate.promptablePermissions.isNotEmpty()
    ) {
      localAutoPromptDispatched = true
      onRequestRuntimePermissions(effectivePermissionGate.promptablePermissions)
    }
  }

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

        // Upfront Runtime Permissions Pre-Home Gate
        if (effectivePermissionGate.items.isNotEmpty()) {
          RuntimePermissionsGateCard(
            gate = effectivePermissionGate,
            onRequestPermissions = {
              val targets = effectivePermissionGate.promptablePermissions
              if (targets.isNotEmpty()) {
                onRequestRuntimePermissions(targets)
              }
            },
            onOpenAppSettings = onOpenAppSettings,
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
            text = "You can switch anytime from over 550 themes in the Themes tab.",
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
private fun RuntimePermissionsGateCard(
  gate: RuntimePermissionGateState,
  onRequestPermissions: () -> Unit,
  onOpenAppSettings: () -> Unit,
) {
  val accent =
    when {
      gate.allGranted -> MintGlow
      gate.anyPermanentlyDenied -> CrimsonGlow
      else -> AmberGlow
    }

  LiquidGlassCard(
    accentGlow = accent.copy(alpha = 0.7f),
    modifier = Modifier.testTag("onboarding_permission_gate_card"),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Icon(
        imageVector = if (gate.allGranted) Icons.Filled.CheckCircle else Icons.Filled.LockOpen,
        contentDescription = null,
        tint = accent,
        modifier = Modifier.size(18.dp),
      )
      Spacer(modifier = Modifier.width(8.dp))
      Text(
        text = stringResource(R.string.onboarding_perm_title),
        style = MaterialTheme.typography.titleMedium,
        color = TextPrimary,
        fontWeight = FontWeight.Bold,
      )
    }
    Spacer(modifier = Modifier.height(6.dp))
    Text(
      text = stringResource(R.string.onboarding_perm_body),
      style = MaterialTheme.typography.labelSmall,
      color = TextSecondary,
    )
    Spacer(modifier = Modifier.height(10.dp))

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
      gate.items.forEach { item ->
        Row(
          modifier =
            Modifier.fillMaxWidth()
              .clip(RoundedCornerShape(10.dp))
              .background(GlassSurface)
              .border(0.75.dp, GlassBorderSubtle, RoundedCornerShape(10.dp))
              .padding(horizontal = 10.dp, vertical = 8.dp)
              .testTag("onboarding_perm_row_${item.permission.substringAfterLast('.')}"),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = item.label,
            style = MaterialTheme.typography.labelSmall,
            color = TextPrimary,
            modifier = Modifier.weight(1f).padding(end = 8.dp),
          )
          Text(
            text =
              when {
                item.granted -> "Active"
                item.permanentlyDenied -> "Denied in Settings"
                else -> "Needed"
              },
            style = MaterialTheme.typography.labelSmall,
            color =
              when {
                item.granted -> MintGlow
                item.permanentlyDenied -> CrimsonGlow
                else -> AmberGlow
              },
            fontWeight = FontWeight.Bold,
          )
        }
      }
    }

    if (gate.allGranted) {
      Spacer(modifier = Modifier.height(10.dp))
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.testTag("onboarding_perm_all_granted_badge"),
      ) {
        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = MintGlow, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(
          text = stringResource(R.string.onboarding_perm_all_granted),
          style = MaterialTheme.typography.labelSmall,
          color = MintGlow,
          fontWeight = FontWeight.SemiBold,
        )
      }
    } else {
      if (gate.anyPermanentlyDenied) {
        Spacer(modifier = Modifier.height(10.dp))
        Row(
          modifier =
            Modifier.fillMaxWidth()
              .clip(RoundedCornerShape(10.dp))
              .background(CrimsonGlow.copy(alpha = 0.12f))
              .border(1.dp, CrimsonGlow.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
              .padding(10.dp)
              .testTag("onboarding_perm_denied_notice"),
          verticalAlignment = Alignment.Top,
        ) {
          Icon(
            imageVector = Icons.Filled.WarningAmber,
            contentDescription = null,
            tint = CrimsonGlow,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = stringResource(R.string.onboarding_perm_denied_notice),
            style = MaterialTheme.typography.labelSmall,
            color = TextPrimary,
          )
        }
      }

      Spacer(modifier = Modifier.height(10.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        if (gate.promptablePermissions.isNotEmpty()) {
          Button(
            onClick = onRequestPermissions,
            modifier =
              Modifier.weight(1f)
                .minimumInteractiveComponentSize()
                .testTag("onboarding_request_permissions"),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = AmberGlow, contentColor = AmoledBlack),
          ) {
            Text(
              text = stringResource(R.string.onboarding_perm_grant_btn),
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.Bold,
            )
          }
        }
        if (gate.anyPermanentlyDenied) {
          OutlinedButton(
            onClick = onOpenAppSettings,
            modifier =
              Modifier.weight(1f)
                .minimumInteractiveComponentSize()
                .testTag("onboarding_open_app_settings"),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, CyanGlow.copy(alpha = 0.65f)),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = CyanGlow),
          ) {
            Icon(Icons.Filled.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = stringResource(R.string.onboarding_perm_open_settings),
              style = MaterialTheme.typography.labelSmall,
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
