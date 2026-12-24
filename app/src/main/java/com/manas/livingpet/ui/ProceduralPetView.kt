/*
 * Powered by ALWAYS POSSIBLE
 * Owner: ALWAYS POSSIBLE
 * Layer: UI / Procedural Home Widget & Store Preview Stage (Software Bitmap)
 */
package com.manas.livingpet.ui

import android.graphics.Bitmap
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.delay
import com.manas.livingpet.R
import com.manas.livingpet.brain.PetReactionEffect
import com.manas.livingpet.core.NeonPetSpec
import com.manas.livingpet.core.PetStateVector
import com.manas.livingpet.core.WidgetFrameLimits
import com.manas.livingpet.store.PetStoreManager
import com.manas.livingpet.widget.NeonArchetypeArtist
import com.manas.livingpet.widget.WidgetPetRenderer

@Composable
fun ProceduralPetView(
  petState: PetStateVector,
  activeReaction: PetReactionEffect = PetReactionEffect.NONE,
  transparentBackground: Boolean = true,
  petId: String = PetStoreManager.BUILT_IN_PET_ID,
  frameCount: Int = WidgetFrameLimits.BUILT_IN_FRAME_COUNT,
  neonSpec: NeonPetSpec? = null,
  overrideFrames: List<Bitmap>? = null,
  tempC: Float = 32f,
  isQuietHoursDim: Boolean = false,
  modifier: Modifier = Modifier,
) {
  val isRobolectric = remember {
    Build.FINGERPRINT.contains("robolectric", ignoreCase = true) ||
      Build.MODEL.contains("robolectric", ignoreCase = true)
  }
  val safeFrameCount = frameCount.coerceIn(3, WidgetFrameLimits.BUILT_IN_FRAME_COUNT)
  var frameIdx by remember(petId, safeFrameCount) { mutableIntStateOf(0) }

  LaunchedEffect(petId, safeFrameCount, isRobolectric) {
    if (isRobolectric) return@LaunchedEffect
    while (true) {
      delay(if (isQuietHoursDim) 260L else 170L)
      frameIdx = (frameIdx + 1) % safeFrameCount
    }
  }

  val frameBitmap =
    remember(
      petId,
      frameIdx,
      safeFrameCount,
      petState.currentAction,
      petState.energyPct,
      activeReaction,
      transparentBackground,
      neonSpec,
      overrideFrames,
      tempC,
    ) {
      val override = overrideFrames?.takeIf { it.isNotEmpty() }
      if (override != null) {
        override[frameIdx % override.size]
      } else if (neonSpec != null && PetStoreManager.builtInSpecForId(petId) == null) {
        NeonArchetypeArtist.renderSingleSpecFrame(
          spec = neonSpec,
          state = petState,
          reaction = activeReaction,
          frameIndex = frameIdx,
          totalFrames = safeFrameCount,
          px = 192,
          transparentBackdrop = transparentBackground,
          transparentFullBleed = transparentBackground,
          widthPx = 192,
          heightPx = 192,
        )
      } else {
        WidgetPetRenderer.renderSingleFrame(
          state = petState,
          reaction = activeReaction,
          frameIndex = frameIdx,
          sizePx = 192,
          transparentBackdrop = transparentBackground,
          petId = petId,
          totalFrames = safeFrameCount,
          transparentFullBleed = transparentBackground,
          widthPx = 192,
          heightPx = 192,
        )
      }
    }

  Box(
    modifier = modifier.alpha(if (isQuietHoursDim) 0.72f else 1f),
    contentAlignment = Alignment.Center,
  ) {
    Image(
      bitmap = frameBitmap.asImageBitmap(),
      contentDescription = stringResource(R.string.pet_avatar_desc),
      contentScale = ContentScale.Fit,
      modifier = Modifier.fillMaxSize(),
    )
  }
}
