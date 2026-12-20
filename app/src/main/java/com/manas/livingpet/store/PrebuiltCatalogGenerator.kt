/*
 * Powered by ALWAYS POSSIBLE
 * Owner: ALWAYS POSSIBLE
 * Layer: Data & Storage / 520+ Prebuilt Theme Store Catalog Generator
 */
package com.manas.livingpet.store

import com.manas.livingpet.core.NeonArchetype
import com.manas.livingpet.core.NeonPetSpec
import com.manas.livingpet.core.PetAction
import com.manas.livingpet.core.PetTarget
import com.manas.livingpet.core.ThemeCategory
import com.manas.livingpet.core.WidgetFrameLimits
import java.util.Locale
import kotlin.math.abs

/**
 * Powered by ALWAYS POSSIBLE — Generates 540+ unique, deterministic prebuilt neon themes
 * (`Cute & Attitude Animals`, `Marvel Verse` featuring #1 `Cute Arc Reactor`, `Wizarding`,
 * `Sci-Fi & Gadgets`, and `Mythic & Cosmic`), lazily rendered without any startup disk PNG churn.
 */
object PrebuiltCatalogGenerator {

  private data class Palette(val label: String, val primary: String, val accent: String, val glow: String)
  private data class Trait(val label: String, val personality: String, val eyeStyle: String, val motion: String)
  private data class AnimalTemplate(val slug: String, val noun: String, val arch: NeonArchetype, val crown: String, val altNoun: String)
  private data class NamedSeed(
    val id: String,
    val name: String,
    val category: ThemeCategory,
    val arch: NeonArchetype,
    val crown: String,
    val personality: String,
    val palette: Palette,
    val eyeStyle: String = "CUTE_KAWAII",
    val motion: String = "FLOAT_BREATHE",
    val chassisType: String = "STANDARD_SLIM",
    val reactorShape: String = "CIRCLE",
  )

  private val NEON_PALETTES =
    listOf(
      Palette("Cyan", "#00F0FF", "#7C4DFF", "#00E5FF"),
      Palette("Sakura", "#FF4D9D", "#00F0FF", "#FF5C8A"),
      Palette("Solar", "#FFB800", "#FF3355", "#FFD600"),
      Palette("Mint", "#00FFA3", "#00E5FF", "#00FF88"),
      Palette("Crimson", "#FF3355", "#FFB800", "#FF1744"),
      Palette("Violet", "#9D7CFF", "#00F0FF", "#B388FF"),
      Palette("Frost", "#E0F7FA", "#6BA6FF", "#00F0FF"),
      Palette("Cobalt", "#40C4FF", "#00FFA3", "#2979FF"),
      Palette("Amber", "#FF8C00", "#FFD600", "#FFB800"),
      Palette("Plasma", "#FF2A85", "#9D7CFF", "#00F0FF"),
    )

  private val CUTE_ATTITUDE_TRAITS =
    listOf(
      Trait("Cute", "CUTE", "CUTE_KAWAII", "FLOAT_BREATHE"),
      Trait("Sassy", "SASSY", "SASSY_WINK", "ENERGETIC_BOUNCE"),
      Trait("Boss", "BOSS", "BOSS_VISOR", "PULSE_ORBIT"),
      Trait("Sleepy", "SLEEPY", "SLEEPY_DROWSY", "FLOAT_BREATHE"),
      Trait("Chibi", "CHIBI", "CUTE_KAWAII", "ENERGETIC_BOUNCE"),
      Trait("Smug", "SMUG", "SASSY_WINK", "FLOAT_BREATHE"),
      Trait("Attitude", "ATTITUDE", "SHARP_SLIT", "ENERGETIC_BOUNCE"),
      Trait("Fierce", "FIERCE", "SHARP_SLIT", "PULSE_ORBIT"),
      Trait("Cosmic", "CUTE", "CYBER_OVAL", "PULSE_ORBIT"),
    )

  fun buildAll(): List<StoredPet> {
    val all = ArrayList<StoredPet>(600)
    val usedIds = HashSet<String>(700)
    val usedNames = HashSet<String>(700)

    fun addUnique(pet: StoredPet) {
      if (usedIds.add(pet.id) && usedNames.add(pet.name.lowercase(Locale.US))) {
        all.add(pet)
      }
    }

    // 1. Featured #1: Cute Arc Reactor at index 0
    addUnique(
      makePet(
        id = PetStoreManager.MARVEL_CUTE_ARC_REACTOR_ID,
        name = "Cute Arc Reactor",
        category = ThemeCategory.MARVEL_VERSE,
        arch = NeonArchetype.ARC_REACTOR,
        primaryHex = "#00F0FF",
        accentHex = "#40C4FF",
        glowHex = "#00E5FF",
        eyeStyle = "CUTE_KAWAII",
        crownStyle = "CUTE_ARC_REACTOR",
        motionStyle = "PULSE_ORBIT",
        personality = "CUTE",
        seed = 1001,
      ),
    )

    // 2. Preserve all canonical 34 original IDs for 100% compatibility
    canonicalClassicAndMarvelEntries().forEach { addUnique(it) }

    // 2b. Dedicated Iron Man Armory Pack (25+ Suits + 25+ Gadgets & Tech Systems = 50+ items)
    ironManArmorySeedCatalog().forEachIndexed { idx, s ->
      addUnique(
        makePet(
          id = s.id,
          name = s.name,
          category = ThemeCategory.IRON_MAN_ARMORY,
          arch = s.arch,
          primaryHex = s.palette.primary,
          accentHex = s.palette.accent,
          glowHex = s.palette.glow,
          eyeStyle = s.eyeStyle,
          crownStyle = s.crown,
          motionStyle = s.motion,
          personality = s.personality,
          seed = 1500 + idx,
        ),
      )
    }

    // 2c. Full-Body Iron Man Armor Roster (42 Head-to-Toe Suits optimized for 6x6 & large widgets)
    ironManFullSuitSeedCatalog().forEachIndexed { idx, s ->
      addUnique(
        makePet(
          id = s.id,
          name = s.name,
          category = ThemeCategory.IRON_MAN_FULL_SUITS,
          arch = s.arch,
          primaryHex = s.palette.primary,
          accentHex = s.palette.accent,
          glowHex = s.palette.glow,
          eyeStyle = s.eyeStyle,
          crownStyle = s.crown,
          motionStyle = s.motion,
          personality = s.personality,
          seed = 1750 + idx,
          chassisType = s.chassisType,
          reactorShape = s.reactorShape,
        ),
      )
    }

    // 2d. Movie-Grade 3D Stark Hologram Themes (MK-85 Lab 3D, Exploded Schematic, J.A.R.V.I.S. Gimbal)
    addUnique(
      makePet(
        id = "holo_mk85_lab_3d",
        name = "MK-85 3D Lab Hologram",
        category = ThemeCategory.STARK_HOLOGRAMS,
        arch = NeonArchetype.STARK_HOLOGRAM_3D,
        primaryHex = "#00F2FF",
        accentHex = "#40C4FF",
        glowHex = "#00E5FF",
        eyeStyle = "CYBER_OVAL",
        crownStyle = "HOLO_MK85_LAB",
        motionStyle = "PULSE_ORBIT",
        personality = "HOLOGRAM",
        seed = 1891,
        chassisType = "HOLO_MK85_MESH",
        reactorShape = "HEX_NANO",
      ),
    )
    addUnique(
      makePet(
        id = "holo_exploded_schematic_3d",
        name = "Exploded Suit Schematic Hologram",
        category = ThemeCategory.STARK_HOLOGRAMS,
        arch = NeonArchetype.STARK_HOLOGRAM_3D,
        primaryHex = "#00F2FF",
        accentHex = "#FFB800",
        glowHex = "#00F2FF",
        eyeStyle = "VISOR_BAR",
        crownStyle = "HOLO_EXPLODED_SCHEMATIC",
        motionStyle = "PULSE_ORBIT",
        personality = "SCHEMATIC",
        seed = 1892,
        chassisType = "HOLO_EXPLODED_SCHEMATIC",
        reactorShape = "CIRCLE",
      ),
    )
    addUnique(
      makePet(
        id = "holo_jarvis_arc_gimbal_3d",
        name = "J.A.R.V.I.S. 3D Arc Gimbal Hologram",
        category = ThemeCategory.STARK_HOLOGRAMS,
        arch = NeonArchetype.STARK_HOLOGRAM_3D,
        primaryHex = "#00F2FF",
        accentHex = "#FFB800",
        glowHex = "#40C4FF",
        eyeStyle = "CYBER_OVAL",
        crownStyle = "HOLO_JARVIS_GIMBAL",
        motionStyle = "PULSE_ORBIT",
        personality = "J.A.R.V.I.S.",
        seed = 1893,
        chassisType = "HOLO_JARVIS_GIMBAL",
        reactorShape = "TRIANGLE",
      ),
    )

    // 3. Expand Marvel-Verse & Heroic Tech (110+ total Marvel items)
    marvelSeedCatalog().forEachIndexed { idx, s ->
      addUnique(
        makePet(
          id = s.id,
          name = s.name,
          category = ThemeCategory.MARVEL_VERSE,
          arch = s.arch,
          primaryHex = s.palette.primary,
          accentHex = s.palette.accent,
          glowHex = s.palette.glow,
          eyeStyle = s.eyeStyle,
          crownStyle = s.crown,
          motionStyle = s.motion,
          personality = s.personality,
          seed = 2000 + idx,
        ),
      )
    }

    // Generate Marvel trait/color editions until Marvel count >= 112
    val marvelBaseConcepts = marvelExpansionConcepts()
    var marvelIdx = 0
    while (all.count { it.neonSpec?.category == ThemeCategory.MARVEL_VERSE.name } < 112) {
      val base = marvelBaseConcepts[marvelIdx % marvelBaseConcepts.size]
      val trait = CUTE_ATTITUDE_TRAITS[(marvelIdx / marvelBaseConcepts.size) % CUTE_ATTITUDE_TRAITS.size]
      val pal = NEON_PALETTES[(marvelIdx * 3 + 1) % NEON_PALETTES.size]
      val name = "${trait.label} ${base.name}"
      val id = "marvel_${slugify(name)}_${marvelIdx}"
      addUnique(
        makePet(
          id = id,
          name = name,
          category = ThemeCategory.MARVEL_VERSE,
          arch = base.arch,
          primaryHex = pal.primary,
          accentHex = pal.accent,
          glowHex = pal.glow,
          eyeStyle = trait.eyeStyle,
          crownStyle = base.crown,
          motionStyle = trait.motion,
          personality = trait.personality,
          seed = 2400 + marvelIdx,
        ),
      )
      marvelIdx++
    }

    // 4. Wizarding World Inspired (75+ items)
    wizardingSeedCatalog().forEachIndexed { idx, s ->
      addUnique(
        makePet(
          id = s.id,
          name = s.name,
          category = ThemeCategory.WIZARDING,
          arch = s.arch,
          primaryHex = s.palette.primary,
          accentHex = s.palette.accent,
          glowHex = s.palette.glow,
          eyeStyle = s.eyeStyle,
          crownStyle = s.crown,
          motionStyle = s.motion,
          personality = s.personality,
          seed = 3000 + idx,
        ),
      )
    }
    val wizardConcepts = wizardingSeedCatalog()
    var wizIdx = 0
    while (all.count { it.neonSpec?.category == ThemeCategory.WIZARDING.name } < 76) {
      val base = wizardConcepts[wizIdx % wizardConcepts.size]
      val trait = CUTE_ATTITUDE_TRAITS[(wizIdx / wizardConcepts.size + 2) % CUTE_ATTITUDE_TRAITS.size]
      val pal = NEON_PALETTES[(wizIdx * 7 + 2) % NEON_PALETTES.size]
      val name = "${trait.label} ${base.name}"
      val id = "wiz_${slugify(name)}_${wizIdx}"
      addUnique(
        makePet(
          id = id,
          name = name,
          category = ThemeCategory.WIZARDING,
          arch = base.arch,
          primaryHex = pal.primary,
          accentHex = pal.accent,
          glowHex = pal.glow,
          eyeStyle = trait.eyeStyle,
          crownStyle = base.crown,
          motionStyle = trait.motion,
          personality = trait.personality,
          seed = 3400 + wizIdx,
        ),
      )
      wizIdx++
    }

    // 5. Sci-Fi & Cyber Gadgets (85+ items)
    sciFiSeedCatalog().forEachIndexed { idx, s ->
      addUnique(
        makePet(
          id = s.id,
          name = s.name,
          category = ThemeCategory.SCI_FI,
          arch = s.arch,
          primaryHex = s.palette.primary,
          accentHex = s.palette.accent,
          glowHex = s.palette.glow,
          eyeStyle = s.eyeStyle,
          crownStyle = s.crown,
          motionStyle = s.motion,
          personality = s.personality,
          seed = 4000 + idx,
        ),
      )
    }
    val scifiConcepts = sciFiSeedCatalog()
    var scifiIdx = 0
    while (all.count { it.neonSpec?.category == ThemeCategory.SCI_FI.name } < 86) {
      val base = scifiConcepts[scifiIdx % scifiConcepts.size]
      val trait = CUTE_ATTITUDE_TRAITS[(scifiIdx / scifiConcepts.size + 4) % CUTE_ATTITUDE_TRAITS.size]
      val pal = NEON_PALETTES[(scifiIdx * 3 + 4) % NEON_PALETTES.size]
      val name = "${trait.label} ${base.name}"
      val id = "scifi_${slugify(name)}_${scifiIdx}"
      addUnique(
        makePet(
          id = id,
          name = name,
          category = ThemeCategory.SCI_FI,
          arch = base.arch,
          primaryHex = pal.primary,
          accentHex = pal.accent,
          glowHex = pal.glow,
          eyeStyle = trait.eyeStyle,
          crownStyle = base.crown,
          motionStyle = trait.motion,
          personality = trait.personality,
          seed = 4400 + scifiIdx,
        ),
      )
      scifiIdx++
    }

    // 6. Mythic & Cosmic Attitude Pets (60+ items)
    mythicSeedCatalog().forEachIndexed { idx, s ->
      addUnique(
        makePet(
          id = s.id,
          name = s.name,
          category = ThemeCategory.MYTHIC,
          arch = s.arch,
          primaryHex = s.palette.primary,
          accentHex = s.palette.accent,
          glowHex = s.palette.glow,
          eyeStyle = s.eyeStyle,
          crownStyle = s.crown,
          motionStyle = s.motion,
          personality = s.personality,
          seed = 5000 + idx,
        ),
      )
    }
    val mythicConcepts = mythicSeedCatalog()
    var mythIdx = 0
    while (all.count { it.neonSpec?.category == ThemeCategory.MYTHIC.name } < 62) {
      val base = mythicConcepts[mythIdx % mythicConcepts.size]
      val trait = CUTE_ATTITUDE_TRAITS[(mythIdx / mythicConcepts.size + 1) % CUTE_ATTITUDE_TRAITS.size]
      val pal = NEON_PALETTES[(mythIdx * 5 + 3) % NEON_PALETTES.size]
      val name = "${trait.label} ${base.name}"
      val id = "myth_${slugify(name)}_${mythIdx}"
      addUnique(
        makePet(
          id = id,
          name = name,
          category = ThemeCategory.MYTHIC,
          arch = base.arch,
          primaryHex = pal.primary,
          accentHex = pal.accent,
          glowHex = pal.glow,
          eyeStyle = trait.eyeStyle,
          crownStyle = base.crown,
          motionStyle = trait.motion,
          personality = trait.personality,
          seed = 5400 + mythIdx,
        ),
      )
      mythIdx++
    }

    // 7. Cute & Attitude Animals (230+ items across all 26 requested species)
    val species = animalTemplates()
    var animIdx = 0
    while (all.count {
        val cat = it.neonSpec?.category
        cat == ThemeCategory.CUTE_ATTITUDE.name || cat == ThemeCategory.ANIMALS.name
      } < 236
    ) {
      val sp = species[animIdx % species.size]
      val cycle = animIdx / species.size
      val trait = CUTE_ATTITUDE_TRAITS[(animIdx + cycle * 2) % CUTE_ATTITUDE_TRAITS.size]
      val pal = NEON_PALETTES[(animIdx * 3 + cycle) % NEON_PALETTES.size]
      val noun = if (cycle % 2 == 0) sp.noun else sp.altNoun
      val name = "${trait.label} ${pal.label} $noun"
      val category =
        if (cycle % 2 == 0) ThemeCategory.CUTE_ATTITUDE
        else ThemeCategory.ANIMALS
      val id = "builtin_${sp.slug}_${slugify(trait.label)}_${slugify(pal.label)}_$animIdx"
      addUnique(
        makePet(
          id = id,
          name = name,
          category = category,
          arch = sp.arch,
          primaryHex = pal.primary,
          accentHex = pal.accent,
          glowHex = pal.glow,
          eyeStyle = trait.eyeStyle,
          crownStyle = sp.crown,
          motionStyle = trait.motion,
          personality = trait.personality,
          seed = 6000 + animIdx,
        ),
      )
      animIdx++
    }

    return all
  }

  private fun animalTemplates(): List<AnimalTemplate> =
    listOf(
      AnimalTemplate("cat", "Cat", NeonArchetype.CAT, "SHARP", "Kitty"),
      AnimalTemplate("dog", "Puppy", NeonArchetype.WOLF, "PUPPY_EARS", "Hound"),
      AnimalTemplate("fox", "Fox", NeonArchetype.FOX, "TALL_KITSUNE", "Vixen"),
      AnimalTemplate("wolf", "Wolf", NeonArchetype.WOLF, "ALPHA_EARS", "Direwolf"),
      AnimalTemplate("snake", "Cobra", NeonArchetype.SNAKE, "COBRA_HOOD", "Viper"),
      AnimalTemplate("dragon", "Dragon", NeonArchetype.DRAGON, "DRACO_HORNS", "Wyvern"),
      AnimalTemplate("owl", "Owl", NeonArchetype.OWL, "HORNED_OWL", "Owlet"),
      AnimalTemplate("panda", "Panda", NeonArchetype.PANDA, "PANDA_PATCH", "Mochi Panda"),
      AnimalTemplate("redpanda", "Red Panda", NeonArchetype.PANDA, "RED_PANDA", "Bandit Panda"),
      AnimalTemplate("bunny", "Bunny", NeonArchetype.BUNNY, "BUNNY_EARS", "Hopper"),
      AnimalTemplate("tiger", "Tiger", NeonArchetype.CAT, "TIGER_STRIPES", "Tigress"),
      AnimalTemplate("lion", "Lion", NeonArchetype.CAT, "LION_MANE", "Cub"),
      AnimalTemplate("panther", "Panther", NeonArchetype.CAT, "PANTHER_MASK", "Puma"),
      AnimalTemplate("bear", "Bear", NeonArchetype.BEAR, "BEAR_EARS", "Grizzly"),
      AnimalTemplate("penguin", "Penguin", NeonArchetype.PENGUIN, "PENGUIN_TUFT", "Pingu"),
      AnimalTemplate("axolotl", "Axolotl", NeonArchetype.AXOLOTL, "AXOLOTL_FRILLS", "Lotl"),
      AnimalTemplate("turtle", "Turtle", NeonArchetype.BEAR, "TURTLE_SHELL", "Terrapin"),
      AnimalTemplate("shark", "Shark", NeonArchetype.SHARK, "SHARK_FIN", "Mega Shark"),
      AnimalTemplate("dolphin", "Dolphin", NeonArchetype.SHARK, "DOLPHIN_CREST", "Fin"),
      AnimalTemplate("octopus", "Octopus", NeonArchetype.JELLYFISH, "OCTO_CURLS", "Takopi"),
      AnimalTemplate("jellyfish", "Jellyfish", NeonArchetype.JELLYFISH, "BIO_BELL", "Moon Jelly"),
      AnimalTemplate("falcon", "Falcon", NeonArchetype.PHOENIX, "AERO_WINGS", "Hawk"),
      AnimalTemplate("raven", "Raven", NeonArchetype.PHOENIX, "RAVEN_PLUMES", "Crow"),
      AnimalTemplate("raccoon", "Raccoon", NeonArchetype.PANDA, "RACCOON_MASK", "Trash Panda"),
      AnimalTemplate("hedgehog", "Hedgehog", NeonArchetype.BEAR, "SPIKE_CROWN", "Hedgie"),
      AnimalTemplate("dino", "Dino", NeonArchetype.DINO, "DORSAL_SPINES", "Rex"),
    )

  private fun ironManArmorySeedCatalog(): List<NamedSeed> {
    val classicRedGold = Palette("Classic", "#FF1E2D", "#FFD147", "#00F0FF")
    val mk1Scrap = Palette("ScrapIron", "#9BA8B4", "#FF6D00", "#FFB800")
    val mk2Chrome = Palette("Chrome", "#E2F6FF", "#9BA8B4", "#00F0FF")
    val silverCenturion = Palette("Centurion", "#FF1E2D", "#E2F6FF", "#00F0FF")
    val prodigalGold = Palette("Prodigal", "#FFD147", "#FF1E2D", "#00F0FF")
    val igorBlue = Palette("IgorHeavy", "#3B4CCA", "#E2F6FF", "#00F0FF")
    val starboostSpace = Palette("Starboost", "#E2F6FF", "#FFD147", "#00F0FF")
    val shotgunGrey = Palette("Shotgun", "#9BA8B4", "#00F0FF", "#FFD147")
    val rescueViolet = Palette("Rescue", "#7B68EE", "#E2F6FF", "#00F0FF")
    val endoSymSilver = Palette("EndoSym", "#E2F6FF", "#00F0FF", "#7B68EE")
    val stealthIndigo = Palette("Stealth", "#3B4CCA", "#00F0FF", "#7B68EE")
    val warMachineTac = Palette("WarMachine", "#9BA8B4", "#FF1E2D", "#00F0FF")
    val patriotBlueRed = Palette("IronPatriot", "#3B4CCA", "#FF1E2D", "#E2F6FF")
    val arcCyanGold = Palette("ArcCyan", "#00F0FF", "#FFD147", "#00F0FF")
    val jarvisGold = Palette("Jarvis", "#FFD147", "#FF8C00", "#00F0FF")
    val fridayHud = Palette("Friday", "#00F0FF", "#FF1E2D", "#FFD147")
    val edithGoldCyan = Palette("Edith", "#FFD147", "#00F0FF", "#00F0FF")

    return listOf(
      // --- 26 Iconic Iron Man Suits ---
      NamedSeed("ironman_suit_mk1", "Mark I (Scrap Iron)", ThemeCategory.IRON_MAN_ARMORY, NeonArchetype.IRON_MAN_HELMET, "MK1_SCRAP", "FIERCE", mk1Scrap, "VISOR_BAR", "FLOAT_BREATHE"),
      NamedSeed("ironman_suit_mk2", "Mark II (Chrome Prototype)", ThemeCategory.IRON_MAN_ARMORY, NeonArchetype.IRON_MAN_HELMET, "MK2_CHROME", "BOSS", mk2Chrome, "VISOR_BAR", "FLOAT_BREATHE"),
      NamedSeed("ironman_suit_mk3", "Mark III (Classic Red-Gold)", ThemeCategory.IRON_MAN_ARMORY, NeonArchetype.IRON_MAN_HELMET, "MK3_CLASSIC", "BOSS", classicRedGold, "VISOR_BAR", "PULSE_ORBIT"),
      NamedSeed("ironman_suit_mk5", "Mark V (Briefcase Armor)", ThemeCategory.IRON_MAN_ARMORY, NeonArchetype.IRON_MAN_HELMET, "MK5_ARMOR", "ATTITUDE", silverCenturion, "VISOR_BAR", "ENERGETIC_BOUNCE"),
      NamedSeed("ironman_suit_mk6", "Mark VI (Triangle Core)", ThemeCategory.IRON_MAN_ARMORY, NeonArchetype.IRON_MAN_HELMET, "MK6_TRIANGLE", "BOSS", classicRedGold, "VISOR_BAR", "PULSE_ORBIT"),
      NamedSeed("ironman_suit_mk7", "Mark VII (Pod Armor)", ThemeCategory.IRON_MAN_ARMORY, NeonArchetype.IRON_MAN_HELMET, "MK7_POD", "FIERCE", classicRedGold, "VISOR_BAR", "ENERGETIC_BOUNCE"),
      NamedSeed("ironman_suit_mk17", "Mark XVII (Heartbreaker)", ThemeCategory.IRON_MAN_ARMORY, NeonArchetype.IRON_MAN_HELMET, "MK17_ARTILLERY", "FIERCE", classicRedGold, "SHARP_SLIT", "PULSE_ORBIT"),
      NamedSeed("ironman_suit_mk33", "Mark XXXIII (Silver Centurion)", ThemeCategory.IRON_MAN_ARMORY, NeonArchetype.IRON_MAN_HELMET, "MK33_CENTURION", "ATTITUDE", silverCenturion, "SHARP_SLIT", "PULSE_ORBIT"),
      NamedSeed("ironman_suit_mk38", "Mark XXXVIII (Igor Heavy)", ThemeCategory.IRON_MAN_ARMORY, NeonArchetype.HULKBUSTER_SUIT, "MK38_IGOR", "BOSS", igorBlue, "BOSS_VISOR", "FLOAT_BREATHE"),
      NamedSeed("ironman_suit_mk39", "Mark XXXIX (Starboost Space)", ThemeCategory.IRON_MAN_ARMORY, NeonArchetype.IRON_MAN_HELMET, "MK39_SPACE", "SMUG", starboostSpace, "VISOR_BAR", "FLOAT_BREATHE"),
      NamedSeed("ironman_suit_mk40", "Mark XL (Shotgun)", ThemeCategory.IRON_MAN_ARMORY, NeonArchetype.IRON_MAN_HELMET, "MK40_HYPER", "FIERCE", shotgunGrey, "SHARP_SLIT", "ENERGETIC_BOUNCE"),
      NamedSeed("ironman_suit_mk42", "Mark XLII (Prodigal Son Gold)", ThemeCategory.IRON_MAN_ARMORY, NeonArchetype.IRON_MAN_HELMET, "MK42_GOLD", "SMUG", prodigalGold, "VISOR_BAR", "ENERGETIC_BOUNCE"),
      NamedSeed("ironman_suit_mk44", "Mark XLIV (Hulkbuster)", ThemeCategory.IRON_MAN_ARMORY, NeonArchetype.HULKBUSTER_SUIT, "MK44_HULKBUSTER", "BOSS", classicRedGold, "BOSS_VISOR", "PULSE_ORBIT"),
      NamedSeed("ironman_suit_mk45", "Mark XLV (Sokovia Armor)", ThemeCategory.IRON_MAN_ARMORY, NeonArchetype.IRON_MAN_HELMET, "MK45_HEX", "BOSS", classicRedGold, "VISOR_BAR", "PULSE_ORBIT"),
      NamedSeed("ironman_suit_mk46", "Mark XLVI (Civil War)", ThemeCategory.IRON_MAN_ARMORY, NeonArchetype.IRON_MAN_HELMET, "MK46_CIVIL", "ATTITUDE", classicRedGold, "SHARP_SLIT", "PULSE_ORBIT"),
      NamedSeed("ironman_suit_mk47", "Mark XLVII (Homecoming)", ThemeCategory.IRON_MAN_ARMORY, NeonArchetype.IRON_MAN_HELMET, "MK47_GUNMETAL", "SASSY", Palette("Mk47", "#9BA8B4", "#FF1E2D", "#00F0FF"), "VISOR_BAR", "FLOAT_BREATHE"),
      NamedSeed("ironman_suit_mk50", "Mark L (Bleeding Edge Nano)", ThemeCategory.IRON_MAN_ARMORY, NeonArchetype.IRON_MAN_HELMET, "MK50_NANO_PRIME", "BOSS", classicRedGold, "SHARP_SLIT", "PULSE_ORBIT"),
      NamedSeed("ironman_suit_mk85", "Mark LXXXV (Endgame Final)", ThemeCategory.IRON_MAN_ARMORY, NeonArchetype.IRON_MAN_HELMET, "MK85_ENDGAME_PRIME", "BOSS", classicRedGold, "BOSS_VISOR", "PULSE_ORBIT"),
      NamedSeed("ironman_suit_war_machine", "War Machine (Tactical)", ThemeCategory.IRON_MAN_ARMORY, NeonArchetype.IRON_MAN_HELMET, "WAR_MACHINE", "FIERCE", warMachineTac, "SHARP_SLIT", "PULSE_ORBIT"),
      NamedSeed("ironman_suit_iron_patriot", "Iron Patriot", ThemeCategory.IRON_MAN_ARMORY, NeonArchetype.IRON_MAN_HELMET, "IRON_PATRIOT", "BOSS", patriotBlueRed, "VISOR_BAR", "PULSE_ORBIT"),
      NamedSeed("ironman_suit_rescue_mk49", "Rescue (Mark XLIX)", ThemeCategory.IRON_MAN_ARMORY, NeonArchetype.IRON_MAN_HELMET, "RESCUE_MK49", "CUTE", rescueViolet, "CUTE_KAWAII", "FLOAT_BREATHE"),
      NamedSeed("ironman_suit_superior_endosym", "Superior Iron Man (Endo-Sym)", ThemeCategory.IRON_MAN_ARMORY, NeonArchetype.IRON_MAN_HELMET, "ENDOSYM_PRIME", "SMUG", endoSymSilver, "SHARP_SLIT", "PULSE_ORBIT"),
      NamedSeed("ironman_suit_stealth", "Stealth Armor", ThemeCategory.IRON_MAN_ARMORY, NeonArchetype.IRON_MAN_HELMET, "STEALTH_INDIGO", "ATTITUDE", stealthIndigo, "SHARP_SLIT", "FLOAT_BREATHE"),
      NamedSeed("ironman_suit_model_prime", "Model-Prime", ThemeCategory.IRON_MAN_ARMORY, NeonArchetype.IRON_MAN_HELMET, "MODEL_PRIME", "BOSS", classicRedGold, "SHARP_SLIT", "PULSE_ORBIT"),
      NamedSeed("ironman_suit_iron_legion", "Iron Legion Suit", ThemeCategory.IRON_MAN_ARMORY, NeonArchetype.STARK_BOT, "LEGION_SENTRY", "CUTE", Palette("Legion", "#E2F6FF", "#3B4CCA", "#00F0FF"), "VISOR_BAR", "FLOAT_BREATHE"),
      NamedSeed("ironman_suit_mk4", "Mark IV (Stark Expo Suit)", ThemeCategory.IRON_MAN_ARMORY, NeonArchetype.IRON_MAN_HELMET, "MK4_EXPO", "SASSY", classicRedGold, "SASSY_WINK", "ENERGETIC_BOUNCE"),

      // --- 25 Iconic Iron Man Gadgets & Tech Systems ---
      NamedSeed("ironman_gadget_arc_mk1", "Mark I Proof Arc Reactor", ThemeCategory.IRON_MAN_ARMORY, NeonArchetype.ARC_REACTOR_TRIANGLE, "MARK1_PROOF", "CUTE", mk1Scrap, "CYBER_OVAL", "PULSE_ORBIT"),
      NamedSeed("ironman_gadget_arc_mk3", "Mark III Circular Arc Reactor", ThemeCategory.IRON_MAN_ARMORY, NeonArchetype.ARC_REACTOR_TRIANGLE, "MARK3_CIRCLE", "BOSS", arcCyanGold, "CYBER_OVAL", "PULSE_ORBIT"),
      NamedSeed("ironman_gadget_arc_mk6", "Mark VI Triangle Arc Reactor", ThemeCategory.IRON_MAN_ARMORY, NeonArchetype.ARC_REACTOR_TRIANGLE, "MARK6_TRIANGLE", "BOSS", arcCyanGold, "VISOR_BAR", "PULSE_ORBIT"),
      NamedSeed("ironman_gadget_arc_mk85", "Mark LXXXV Nano Housing Core", ThemeCategory.IRON_MAN_ARMORY, NeonArchetype.ARC_REACTOR_TRIANGLE, "MARK85_NANO", "BOSS", classicRedGold, "BOSS_VISOR", "PULSE_ORBIT"),
      NamedSeed("ironman_gadget_repulsor_palm", "Repulsor Palm Blaster", ThemeCategory.IRON_MAN_ARMORY, NeonArchetype.REPULSOR_PALM, "REPULSOR_PALM", "ATTITUDE", classicRedGold, "VISOR_BAR", "PULSE_ORBIT"),
      NamedSeed("ironman_gadget_unibeam", "Chest Uni-Beam Cannon", ThemeCategory.IRON_MAN_ARMORY, NeonArchetype.REPULSOR_PALM, "UNI_BEAM", "FIERCE", arcCyanGold, "BOSS_VISOR", "PULSE_ORBIT"),
      NamedSeed("ironman_gadget_nano_shield", "Nano Energy Shield", ThemeCategory.IRON_MAN_ARMORY, NeonArchetype.NANO_SHIELD, "NANO_SHIELD", "BOSS", classicRedGold, "CYBER_OVAL", "PULSE_ORBIT"),
      NamedSeed("ironman_gadget_nano_blade", "Nano Plasma Blade", ThemeCategory.IRON_MAN_ARMORY, NeonArchetype.NANO_BLADE, "NANO_BLADE", "FIERCE", classicRedGold, "SHARP_SLIT", "ENERGETIC_BOUNCE"),
      NamedSeed("ironman_gadget_nano_hammer", "Nano Battering Hammer", ThemeCategory.IRON_MAN_ARMORY, NeonArchetype.NANO_BLADE, "NANO_HAMMER", "FIERCE", prodigalGold, "SHARP_SLIT", "ENERGETIC_BOUNCE"),
      NamedSeed("ironman_gadget_nano_gauntlet", "Nano-Gauntlet (6 Infinity Stones)", ThemeCategory.IRON_MAN_ARMORY, NeonArchetype.NANO_GAUNTLET, "NANO_GAUNTLET_6", "BOSS", classicRedGold, "BOSS_VISOR", "PULSE_ORBIT"),
      NamedSeed("ironman_gadget_wrist_laser", "Wrist Laser Cutter", ThemeCategory.IRON_MAN_ARMORY, NeonArchetype.NANO_BLADE, "LASER_CUTTER", "ATTITUDE", Palette("Laser", "#FF1E2D", "#9BA8B4", "#FF1E2D"), "SHARP_SLIT", "ENERGETIC_BOUNCE"),
      NamedSeed("ironman_gadget_micro_missile", "Micro-Missile Shoulder Pod", ThemeCategory.IRON_MAN_ARMORY, NeonArchetype.MISSILE_POD, "SHOULDER_POD", "FIERCE", shotgunGrey, "VISOR_BAR", "PULSE_ORBIT"),
      NamedSeed("ironman_gadget_anti_tank", "Anti-Tank Wrist Missile", ThemeCategory.IRON_MAN_ARMORY, NeonArchetype.MISSILE_POD, "WRIST_MISSILE", "ATTITUDE", classicRedGold, "SHARP_SLIT", "ENERGETIC_BOUNCE"),
      NamedSeed("ironman_gadget_wing_thrusters", "Nano Back Wing Thrusters", ThemeCategory.IRON_MAN_ARMORY, NeonArchetype.MISSILE_POD, "WING_THRUSTER", "BOSS", classicRedGold, "VISOR_BAR", "ENERGETIC_BOUNCE"),
      NamedSeed("ironman_gadget_boot_jet", "Flight Boot Jet Stabilizer", ThemeCategory.IRON_MAN_ARMORY, NeonArchetype.MISSILE_POD, "BOOT_JET", "ENERGETIC", prodigalGold, "VISOR_BAR", "ENERGETIC_BOUNCE"),
      NamedSeed("ironman_gadget_gatling", "War Machine Shoulder Gatling", ThemeCategory.IRON_MAN_ARMORY, NeonArchetype.MISSILE_POD, "GATLING_TURRET", "FIERCE", warMachineTac, "SHARP_SLIT", "PULSE_ORBIT"),
      NamedSeed("ironman_gadget_proton_cannon", "Proton Cannon", ThemeCategory.IRON_MAN_ARMORY, NeonArchetype.REPULSOR_PALM, "PROTON_CANNON", "BOSS", arcCyanGold, "BOSS_VISOR", "PULSE_ORBIT"),
      NamedSeed("ironman_gadget_jarvis", "J.A.R.V.I.S. Golden Neural Core", ThemeCategory.IRON_MAN_ARMORY, NeonArchetype.JARVIS_CORE, "JARVIS_GOLD", "CUTE", jarvisGold, "CYBER_OVAL", "PULSE_ORBIT"),
      NamedSeed("ironman_gadget_friday", "F.R.I.D.A.Y. Tactical HUD Visor", ThemeCategory.IRON_MAN_ARMORY, NeonArchetype.JARVIS_CORE, "FRIDAY_HUD", "SASSY", fridayHud, "VISOR_BAR", "PULSE_ORBIT"),
      NamedSeed("ironman_gadget_edith", "E.D.I.T.H. Smart Glasses", ThemeCategory.IRON_MAN_ARMORY, NeonArchetype.EDITH_GLASSES, "EDITH_SHADES", "SMUG", edithGoldCyan, "BOSS_VISOR", "FLOAT_BREATHE"),
      NamedSeed("ironman_gadget_briefcase", "Mark V Transforming Briefcase", ThemeCategory.IRON_MAN_ARMORY, NeonArchetype.STARK_BRIEFCASE, "MK5_BRIEFCASE", "ATTITUDE", silverCenturion, "VISOR_BAR", "ENERGETIC_BOUNCE"),
      NamedSeed("ironman_gadget_veronica", "Veronica Orbital Hulkbuster Pod", ThemeCategory.IRON_MAN_ARMORY, NeonArchetype.STARK_BRIEFCASE, "VERONICA_POD", "BOSS", classicRedGold, "BOSS_VISOR", "PULSE_ORBIT"),
      NamedSeed("ironman_gadget_dum_e", "Dum-E Workshop Claw Bot", ThemeCategory.IRON_MAN_ARMORY, NeonArchetype.STARK_BOT, "DUM_E_BOT", "CUTE", Palette("DumE", "#FFD147", "#9BA8B4", "#00F0FF"), "CUTE_KAWAII", "ENERGETIC_BOUNCE"),
      NamedSeed("ironman_gadget_legion_drone", "Iron Legion Sentry Drone", ThemeCategory.IRON_MAN_ARMORY, NeonArchetype.STARK_BOT, "LEGION_SENTRY", "ATTITUDE", patriotBlueRed, "VISOR_BAR", "FLOAT_BREATHE"),
      NamedSeed("ironman_gadget_holo_table", "Stark Hologram Projector", ThemeCategory.IRON_MAN_ARMORY, NeonArchetype.JARVIS_CORE, "HOLO_TABLE", "CUTE", arcCyanGold, "CYBER_OVAL", "PULSE_ORBIT"),
    )
  }

  private fun ironManFullSuitSeedCatalog(): List<NamedSeed> {
    val bleedingEdgeWinged = Palette("BleedingEdgeWinged", "#FF1A2B", "#FFB800", "#00F2FF")
    val classic = Palette("ClassicRedGold", "#FF1E2D", "#FFD147", "#00F0FF")
    val sleekCrimson = Palette("SleekCrimson", "#FF2A3B", "#FFD147", "#00E5FF")
    val battleCrimson = Palette("BattlePod", "#E51B24", "#FFD147", "#00F0FF")
    val mk1Scrap = Palette("ScrapArmor", "#9BA8B4", "#FF6D00", "#FFB800")
    val mk2Chrome = Palette("ChromeProto", "#E2F6FF", "#9BA8B4", "#00F0FF")
    val mk5Suitcase = Palette("SilverRed", "#FF1E2D", "#E2F6FF", "#00F0FF")
    val mk42Prodigal = Palette("ProdigalGold", "#FFD147", "#FF1E2D", "#00F0FF")
    val mk43Ultron = Palette("UltronRed", "#FF1E2D", "#FFC107", "#00E5FF")
    val mk47Homecoming = Palette("Homecoming", "#9BA8B4", "#FF1E2D", "#00F0FF")
    val stealthBlue = Palette("SneakyStealth", "#3B4CCA", "#00F0FF", "#40C4FF")
    val nightclubOps = Palette("NightclubOps", "#637381", "#FF1E2D", "#FF3355")
    val midasGold = Palette("MidasPureGold", "#FFD700", "#FFF3B0", "#FFB800")
    val desertSand = Palette("DesertSand", "#D4A373", "#FFD147", "#00F0FF")
    val strikerAmber = Palette("StrikerHeavy", "#FFB800", "#9BA8B4", "#00F0FF")
    val blueSteel = Palette("BlueSteel", "#2979FF", "#E2F6FF", "#00F0FF")
    val snapperClaw = Palette("RedSnapper", "#FF1E2D", "#9BA8B4", "#00F0FF")
    val hammerheadTeal = Palette("Hammerhead", "#00897B", "#FF6D00", "#00F0FF")
    val igorHeavy = Palette("IgorHeavy", "#3B4CCA", "#E2F6FF", "#00F0FF")
    val starboost = Palette("StarboostWhite", "#E2F6FF", "#FFD147", "#00F0FF")
    val shotgunGrey = Palette("ShotgunGrey", "#9BA8B4", "#00F0FF", "#40C4FF")
    val bonesSkeleton = Palette("BonesGold", "#78909C", "#FFD147", "#00F0FF")
    val rescueViolet = Palette("RescueViolet", "#7B68EE", "#FFD147", "#00F0FF")
    val warMachine1 = Palette("WarMachine1", "#9BA8B4", "#FF1E2D", "#FF3355")
    val warMachine4 = Palette("WarMachine4", "#78909C", "#FF1E2D", "#FF3355")
    val warMachineCosmic = Palette("WMCosmic", "#40C4FF", "#9D7CFF", "#00F0FF")
    val ironPatriot = Palette("IronPatriot", "#3B4CCA", "#FF1E2D", "#E2F6FF")
    val endoSym = Palette("EndoSym", "#E2F6FF", "#40C4FF", "#00F0FF")
    val godbuster = Palette("Godbuster", "#FF1744", "#00F0FF", "#FF3355")
    val thorbuster = Palette("Thorbuster", "#00E5FF", "#FFD147", "#00F0FF")
    val stealthModel7 = Palette("Stealth7", "#2979FF", "#FF1E2D", "#00F0FF")
    val ironLegion = Palette("IronLegion", "#E2F6FF", "#3B4CCA", "#00F0FF")

    fun suit(
      id: String,
      name: String,
      chassis: String,
      reactor: String,
      palette: Palette,
      personality: String = "BOSS",
      motion: String = "PULSE_ORBIT",
    ) = NamedSeed(
      id = id,
      name = name,
      category = ThemeCategory.IRON_MAN_FULL_SUITS,
      arch = NeonArchetype.IRON_MAN_FULL_BODY,
      crown = "FULL_SUIT",
      personality = personality,
      palette = palette,
      eyeStyle = "VISOR_BAR",
      motion = motion,
      chassisType = chassis,
      reactorShape = reactor,
    )

    return listOf(
      // Flagship #1 in Iron Man Full Suits: 5-Layer Winged Bleeding Edge Shield Crest
      NamedSeed(
        id = "ironman_mk50_winged_neon",
        name = "Mark L Winged Neon (Bleeding Edge)",
        category = ThemeCategory.IRON_MAN_FULL_SUITS,
        arch = NeonArchetype.IRON_MAN_FULL_BODY,
        crown = "MK50_WINGED_FLAGSHIP",
        personality = "BOSS",
        palette = bleedingEdgeWinged,
        eyeStyle = "VISOR_BAR",
        motion = "PULSE_ORBIT",
        chassisType = "WINGED_BLEEDING_EDGE",
        reactorShape = "TRIANGLE",
      ),
      // Mainline Saga Suits (14)
      suit("ironman_full_mk1", "Mark I (Scrap Full Armor)", "SKELETON_BONES", "CIRCLE", mk1Scrap, "FIERCE", "FLOAT_BREATHE"),
      suit("ironman_full_mk2", "Mark II (Chrome Prototype Full)", "STANDARD_SLIM", "CIRCLE", mk2Chrome, "BOSS", "FLOAT_BREATHE"),
      suit("ironman_full_mk3", "Mark III (Classic Red-Gold Full)", "STANDARD_SLIM", "CIRCLE", classic, "BOSS"),
      suit("ironman_full_mk4", "Mark IV (Sleek Full)", "STANDARD_SLIM", "CIRCLE", sleekCrimson, "SASSY", "ENERGETIC_BOUNCE"),
      suit("ironman_full_mk5", "Mark V (Silver-Red Suitcase Full)", "STANDARD_SLIM", "CIRCLE", mk5Suitcase, "ATTITUDE", "ENERGETIC_BOUNCE"),
      suit("ironman_full_mk6", "Mark VI (Triangle Reactor Full)", "STANDARD_SLIM", "TRIANGLE", classic, "BOSS"),
      suit("ironman_full_mk7", "Mark VII (Battle Pod Full)", "STANDARD_SLIM", "CIRCLE", battleCrimson, "FIERCE", "ENERGETIC_BOUNCE"),
      suit("ironman_full_mk42", "Mark XLII (Prodigal Gold Full)", "STANDARD_SLIM", "CIRCLE", mk42Prodigal, "SMUG", "ENERGETIC_BOUNCE"),
      suit("ironman_full_mk43", "Mark XLIII (Ultron Red Full)", "STANDARD_SLIM", "CIRCLE", mk43Ultron, "BOSS"),
      suit("ironman_full_mk45", "Mark XLV (Hex Core Full)", "NANO_SLEEK", "HEX_NANO", classic, "BOSS"),
      suit("ironman_full_mk46", "Mark XLVI (Civil War Full)", "NANO_SLEEK", "CIRCLE", battleCrimson, "ATTITUDE"),
      suit("ironman_full_mk47", "Mark XLVII (Homecoming Full)", "STANDARD_SLIM", "CIRCLE", mk47Homecoming, "SASSY", "FLOAT_BREATHE"),
      suit("ironman_full_mk50", "Mark L (Bleeding Edge Nano Full)", "NANO_SLEEK", "HEX_NANO", classic, "BOSS"),
      suit("ironman_full_mk85", "Mark LXXXV (Endgame Final Full)", "NANO_SLEEK", "HEX_NANO", classic, "BOSS"),

      // House Party & Heavy Suits (17)
      suit("ironman_full_mk15", "Mark XV (Sneaky Stealth Full)", "NANO_SLEEK", "TRIANGLE", stealthBlue, "ATTITUDE", "FLOAT_BREATHE"),
      suit("ironman_full_mk16", "Mark XVI (Nightclub Black Ops Full)", "STANDARD_SLIM", "REACTOR_RED", nightclubOps, "FIERCE", "FLOAT_BREATHE"),
      suit("ironman_full_mk17", "Mark XVII (Heartbreaker Artillery Full)", "HEAVY_BUSTER", "WIDE_RT", classic, "FIERCE"),
      suit("ironman_full_mk21", "Mark XXI (Midas Pure Gold Full)", "STANDARD_SLIM", "CIRCLE", midasGold, "SMUG"),
      suit("ironman_full_mk23", "Mark XXIII (Shades Desert Full)", "STANDARD_SLIM", "WIDE_RT", desertSand, "BOSS", "FLOAT_BREATHE"),
      suit("ironman_full_mk25", "Mark XXV (Striker Heavy Full)", "HEAVY_BUSTER", "WIDE_RT", strikerAmber, "FIERCE", "ENERGETIC_BOUNCE"),
      suit("ironman_full_mk30", "Mark XXX (Blue Steel Full)", "STANDARD_SLIM", "TRIANGLE", blueSteel, "ATTITUDE"),
      suit("ironman_full_mk33", "Mark XXXIII (Silver Centurion Full)", "STANDARD_SLIM", "TRIANGLE", mk5Suitcase, "ATTITUDE"),
      suit("ironman_full_mk35", "Mark XXXV (Red Snapper Claw Full)", "HEAVY_BUSTER", "WIDE_RT", snapperClaw, "FIERCE"),
      suit("ironman_full_mk37", "Mark XXXVII (Hammerhead Deep-Sea Full)", "HEAVY_BUSTER", "CIRCLE", hammerheadTeal, "BOSS", "FLOAT_BREATHE"),
      suit("ironman_full_mk38", "Mark XXXVIII (Igor Heavy Full)", "HEAVY_BUSTER", "WIDE_RT", igorHeavy, "BOSS", "FLOAT_BREATHE"),
      suit("ironman_full_mk39", "Mark XXXIX (Starboost Space Full)", "NANO_SLEEK", "CIRCLE", starboost, "SMUG", "FLOAT_BREATHE"),
      suit("ironman_full_mk40", "Mark XL (Shotgun Hypervelocity Full)", "NANO_SLEEK", "CIRCLE", shotgunGrey, "FIERCE", "ENERGETIC_BOUNCE"),
      suit("ironman_full_mk41", "Mark XLI (Bones Skeleton Full)", "SKELETON_BONES", "CIRCLE", bonesSkeleton, "ATTITUDE", "ENERGETIC_BOUNCE"),
      suit("ironman_full_mk44", "Mark XLIV (Hulkbuster Full)", "HEAVY_BUSTER", "WIDE_RT", classic, "BOSS"),
      suit("ironman_full_mk48", "Mark XLVIII (Hulkbuster 2.0 Full)", "HEAVY_BUSTER", "HEX_NANO", battleCrimson, "BOSS"),
      suit("ironman_full_mk49", "Mark XLIX (Rescue Violet-Gold Full)", "NANO_SLEEK", "HEX_NANO", rescueViolet, "CUTE", "FLOAT_BREATHE"),

      // Tactical, Allied & Comic Editions (11)
      suit("ironman_full_wm1", "War Machine Mark I (Gunmetal Full)", "WAR_MACHINE_ORDNANCE", "CIRCLE", warMachine1, "FIERCE"),
      suit("ironman_full_wm4", "War Machine Mark IV (Carbon-Red Full)", "WAR_MACHINE_ORDNANCE", "HEX_NANO", warMachine4, "FIERCE"),
      suit("ironman_full_wm_cosmic", "War Machine Cosmic (Heavy Full)", "WAR_MACHINE_ORDNANCE", "STAR_CORE", warMachineCosmic, "BOSS"),
      suit("ironman_full_patriot", "Iron Patriot (Navy-Red-Star Full)", "WAR_MACHINE_ORDNANCE", "STAR_CORE", ironPatriot, "BOSS"),
      suit("ironman_full_endosym", "Superior Iron Man (Endo-Sym Full)", "NANO_SLEEK", "HEX_NANO", endoSym, "SMUG"),
      suit("ironman_full_model_prime", "Model-Prime (Mark 51 Hex Full)", "NANO_SLEEK", "HEX_NANO", classic, "BOSS"),
      suit("ironman_full_godbuster", "Godbuster (Neon Overdrive Full)", "NANO_SLEEK", "REACTOR_RED", godbuster, "FIERCE"),
      suit("ironman_full_thorbuster", "Thorbuster (Asgardian Crystal Full)", "HEAVY_BUSTER", "STAR_CORE", thorbuster, "BOSS"),
      suit("ironman_full_stealth7", "Stealth Model 7 (Midnight Blue Full)", "STANDARD_SLIM", "REACTOR_RED", stealthModel7, "ATTITUDE", "FLOAT_BREATHE"),
      suit("ironman_full_iron_spider", "Stark Iron Spider (Full Nano Suit)", "NANO_SLEEK", "STAR_CORE", classic, "SASSY", "ENERGETIC_BOUNCE"),
      suit("ironman_full_legion", "Iron Legion Sentry (Full Body)", "WAR_MACHINE_ORDNANCE", "CIRCLE", ironLegion, "CUTE", "FLOAT_BREATHE"),
    )
  }

  private fun marvelSeedCatalog(): List<NamedSeed> {
    val cyan = NEON_PALETTES[0]
    val sakura = NEON_PALETTES[1]
    val solar = NEON_PALETTES[2]
    val mint = NEON_PALETTES[3]
    val crimson = NEON_PALETTES[4]
    val violet = NEON_PALETTES[5]
    val frost = NEON_PALETTES[6]
    val cobalt = NEON_PALETTES[7]
    val amber = NEON_PALETTES[8]
    val plasma = NEON_PALETTES[9]
    return listOf(
      NamedSeed("marvel_mk85_nano", "Mark-85 Nano Reactor", ThemeCategory.MARVEL_VERSE, NeonArchetype.ARC_REACTOR, "NANO_CORE", "BOSS", crimson, "VISOR_BAR", "PULSE_ORBIT"),
      NamedSeed("marvel_heartbreaker", "Heartbreaker Core", ThemeCategory.MARVEL_VERSE, NeonArchetype.ARC_REACTOR, "CUTE_ARC_REACTOR", "CUTE", solar, "CUTE_KAWAII", "PULSE_ORBIT"),
      NamedSeed("marvel_silver_centurion", "Silver Centurion Core", ThemeCategory.MARVEL_VERSE, NeonArchetype.ARC_REACTOR, "NANO_CORE", "ATTITUDE", frost, "SHARP_SLIT", "PULSE_ORBIT"),
      NamedSeed("marvel_stealth_spider", "Stealth Spider", ThemeCategory.MARVEL_VERSE, NeonArchetype.SPIDER, "WEB_FILAMENT", "ATTITUDE", mint, "SHARP_SLIT", "ENERGETIC_BOUNCE"),
      NamedSeed("marvel_iron_spider", "Iron Spider Core", ThemeCategory.MARVEL_VERSE, NeonArchetype.SPIDER, "SPIDER_EMBLEM", "BOSS", solar, "VISOR_BAR", "ENERGETIC_BOUNCE"),
      NamedSeed("marvel_miles_venom", "Miles Bio Spider", ThemeCategory.MARVEL_VERSE, NeonArchetype.SPIDER, "WEB_FILAMENT", "ENERGETIC", crimson, "CUTE_KAWAII", "ENERGETIC_BOUNCE"),
      NamedSeed("marvel_spider_gwen", "Spider-Gwen Pulse", ThemeCategory.MARVEL_VERSE, NeonArchetype.SPIDER, "WEB_FILAMENT", "SASSY", sakura, "SASSY_WINK", "ENERGETIC_BOUNCE"),
      NamedSeed("marvel_anti_venom", "Anti-Venom Halo", ThemeCategory.MARVEL_VERSE, NeonArchetype.SYMBIOTE, "SYMBIOTE_TENDRILS", "FIERCE", frost, "SHARP_SLIT", "FLOAT_BREATHE"),
      NamedSeed("marvel_carnage_pulse", "Carnage Crimson Pulse", ThemeCategory.MARVEL_VERSE, NeonArchetype.SYMBIOTE, "SYMBIOTE_TENDRILS", "FIERCE", crimson, "SHARP_SLIT", "ENERGETIC_BOUNCE"),
      NamedSeed("marvel_eye_agamotto", "Eye of Agamotto", ThemeCategory.MARVEL_VERSE, NeonArchetype.ORB, "TIME_RUNE", "BOSS", mint, "CYBER_OVAL", "PULSE_ORBIT"),
      NamedSeed("marvel_inf_gauntlet", "Infinity Gauntlet", ThemeCategory.MARVEL_VERSE, NeonArchetype.GAUNTLET, "INFINITY_GAUNTLET", "BOSS", solar, "BOSS_VISOR", "PULSE_ORBIT"),
      NamedSeed("marvel_time_stone", "Time Stone Core", ThemeCategory.MARVEL_VERSE, NeonArchetype.ORB, "GAMMA_RAD", "CUTE", mint, "CUTE_KAWAII", "PULSE_ORBIT"),
      NamedSeed("marvel_quantum_helm", "Quantum Helmet", ThemeCategory.MARVEL_VERSE, NeonArchetype.CROWN_HELM, "ANT_QUANTUM", "SMUG", plasma, "VISOR_BAR", "ENERGETIC_BOUNCE"),
      NamedSeed("marvel_baby_groot", "Baby Groot Sprout", ThemeCategory.MARVEL_VERSE, NeonArchetype.CROWN_HELM, "GROOT_SPROUT", "CUTE", mint, "CUTE_KAWAII", "ENERGETIC_BOUNCE"),
      NamedSeed("marvel_starlord_visor", "Star-Lord Visor", ThemeCategory.MARVEL_VERSE, NeonArchetype.CROWN_HELM, "STARLORD_VISOR", "SASSY", crimson, "VISOR_BAR", "FLOAT_BREATHE"),
      NamedSeed("marvel_deadpool_mask", "Deadpool Mask", ThemeCategory.MARVEL_VERSE, NeonArchetype.SAMURAI_ONI, "DEADPOOL_MASK", "SASSY", crimson, "SASSY_WINK", "ENERGETIC_BOUNCE"),
      NamedSeed("marvel_wolverine_claws", "Wolverine Claws", ThemeCategory.MARVEL_VERSE, NeonArchetype.GAUNTLET, "WOLVERINE_CLAWS", "FIERCE", solar, "SHARP_SLIT", "ENERGETIC_BOUNCE"),
      NamedSeed("marvel_loki_crown", "Loki Crown", ThemeCategory.MARVEL_VERSE, NeonArchetype.CROWN_HELM, "LOKI_CROWN", "SMUG", amber, "SASSY_WINK", "FLOAT_BREATHE"),
      NamedSeed("marvel_scarlet_hex", "Scarlet Hex", ThemeCategory.MARVEL_VERSE, NeonArchetype.CROWN_HELM, "SCARLET_HEX", "ATTITUDE", crimson, "SHARP_SLIT", "PULSE_ORBIT"),
      NamedSeed("marvel_vision_core", "Vision Mind Core", ThemeCategory.MARVEL_VERSE, NeonArchetype.ARC_REACTOR, "CUTE_ARC_REACTOR", "CUTE", cobalt, "CUTE_KAWAII", "PULSE_ORBIT"),
      NamedSeed("marvel_moon_crescent", "Moon Crescent", ThemeCategory.MARVEL_VERSE, NeonArchetype.SAMURAI_ONI, "MOON_CRESCENT", "BOSS", frost, "SHARP_SLIT", "FLOAT_BREATHE"),
      NamedSeed("marvel_nova_star", "Nova Star", ThemeCategory.MARVEL_VERSE, NeonArchetype.ORB, "QUANTUM_RINGS", "CUTE", amber, "CUTE_KAWAII", "PULSE_ORBIT"),
      NamedSeed("marvel_binary_star", "Captain Binary Core", ThemeCategory.MARVEL_VERSE, NeonArchetype.ARC_REACTOR, "NANO_CORE", "BOSS", solar, "SHARP_SLIT", "PULSE_ORBIT"),
      NamedSeed("marvel_ten_rings", "Ten Rings Halo", ThemeCategory.MARVEL_VERSE, NeonArchetype.ORB, "QUANTUM_RINGS", "BOSS", cobalt, "CYBER_OVAL", "PULSE_ORBIT"),
      NamedSeed("marvel_rocket_core", "Rocket Trash Fox", ThemeCategory.MARVEL_VERSE, NeonArchetype.PANDA, "RACCOON_MASK", "SASSY", amber, "SASSY_WINK", "ENERGETIC_BOUNCE"),
      NamedSeed("marvel_alligator_loki", "Alligator Loki", ThemeCategory.MARVEL_VERSE, NeonArchetype.DINO, "LOKI_CROWN", "SMUG", mint, "SASSY_WINK", "ENERGETIC_BOUNCE"),
    )
  }

  private fun marvelExpansionConcepts(): List<NamedSeed> {
    val c = NEON_PALETTES[0]
    return listOf(
      NamedSeed("x1", "Arc Reactor", ThemeCategory.MARVEL_VERSE, NeonArchetype.ARC_REACTOR, "CUTE_ARC_REACTOR", "CUTE", c),
      NamedSeed("x2", "Nano Shield", ThemeCategory.MARVEL_VERSE, NeonArchetype.SHIELD, "VIBRANIUM_STAR", "BOSS", c),
      NamedSeed("x3", "Spider Bot", ThemeCategory.MARVEL_VERSE, NeonArchetype.SPIDER, "WEB_FILAMENT", "SASSY", c),
      NamedSeed("x4", "Symbiote Pod", ThemeCategory.MARVEL_VERSE, NeonArchetype.SYMBIOTE, "SYMBIOTE_TENDRILS", "FIERCE", c),
      NamedSeed("x5", "Uru Hammer", ThemeCategory.MARVEL_VERSE, NeonArchetype.HAMMER, "MJOLNIR", "BOSS", c),
      NamedSeed("x6", "Bifrost Breaker", ThemeCategory.MARVEL_VERSE, NeonArchetype.HAMMER, "STORMBREAKER", "FIERCE", c),
      NamedSeed("x7", "Gauntlet Rig", ThemeCategory.MARVEL_VERSE, NeonArchetype.GAUNTLET, "INFINITY_GAUNTLET", "SMUG", c),
      NamedSeed("x8", "Space Tesseract", ThemeCategory.MARVEL_VERSE, NeonArchetype.CUBE, "SPACE_CUBE", "CUTE", c),
      NamedSeed("x9", "Panther Crest", ThemeCategory.MARVEL_VERSE, NeonArchetype.CAT, "PANTHER_MASK", "ATTITUDE", c),
      NamedSeed("x10", "Groot Sprout", ThemeCategory.MARVEL_VERSE, NeonArchetype.CROWN_HELM, "GROOT_SPROUT", "CUTE", c),
      NamedSeed("x11", "Merc Mask", ThemeCategory.MARVEL_VERSE, NeonArchetype.SAMURAI_ONI, "DEADPOOL_MASK", "SASSY", c),
      NamedSeed("x12", "Adamantium Claws", ThemeCategory.MARVEL_VERSE, NeonArchetype.GAUNTLET, "WOLVERINE_CLAWS", "FIERCE", c),
      NamedSeed("x13", "Chaos Tiara", ThemeCategory.MARVEL_VERSE, NeonArchetype.CROWN_HELM, "SCARLET_HEX", "ATTITUDE", c),
      NamedSeed("x14", "Mischief Horns", ThemeCategory.MARVEL_VERSE, NeonArchetype.CROWN_HELM, "LOKI_CROWN", "SMUG", c),
    )
  }

  private fun wizardingSeedCatalog(): List<NamedSeed> {
    val frost = NEON_PALETTES[6]
    val solar = NEON_PALETTES[2]
    val crimson = NEON_PALETTES[4]
    val mint = NEON_PALETTES[3]
    val violet = NEON_PALETTES[5]
    val cyan = NEON_PALETTES[0]
    val amber = NEON_PALETTES[8]
    val cobalt = NEON_PALETTES[7]
    return listOf(
      NamedSeed("wiz_snowy_owl", "Hedwig Snowy Owl", ThemeCategory.WIZARDING, NeonArchetype.OWL, "HORNED_OWL", "CUTE", frost, "CUTE_KAWAII", "FLOAT_BREATHE"),
      NamedSeed("wiz_fawkes_phoenix", "Fawkes Phoenix", ThemeCategory.WIZARDING, NeonArchetype.PHOENIX, "FLAME_PLUMES", "CUTE", crimson, "CUTE_KAWAII", "ENERGETIC_BOUNCE"),
      NamedSeed("wiz_golden_snitch", "Golden Snitch", ThemeCategory.WIZARDING, NeonArchetype.WAND_SNITCH, "GOLDEN_SNITCH", "SASSY", solar, "CUTE_KAWAII", "ENERGETIC_BOUNCE"),
      NamedSeed("wiz_sorting_hat", "Smirk Sorting Hat", ThemeCategory.WIZARDING, NeonArchetype.WAND_SNITCH, "SORTING_HAT", "SMUG", amber, "SASSY_WINK", "FLOAT_BREATHE"),
      NamedSeed("wiz_deathly_hallows", "Deathly Hallows Neon", ThemeCategory.WIZARDING, NeonArchetype.WAND_SNITCH, "DEATHLY_HALLOWS", "BOSS", violet, "CYBER_OVAL", "PULSE_ORBIT"),
      NamedSeed("wiz_elder_wand", "Elder Wand Sparks", ThemeCategory.WIZARDING, NeonArchetype.WAND_SNITCH, "ELDER_WAND", "ATTITUDE", cyan, "CUTE_KAWAII", "PULSE_ORBIT"),
      NamedSeed("wiz_lightning_scar", "Lightning Scar Core", ThemeCategory.WIZARDING, NeonArchetype.ARC_REACTOR, "CUTE_ARC_REACTOR", "CUTE", solar, "CUTE_KAWAII", "PULSE_ORBIT"),
      NamedSeed("wiz_patronus_stag", "Patronus Stag", ThemeCategory.WIZARDING, NeonArchetype.WOLF, "PATRONUS_ANTLER", "CUTE", frost, "CYBER_OVAL", "FLOAT_BREATHE"),
      NamedSeed("wiz_niffler", "Niffler Gold Paws", ThemeCategory.WIZARDING, NeonArchetype.BEAR, "NIFFLER_POUCH", "SASSY", amber, "CUTE_KAWAII", "ENERGETIC_BOUNCE"),
      NamedSeed("wiz_basilisk", "Basilisk Serpent", ThemeCategory.WIZARDING, NeonArchetype.SNAKE, "COBRA_HOOD", "FIERCE", mint, "SHARP_SLIT", "FLOAT_BREATHE"),
      NamedSeed("wiz_time_turner", "Time-Turner Core", ThemeCategory.WIZARDING, NeonArchetype.WAND_SNITCH, "TIME_TURNER", "CUTE", solar, "CUTE_KAWAII", "PULSE_ORBIT"),
      NamedSeed("wiz_gryffindor_lion", "Crimson Lion Crest", ThemeCategory.WIZARDING, NeonArchetype.CAT, "LION_MANE", "BOSS", crimson, "SHARP_SLIT", "ENERGETIC_BOUNCE"),
      NamedSeed("wiz_slytherin_serpent", "Emerald Serpent Crest", ThemeCategory.WIZARDING, NeonArchetype.SNAKE, "VIPER_FANGS", "SMUG", mint, "SHARP_SLIT", "FLOAT_BREATHE"),
      NamedSeed("wiz_ravenclaw_eagle", "Sapphire Eagle Crest", ThemeCategory.WIZARDING, NeonArchetype.OWL, "HORNED_OWL", "ATTITUDE", cobalt, "CYBER_OVAL", "FLOAT_BREATHE"),
      NamedSeed("wiz_hufflepuff_badger", "Amber Badger Crest", ThemeCategory.WIZARDING, NeonArchetype.BEAR, "BEAR_EARS", "CUTE", solar, "CUTE_KAWAII", "ENERGETIC_BOUNCE"),
      NamedSeed("wiz_cauldron", "Bubbling Cauldron", ThemeCategory.WIZARDING, NeonArchetype.WAND_SNITCH, "CAULDRON", "CUTE", mint, "CUTE_KAWAII", "FLOAT_BREATHE"),
      NamedSeed("wiz_nimbus_broom", "Nimbus Cyber Broom", ThemeCategory.WIZARDING, NeonArchetype.WAND_SNITCH, "BROOMSTICK", "ATTITUDE", amber, "SASSY_WINK", "ENERGETIC_BOUNCE"),
      NamedSeed("wiz_firebolt_broom", "Firebolt Nova Broom", ThemeCategory.WIZARDING, NeonArchetype.WAND_SNITCH, "BROOMSTICK", "FIERCE", crimson, "SHARP_SLIT", "ENERGETIC_BOUNCE"),
      NamedSeed("wiz_patronus_otter", "Patronus Otter", ThemeCategory.WIZARDING, NeonArchetype.AXOLOTL, "AXOLOTL_FRILLS", "CUTE", cyan, "CUTE_KAWAII", "FLOAT_BREATHE"),
      NamedSeed("wiz_chocolate_frog", "Cosmic Hop Frog", ThemeCategory.WIZARDING, NeonArchetype.SLIME, "WIZARD_STAR", "CUTE", violet, "CUTE_KAWAII", "ENERGETIC_BOUNCE"),
    )
  }

  private fun sciFiSeedCatalog(): List<NamedSeed> {
    val cyan = NEON_PALETTES[0]
    val frost = NEON_PALETTES[6]
    val mint = NEON_PALETTES[3]
    val solar = NEON_PALETTES[2]
    val sakura = NEON_PALETTES[1]
    val crimson = NEON_PALETTES[4]
    val violet = NEON_PALETTES[5]
    val cobalt = NEON_PALETTES[7]
    return listOf(
      NamedSeed("scifi_baymax", "Baymax Cute Visor", ThemeCategory.SCI_FI, NeonArchetype.DROID, "BAYMAX", "CUTE", frost, "BAYMAX_LINE", "FLOAT_BREATHE"),
      NamedSeed("scifi_astromech", "Astromech R2 Neon", ThemeCategory.SCI_FI, NeonArchetype.DROID, "ASTROMECH", "CUTE", cobalt, "CUTE_KAWAII", "ENERGETIC_BOUNCE"),
      NamedSeed("scifi_hover_pod", "Hover Pod Child", ThemeCategory.SCI_FI, NeonArchetype.DROID, "HOVER_POD", "CUTE", mint, "CUTE_KAWAII", "FLOAT_BREATHE"),
      NamedSeed("scifi_mando_visor", "Mandalorian Visor", ThemeCategory.SCI_FI, NeonArchetype.DROID, "MANDO_VISOR", "BOSS", frost, "VISOR_BAR", "FLOAT_BREATHE"),
      NamedSeed("scifi_kyber_saber", "Kyber Saber Blue", ThemeCategory.SCI_FI, NeonArchetype.HAMMER, "LIGHTSABER", "BOSS", cyan, "SHARP_SLIT", "ENERGETIC_BOUNCE"),
      NamedSeed("scifi_sith_saber", "Crimson Sith Saber", ThemeCategory.SCI_FI, NeonArchetype.HAMMER, "LIGHTSABER", "FIERCE", crimson, "SHARP_SLIT", "ENERGETIC_BOUNCE"),
      NamedSeed("scifi_tron_disc", "TRON Light Disc", ThemeCategory.SCI_FI, NeonArchetype.DROID, "LIGHT_DISC", "ATTITUDE", cyan, "VISOR_BAR", "PULSE_ORBIT"),
      NamedSeed("scifi_companion_cube", "Portal Companion Cube", ThemeCategory.SCI_FI, NeonArchetype.CUBE, "COMPANION_CUBE", "CUTE", sakura, "CUTE_KAWAII", "FLOAT_BREATHE"),
      NamedSeed("scifi_walle_bot", "Wall-E Binocular Bot", ThemeCategory.SCI_FI, NeonArchetype.DROID, "WALL_E", "CUTE", solar, "CUTE_KAWAII", "ENERGETIC_BOUNCE"),
      NamedSeed("scifi_eve_pod", "EVE Sleek Pod", ThemeCategory.SCI_FI, NeonArchetype.DROID, "EVE_POD", "CUTE", frost, "CUTE_KAWAII", "FLOAT_BREATHE"),
      NamedSeed("scifi_flux_cap", "Flux Capacitor", ThemeCategory.SCI_FI, NeonArchetype.ARC_REACTOR, "CUTE_ARC_REACTOR", "CUTE", solar, "CUTE_KAWAII", "PULSE_ORBIT"),
      NamedSeed("scifi_omnitrix", "Omnitrix Core", ThemeCategory.SCI_FI, NeonArchetype.DROID, "OMNITRIX", "ATTITUDE", mint, "SHARP_SLIT", "PULSE_ORBIT"),
      NamedSeed("scifi_cyber_samurai", "Cyberpunk Samurai", ThemeCategory.SCI_FI, NeonArchetype.SAMURAI_ONI, "CYBER_SAMURAI", "BOSS", crimson, "SHARP_SLIT", "FLOAT_BREATHE"),
      NamedSeed("scifi_holo_drone", "Holo Scout Drone", ThemeCategory.SCI_FI, NeonArchetype.DROID, "HOLO_DRONE", "SASSY", cyan, "SASSY_WINK", "PULSE_ORBIT"),
      NamedSeed("scifi_warp_core", "Subspace Warp Core", ThemeCategory.SCI_FI, NeonArchetype.ARC_REACTOR, "NANO_CORE", "BOSS", cobalt, "CYBER_OVAL", "PULSE_ORBIT"),
      NamedSeed("scifi_tardis_pulse", "Blue Box Pulse", ThemeCategory.SCI_FI, NeonArchetype.CUBE, "SPACE_CUBE", "CUTE", cobalt, "CUTE_KAWAII", "PULSE_ORBIT"),
      NamedSeed("scifi_eva_core", "EVA Unit Core", ThemeCategory.SCI_FI, NeonArchetype.SAMURAI_ONI, "CYBER_ONI", "FIERCE", violet, "SHARP_SLIT", "ENERGETIC_BOUNCE"),
      NamedSeed("scifi_tachikoma", "Spider Think Bot", ThemeCategory.SCI_FI, NeonArchetype.BOT, "ARACHNID_LEGS", "CUTE", cobalt, "CUTE_KAWAII", "ENERGETIC_BOUNCE"),
      NamedSeed("scifi_bb_orb", "Rolling BB Droid", ThemeCategory.SCI_FI, NeonArchetype.ORB, "ASTROMECH", "CUTE", solar, "CUTE_KAWAII", "ENERGETIC_BOUNCE"),
      NamedSeed("scifi_cortana", "Holo AI Prism", ThemeCategory.SCI_FI, NeonArchetype.ORB, "QUANTUM_RINGS", "SASSY", cyan, "SASSY_WINK", "PULSE_ORBIT"),
    )
  }

  private fun mythicSeedCatalog(): List<NamedSeed> {
    val sakura = NEON_PALETTES[1]
    val crimson = NEON_PALETTES[4]
    val violet = NEON_PALETTES[5]
    val solar = NEON_PALETTES[2]
    val cyan = NEON_PALETTES[0]
    val mint = NEON_PALETTES[3]
    val plasma = NEON_PALETTES[9]
    return listOf(
      NamedSeed("myth_nine_kitsune", "Nine-Tailed Kitsune", ThemeCategory.MYTHIC, NeonArchetype.SAMURAI_ONI, "KITSUNE_MASK", "SASSY", sakura, "SASSY_WINK", "FLOAT_BREATHE"),
      NamedSeed("myth_cyber_oni", "Cyber Oni Mask", ThemeCategory.MYTHIC, NeonArchetype.SAMURAI_ONI, "CYBER_ONI", "ATTITUDE", crimson, "SHARP_SLIT", "ENERGETIC_BOUNCE"),
      NamedSeed("myth_nebula_slime", "Squishy Nebula Slime", ThemeCategory.MYTHIC, NeonArchetype.SLIME, "NEBULA_SLIME", "CUTE", violet, "CUTE_KAWAII", "ENERGETIC_BOUNCE"),
      NamedSeed("myth_celestial_kraken", "Celestial Kraken", ThemeCategory.MYTHIC, NeonArchetype.JELLYFISH, "OCTO_CURLS", "BOSS", plasma, "SHARP_SLIT", "FLOAT_BREATHE"),
      NamedSeed("myth_thunder_raiju", "Thunder Raiju", ThemeCategory.MYTHIC, NeonArchetype.WOLF, "ALPHA_EARS", "FIERCE", solar, "SHARP_SLIT", "ENERGETIC_BOUNCE"),
      NamedSeed("myth_shadow_ninja", "Shadow Ninja", ThemeCategory.MYTHIC, NeonArchetype.SAMURAI_ONI, "CYBER_SAMURAI", "ATTITUDE", violet, "SHARP_SLIT", "FLOAT_BREATHE"),
      NamedSeed("myth_star_unicorn", "Starlight Unicorn", ThemeCategory.MYTHIC, NeonArchetype.BUNNY, "UNICORN_HORN", "CUTE", sakura, "CUTE_KAWAII", "ENERGETIC_BOUNCE"),
      NamedSeed("myth_mochi_slime", "Starlight Mochi Slime", ThemeCategory.MYTHIC, NeonArchetype.SLIME, "STAR_SPROUT", "CUTE", mint, "CUTE_KAWAII", "ENERGETIC_BOUNCE"),
      NamedSeed("myth_astral_dragon", "Astral Celestia Dragon", ThemeCategory.MYTHIC, NeonArchetype.DRAGON, "DRACO_HORNS", "BOSS", cyan, "CYBER_OVAL", "FLOAT_BREATHE"),
      NamedSeed("myth_lucky_neko", "Cyber Maneki-Neko", ThemeCategory.MYTHIC, NeonArchetype.CAT, "SHARP", "CUTE", solar, "CUTE_KAWAII", "ENERGETIC_BOUNCE"),
      NamedSeed("myth_cosmic_axolotl", "Nebula Cosmic Axolotl", ThemeCategory.MYTHIC, NeonArchetype.AXOLOTL, "AXOLOTL_FRILLS", "CUTE", cyan, "CUTE_KAWAII", "FLOAT_BREATHE"),
      NamedSeed("myth_void_tanuki", "Sakura Tanuki", ThemeCategory.MYTHIC, NeonArchetype.PANDA, "RACCOON_MASK", "SMUG", sakura, "SASSY_WINK", "ENERGETIC_BOUNCE"),
    )
  }

  private fun canonicalClassicAndMarvelEntries(): List<StoredPet> {
    return listOf(
      makePet(PetStoreManager.BUILT_IN_PET_ID, "Neon Cyber Cat", ThemeCategory.CUTE_ATTITUDE, NeonArchetype.CAT, "#00F0FF", "#7C4DFF", "#00E5FF", "CYBER_OVAL", "SHARP", "FLOAT_BREATHE", "CUTE", 1),
      makePet(PetStoreManager.BUILT_IN_CYBER_FOX_ID, "Neon Cyber Fox", ThemeCategory.CUTE_ATTITUDE, NeonArchetype.FOX, "#FF4D9D", "#00F0FF", "#FF4D9D", "SHARP_SLIT", "TALL_KITSUNE", "FLOAT_BREATHE", "SASSY", 2),
      makePet(PetStoreManager.BUILT_IN_PULSE_BOT_ID, "Pulse Bot", ThemeCategory.SCI_FI, NeonArchetype.BOT, "#00FFA3", "#00E5FF", "#00FFA3", "VISOR_BAR", "ANTENNA", "PULSE_ORBIT", "CUTE", 3),
      makePet(PetStoreManager.BUILT_IN_CORE_ORB_ID, "AMOLED Core", ThemeCategory.SCI_FI, NeonArchetype.ORB, "#9D7CFF", "#00F0FF", "#9D7CFF", "CYBER_OVAL", "ORBIT_HALO", "PULSE_ORBIT", "BOSS", 4),
      makePet(PetStoreManager.BUILTIN_VENOM_VIPER_ID, "Venom Viper", ThemeCategory.ANIMALS, NeonArchetype.SNAKE, "#00FFA3", "#7C4DFF", "#00FFA3", "SHARP_SLIT", "VIPER_FANGS", "FLOAT_BREATHE", "ATTITUDE", 5),
      makePet(PetStoreManager.BUILTIN_SOLAR_COBRA_ID, "Solar Cobra", ThemeCategory.ANIMALS, NeonArchetype.SNAKE, "#FFB800", "#FF3355", "#FFB800", "SHARP_SLIT", "COBRA_HOOD", "FLOAT_BREATHE", "FIERCE", 6),
      makePet(PetStoreManager.BUILTIN_INFERNO_DRAGON_ID, "Inferno Dragon", ThemeCategory.MYTHIC, NeonArchetype.DRAGON, "#FF3355", "#FFB800", "#FF3355", "SHARP_SLIT", "DRACO_HORNS", "FLOAT_BREATHE", "FIERCE", 7),
      makePet(PetStoreManager.BUILTIN_FROST_WYVERN_ID, "Frost Wyvern", ThemeCategory.MYTHIC, NeonArchetype.DRAGON, "#00F0FF", "#6BA6FF", "#00E5FF", "SHARP_SLIT", "CRYO_WINGS", "FLOAT_BREATHE", "BOSS", 8),
      makePet(PetStoreManager.BUILTIN_CYBER_WOLF_ID, "Cyber Wolf", ThemeCategory.ANIMALS, NeonArchetype.WOLF, "#6BA6FF", "#00F0FF", "#6BA6FF", "SHARP_SLIT", "ALPHA_EARS", "FLOAT_BREATHE", "ATTITUDE", 9),
      makePet(PetStoreManager.BUILTIN_NEON_TIGER_ID, "Neon Tiger", ThemeCategory.ANIMALS, NeonArchetype.CAT, "#FF8C00", "#00F0FF", "#FFB800", "SHARP_SLIT", "TIGER_STRIPES", "ENERGETIC_BOUNCE", "FIERCE", 10),
      makePet(PetStoreManager.BUILTIN_SHADOW_PANTHER_ID, "Shadow Panther", ThemeCategory.ANIMALS, NeonArchetype.CAT, "#9D7CFF", "#00F0FF", "#9D7CFF", "SHARP_SLIT", "PANTHER_MASK", "FLOAT_BREATHE", "BOSS", 11),
      makePet(PetStoreManager.BUILTIN_ARCTIC_FOX_ID, "Arctic Fox", ThemeCategory.CUTE_ATTITUDE, NeonArchetype.FOX, "#E0F7FA", "#00F0FF", "#6BA6FF", "CUTE_KAWAII", "ARCTIC_EARS", "FLOAT_BREATHE", "CUTE", 12),
      makePet(PetStoreManager.BUILTIN_PHOENIX_BLAZE_ID, "Phoenix Blaze", ThemeCategory.MYTHIC, NeonArchetype.PHOENIX, "#FF5722", "#FFD600", "#FF6D00", "SHARP_SLIT", "FLAME_PLUMES", "ENERGETIC_BOUNCE", "FIERCE", 13),
      makePet(PetStoreManager.BUILTIN_VOID_SPECTER_ID, "Void Specter", ThemeCategory.MYTHIC, NeonArchetype.GHOST, "#B388FF", "#00E5FF", "#9D7CFF", "CUTE_KAWAII", "SPECTRAL_WISP", "FLOAT_BREATHE", "SLEEPY", 14),
      makePet(PetStoreManager.BUILTIN_NEON_JELLYFISH_ID, "Neon Jellyfish", ThemeCategory.ANIMALS, NeonArchetype.JELLYFISH, "#FF4D9D", "#00F0FF", "#FF4D9D", "CUTE_KAWAII", "BIO_BELL", "FLOAT_BREATHE", "CUTE", 15),
      makePet(PetStoreManager.BUILTIN_CYBER_ARACHNID_ID, "Cyber Arachnid", ThemeCategory.SCI_FI, NeonArchetype.BOT, "#00FFA3", "#FF3355", "#00FFA3", "VISOR_BAR", "ARACHNID_LEGS", "PULSE_ORBIT", "ATTITUDE", 16),
      makePet(PetStoreManager.BUILTIN_NEON_OWL_ID, "Neon Owl", ThemeCategory.ANIMALS, NeonArchetype.OWL, "#FFB800", "#00E5FF", "#FFB800", "CYBER_OVAL", "HORNED_OWL", "FLOAT_BREATHE", "SMUG", 17),
      makePet(PetStoreManager.BUILTIN_PLASMA_REX_ID, "Plasma Rex", ThemeCategory.ANIMALS, NeonArchetype.DINO, "#00FFA3", "#FFB800", "#00FFA3", "SHARP_SLIT", "DORSAL_SPINES", "ENERGETIC_BOUNCE", "FIERCE", 18),
      makePet(PetStoreManager.BUILTIN_CYBER_BEAR_ID, "Cyber Bear", ThemeCategory.CUTE_ATTITUDE, NeonArchetype.BEAR, "#00E5FF", "#7C4DFF", "#00E5FF", "CUTE_KAWAII", "BEAR_EARS", "FLOAT_BREATHE", "CUTE", 19),
      makePet(PetStoreManager.BUILTIN_VOLT_BUNNY_ID, "Volt Bunny", ThemeCategory.CUTE_ATTITUDE, NeonArchetype.BUNNY, "#FFD600", "#00F0FF", "#FFD600", "CUTE_KAWAII", "BUNNY_EARS", "ENERGETIC_BOUNCE", "CUTE", 20),
      makePet(PetStoreManager.BUILTIN_NOVA_FALCON_ID, "Nova Falcon", ThemeCategory.ANIMALS, NeonArchetype.PHOENIX, "#FF3355", "#00F0FF", "#FFB800", "SHARP_SLIT", "AERO_WINGS", "ENERGETIC_BOUNCE", "BOSS", 21),
      makePet(PetStoreManager.BUILTIN_QUANTUM_ORB_ID, "Quantum Orb", ThemeCategory.SCI_FI, NeonArchetype.ORB, "#00F0FF", "#FF4D9D", "#7C4DFF", "CYBER_OVAL", "QUANTUM_RINGS", "PULSE_ORBIT", "CUTE", 22),
      makePet(PetStoreManager.MARVEL_ARC_REACTOR_ID, "Arc Reactor", ThemeCategory.MARVEL_VERSE, NeonArchetype.ARC_REACTOR, "#00F0FF", "#FFB800", "#00E5FF", "CYBER_OVAL", "REACTOR_COIL", "PULSE_ORBIT", "BOSS", 101),
      makePet(PetStoreManager.MARVEL_NEON_SPIDER_ID, "Neon Spider", ThemeCategory.MARVEL_VERSE, NeonArchetype.SPIDER, "#FF3355", "#00F0FF", "#FF3355", "SHARP_SLIT", "SPIDER_EMBLEM", "ENERGETIC_BOUNCE", "ATTITUDE", 102),
      makePet(PetStoreManager.MARVEL_SYMBIOTE_ID, "Symbiote Entity", ThemeCategory.MARVEL_VERSE, NeonArchetype.SYMBIOTE, "#E0E6FF", "#7C4DFF", "#9D7CFF", "SHARP_SLIT", "SYMBIOTE_TENDRILS", "FLOAT_BREATHE", "FIERCE", 103),
      makePet(PetStoreManager.MARVEL_NANO_CORE_ID, "Nano Core", ThemeCategory.MARVEL_VERSE, NeonArchetype.ARC_REACTOR, "#FFB800", "#FF3355", "#00F0FF", "VISOR_BAR", "NANO_CORE", "PULSE_ORBIT", "BOSS", 104),
      makePet(PetStoreManager.MARVEL_VIBRANIUM_SHIELD_ID, "Vibranium Shield", ThemeCategory.MARVEL_VERSE, NeonArchetype.SHIELD, "#00F0FF", "#FF3355", "#E0F7FA", "CYBER_OVAL", "VIBRANIUM_STAR", "PULSE_ORBIT", "BOSS", 105),
      makePet(PetStoreManager.MARVEL_MJOLNIR_ID, "Mjolnir Hammer", ThemeCategory.MARVEL_VERSE, NeonArchetype.HAMMER, "#6BA6FF", "#00F0FF", "#B0C4DE", "VISOR_BAR", "MJOLNIR", "FLOAT_BREATHE", "BOSS", 106),
      makePet(PetStoreManager.MARVEL_STORMBREAKER_ID, "Stormbreaker", ThemeCategory.MARVEL_VERSE, NeonArchetype.HAMMER, "#00FFA3", "#FFB800", "#00F0FF", "SHARP_SLIT", "STORMBREAKER", "ENERGETIC_BOUNCE", "FIERCE", 107),
      makePet(PetStoreManager.MARVEL_TESSERACT_ID, "Tesseract Cube", ThemeCategory.MARVEL_VERSE, NeonArchetype.CUBE, "#00E5FF", "#6BA6FF", "#00F0FF", "CYBER_OVAL", "SPACE_CUBE", "PULSE_ORBIT", "CUTE", 108),
      makePet(PetStoreManager.MARVEL_GAMMA_CORE_ID, "Gamma Core", ThemeCategory.MARVEL_VERSE, NeonArchetype.ORB, "#00FF66", "#9D7CFF", "#00FFA3", "SHARP_SLIT", "GAMMA_RAD", "PULSE_ORBIT", "FIERCE", 109),
      makePet(PetStoreManager.MARVEL_PANTHER_CORE_ID, "Panther Core", ThemeCategory.MARVEL_VERSE, NeonArchetype.CAT, "#AA00FF", "#00F0FF", "#9D7CFF", "SHARP_SLIT", "PANTHER_MASK", "FLOAT_BREATHE", "BOSS", 110),
      makePet(PetStoreManager.MARVEL_WEB_CORE_ID, "Web Core", ThemeCategory.MARVEL_VERSE, NeonArchetype.SPIDER, "#FF4D9D", "#00F0FF", "#FF3355", "CUTE_KAWAII", "WEB_FILAMENT", "ENERGETIC_BOUNCE", "CUTE", 111),
      makePet(PetStoreManager.MARVEL_INFINITY_CORE_ID, "Infinity Core", ThemeCategory.MARVEL_VERSE, NeonArchetype.ORB, "#FFD600", "#9D7CFF", "#00F0FF", "CYBER_OVAL", "INFINITY_STONES", "PULSE_ORBIT", "BOSS", 112),
    )
  }

  private fun makePet(
    id: String,
    name: String,
    category: ThemeCategory,
    arch: NeonArchetype,
    primaryHex: String,
    accentHex: String,
    glowHex: String,
    eyeStyle: String,
    crownStyle: String,
    motionStyle: String,
    personality: String,
    seed: Int,
    chassisType: String = "STANDARD_SLIM",
    reactorShape: String = "CIRCLE",
  ): StoredPet {
    val lines =
      mapOf(
        PetAction.IDLE.name to "$name pulsing with ${personality.lowercase(Locale.US)} energy.",
        PetAction.PLAY.name to "$name surging with neon sparks!",
        PetAction.SLEEP.name to "$name resting in AMOLED shadow.",
        PetAction.PANT.name to "$name venting thermal core.",
        PetAction.GLARE.name to "$name giving pure attitude.",
        PetAction.EAT.name to "$name absorbing SuperVOOC power!",
        PetAction.CURIOUS.name to "$name scanning live sensors.",
        PetAction.HAPPY.name to "$name glowing happily!",
      )
    val spec =
      NeonPetSpec(
        name = name,
        archetype = arch.name,
        primaryHex = primaryHex,
        accentHex = accentHex,
        glowHex = glowHex,
        eyeStyle = eyeStyle,
        earOrCrownStyle = crownStyle,
        motionStyle = motionStyle,
        emotionLines = lines,
        category = category.name,
        personality = personality,
        visualSeed = abs(seed),
        chassisType = chassisType,
        reactorShape = reactorShape,
      )
    return StoredPet(
      id = id,
      name = name,
      filePath = null,
      thumbPath = null,
      isBuiltIn = true,
      addedAtMs = 0L,
      targets = setOf(PetTarget.WIDGET.name, PetTarget.FLOATED.name),
      widgetFrameCount = WidgetFrameLimits.BUILT_IN_FRAME_COUNT,
      neonSpec = spec,
    )
  }

  private fun slugify(raw: String): String {
    return raw.lowercase(Locale.US)
      .replace(Regex("[^a-z0-9]+"), "_")
      .trim('_')
      .take(28)
      .ifBlank { "theme" }
  }
}
