package com.example.stockfishchess.game

import kotlin.math.roundToInt

/**
 * Six equal-width named tiers on the engine strength slider, plus the far-right
 * unrestricted Stockfish 19 maximum (`3650 ELO (Max)`).
 *
 * Internal numeric calibration ranges are never shown in the UI except at Max,
 * where Stockfish 19's unrestricted strength is known to be 3650 ELO.
 */
enum class EngineStrengthTier(
    val displayName: String,
    val shortLabel: String,
    val minElo: Int,
    val maxElo: Int
) {
    MINIMUM("Minimum", "Min", 200, 200),
    BEGINNER("Beginner", "Beg", 201, 759),
    NOVICE("Novice", "Nov", 760, 1319),
    INTERMEDIATE("Intermediate", "Int", 1320, 1787),
    ADVANCED("Advanced", "Adv", 1788, 2255),
    MASTER("Master", "Mst", 2256, 2723),
    GRANDMASTER("Grandmaster", "GM", 2724, 3190),
    MAX("3650 ELO (Max)", "Max", 3650, 3650)
}

/**
 * Single source of truth mapping between equal-space slider steps (`0..60`),
 * internal engine strength values (`200..3650`), and user-facing strength labels.
 */
object EngineStrength {
    const val MIN_ELO = 200
    const val STOCKFISH_MIN_ELO = 1320
    const val STOCKFISH_MAX_ELO = 3190
    const val MAX_ELO = 3650

    const val STEPS_PER_TIER = 10
    const val NAMED_TIER_COUNT = 6
    const val MAX_STEP = NAMED_TIER_COUNT * STEPS_PER_TIER // 60

    val NAMED_TIERS: List<EngineStrengthTier> = listOf(
        EngineStrengthTier.BEGINNER,
        EngineStrengthTier.NOVICE,
        EngineStrengthTier.INTERMEDIATE,
        EngineStrengthTier.ADVANCED,
        EngineStrengthTier.MASTER,
        EngineStrengthTier.GRANDMASTER
    )

    fun clampElo(elo: Int): Int = elo.coerceIn(MIN_ELO, MAX_ELO)

    fun tierForElo(elo: Int): EngineStrengthTier {
        val clamped = clampElo(elo)
        if (clamped <= MIN_ELO) return EngineStrengthTier.MINIMUM
        if (clamped >= MAX_ELO) return EngineStrengthTier.MAX
        for (tier in NAMED_TIERS) {
            if (clamped <= tier.maxElo) return tier
        }
        // Legacy saved games between 3191..3649 stay labeled Grandmaster rather than claiming 3650 ELO.
        return EngineStrengthTier.GRANDMASTER
    }

    fun tierForStep(step: Int): EngineStrengthTier {
        val clamped = step.coerceIn(0, MAX_STEP)
        if (clamped <= 0) return EngineStrengthTier.MINIMUM
        if (clamped >= MAX_STEP) return EngineStrengthTier.MAX
        return NAMED_TIERS[clamped / STEPS_PER_TIER]
    }

    /**
     * Converts an equal-space slider step (`0..60`) into the internal strength value (`200..3650`).
     * Step `0` is Minimum (`200`), steps `1..59` divide evenly across the 6 named tiers, and step `60` is Max (`3650`).
     */
    fun stepToElo(step: Int): Int {
        val clamped = step.coerceIn(0, MAX_STEP)
        if (clamped <= 0) return MIN_ELO
        if (clamped >= MAX_STEP) return MAX_ELO
        val tierIdx = clamped / STEPS_PER_TIER
        val subStep = clamped % STEPS_PER_TIER
        val tier = NAMED_TIERS[tierIdx]
        val zoneStartElo = if (tierIdx == 0) MIN_ELO else tier.minElo
        val fraction = subStep.toFloat() / (STEPS_PER_TIER - 1).toFloat()
        return (zoneStartElo + fraction * (tier.maxElo - zoneStartElo)).roundToInt()
    }

    /**
     * Converts an internal strength value (`200..3650`) into the nearest equal-space slider step (`0..60`).
     */
    fun eloToStep(elo: Int): Int {
        val clamped = clampElo(elo)
        if (clamped <= MIN_ELO) return 0
        if (clamped >= MAX_ELO) return MAX_STEP
        for (idx in NAMED_TIERS.indices) {
            val tier = NAMED_TIERS[idx]
            if (clamped <= tier.maxElo) {
                val zoneStartElo = if (idx == 0) MIN_ELO else tier.minElo
                val span = (tier.maxElo - zoneStartElo).coerceAtLeast(1)
                val fraction = ((clamped - zoneStartElo).toFloat() / span.toFloat()).coerceIn(0f, 1f)
                val minSubStep = if (idx == 0) 1 else 0
                val subStep = (fraction * (STEPS_PER_TIER - 1))
                    .roundToInt()
                    .coerceIn(minSubStep, STEPS_PER_TIER - 1)
                return idx * STEPS_PER_TIER + subStep
            }
        }
        return MAX_STEP - 1
    }

    /**
     * Full label shown in slider headers (`Beginner`, `Novice`, ..., `Grandmaster`, `3650 ELO (Max)`).
     */
    fun formatLabel(elo: Int): String = tierForElo(elo).displayName

    /**
     * Compact label for player headers and saved-game titles (`Beginner`, ..., `Grandmaster`, `3650 ELO`).
     */
    fun formatCompactLabel(elo: Int): String {
        val tier = tierForElo(elo)
        return if (tier == EngineStrengthTier.MAX) "3650 ELO" else tier.displayName
    }
}
