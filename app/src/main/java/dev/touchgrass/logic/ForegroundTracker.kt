package dev.touchgrass.logic

/** Works out the foreground app from a stream of activity resumed/paused events. */
class ForegroundTracker {
    private var pkg: String? = null
    private var activity: String? = null
    private var emptySince = -1L

    fun onResumed(pkg: String, activity: String?) {
        this.pkg = pkg
        this.activity = activity
        emptySince = -1
    }

    fun onPaused(pkg: String, activity: String?, at: Long) {
        if (pkg == this.pkg && activity == this.activity && emptySince < 0) emptySince = at
    }

    /** Between two screens nothing is resumed for a moment; the grace stops effects flickering. */
    fun current(now: Long): String? =
        if (emptySince >= 0 && now - emptySince > GRACE_MS) null else pkg

    companion object { const val GRACE_MS = 1_000L }
}
