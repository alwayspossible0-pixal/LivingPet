/*
 * Powered by ALWAYS POSSIBLE
 * Owner: ALWAYS POSSIBLE
 * Layer: Core Domain Models
 */
package com.manas.livingpet.core

import kotlinx.serialization.Serializable

@Serializable
enum class PetAction {
  IDLE,
  PLAY,
  SLEEP,
  PANT,
  GLARE,
  EAT,
  CURIOUS,
  HAPPY,
}

@Serializable
data class EnvironmentSnapshot(
  val hr: Int,
  val lux: Float,
  val bat: Int,
  val chg: Boolean,
  val chargeWatts: Float,
  val tempC: Float,
  val scrMin: Int,
  val appCat: String,
  val steps1h: Int,
  val idleMin: Int,
  val prevMood: String,
)

@Serializable
data class PetStateVector(
  val energy: Float = 0.78f,
  val curiosity: Float = 0.62f,
  val affection: Float = 0.74f,
  val heatStress: Float = 0.05f,
  val currentAction: PetAction = PetAction.IDLE,
  val reactionTag: String = "HOMEOSTASIS_CALM",
  val statusLine: String = "Pulse steady. Habitat synchronized.",
  val intensity: Float = 0.45f,
  val lastUpdatedMs: Long = System.currentTimeMillis(),
) {
  val energyPct: Int
    get() = (energy * 100f).toInt().coerceIn(0, 100)

  val curiosityPct: Int
    get() = (curiosity * 100f).toInt().coerceIn(0, 100)

  val affectionPct: Int
    get() = (affection * 100f).toInt().coerceIn(0, 100)

  val heatStressPct: Int
    get() = (heatStress * 100f).toInt().coerceIn(0, 100)
}

@Serializable
data class NeedleDecision(
  val act: PetAction,
  val dE: Float,
  val dA: Float,
  val int: Float,
  val line: String,
)

enum class PetInteraction {
  FEED,
  PET,
  PLAY,
}

enum class TelemetrySourceMode {
  ROOT_SYSFS,
  BATTERY_MANAGER_FALLBACK,
}

@Serializable
data class SysfsTelemetry(
  val currentMicroAmps: Long = 0L,
  val voltageMicroVolts: Long = 0L,
  val chargeWatts: Float = 0f,
  val tempC: Float = 32.0f,
  val isCharging: Boolean = false,
  val sourceMode: TelemetrySourceMode = TelemetrySourceMode.BATTERY_MANAGER_FALLBACK,
  val rootVerified: Boolean = false,
  val sysfsPathUsed: String = "BatteryManager",
)

@Serializable
enum class PetTarget {
  WIDGET,
  FLOATED,
}

@Serializable
enum class PreviewViewMode {
  WIDGET,
  FLOATED,
}

object WidgetFrameLimits {
  const val BUILT_IN_FRAME_COUNT = 6
  const val FLIP_INTERVAL_MS = 220L
}

@Serializable
enum class ThemeCategory(val displayLabel: String) {
  CUTE_ATTITUDE("Cute & Attitude"),
  IRON_MAN_ARMORY("Iron Man Armory"),
  IRON_MAN_FULL_SUITS("Iron Man Full Suits"),
  STARK_HOLOGRAMS("Stark Holograms"),
  MARVEL_VERSE("Marvel Verse"),
  WIZARDING("Wizarding"),
  SCI_FI("Sci-Fi & Gadgets"),
  ANIMALS("Animals"),
  MYTHIC("Mythic & Cosmic"),
  AI_CREATED("AI Created"),
}

@Serializable
enum class PhotoFxMode(val label: String) {
  NEON_ALPHA_FX("Neon Alpha Extract"),
  STARK_HOLOGRAM_FX("J.A.R.V.I.S. Hologram FX"),
  HD_SUIT_HUD_FX("HD Realistic + HUD FX"),
}

@Serializable
enum class NeonArchetype {
  CAT,
  FOX,
  BOT,
  ORB,
  DRAGON,
  WOLF,
  SNAKE,
  PHOENIX,
  GHOST,
  JELLYFISH,
  OWL,
  DINO,
  ARC_REACTOR,
  SPIDER,
  SYMBIOTE,
  SHIELD,
  HAMMER,
  CUBE,
  BUNNY,
  PANDA,
  BEAR,
  PENGUIN,
  AXOLOTL,
  SHARK,
  CROWN_HELM,
  GAUNTLET,
  WAND_SNITCH,
  DROID,
  SAMURAI_ONI,
  SLIME,
  FROG,
  IRON_MAN_HELMET,
  HULKBUSTER_SUIT,
  REPULSOR_PALM,
  ARC_REACTOR_TRIANGLE,
  NANO_GAUNTLET,
  NANO_SHIELD,
  NANO_BLADE,
  EDITH_GLASSES,
  JARVIS_CORE,
  STARK_BRIEFCASE,
  MISSILE_POD,
  STARK_BOT,
  IRON_MAN_FULL_BODY,
  STARK_HOLOGRAM_3D,
  CUSTOM_PHOTO_SUIT,
}

@Serializable
data class NeonPetSpec(
  val name: String,
  val archetype: String = NeonArchetype.CAT.name,
  val primaryHex: String = "#00F0FF",
  val accentHex: String = "#7C4DFF",
  val glowHex: String = "#00E5FF",
  val eyeStyle: String = "CYBER_OVAL",
  val earOrCrownStyle: String = "SHARP",
  val motionStyle: String = "FLOAT_BREATHE",
  val emotionLines: Map<String, String> = emptyMap(),
  val category: String = ThemeCategory.CUTE_ATTITUDE.name,
  val personality: String = "CUTE",
  val visualSeed: Int = 0,
  val chassisType: String = "STANDARD_SLIM",
  val reactorShape: String = "CIRCLE",
  val customPhotoPath: String? = null,
  val photoFxMode: String? = null,
)
