package dev.touchgrass.logic

/** Apps that must never be covered, whatever the settings say. */
object SafetyRules {
    private val exact = setOf(
        "android", "com.android.systemui", "com.android.phone", "com.android.server.telecom",
        "com.android.incallui", "com.android.contacts", "com.google.android.contacts",
        "com.android.permissioncontroller", "com.google.android.permissioncontroller",
        "com.android.packageinstaller", "com.google.android.packageinstaller",
        "com.miui.packageinstaller", "com.miui.securitycenter", "com.miui.powerkeeper",
        "com.google.android.apps.safetyhub",
    )
    private val fragments = listOf("dialer", "incallui", "emergency", "telecom")

    /** @param discovered this phone's own dialer, settings and launcher packages */
    fun isProtected(pkg: String, discovered: Set<String> = emptySet()): Boolean =
        pkg in exact || pkg in discovered || pkg.endsWith(".settings") ||
            fragments.any { pkg.contains(it, ignoreCase = true) }
}
