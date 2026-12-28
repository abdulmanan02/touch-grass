package dev.touchgrass.logic

data class AppUsage(val usedMs: Long, val lastSeenAt: Long)

/**
 * Accumulates time per watched app. Leaving an app keeps its total; only staying away for a full
 * break clears it, so quickly closing and reopening changes nothing.
 */
class UsageEngine(initial: Map<String, AppUsage> = emptyMap()) {
    private val usage = initial.toMutableMap()
    private var lastTick = -1L
    private var lastPkg: String? = null

    /**
     * @param pkg watched app now in the foreground, or null (other app, screen off, locked)
     * @param counting false while snoozed: time is frozen, but it isn't a break either
     * @return time used in [pkg] so far
     */
    fun tick(now: Long, pkg: String?, breakMs: Long, counting: Boolean = true): Long {
        val delta = if (pkg != null && pkg == lastPkg) (now - lastTick).coerceIn(0, MAX_STEP_MS) else 0
        lastTick = now
        lastPkg = pkg
        if (pkg == null) return 0
        val previous = usage[pkg]
        val base = if (previous == null || now - previous.lastSeenAt >= breakMs) 0 else previous.usedMs
        val used = base + if (counting) delta else 0
        usage[pkg] = AppUsage(used, now)
        return used
    }

    fun snapshot(): Map<String, AppUsage> = usage.toMap()

    fun reset() {
        usage.clear()
        lastPkg = null
    }

    companion object {
        /** Ticks come about once a second; a bigger gap means we weren't really watching. */
        const val MAX_STEP_MS = 5_000L
    }
}
