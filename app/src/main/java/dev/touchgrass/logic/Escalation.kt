package dev.touchgrass.logic

object Escalation {
    /** Damage at the instant the limit is passed. */
    const val INITIAL = 0.04f
    /** The last effect joins in at this severity. */
    const val LAST_START = 0.6f

    /** 0 = no damage, 1 = ruined. */
    fun severity(usedMs: Long, limitMs: Long, fullDamageMs: Long): Float {
        if (usedMs < limitMs) return 0f
        val t = (usedMs - limitMs).toFloat() / fullDamageMs.coerceAtLeast(1)
        return (INITIAL + (1 - INITIAL) * t).coerceIn(0f, 1f)
    }

    /**
     * Strength of each enabled effect. Starts are spread over the *enabled* ones, so there's always
     * something at the limit, even if only a normally-late effect is switched on.
     */
    fun levels(severity: Float, settings: Settings): Map<EffectType, Float> {
        val on = EffectType.entries.filter { settings.effect(it).on }
        return on.withIndex().associate { (i, type) ->
            val start = if (on.size < 2) 0f else LAST_START * i / (on.size - 1)
            val raw = ((severity - start) / (1 - start)).coerceIn(0f, 1f)
            type to raw * settings.effect(type).intensity.coerceIn(0f, 1f)
        }
    }

    /** 0 = gentle .. 3 = savage. */
    fun roastTier(severity: Float): Int = (severity * 4).toInt().coerceIn(0, 3)
}
