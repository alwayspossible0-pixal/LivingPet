package com.manas.livingpet

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import com.manas.livingpet.core.EnvironmentSnapshot
import com.manas.livingpet.core.NeedleDecision
import com.manas.livingpet.core.PetAction
import com.manas.livingpet.core.PetStateVector

class ModelsSerializationTest {

  private val json = Json { ignoreUnknownKeys = true }

  @Test
  fun `snapshot and decision serialize cleanly`() {
    val snapshot =
      EnvironmentSnapshot(
        hr = 21,
        lux = 145.5f,
        bat = 64,
        chg = true,
        chargeWatts = 84.2f,
        tempC = 39.4f,
        scrMin = 14,
        appCat = "PRODUCTIVITY",
        steps1h = 310,
        idleMin = 0,
        prevMood = "CURIOUS",
      )
    val encoded = json.encodeToString(snapshot)
    val decoded = json.decodeFromString<EnvironmentSnapshot>(encoded)
    assertEquals(snapshot, decoded)

    val decision =
      NeedleDecision(
        act = PetAction.EAT,
        dE = 0.15f,
        dA = 0.05f,
        int = 0.85f,
        line = "Feasting on 84W SuperVOOC.",
      )
    val decodedDecision = json.decodeFromString<NeedleDecision>(json.encodeToString(decision))
    assertEquals(decision, decodedDecision)

    val state = PetStateVector()
    assertTrue(state.energyPct in 0..100)
  }
}
