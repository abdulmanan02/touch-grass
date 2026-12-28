package dev.touchgrass

import dev.touchgrass.logic.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

private const val APP = "com.instagram.android"
private const val OTHER = "com.zhiliaoapp.musically"
private const val MIN = Settings.MINUTE

class UsageEngineTest {
    private val engine = UsageEngine()
    private var now = 1_000_000L

    private fun use(pkg: String?, seconds: Int, counting: Boolean = true): Long {
        var used = 0L
        repeat(seconds) { now += 1000; used = engine.tick(now, pkg, 10 * MIN, counting) }
        return used
    }

    @Test fun `time accumulates while the app is open`() {
        engine.tick(now, APP, 10 * MIN)
        assertEquals(60_000, use(APP, 60))
    }

    @Test fun `quick reopen keeps the damage`() {
        engine.tick(now, APP, 10 * MIN)
        use(APP, 60)
        use(null, 9 * 60)
        assertTrue(use(APP, 1) >= 60_000)
    }

    @Test fun `a full break resets it`() {
        engine.tick(now, APP, 10 * MIN)
        use(APP, 60)
        use(null, 10 * 60)
        assertEquals(0, use(APP, 1))
    }

    @Test fun `several short breaks do not add up to a long one`() {
        engine.tick(now, APP, 10 * MIN)
        use(APP, 60)
        repeat(4) { use(null, 5 * 60); use(APP, 2) }
        assertTrue(use(APP, 1) >= 60_000)
    }

    @Test fun `apps have separate totals and one is a break from the other`() {
        engine.tick(now, APP, 10 * MIN)
        use(APP, 60)
        val other = use(OTHER, 10 * 60)
        assertEquals(599_000, other)
        assertEquals(0, use(APP, 1))
    }

    @Test fun `snooze freezes the total without counting as a break`() {
        engine.tick(now, APP, 10 * MIN)
        val before = use(APP, 60)
        assertEquals(before, use(APP, 20 * 60, counting = false))
        assertEquals(before + 1000, use(APP, 1))
    }

    @Test fun `stalled ticks are capped`() {
        engine.tick(now, APP, 10 * MIN)
        now += 5 * MIN
        assertEquals(UsageEngine.MAX_STEP_MS, engine.tick(now, APP, 10 * MIN))
    }

    @Test fun `clock going backwards never removes time`() {
        engine.tick(now, APP, 10 * MIN)
        val before = use(APP, 30)
        now -= 60 * MIN
        assertEquals(before, engine.tick(now, APP, 10 * MIN))
    }

    @Test fun `totals survive a service restart`() {
        engine.tick(now, APP, 10 * MIN)
        use(APP, 60)
        val restarted = UsageEngine(engine.snapshot())
        assertEquals(60_000, restarted.tick(now + 30_000, APP, 10 * MIN))
        assertEquals(0, UsageEngine(engine.snapshot()).tick(now + 11 * MIN, APP, 10 * MIN))
    }

    @Test fun `reset clears everything`() {
        engine.tick(now, APP, 10 * MIN)
        use(APP, 60)
        engine.reset()
        assertEquals(0, use(APP, 1))
    }
}

class EscalationTest {
    private val all = Settings()

    @Test fun `nothing happens before the limit`() {
        val s = Escalation.severity(15 * MIN - 1, 15 * MIN, 10 * MIN)
        assertEquals(0f, s, 0f)
        assertTrue(Escalation.levels(s, all).values.all { it == 0f })
    }

    @Test fun `starts mild at the limit and tops out`() {
        assertEquals(Escalation.INITIAL, Escalation.severity(15 * MIN, 15 * MIN, 10 * MIN), 1e-6f)
        assertEquals(1f, Escalation.severity(25 * MIN, 15 * MIN, 10 * MIN), 1e-6f)
        assertEquals(1f, Escalation.severity(500 * MIN, 15 * MIN, 10 * MIN), 0f)
    }

    @Test fun `severity and every level only ever rise`() {
        var last = 0f
        var lastLevels = Escalation.levels(0f, all)
        for (sec in 0..1800) {
            val s = Escalation.severity(sec * 1000L, 5 * MIN, 10 * MIN)
            val levels = Escalation.levels(s, all)
            assertTrue(s >= last)
            for (t in EffectType.entries) assertTrue(levels.getValue(t) >= lastLevels.getValue(t))
            last = s; lastLevels = levels
        }
    }

    @Test fun `faster escalation is worse sooner`() {
        assertTrue(Escalation.severity(17 * MIN, 15 * MIN, 3 * MIN) > Escalation.severity(17 * MIN, 15 * MIN, 20 * MIN))
    }

    @Test fun `effects join one at a time`() {
        fun active(s: Float) = Escalation.levels(s, all).count { it.value > 0 }
        assertEquals(1, active(Escalation.INITIAL))
        assertTrue(active(0.3f) in 2..4)
        assertEquals(EffectType.entries.size, active(0.9f))
    }

    @Test fun `a single late effect still starts at the limit`() {
        val only = Settings(effects = EffectType.entries.associateWith { EffectConfig(on = it == EffectType.MELT) })
        val levels = Escalation.levels(Escalation.INITIAL, only)
        assertEquals(setOf(EffectType.MELT), levels.keys)
        assertTrue(levels.getValue(EffectType.MELT) > 0)
    }

    @Test fun `intensity scales the maximum`() {
        val half = Settings(effects = EffectType.entries.associateWith { EffectConfig(true, 0.5f) })
        assertTrue(Escalation.levels(1f, half).values.all { it == 0.5f })
    }

    @Test fun `roast tiers cover the range`() {
        assertEquals(listOf(0, 1, 2, 3, 3), listOf(0.04f, 0.3f, 0.6f, 0.8f, 1f).map(Escalation::roastTier))
    }
}

class SettingsTest {
    @Test fun `test mode uses ten seconds and expires`() {
        val s = Settings(limits = mapOf(APP to 15), testModeUntil = 5000)
        assertEquals(10_000, s.timing(APP, 4999)!!.limitMs)
        assertEquals(15 * MIN, s.timing(APP, 5000)!!.limitMs)
        assertNull(s.timing(OTHER, 0))
    }

    @Test fun `snooze expires`() {
        assertTrue(Settings(snoozedUntil = 100).isSnoozed(99))
        assertFalse(Settings(snoozedUntil = 100).isSnoozed(100))
    }
}

class ForegroundTrackerTest {
    private val t = ForegroundTracker()

    @Test fun `follows the latest resumed app`() {
        assertNull(t.current(0))
        t.onResumed(APP, "A")
        assertEquals(APP, t.current(1))
        t.onPaused(APP, "A", 2); t.onResumed("launcher", "L"); t.onPaused(APP, "A", 3)
        assertEquals("launcher", t.current(9999))
    }

    @Test fun `moving between screens of one app does not flicker`() {
        t.onResumed(APP, "A"); t.onPaused(APP, "A", 100)
        assertEquals(APP, t.current(600))
        t.onResumed(APP, "B"); t.onPaused(APP, "A", 700)
        assertEquals(APP, t.current(99_999))
    }

    @Test fun `paused with nothing after it clears`() {
        t.onResumed(APP, "A"); t.onPaused(APP, "A", 100)
        assertNull(t.current(1101))
    }
}

class SafetyRulesTest {
    @Test fun `phone, emergency and settings are protected`() {
        for (p in listOf("com.google.android.dialer", "com.samsung.android.dialer", "com.android.incallui",
            "com.android.phone", "com.android.emergency", "com.android.settings", "com.miui.securitycenter"))
            assertTrue(p, SafetyRules.isProtected(p))
        assertTrue(SafetyRules.isProtected("my.odd.phoneapp", setOf("my.odd.phoneapp")))
    }

    @Test fun `social apps are not`() {
        for (p in listOf(APP, OTHER, "com.google.android.youtube", "com.facebook.katana", "com.twitter.android", "com.snapchat.android"))
            assertFalse(p, SafetyRules.isProtected(p))
    }
}

class RoastsTest {
    @Test fun `never repeats back to back`() {
        var last: String? = null
        repeat(200) {
            val next = Roasts.pick(it % 4, listOf("mine"), false, last, Random(it))
            assertNotEquals(last, next); last = next
        }
    }

    @Test fun `custom only, blanks ignored, falls back when empty`() {
        repeat(20) { assertEquals("hi", Roasts.pick(3, listOf(" ", "hi"), true, null)) }
        assertTrue(Roasts.pick(0, listOf(" "), true, null) in Roasts.tiers[0])
    }

    @Test fun `placeholders are filled`() =
        assertEquals("X for 7", Roasts.fill("{app} for {min}", "X", 7))
}
