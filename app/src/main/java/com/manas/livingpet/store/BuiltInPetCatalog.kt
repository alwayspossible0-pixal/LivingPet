/*
 * Powered by ALWAYS POSSIBLE
 * Owner: ALWAYS POSSIBLE
 * Layer: Data & Storage / Prebuilt 520+ Cute & Attitude, Marvel, Wizarding & Sci-Fi Catalog
 */
package com.manas.livingpet.store

import com.manas.livingpet.core.NeonArchetype
import com.manas.livingpet.core.NeonPetSpec
import com.manas.livingpet.core.ThemeCategory

/**
 * Powered by ALWAYS POSSIBLE — Exposes the unified 580+ built-in Neon Theme catalog
 * generated deterministically by [PrebuiltCatalogGenerator] with Cute Arc Reactor featured #1.
 */
object BuiltInPetCatalog {

  val ALL_BUILT_IN_NEON_PETS: List<StoredPet> = PrebuiltCatalogGenerator.buildAll()

  private val byId: Map<String, StoredPet> = ALL_BUILT_IN_NEON_PETS.associateBy { it.id }

  private val specById: Map<String, NeonPetSpec> =
    ALL_BUILT_IN_NEON_PETS.mapNotNull { pet -> pet.neonSpec?.let { pet.id to it } }.toMap()

  val BUILT_IN_CYBER_CAT: StoredPet =
    byId[PetStoreManager.BUILT_IN_PET_ID] ?: ALL_BUILT_IN_NEON_PETS.first()

  val BUILT_IN_CYBER_FOX: StoredPet =
    byId[PetStoreManager.BUILT_IN_CYBER_FOX_ID] ?: BUILT_IN_CYBER_CAT

  val BUILT_IN_PULSE_BOT: StoredPet =
    byId[PetStoreManager.BUILT_IN_PULSE_BOT_ID] ?: BUILT_IN_CYBER_CAT

  val BUILT_IN_CORE_ORB: StoredPet =
    byId[PetStoreManager.BUILT_IN_CORE_ORB_ID] ?: BUILT_IN_CYBER_CAT

  val IRON_MAN_ARMORY_ITEMS: List<StoredPet> =
    ALL_BUILT_IN_NEON_PETS.filter {
      it.neonSpec?.category == ThemeCategory.IRON_MAN_ARMORY.name ||
        it.id.startsWith("ironman_suit_") ||
        it.id.startsWith("ironman_gadget_")
    }

  val IRON_MAN_FULL_SUITS: List<StoredPet> =
    ALL_BUILT_IN_NEON_PETS.filter {
      it.neonSpec?.category == ThemeCategory.IRON_MAN_FULL_SUITS.name ||
        it.neonSpec?.archetype == NeonArchetype.IRON_MAN_FULL_BODY.name ||
        it.id.startsWith("ironman_full_")
    }

  val STARK_HOLOGRAM_ITEMS: List<StoredPet> =
    ALL_BUILT_IN_NEON_PETS.filter {
      it.neonSpec?.category == ThemeCategory.STARK_HOLOGRAMS.name ||
        it.neonSpec?.archetype == NeonArchetype.STARK_HOLOGRAM_3D.name ||
        it.id.startsWith("holo_")
    }

  val MARVEL_NEON_ITEMS: List<StoredPet> =
    ALL_BUILT_IN_NEON_PETS.filter {
      it.neonSpec?.category == ThemeCategory.MARVEL_VERSE.name ||
        it.neonSpec?.category == ThemeCategory.IRON_MAN_ARMORY.name ||
        it.neonSpec?.category == ThemeCategory.IRON_MAN_FULL_SUITS.name ||
        it.neonSpec?.category == ThemeCategory.STARK_HOLOGRAMS.name ||
        it.id.startsWith("marvel_") ||
        it.id.startsWith("ironman_") ||
        it.id.startsWith("holo_")
    }

  val PREBUILT_NEON_PETS: List<StoredPet> =
    ALL_BUILT_IN_NEON_PETS.filterNot {
      it.neonSpec?.category == ThemeCategory.MARVEL_VERSE.name ||
        it.neonSpec?.category == ThemeCategory.IRON_MAN_ARMORY.name ||
        it.neonSpec?.category == ThemeCategory.IRON_MAN_FULL_SUITS.name ||
        it.neonSpec?.category == ThemeCategory.STARK_HOLOGRAMS.name ||
        it.id.startsWith("marvel_") ||
        it.id.startsWith("ironman_") ||
        it.id.startsWith("holo_")
    }

  fun specForId(petId: String): NeonPetSpec? = specById[petId]
}
