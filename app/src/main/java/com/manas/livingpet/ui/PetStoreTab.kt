/*
 * Powered by ALWAYS POSSIBLE
 * Owner: ALWAYS POSSIBLE
 * Layer: UI / Visit Theme Store (550+ Virtualized Grid, Search, Filters & Cute Arc Reactor)
 */
package com.manas.livingpet.ui

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.manas.livingpet.R
import com.manas.livingpet.brain.PetReactionEffect
import com.manas.livingpet.brain.RiveInspectionInfo
import com.manas.livingpet.core.NeonArchetype
import com.manas.livingpet.core.PetAction
import com.manas.livingpet.core.PetStateVector
import com.manas.livingpet.core.PetTarget
import com.manas.livingpet.core.PhotoFxMode
import com.manas.livingpet.core.PreviewViewMode
import com.manas.livingpet.core.ThemeCategory
import com.manas.livingpet.store.PetStoreManager
import com.manas.livingpet.store.StoredPet
import com.manas.livingpet.ui.theme.AmberGlow
import com.manas.livingpet.ui.theme.AmoledBlack
import com.manas.livingpet.ui.theme.CrimsonGlow
import com.manas.livingpet.ui.theme.CyanGlow
import com.manas.livingpet.ui.theme.GlassBorderSubtle
import com.manas.livingpet.ui.theme.GlassSurface
import com.manas.livingpet.ui.theme.GlassSurfaceElevated
import com.manas.livingpet.ui.theme.MintGlow
import com.manas.livingpet.ui.theme.TextMuted
import com.manas.livingpet.ui.theme.TextPrimary
import com.manas.livingpet.ui.theme.TextSecondary
import com.manas.livingpet.widget.WidgetInstanceState
import com.manas.livingpet.widget.WidgetPetRenderer

@Composable
fun IsolatedPetStoreSection(
  target: PetTarget,
  pets: List<StoredPet>,
  activePet: StoredPet,
  petState: PetStateVector,
  statusMessage: String?,
  isErrorStatus: Boolean,
  isImporting: Boolean,
  isImportingCustomSuit: Boolean = false,
  moodColor: Color,
  hasCachedFloatedFrames: (String) -> Boolean,
  onRiveInspected: (RiveInspectionInfo) -> Unit,
  onCapturedFloatedPngDataUrls: (String, List<String>) -> Unit,
  onUploadUris: (List<Uri>) -> Unit,
  onImportCustomSuitPhoto: (Uri, String, PhotoFxMode) -> Unit = { _, _, _ -> },
  onSelectPet: (String) -> Unit,
  onDeletePet: (String) -> Unit,
  favoritePetIds: Set<String> = emptySet(),
  onToggleFavoritePet: (String) -> Unit = {},
  showTargetToggle: Boolean = false,
  previewViewMode: PreviewViewMode = PreviewViewMode.WIDGET,
  onSelectPreviewMode: (PreviewViewMode) -> Unit = {},
  geminiApiKey: String = "",
  groqApiKey: String = "",
  autoGenerateMissingEmotions: Boolean = false,
  isGeneratingAiPet: Boolean = false,
  onUpdateGeminiApiKey: (String) -> Unit = {},
  onUpdateGroqApiKey: (String) -> Unit = {},
  onToggleAutoGenerateEmotions: (Boolean) -> Unit = {},
  onGenerateAiNeonPet: (String) -> Unit = {},
  widgetInstances: List<WidgetInstanceState> = emptyList(),
  selectedTargetWidgetId: Int? = null,
  onSelectTargetWidget: (Int?) -> Unit = {},
  shareableThemeStatusMessage: String? = null,
  onExportShareableThemes: () -> Unit = {},
  onImportShareableThemes: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  var pendingPhotoUri by remember { mutableStateOf<Uri?>(null) }
  val rivPickerLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
      if (uris.isNotEmpty()) {
        onUploadUris(uris)
      }
    }
  val photoPickerLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
      if (uri != null) {
        pendingPhotoUri = uri
      }
    }

  val isWidgetStore = target == PetTarget.WIDGET
  val storeTitle =
    stringResource(
      if (isWidgetStore) R.string.widget_store_title else R.string.floated_store_title,
    )
  val storeSubtitle =
    stringResource(
      if (isWidgetStore) R.string.widget_store_subtitle else R.string.floated_store_subtitle,
    )
  val activeBadgeLabel =
    stringResource(
      if (isWidgetStore) R.string.badge_widget_active else R.string.badge_floated_active,
    )

  var selectedCategory by rememberSaveable(target.name) { mutableStateOf("ALL") }
  var searchQuery by rememberSaveable(target.name) { mutableStateOf("") }
  var isAiGeneratorExpanded by rememberSaveable(target.name) { mutableStateOf(false) }

  val flagshipStarterIds =
    remember {
      setOf(
        PetStoreManager.BUILT_IN_PET_ID,
        PetStoreManager.BUILT_IN_CYBER_FOX_ID,
        PetStoreManager.MARVEL_CUTE_ARC_REACTOR_ID,
        PetStoreManager.BUILT_IN_PULSE_BOT_ID,
        PetStoreManager.BUILT_IN_CORE_ORB_ID,
        "ironman_mk50_winged_neon",
        "ironman_full_mk50_bleeding_edge_winged",
      )
    }

  val filteredPets =
    remember(pets, favoritePetIds, selectedCategory, searchQuery) {
      val trimmedQuery = searchQuery.trim().lowercase(Locale.US)
      val byCat =
        when (selectedCategory) {
          "FAVORITES" ->
            pets.filter { it.id in favoritePetIds }
          "PACK_FLAGSHIP" ->
            pets.filter { it.id in flagshipStarterIds }
          "STARK_HOLOGRAMS" ->
            pets.filter { pet ->
              pet.neonSpec?.category == ThemeCategory.STARK_HOLOGRAMS.name ||
                pet.neonSpec?.archetype == NeonArchetype.STARK_HOLOGRAM_3D.name ||
                pet.id.startsWith("holo_")
            }
          "IRON_MAN_FULL_SUITS" ->
            pets.filter { pet ->
              pet.neonSpec?.category == ThemeCategory.IRON_MAN_FULL_SUITS.name ||
                pet.neonSpec?.archetype == NeonArchetype.IRON_MAN_FULL_BODY.name ||
                pet.id.startsWith("ironman_full_")
            }
          "IRON_MAN_ARMORY" ->
            pets.filter { pet ->
              pet.neonSpec?.category == ThemeCategory.IRON_MAN_ARMORY.name ||
                pet.id.startsWith("ironman_suit_") ||
                pet.id.startsWith("ironman_gadget_")
            }
          "CUTE_ATTITUDE" ->
            pets.filter { pet ->
              val spec = pet.neonSpec
              spec?.category == ThemeCategory.CUTE_ATTITUDE.name ||
                spec?.personality in setOf("CUTE", "CHIBI", "SASSY", "SMUG", "ATTITUDE") ||
                pet.id == PetStoreManager.MARVEL_CUTE_ARC_REACTOR_ID
            }
          "MARVEL_VERSE" ->
            pets.filter { pet ->
              val cat = pet.neonSpec?.category
              cat == ThemeCategory.MARVEL_VERSE.name ||
                cat == ThemeCategory.IRON_MAN_ARMORY.name ||
                cat == ThemeCategory.IRON_MAN_FULL_SUITS.name ||
                cat == ThemeCategory.STARK_HOLOGRAMS.name ||
                pet.id.startsWith("marvel_") ||
                pet.id.startsWith("ironman_") ||
                pet.id.startsWith("holo_")
            }
          "WIZARDING" ->
            pets.filter { it.neonSpec?.category == ThemeCategory.WIZARDING.name }
          "SCI_FI" ->
            pets.filter { it.neonSpec?.category == ThemeCategory.SCI_FI.name }
          "ANIMALS" ->
            pets.filter { pet ->
              val cat = pet.neonSpec?.category
              cat == ThemeCategory.ANIMALS.name || cat == ThemeCategory.CUTE_ATTITUDE.name
            }
          "MYTHIC" ->
            pets.filter { it.neonSpec?.category == ThemeCategory.MYTHIC.name }
          "AI_CREATED" ->
            pets.filter { !it.isBuiltIn }
          else -> pets
        }
      if (trimmedQuery.isBlank()) {
        byCat
      } else {
        byCat.filter { pet ->
          pet.name.lowercase(Locale.US).contains(trimmedQuery) ||
            (pet.neonSpec?.archetype?.lowercase(Locale.US)?.contains(trimmedQuery) == true) ||
            (pet.neonSpec?.personality?.lowercase(Locale.US)?.contains(trimmedQuery) == true) ||
            (pet.neonSpec?.category?.lowercase(Locale.US)?.contains(trimmedQuery) == true) ||
            (pet.neonSpec?.chassisType?.lowercase(Locale.US)?.contains(trimmedQuery) == true) ||
            (pet.neonSpec?.reactorShape?.lowercase(Locale.US)?.contains(trimmedQuery) == true)
        }
      }
    }

  val counts =
    remember(pets, favoritePetIds) {
      mapOf(
        "ALL" to pets.size,
        "FAVORITES" to pets.count { it.id in favoritePetIds },
        "PACK_FLAGSHIP" to pets.count { it.id in flagshipStarterIds },
        "STARK_HOLOGRAMS" to
          pets.count { p ->
            p.neonSpec?.category == ThemeCategory.STARK_HOLOGRAMS.name ||
              p.neonSpec?.archetype == NeonArchetype.STARK_HOLOGRAM_3D.name ||
              p.id.startsWith("holo_")
          },
        "IRON_MAN_FULL_SUITS" to
          pets.count { p ->
            p.neonSpec?.category == ThemeCategory.IRON_MAN_FULL_SUITS.name ||
              p.neonSpec?.archetype == NeonArchetype.IRON_MAN_FULL_BODY.name ||
              p.id.startsWith("ironman_full_")
          },
        "IRON_MAN_ARMORY" to
          pets.count { p ->
            p.neonSpec?.category == ThemeCategory.IRON_MAN_ARMORY.name ||
              p.id.startsWith("ironman_suit_") ||
              p.id.startsWith("ironman_gadget_")
          },
        "CUTE_ATTITUDE" to
          pets.count { p ->
            p.neonSpec?.category == ThemeCategory.CUTE_ATTITUDE.name ||
              p.neonSpec?.personality in setOf("CUTE", "CHIBI", "SASSY", "SMUG", "ATTITUDE") ||
              p.id == PetStoreManager.MARVEL_CUTE_ARC_REACTOR_ID
          },
        "MARVEL_VERSE" to
          pets.count { p ->
            val cat = p.neonSpec?.category
            cat == ThemeCategory.MARVEL_VERSE.name ||
              cat == ThemeCategory.IRON_MAN_ARMORY.name ||
              cat == ThemeCategory.IRON_MAN_FULL_SUITS.name ||
              cat == ThemeCategory.STARK_HOLOGRAMS.name ||
              p.id.startsWith("marvel_") ||
              p.id.startsWith("ironman_") ||
              p.id.startsWith("holo_")
          },
        "WIZARDING" to pets.count { it.neonSpec?.category == ThemeCategory.WIZARDING.name },
        "SCI_FI" to pets.count { it.neonSpec?.category == ThemeCategory.SCI_FI.name },
        "ANIMALS" to
          pets.count { p ->
            val c = p.neonSpec?.category
            c == ThemeCategory.ANIMALS.name || c == ThemeCategory.CUTE_ATTITUDE.name
          },
        "MYTHIC" to pets.count { it.neonSpec?.category == ThemeCategory.MYTHIC.name },
        "AI_CREATED" to pets.count { !it.isBuiltIn },
      )
    }

  val featuredCuteArc =
    remember(pets) { pets.firstOrNull { it.id == PetStoreManager.MARVEL_CUTE_ARC_REACTOR_ID } }

  // Background 144x144 PNG capture stage strictly for Floated Mode custom .riv cards
  val petNeedingCapture =
    if (!isWidgetStore) {
      if (activePet.isRivPet && !hasCachedFloatedFrames(activePet.id)) {
        activePet
      } else {
        pets.firstOrNull { it.isRivPet && !hasCachedFloatedFrames(it.id) }
      }
    } else {
      null
    }

  Box(modifier = modifier.fillMaxSize()) {
    LazyVerticalGrid(
      columns = GridCells.Fixed(2),
      modifier = Modifier.fillMaxSize().testTag("grid_visit_theme_store"),
      contentPadding = PaddingValues(bottom = 16.dp),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      item(span = { GridItemSpan(2) }, key = "store_header") {
        LiquidGlassCard(accentGlow = moodColor.copy(alpha = 0.55f)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              SectionTitle(storeTitle)
              Spacer(modifier = Modifier.height(4.dp))
              Text(
                text = storeSubtitle,
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
              )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Box(
              modifier =
                Modifier.clip(RoundedCornerShape(50))
                  .background(GlassSurface)
                  .border(1.dp, moodColor.copy(alpha = 0.45f), RoundedCornerShape(50))
                  .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
              Text(
                text = "${filteredPets.size}/${pets.size}",
                style = MaterialTheme.typography.labelSmall,
                color = moodColor,
                fontWeight = FontWeight.Bold,
              )
            }
          }

          if (showTargetToggle) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              val isWidgetSelected = previewViewMode == PreviewViewMode.WIDGET
              Surface(
                onClick = { onSelectPreviewMode(PreviewViewMode.WIDGET) },
                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("themes_target_widget"),
                shape = RoundedCornerShape(12.dp),
                color = if (isWidgetSelected) moodColor.copy(alpha = 0.2f) else GlassSurface,
                border = BorderStroke(1.dp, if (isWidgetSelected) moodColor else GlassBorderSubtle),
              ) {
                Box(
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                  contentAlignment = Alignment.Center,
                ) {
                  Text(
                    text = "Widget Themes",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isWidgetSelected) moodColor else TextSecondary,
                    fontWeight = if (isWidgetSelected) FontWeight.Bold else FontWeight.Medium,
                  )
                }
              }
              Surface(
                onClick = { onSelectPreviewMode(PreviewViewMode.FLOATED) },
                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("themes_target_floated"),
                shape = RoundedCornerShape(12.dp),
                color = if (!isWidgetSelected) moodColor.copy(alpha = 0.2f) else GlassSurface,
                border = BorderStroke(1.dp, if (!isWidgetSelected) moodColor else GlassBorderSubtle),
              ) {
                Box(
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                  contentAlignment = Alignment.Center,
                ) {
                  Text(
                    text = "Floated Themes",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (!isWidgetSelected) moodColor else TextSecondary,
                    fontWeight = if (!isWidgetSelected) FontWeight.Bold else FontWeight.Medium,
                  )
                }
              }
            }
          }

          if (isWidgetStore) {
            Spacer(modifier = Modifier.height(10.dp))
            WidgetTargetSelectorRow(
              instances = widgetInstances,
              selectedTargetWidgetId = selectedTargetWidgetId,
              accent = moodColor,
              onSelectTargetWidget = onSelectTargetWidget,
            )
          }

          if (!isWidgetStore) {
            Spacer(modifier = Modifier.height(12.dp))
            Button(
              onClick = { rivPickerLauncher.launch(arrayOf("*/*")) },
              enabled = !isImporting,
              modifier =
                Modifier.fillMaxWidth()
                  .minimumInteractiveComponentSize()
                  .testTag("btn_upload_floated_store"),
              shape = RoundedCornerShape(16.dp),
              colors =
                ButtonDefaults.buttonColors(
                  containerColor = CyanGlow,
                  contentColor = AmoledBlack,
                ),
            ) {
              if (isImporting) {
                CircularProgressIndicator(
                  modifier = Modifier.size(18.dp),
                  strokeWidth = 2.dp,
                  color = AmoledBlack,
                )
              } else {
                Icon(
                  imageVector = Icons.Filled.AddCircleOutline,
                  contentDescription = null,
                  modifier = Modifier.size(20.dp),
                )
              }
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text =
                  if (isImporting) "Validating RIVE binaries..."
                  else stringResource(R.string.btn_upload_floated_store),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
              )
            }
          }

          Spacer(modifier = Modifier.height(10.dp))
          OutlinedButton(
            onClick = { photoPickerLauncher.launch(arrayOf("image/*")) },
            enabled = !isImportingCustomSuit,
            modifier =
              Modifier.fillMaxWidth()
                .minimumInteractiveComponentSize()
                .testTag("btn_import_custom_suit_photo"),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, CyanGlow.copy(alpha = 0.72f)),
            colors =
              ButtonDefaults.outlinedButtonColors(
                containerColor = GlassSurface,
                contentColor = CyanGlow,
              ),
          ) {
            if (isImportingCustomSuit) {
              CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = CyanGlow,
              )
            } else {
              Icon(
                imageVector = Icons.Filled.AddPhotoAlternate,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
              )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text =
                if (isImportingCustomSuit) "Processing Suit Photo FX..."
                else stringResource(R.string.btn_import_custom_suit_photo),
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.Bold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }

          Spacer(modifier = Modifier.height(10.dp))
          Row(
            modifier = Modifier.fillMaxWidth().testTag("shareable_themes_row"),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedButton(
              onClick = onExportShareableThemes,
              modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("btn_share_export_themes"),
              shape = RoundedCornerShape(14.dp),
              border = BorderStroke(1.dp, CyanGlow.copy(alpha = 0.55f)),
              colors = ButtonDefaults.outlinedButtonColors(containerColor = GlassSurface, contentColor = CyanGlow),
            ) {
              Text(
                text = stringResource(R.string.btn_share_export_themes),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
            OutlinedButton(
              onClick = onImportShareableThemes,
              modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("btn_share_import_themes"),
              shape = RoundedCornerShape(14.dp),
              border = BorderStroke(1.dp, GlassBorderSubtle),
              colors = ButtonDefaults.outlinedButtonColors(containerColor = GlassSurface, contentColor = TextPrimary),
            ) {
              Text(
                text = stringResource(R.string.btn_share_import_themes),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
          if (!shareableThemeStatusMessage.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
              text = shareableThemeStatusMessage,
              style = MaterialTheme.typography.labelSmall,
              color = CyanGlow,
              modifier = Modifier.testTag("shareable_theme_status"),
            )
          }

          if (!statusMessage.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(10.dp))
            val bannerColor = if (isErrorStatus) CrimsonGlow else CyanGlow
            Box(
              modifier =
                Modifier.fillMaxWidth()
                  .clip(RoundedCornerShape(12.dp))
                  .background(bannerColor.copy(alpha = 0.12f))
                  .border(1.dp, bannerColor.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                  .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
              Text(
                text = statusMessage,
                style = MaterialTheme.typography.labelSmall,
                color = bannerColor,
              )
            }
          }
        }
      }

      if (featuredCuteArc != null &&
        searchQuery.isBlank() &&
        (selectedCategory == "ALL" || selectedCategory == "MARVEL_VERSE" || selectedCategory == "CUTE_ATTITUDE")
      ) {
        item(span = { GridItemSpan(2) }, key = "featured_cute_arc_banner") {
          FeaturedCuteArcReactorBanner(
            pet = featuredCuteArc,
            petState = petState,
            isActive = featuredCuteArc.id == activePet.id,
            transparentBackdrop = !isWidgetStore,
            onSelect = { onSelectPet(featuredCuteArc.id) },
          )
        }
      }

      if (isWidgetStore) {
        item(span = { GridItemSpan(2) }, key = "widget_ai_generator") {
          ExpandableWidgetAiGeneratorCard(
            expanded = isAiGeneratorExpanded,
            onToggleExpand = { isAiGeneratorExpanded = !isAiGeneratorExpanded },
            geminiApiKey = geminiApiKey,
            groqApiKey = groqApiKey,
            autoGenerateMissingEmotions = autoGenerateMissingEmotions,
            isGeneratingAiPet = isGeneratingAiPet,
            moodColor = moodColor,
            onUpdateGeminiApiKey = onUpdateGeminiApiKey,
            onUpdateGroqApiKey = onUpdateGroqApiKey,
            onToggleAutoGenerateEmotions = onToggleAutoGenerateEmotions,
            onGenerateAiNeonPet = onGenerateAiNeonPet,
          )
        }
      }

      item(span = { GridItemSpan(2) }, key = "search_and_filters") {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = {
              Text(
                text = stringResource(R.string.store_search_hint),
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
              )
            },
            leadingIcon = {
              Icon(
                imageVector = Icons.Filled.Search,
                contentDescription = null,
                tint = CyanGlow,
                modifier = Modifier.size(18.dp),
              )
            },
            trailingIcon = {
              if (searchQuery.isNotEmpty()) {
                IconButton(
                  onClick = { searchQuery = "" },
                  modifier = Modifier.minimumInteractiveComponentSize().testTag("btn_clear_store_search"),
                ) {
                  Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Clear search",
                    tint = TextSecondary,
                  )
                }
              }
            },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = TextPrimary),
            colors =
              OutlinedTextFieldDefaults.colors(
                focusedBorderColor = CyanGlow,
                unfocusedBorderColor = GlassBorderSubtle,
                focusedContainerColor = GlassSurface,
                unfocusedContainerColor = GlassSurface,
              ),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().testTag("input_store_search"),
          )

          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).testTag("curated_packs_row"),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            StoreFilterChip(
              label = "Pack: Flagship Starters",
              selected = selectedCategory == "PACK_FLAGSHIP",
              accent = MintGlow,
              testTag = "pack_flagship_starters",
              onClick = {
                selectedCategory = if (selectedCategory == "PACK_FLAGSHIP") "ALL" else "PACK_FLAGSHIP"
              },
            )
            StoreFilterChip(
              label = "Pack: Iron Man Suits",
              selected = selectedCategory == "IRON_MAN_FULL_SUITS",
              accent = AmberGlow,
              testTag = "pack_iron_man_suits",
              onClick = {
                selectedCategory = if (selectedCategory == "IRON_MAN_FULL_SUITS") "ALL" else "IRON_MAN_FULL_SUITS"
              },
            )
            StoreFilterChip(
              label = "Pack: Stark Holograms",
              selected = selectedCategory == "STARK_HOLOGRAMS",
              accent = CyanGlow,
              testTag = "pack_stark_holograms",
              onClick = {
                selectedCategory = if (selectedCategory == "STARK_HOLOGRAMS") "ALL" else "STARK_HOLOGRAMS"
              },
            )
            StoreFilterChip(
              label = "Pack: Cute & Attitude",
              selected = selectedCategory == "CUTE_ATTITUDE",
              accent = Color(0xFFFF4D9D),
              testTag = "pack_cute_companions",
              onClick = {
                selectedCategory = if (selectedCategory == "CUTE_ATTITUDE") "ALL" else "CUTE_ATTITUDE"
              },
            )
          }

          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            StoreFilterChip(
              label = "All (${counts["ALL"] ?: pets.size})",
              selected = selectedCategory == "ALL",
              accent = CyanGlow,
              testTag = "filter_store_all",
              onClick = { selectedCategory = "ALL" },
            )
            StoreFilterChip(
              label = "${stringResource(R.string.filter_store_favorites)} (${counts["FAVORITES"] ?: 0})",
              selected = selectedCategory == "FAVORITES",
              accent = CrimsonGlow,
              testTag = "filter_store_favorites",
              onClick = { selectedCategory = "FAVORITES" },
            )
            StoreFilterChip(
              label = "${stringResource(R.string.filter_stark_holograms)} (${counts["STARK_HOLOGRAMS"] ?: 0})",
              selected = selectedCategory == "STARK_HOLOGRAMS",
              accent = CyanGlow,
              testTag = "filter_store_stark_holograms",
              onClick = { selectedCategory = "STARK_HOLOGRAMS" },
            )
            StoreFilterChip(
              label = "Iron Man Full Suits (${counts["IRON_MAN_FULL_SUITS"] ?: 0})",
              selected = selectedCategory == "IRON_MAN_FULL_SUITS",
              accent = AmberGlow,
              testTag = "filter_store_iron_man_full_suits",
              onClick = { selectedCategory = "IRON_MAN_FULL_SUITS" },
            )
            StoreFilterChip(
              label = "Iron Man Armory (${counts["IRON_MAN_ARMORY"] ?: 0})",
              selected = selectedCategory == "IRON_MAN_ARMORY",
              accent = CrimsonGlow,
              testTag = "filter_store_iron_man_armory",
              onClick = { selectedCategory = "IRON_MAN_ARMORY" },
            )
            StoreFilterChip(
              label = "Marvel Verse (${counts["MARVEL_VERSE"] ?: 0})",
              selected = selectedCategory == "MARVEL_VERSE",
              accent = AmberGlow,
              testTag = "filter_store_marvel",
              onClick = { selectedCategory = "MARVEL_VERSE" },
            )
            StoreFilterChip(
              label = "Cute & Attitude (${counts["CUTE_ATTITUDE"] ?: 0})",
              selected = selectedCategory == "CUTE_ATTITUDE",
              accent = Color(0xFFFF4D9D),
              testTag = "filter_store_cute",
              onClick = { selectedCategory = "CUTE_ATTITUDE" },
            )
            StoreFilterChip(
              label = "Wizarding (${counts["WIZARDING"] ?: 0})",
              selected = selectedCategory == "WIZARDING",
              accent = Color(0xFF9D7CFF),
              testTag = "filter_store_wizarding",
              onClick = { selectedCategory = "WIZARDING" },
            )
            StoreFilterChip(
              label = "Sci-Fi (${counts["SCI_FI"] ?: 0})",
              selected = selectedCategory == "SCI_FI",
              accent = Color(0xFF00FFA3),
              testTag = "filter_store_scifi",
              onClick = { selectedCategory = "SCI_FI" },
            )
            StoreFilterChip(
              label = "Animals (${counts["ANIMALS"] ?: 0})",
              selected = selectedCategory == "ANIMALS",
              accent = CyanGlow,
              testTag = "filter_store_animals",
              onClick = { selectedCategory = "ANIMALS" },
            )
            StoreFilterChip(
              label = "Mythic (${counts["MYTHIC"] ?: 0})",
              selected = selectedCategory == "MYTHIC",
              accent = Color(0xFFFF8C00),
              testTag = "filter_store_mythic",
              onClick = { selectedCategory = "MYTHIC" },
            )
            StoreFilterChip(
              label = "AI Created (${counts["AI_CREATED"] ?: 0})",
              selected = selectedCategory == "AI_CREATED",
              accent = moodColor,
              testTag = "filter_store_ai",
              onClick = { selectedCategory = "AI_CREATED" },
            )
          }
        }
      }

      if (filteredPets.isEmpty()) {
        item(span = { GridItemSpan(2) }, key = "empty_search_state") {
          LiquidGlassCard(accentGlow = GlassBorderSubtle) {
            Text(
              text = "No themes match \"$searchQuery\" in this filter.",
              style = MaterialTheme.typography.bodyMedium,
              color = TextSecondary,
            )
          }
        }
      } else {
        items(
          items = filteredPets,
          key = { "${target.name}_${it.id}" },
        ) { pet ->
          IsolatedStorePetCard(
            target = target,
            pet = pet,
            isActive = pet.id == activePet.id,
            isFavorite = pet.id in favoritePetIds,
            activeBadgeLabel = activeBadgeLabel,
            petState = petState,
            modifier = Modifier.fillMaxWidth(),
            onSelect = { onSelectPet(pet.id) },
            onToggleFavorite = { onToggleFavoritePet(pet.id) },
            onDelete = { onDeletePet(pet.id) },
          )
        }
      }

      item(span = { GridItemSpan(2) }, key = "store_footer") {
        Column(modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
          AlwaysPossibleFooterBadge(accentColor = moodColor)
        }
      }
    }

    if (petNeedingCapture != null) {
      Box(modifier = Modifier.size(144.dp).alpha(0.01f)) {
        key("${target.name}_${petNeedingCapture.id}") {
          RiveWebPetView(
            pet = petNeedingCapture,
            petState = petState,
            activeReaction = PetReactionEffect.NONE,
            shouldCaptureFrames = true,
            transparentBackground = true,
            onRiveInspected = onRiveInspected,
            onFramesCaptured = onCapturedFloatedPngDataUrls,
            onLoadError = {},
            modifier = Modifier.size(144.dp),
          )
        }
      }
    }

    pendingPhotoUri?.let { chosenUri ->
      ImportSuitPhotoDialog(
        sourceUri = chosenUri,
        onDismiss = { pendingPhotoUri = null },
        onConfirm = { suitName, mode ->
          pendingPhotoUri = null
          onImportCustomSuitPhoto(chosenUri, suitName, mode)
        },
      )
    }
  }
}

@Composable
private fun FeaturedCuteArcReactorBanner(
  pet: StoredPet,
  petState: PetStateVector,
  isActive: Boolean,
  transparentBackdrop: Boolean,
  onSelect: () -> Unit,
) {
  Surface(
    onClick = onSelect,
    modifier = Modifier.fillMaxWidth().testTag("banner_featured_cute_arc_reactor"),
    shape = RoundedCornerShape(24.dp),
    color = GlassSurfaceElevated,
    border = BorderStroke(if (isActive) 1.5.dp else 1.dp, CyanGlow.copy(alpha = 0.65f)),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(
        modifier =
          Modifier.size(84.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(AmoledBlack)
            .border(1.dp, CyanGlow.copy(alpha = 0.45f), RoundedCornerShape(16.dp)),
        contentAlignment = Alignment.Center,
      ) {
        ProceduralPetView(
          petState = petState,
          activeReaction = PetReactionEffect.NONE,
          transparentBackground = transparentBackdrop,
          petId = pet.id,
          frameCount = pet.widgetFrameCount,
          neonSpec = pet.neonSpec,
          modifier = Modifier.size(76.dp),
        )
      }
      Spacer(modifier = Modifier.width(12.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = stringResource(R.string.featured_cute_arc_badge),
          style = MaterialTheme.typography.labelSmall,
          color = AmberGlow,
          fontWeight = FontWeight.Bold,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
          text = stringResource(R.string.featured_cute_arc_title),
          style = MaterialTheme.typography.titleMedium,
          color = TextPrimary,
          fontWeight = FontWeight.Bold,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
          text = stringResource(R.string.featured_cute_arc_desc),
          style = MaterialTheme.typography.labelSmall,
          color = TextSecondary,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Box(
          modifier =
            Modifier.clip(RoundedCornerShape(50))
              .background(if (isActive) CyanGlow else CyanGlow.copy(alpha = 0.16f))
              .border(1.dp, CyanGlow.copy(alpha = 0.7f), RoundedCornerShape(50))
              .padding(horizontal = 12.dp, vertical = 4.dp)
              .testTag("btn_activate_featured_cute_arc"),
        ) {
          Text(
            text = if (isActive) "ACTIVE NOW" else "ACTIVATE CUTE ARC",
            style = MaterialTheme.typography.labelSmall,
            color = if (isActive) AmoledBlack else CyanGlow,
            fontWeight = FontWeight.Bold,
          )
        }
      }
    }
  }
}

@Composable
private fun ExpandableWidgetAiGeneratorCard(
  expanded: Boolean,
  onToggleExpand: () -> Unit,
  geminiApiKey: String,
  groqApiKey: String,
  autoGenerateMissingEmotions: Boolean,
  isGeneratingAiPet: Boolean,
  moodColor: Color,
  onUpdateGeminiApiKey: (String) -> Unit,
  onUpdateGroqApiKey: (String) -> Unit,
  onToggleAutoGenerateEmotions: (Boolean) -> Unit,
  onGenerateAiNeonPet: (String) -> Unit,
) {
  var promptInput by rememberSaveable { mutableStateOf("") }
  var showGeminiKey by rememberSaveable { mutableStateOf(false) }
  var showGroqKey by rememberSaveable { mutableStateOf(false) }

  LiquidGlassCard(accentGlow = moodColor.copy(alpha = 0.45f)) {
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .minimumInteractiveComponentSize()
          .clickable(onClick = onToggleExpand)
          .testTag("btn_toggle_ai_generator_card"),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(
        modifier = Modifier.weight(1f),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(
          imageVector = Icons.Filled.AutoAwesome,
          contentDescription = null,
          tint = CyanGlow,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Column {
          SectionTitle("AI NEON PET GENERATOR · GEMINI & GROQ")
          Text(
            text =
              if (geminiApiKey.isNotBlank() || groqApiKey.isNotBlank()) "Dual API keys configured · Tap to create"
              else "Create custom 6F pets from text/emoji (offline ready)",
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
          )
        }
      }
      Icon(
        imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
        contentDescription = if (expanded) "Collapse AI Generator" else "Expand AI Generator",
        tint = CyanGlow,
      )
    }

    if (expanded) {
      Spacer(modifier = Modifier.height(10.dp))
      Text(
        text = stringResource(R.string.desc_dual_ai_keys),
        style = MaterialTheme.typography.labelSmall,
        color = TextSecondary,
      )
      Spacer(modifier = Modifier.height(8.dp))

      OutlinedTextField(
        value = geminiApiKey,
        onValueChange = onUpdateGeminiApiKey,
        label = { Text(stringResource(R.string.label_gemini_api_key), style = MaterialTheme.typography.labelSmall) },
        placeholder = { Text(stringResource(R.string.hint_gemini_api_key), style = MaterialTheme.typography.labelSmall, color = TextMuted) },
        singleLine = true,
        visualTransformation = if (showGeminiKey) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = {
          Row(verticalAlignment = Alignment.CenterVertically) {
            if (geminiApiKey.isNotBlank()) {
              IconButton(
                onClick = { onUpdateGeminiApiKey("") },
                modifier = Modifier.minimumInteractiveComponentSize().testTag("btn_store_clear_gemini_key"),
              ) {
                Icon(
                  imageVector = Icons.Filled.Close,
                  contentDescription = "Clear Gemini API key",
                  tint = TextSecondary,
                )
              }
            }
            IconButton(
              onClick = { showGeminiKey = !showGeminiKey },
              modifier = Modifier.minimumInteractiveComponentSize().testTag("toggle_gemini_key_visibility"),
            ) {
              Icon(
                imageVector = if (showGeminiKey) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                contentDescription = if (showGeminiKey) "Hide Gemini API key" else "Show Gemini API key",
                tint = TextSecondary,
              )
            }
          }
        },
        textStyle = MaterialTheme.typography.labelSmall.copy(color = TextPrimary),
        colors =
          OutlinedTextFieldDefaults.colors(
            focusedBorderColor = CyanGlow,
            unfocusedBorderColor = GlassBorderSubtle,
            focusedLabelColor = CyanGlow,
            unfocusedLabelColor = TextMuted,
          ),
        modifier = Modifier.fillMaxWidth().testTag("input_gemini_api_key"),
      )

      Spacer(modifier = Modifier.height(8.dp))

      OutlinedTextField(
        value = groqApiKey,
        onValueChange = onUpdateGroqApiKey,
        label = { Text(stringResource(R.string.label_groq_api_key), style = MaterialTheme.typography.labelSmall) },
        placeholder = { Text(stringResource(R.string.hint_groq_api_key), style = MaterialTheme.typography.labelSmall, color = TextMuted) },
        singleLine = true,
        visualTransformation = if (showGroqKey) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = {
          Row(verticalAlignment = Alignment.CenterVertically) {
            if (groqApiKey.isNotBlank()) {
              IconButton(
                onClick = { onUpdateGroqApiKey("") },
                modifier = Modifier.minimumInteractiveComponentSize().testTag("btn_store_clear_groq_key"),
              ) {
                Icon(
                  imageVector = Icons.Filled.Close,
                  contentDescription = "Clear Groq API key",
                  tint = TextSecondary,
                )
              }
            }
            IconButton(
              onClick = { showGroqKey = !showGroqKey },
              modifier = Modifier.minimumInteractiveComponentSize().testTag("toggle_groq_key_visibility"),
            ) {
              Icon(
                imageVector = if (showGroqKey) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                contentDescription = if (showGroqKey) "Hide Groq API key" else "Show Groq API key",
                tint = TextSecondary,
              )
            }
          }
        },
        textStyle = MaterialTheme.typography.labelSmall.copy(color = TextPrimary),
        colors =
          OutlinedTextFieldDefaults.colors(
            focusedBorderColor = AmberGlow,
            unfocusedBorderColor = GlassBorderSubtle,
            focusedLabelColor = AmberGlow,
            unfocusedLabelColor = TextMuted,
          ),
        modifier = Modifier.fillMaxWidth().testTag("input_groq_api_key"),
      )

      Spacer(modifier = Modifier.height(10.dp))

      Row(
        modifier =
          Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(GlassSurface)
            .border(1.dp, GlassBorderSubtle, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
          Text(
            text = stringResource(R.string.label_auto_generate_emotions),
            style = MaterialTheme.typography.bodyMedium,
            color = TextPrimary,
          )
          Text(
            text = stringResource(R.string.desc_auto_generate_emotions),
            style = MaterialTheme.typography.labelSmall,
            color = if (autoGenerateMissingEmotions) AmberGlow else TextSecondary,
          )
        }
        Switch(
          checked = autoGenerateMissingEmotions,
          onCheckedChange = onToggleAutoGenerateEmotions,
          modifier = Modifier.testTag("switch_auto_generate_emotions"),
          colors =
            SwitchDefaults.colors(
              checkedThumbColor = AmoledBlack,
              checkedTrackColor = CyanGlow,
              uncheckedThumbColor = TextSecondary,
              uncheckedTrackColor = GlassSurfaceElevated,
            ),
        )
      }

      Spacer(modifier = Modifier.height(10.dp))

      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedTextField(
          value = promptInput,
          onValueChange = { promptInput = it },
          label = { Text(stringResource(R.string.label_ai_pet_prompt), style = MaterialTheme.typography.labelSmall) },
          placeholder = { Text(stringResource(R.string.hint_ai_pet_prompt), style = MaterialTheme.typography.labelSmall, color = TextMuted) },
          singleLine = true,
          textStyle = MaterialTheme.typography.bodyMedium.copy(color = TextPrimary),
          colors =
            OutlinedTextFieldDefaults.colors(
              focusedBorderColor = CyanGlow,
              unfocusedBorderColor = GlassBorderSubtle,
              focusedLabelColor = CyanGlow,
              unfocusedLabelColor = TextMuted,
            ),
          modifier = Modifier.weight(1f).testTag("input_ai_pet_prompt"),
        )

        Button(
          onClick = { onGenerateAiNeonPet(promptInput) },
          enabled = !isGeneratingAiPet,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("btn_generate_ai_pet"),
          shape = RoundedCornerShape(14.dp),
          colors = ButtonDefaults.buttonColors(containerColor = CyanGlow, contentColor = AmoledBlack),
        ) {
          if (isGeneratingAiPet) {
            CircularProgressIndicator(
              modifier = Modifier.size(16.dp),
              strokeWidth = 2.dp,
              color = AmoledBlack,
            )
          } else {
            Icon(
              imageVector = Icons.Filled.AutoAwesome,
              contentDescription = null,
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
              text = stringResource(R.string.btn_generate_neon_pet),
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
private fun IsolatedStorePetCard(
  target: PetTarget,
  pet: StoredPet,
  isActive: Boolean,
  isFavorite: Boolean = false,
  activeBadgeLabel: String,
  petState: PetStateVector,
  modifier: Modifier = Modifier,
  onSelect: () -> Unit,
  onToggleFavorite: () -> Unit = {},
  onDelete: () -> Unit,
) {
  val accentColor =
    remember(pet.id) {
      runCatching { Color(android.graphics.Color.parseColor(pet.neonSpec?.primaryHex ?: "#00F0FF")) }
        .getOrDefault(CyanGlow)
    }
  val borderColor = if (isActive) CyanGlow else GlassBorderSubtle
  val keyAction = if (pet.isBuiltIn) petState.currentAction else PetAction.IDLE
  val transparent = target == PetTarget.FLOATED

  val cachedSync =
    remember(pet.id, keyAction, transparent) {
      WidgetPetRenderer.getCachedStoreThumbnail(pet.id, keyAction, transparent)
    }
  val thumbBitmap by
    produceState<Bitmap?>(initialValue = cachedSync, pet.id, pet.thumbPath, keyAction, transparent) {
      if (value == null) {
        value =
          withContext(Dispatchers.Default) {
            WidgetPetRenderer.getOrRenderStoreThumbnail(pet, petState, transparent)
          }
      }
    }

  val tagPrefix = if (target == PetTarget.WIDGET) "widget" else "floated"
  val bankLabel = if (pet.bankFrameCount == 1) "1 frame" else "${pet.bankFrameCount} frames"
  val personalityTag = pet.neonSpec?.personality?.ifBlank { "NEON" } ?: "RIVE"

  Column(
    modifier =
      modifier
        .clip(RoundedCornerShape(20.dp))
        .background(if (isActive) GlassSurfaceElevated else GlassSurface)
        .border(if (isActive) 1.5.dp else 1.dp, borderColor, RoundedCornerShape(20.dp))
        .clickable(onClick = onSelect)
        .padding(12.dp)
        .testTag("${tagPrefix}_pet_card_${pet.id}"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(modifier = Modifier.weight(1f)) {
        if (isActive) {
          Box(
            modifier =
              Modifier.clip(RoundedCornerShape(50))
                .background(CyanGlow.copy(alpha = 0.18f))
                .border(1.dp, CyanGlow.copy(alpha = 0.65f), RoundedCornerShape(50))
                .padding(horizontal = 8.dp, vertical = 2.dp),
          ) {
            Text(
              text = activeBadgeLabel,
              style = MaterialTheme.typography.labelSmall,
              color = CyanGlow,
              fontWeight = FontWeight.Bold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        } else {
          val cat = pet.neonSpec?.category
          val isMarvel =
            cat == ThemeCategory.MARVEL_VERSE.name ||
              cat == ThemeCategory.IRON_MAN_ARMORY.name ||
              cat == ThemeCategory.IRON_MAN_FULL_SUITS.name ||
              cat == ThemeCategory.STARK_HOLOGRAMS.name ||
              pet.id.startsWith("marvel_") ||
              pet.id.startsWith("ironman_") ||
              pet.id.startsWith("holo_")
          val kindLabel =
            if (pet.isRivPet) {
              ".RIV OVERLAY"
            } else {
              personalityTag
            }
          Row(verticalAlignment = Alignment.CenterVertically) {
            Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(accentColor))
            Spacer(modifier = Modifier.width(5.dp))
            Text(
              text = kindLabel,
              style = MaterialTheme.typography.labelSmall,
              color = if (isMarvel) AmberGlow else accentColor.copy(alpha = 0.9f),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }

      Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(
          onClick = onToggleFavorite,
          modifier =
            Modifier.minimumInteractiveComponentSize()
              .testTag("btn_favorite_pet_${pet.id}"),
        ) {
          Icon(
            imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
            contentDescription =
              if (isFavorite) "Remove ${pet.name} from favorites"
              else "Add ${pet.name} to favorites",
            tint = if (isFavorite) CrimsonGlow else TextMuted,
            modifier = Modifier.size(18.dp),
          )
        }

        if (!pet.isBuiltIn) {
          IconButton(
            onClick = onDelete,
            modifier =
              Modifier.minimumInteractiveComponentSize()
                .testTag("btn_delete_${tagPrefix}_pet_${pet.id}"),
          ) {
            Icon(
              imageVector = Icons.Filled.DeleteOutline,
              contentDescription = stringResource(R.string.desc_delete_pet),
              tint = CrimsonGlow,
              modifier = Modifier.size(18.dp),
            )
          }
        }
      }
    }

    Spacer(modifier = Modifier.height(6.dp))

    Box(
      modifier =
        Modifier.fillMaxWidth()
          .height(104.dp)
          .clip(RoundedCornerShape(14.dp))
          .background(AmoledBlack)
          .border(1.dp, accentColor.copy(alpha = 0.25f), RoundedCornerShape(14.dp)),
      contentAlignment = Alignment.Center,
    ) {
      val bmp = thumbBitmap?.takeIf { !it.isRecycled }
      if (bmp != null) {
        Image(
          bitmap = bmp.asImageBitmap(),
          contentDescription = pet.name,
          modifier = Modifier.fillMaxSize().padding(6.dp),
          contentScale = ContentScale.Fit,
        )
      } else {
        Box(
          modifier =
            Modifier.size(44.dp)
              .clip(CircleShape)
              .border(1.5.dp, accentColor.copy(alpha = 0.55f), CircleShape),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Filled.AutoAwesome,
            contentDescription = pet.name,
            tint = accentColor,
            modifier = Modifier.size(20.dp),
          )
        }
      }
      when (pet.neonSpec?.archetype) {
        NeonArchetype.STARK_HOLOGRAM_3D.name -> {
          Box(
            modifier =
              Modifier.align(Alignment.TopStart)
                .padding(6.dp)
                .clip(RoundedCornerShape(50))
                .background(Color(0xD905080D))
                .border(1.dp, CyanGlow.copy(alpha = 0.85f), RoundedCornerShape(50))
                .padding(horizontal = 7.dp, vertical = 2.dp)
                .testTag("${tagPrefix}_hologram_badge_${pet.id}"),
          ) {
            Text(
              text = "3D HOLOGRAM",
              style = MaterialTheme.typography.labelSmall,
              color = CyanGlow,
              fontWeight = FontWeight.Bold,
              maxLines = 1,
            )
          }
        }
        NeonArchetype.CUSTOM_PHOTO_SUIT.name -> {
          Box(
            modifier =
              Modifier.align(Alignment.TopStart)
                .padding(6.dp)
                .clip(RoundedCornerShape(50))
                .background(Color(0xD905080D))
                .border(1.dp, AmberGlow.copy(alpha = 0.85f), RoundedCornerShape(50))
                .padding(horizontal = 7.dp, vertical = 2.dp)
                .testTag("${tagPrefix}_photo_fx_badge_${pet.id}"),
          ) {
            Text(
              text = "CUSTOM PHOTO FX",
              style = MaterialTheme.typography.labelSmall,
              color = AmberGlow,
              fontWeight = FontWeight.Bold,
              maxLines = 1,
            )
          }
        }
        NeonArchetype.IRON_MAN_FULL_BODY.name -> {
          val isWingedFlagship = pet.id == "ironman_mk50_winged_neon"
          Box(
            modifier =
              Modifier.align(Alignment.TopStart)
                .padding(6.dp)
                .clip(RoundedCornerShape(50))
                .background(Color(0xD905080D))
                .border(1.dp, (if (isWingedFlagship) CyanGlow else AmberGlow).copy(alpha = 0.80f), RoundedCornerShape(50))
                .padding(horizontal = 7.dp, vertical = 2.dp)
                .testTag("${tagPrefix}_full_suit_badge_${pet.id}"),
          ) {
            Text(
              text = if (isWingedFlagship) "FLAGSHIP · 6x6 HD" else "6x6 HD FULL SUIT",
              style = MaterialTheme.typography.labelSmall,
              color = if (isWingedFlagship) CyanGlow else AmberGlow,
              fontWeight = FontWeight.Bold,
              maxLines = 1,
            )
          }
        }
      }
      Box(
        modifier =
          Modifier.align(Alignment.BottomEnd)
            .padding(6.dp)
            .clip(RoundedCornerShape(50))
            .background(Color(0xD905080D))
            .border(1.dp, accentColor.copy(alpha = 0.45f), RoundedCornerShape(50))
            .padding(horizontal = 7.dp, vertical = 2.dp)
            .testTag("${tagPrefix}_pet_frames_${pet.id}"),
      ) {
        Text(
          text = bankLabel,
          style = MaterialTheme.typography.labelSmall,
          color = CyanGlow,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
        )
      }
    }

    Spacer(modifier = Modifier.height(8.dp))

    Text(
      text = pet.name,
      style = MaterialTheme.typography.titleMedium,
      color = TextPrimary,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )

    Spacer(modifier = Modifier.height(2.dp))

    val activeSub =
      if (target == PetTarget.WIDGET) {
        "$bankLabel · ${pet.widgetFrameCount}F widget"
      } else {
        if (isActive) "$bankLabel · Overlay Active" else "$bankLabel · Tap to activate"
      }
    Text(
      text = activeSub,
      style = MaterialTheme.typography.labelSmall,
      color = if (isActive) CyanGlow else TextMuted,
      maxLines = 1,
    )
  }
}

@Composable
private fun StoreFilterChip(
  label: String,
  selected: Boolean,
  accent: Color,
  testTag: String,
  onClick: () -> Unit,
) {
  Surface(
    onClick = onClick,
    modifier = Modifier.minimumInteractiveComponentSize().testTag(testTag),
    shape = RoundedCornerShape(50),
    color = if (selected) accent.copy(alpha = 0.20f) else GlassSurface,
    border = BorderStroke(1.dp, if (selected) accent.copy(alpha = 0.8f) else GlassBorderSubtle),
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = if (selected) accent else TextSecondary,
      fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
      maxLines = 1,
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
    )
  }
}

@Composable
private fun ImportSuitPhotoDialog(
  sourceUri: Uri,
  onDismiss: () -> Unit,
  onConfirm: (String, PhotoFxMode) -> Unit,
) {
  val suggestedName =
    remember(sourceUri) {
      val raw = sourceUri.lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.') ?: ""
      val cleaned = raw.replace('_', ' ').replace('-', ' ').trim().take(28)
      cleaned.ifBlank { "Custom Iron Suit" }
    }
  var suitName by rememberSaveable(sourceUri.toString()) { mutableStateOf(suggestedName) }
  var selectedMode by rememberSaveable(sourceUri.toString()) { mutableStateOf(PhotoFxMode.NEON_ALPHA_FX) }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = Color(0xFF0A1018),
    titleContentColor = TextPrimary,
    textContentColor = TextSecondary,
    title = {
      Text(
        text = stringResource(R.string.dialog_import_suit_title),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
      )
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
          value = suitName,
          onValueChange = { suitName = it },
          label = { Text(stringResource(R.string.label_custom_suit_name), style = MaterialTheme.typography.labelSmall) },
          placeholder = { Text(stringResource(R.string.hint_custom_suit_name), style = MaterialTheme.typography.labelSmall, color = TextMuted) },
          singleLine = true,
          textStyle = MaterialTheme.typography.bodyMedium.copy(color = TextPrimary),
          colors =
            OutlinedTextFieldDefaults.colors(
              focusedBorderColor = CyanGlow,
              unfocusedBorderColor = GlassBorderSubtle,
              focusedLabelColor = CyanGlow,
              unfocusedLabelColor = TextMuted,
            ),
          modifier = Modifier.fillMaxWidth().testTag("input_custom_suit_name"),
        )

        PhotoFxMode.entries.forEach { mode ->
          val isSelected = selectedMode == mode
          val titleRes =
            when (mode) {
              PhotoFxMode.NEON_ALPHA_FX -> R.string.fx_mode_neon_alpha_title
              PhotoFxMode.STARK_HOLOGRAM_FX -> R.string.fx_mode_stark_holo_title
              PhotoFxMode.HD_SUIT_HUD_FX -> R.string.fx_mode_hd_hud_title
            }
          val descRes =
            when (mode) {
              PhotoFxMode.NEON_ALPHA_FX -> R.string.fx_mode_neon_alpha_desc
              PhotoFxMode.STARK_HOLOGRAM_FX -> R.string.fx_mode_stark_holo_desc
              PhotoFxMode.HD_SUIT_HUD_FX -> R.string.fx_mode_hd_hud_desc
            }
          val accent =
            when (mode) {
              PhotoFxMode.NEON_ALPHA_FX -> Color(0xFFFF1E2D)
              PhotoFxMode.STARK_HOLOGRAM_FX -> CyanGlow
              PhotoFxMode.HD_SUIT_HUD_FX -> AmberGlow
            }
          Surface(
            onClick = { selectedMode = mode },
            shape = RoundedCornerShape(14.dp),
            color = if (isSelected) accent.copy(alpha = 0.14f) else GlassSurface,
            border = BorderStroke(1.dp, if (isSelected) accent else GlassBorderSubtle),
            modifier = Modifier.fillMaxWidth().testTag("fx_mode_card_${mode.name}"),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              RadioButton(
                selected = isSelected,
                onClick = { selectedMode = mode },
                colors = RadioButtonDefaults.colors(selectedColor = accent, unselectedColor = TextMuted),
              )
              Spacer(modifier = Modifier.width(6.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = stringResource(titleRes),
                  style = MaterialTheme.typography.labelMedium,
                  fontWeight = FontWeight.Bold,
                  color = if (isSelected) accent else TextPrimary,
                )
                Text(
                  text = stringResource(descRes),
                  style = MaterialTheme.typography.labelSmall,
                  color = TextSecondary,
                )
              }
            }
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = { onConfirm(suitName.trim().ifBlank { "Custom Iron Suit" }, selectedMode) },
        modifier = Modifier.minimumInteractiveComponentSize().testTag("btn_confirm_import_suit"),
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(containerColor = CyanGlow, contentColor = AmoledBlack),
      ) {
        Text(
          text = stringResource(R.string.btn_import_create_suit),
          style = MaterialTheme.typography.labelMedium,
          fontWeight = FontWeight.Bold,
        )
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.minimumInteractiveComponentSize().testTag("btn_cancel_import_suit"),
      ) {
        Text(text = "Cancel", color = TextSecondary)
      }
    },
  )
}
