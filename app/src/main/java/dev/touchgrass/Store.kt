package dev.touchgrass

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import dev.touchgrass.logic.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

/** Settings and running totals, kept in private app storage. */
object Store {
    private lateinit var prefs: SharedPreferences
    private val state = MutableStateFlow(Settings())
    val settings: StateFlow<Settings> get() = state

    private val defaultApps = listOf(
        "com.instagram.android", "com.instagram.lite", "com.zhiliaoapp.musically", "com.ss.android.ugc.trill",
        "com.google.android.youtube", "com.facebook.katana", "com.facebook.lite", "com.twitter.android",
        "com.snapchat.android",
    )
    const val DEFAULT_LIMIT = 15

    fun init(context: Context) {
        prefs = context.getSharedPreferences("touchgrass", Context.MODE_PRIVATE)
        val saved = prefs.getString("settings", null)
        state.value = saved?.let {
            runCatching { decode(it) }.onFailure { e -> Log.w("TouchGrass", "settings unreadable", e) }.getOrNull()
        } ?: Settings(limits = defaultApps.filter { Apps.isInstalled(context, it) }.associateWith { DEFAULT_LIMIT })
    }

    @Synchronized
    fun update(change: (Settings) -> Settings) {
        state.value = change(state.value)
        prefs.edit().putString("settings", encode(state.value)).apply()
    }

    fun loadUsage(): Map<String, AppUsage> = runCatching {
        val o = JSONObject(prefs.getString("usage", "{}")!!)
        o.keys().asSequence().associateWith { k -> o.getJSONArray(k).let { AppUsage(it.getLong(0), it.getLong(1)) } }
    }.getOrDefault(emptyMap())

    fun saveUsage(usage: Map<String, AppUsage>) {
        val o = JSONObject()
        usage.forEach { (k, v) -> o.put(k, JSONArray().put(v.usedMs).put(v.lastSeenAt)) }
        prefs.edit().putString("usage", o.toString()).apply()
    }

    fun encode(s: Settings): String = JSONObject().apply {
        put("enabled", s.enabled)
        put("limits", JSONObject(s.limits))
        put("full", s.minutesToFullDamage); put("break", s.breakMinutes); put("snooze", s.snoozeMinutes)
        put("sound", s.sound); put("vibration", s.vibration)
        put("effects", JSONObject().apply {
            s.effects.forEach { (t, c) -> put(t.name, JSONObject().put("on", c.on).put("intensity", c.intensity.toDouble())) }
        })
        put("roasts", JSONArray(s.customRoasts)); put("onlyCustom", s.onlyCustomRoasts)
        put("testUntil", s.testModeUntil); put("snoozedUntil", s.snoozedUntil)
        put("autostart", s.autostartConfirmed)
    }.toString()

    fun decode(json: String): Settings {
        val o = JSONObject(json); val d = Settings()
        val limits = o.getJSONObject("limits")
        val effects = o.optJSONObject("effects") ?: JSONObject()
        val roasts = o.optJSONArray("roasts") ?: JSONArray()
        return Settings(
            enabled = o.optBoolean("enabled", d.enabled),
            limits = limits.keys().asSequence().associateWith { limits.getInt(it) },
            minutesToFullDamage = o.optInt("full", d.minutesToFullDamage),
            breakMinutes = o.optInt("break", d.breakMinutes),
            snoozeMinutes = o.optInt("snooze", d.snoozeMinutes),
            sound = o.optBoolean("sound", d.sound),
            vibration = o.optBoolean("vibration", d.vibration),
            effects = EffectType.entries.associateWith { t ->
                effects.optJSONObject(t.name)?.let { EffectConfig(it.getBoolean("on"), it.getDouble("intensity").toFloat()) } ?: EffectConfig()
            },
            customRoasts = List(roasts.length()) { roasts.getString(it) },
            onlyCustomRoasts = o.optBoolean("onlyCustom", d.onlyCustomRoasts),
            testModeUntil = o.optLong("testUntil"), snoozedUntil = o.optLong("snoozedUntil"),
            autostartConfirmed = o.optBoolean("autostart"),
        )
    }
}
