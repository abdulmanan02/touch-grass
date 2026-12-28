package dev.touchgrass.logic

/** Declared in the order they join in as things get worse. */
enum class EffectType(val title: String, val blurb: String) {
    ROAST("Roast messages", "Insults that get harsher over time"),
    COBWEB("Cobwebs", "Webs grow from the corners"),
    FOG("Fog", "Slowly hides the screen"),
    CRACK("Cracked glass", "Cracks spread when you tap"),
    CAT("Cat", "Walks in, sits down, stays"),
    MELT("Melting goo", "Slime drips down the screen"),
}

data class EffectConfig(val on: Boolean = true, val intensity: Float = 0.8f)

data class Settings(
    val enabled: Boolean = true,
    /** Watched package -> limit in minutes. */
    val limits: Map<String, Int> = emptyMap(),
    val minutesToFullDamage: Int = 10,
    val breakMinutes: Int = 10,
    val snoozeMinutes: Int = 10,
    val sound: Boolean = true,
    val vibration: Boolean = true,
    val effects: Map<EffectType, EffectConfig> = EffectType.entries.associateWith { EffectConfig() },
    val customRoasts: List<String> = emptyList(),
    val onlyCustomRoasts: Boolean = false,
    /** Test mode and snooze are timestamps so that neither can be left on by accident. */
    val testModeUntil: Long = 0,
    val snoozedUntil: Long = 0,
    val autostartConfirmed: Boolean = false,
) {
    fun isTestMode(now: Long) = now < testModeUntil
    fun isSnoozed(now: Long) = now < snoozedUntil
    fun effect(type: EffectType) = effects[type] ?: EffectConfig()

    fun timing(pkg: String, now: Long): Timing? {
        val limit = limits[pkg] ?: return null
        return if (isTestMode(now)) Timing.TEST
        else Timing(limit * MINUTE, minutesToFullDamage * MINUTE, breakMinutes * MINUTE)
    }

    companion object {
        const val MINUTE = 60_000L
        const val TEST_MODE_MS = 15 * MINUTE
    }
}

data class Timing(val limitMs: Long, val fullDamageMs: Long, val breakMs: Long) {
    companion object {
        /** 10 s limit, everything ruined 40 s later, 15 s break heals it. */
        val TEST = Timing(10_000, 40_000, 15_000)
    }
}
