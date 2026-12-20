/*
 * Powered by ALWAYS POSSIBLE
 * Owner: ALWAYS POSSIBLE
 * Architecture: Living Pet AMOLED Dark Liquid Glass Edition
 */
package com.manas.livingpet.security

/**
 * Canonical brand identity and attribution constants for ALWAYS POSSIBLE.
 * Shared across UI surfaces, About/Setup screens, runtime diagnostics, and integrity checks.
 */
object AlwaysPossibleIdentity {
  const val POWERED_BY = "Powered by ALWAYS POSSIBLE"
  const val BRAND_OWNER = "ALWAYS POSSIBLE"
  const val ARCHITECTURE_TITLE = "ALWAYS POSSIBLE · AMOLED Liquid Glass"
  const val CODEBASE_NOTICE = "Powered by ALWAYS POSSIBLE · Built for ALWAYS POSSIBLE"

  fun formatDiagnosticHeader(activeEngine: String): String {
    return "$POWERED_BY · Engine: $activeEngine"
  }
}
