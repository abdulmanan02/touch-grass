package dev.touchgrass

import android.app.NotificationManager
import android.content.Context
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import dev.touchgrass.logic.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

private const val FAKE = "dev.touchgrass.test"

@RunWith(AndroidJUnit4::class)
class DeviceTest {
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val app: Context = inst.targetContext
    private val device = UiDevice.getInstance(inst)

    private fun sh(cmd: String) = device.executeShellCommand(cmd)
    private fun shot(name: String) { sh("screencap -p /data/local/tmp/shots/$name.png") }
    private fun onMain(block: () -> Unit) = inst.runOnMainSync(block)
    private fun showing(): Boolean { var r = false; onMain { r = Overlay.isShowing }; return r }
    private fun waitFor(what: String, ms: Long, test: () -> Boolean) {
        val end = SystemClock.uptimeMillis() + ms
        while (!test()) { if (SystemClock.uptimeMillis() > end) fail("timed out: $what"); Thread.sleep(100) }
    }
    private fun configure(s: Settings) = Store.update { s }
    private fun testMode(limits: Map<String, Int>) =
        Settings(limits = limits, testModeUntil = System.currentTimeMillis() + Settings.TEST_MODE_MS)
    private fun openFake() {
        sh("am start -W -n $FAKE/$FAKE.FakeSocialActivity")
        assertTrue(device.wait(Until.hasObject(By.textStartsWith("taps=")), 10_000))
    }
    private fun openOwnApp() { sh("am start -W -n dev.touchgrass/.MainActivity"); device.wait(Until.hasObject(By.pkg("dev.touchgrass")), 10_000) }
    private fun action(label: String) {
        val nm = app.getSystemService(NotificationManager::class.java)
        nm.activeNotifications.first().notification.actions.first { it.title.startsWith(label) }.actionIntent.send()
    }

    @Before fun setUp() {
        sh("mkdir -p /data/local/tmp/shots")
        sh("appops set dev.touchgrass GET_USAGE_STATS allow")
        sh("appops set dev.touchgrass SYSTEM_ALERT_WINDOW allow")
        sh("pm grant dev.touchgrass android.permission.POST_NOTIFICATIONS")
        sh("settings put system screen_off_timeout 1800000")
        device.wakeUp(); sh("wm dismiss-keyguard")
        waitFor("permissions", 5000) { Permissions.canWatch(app) }
    }

    @After fun tearDown() { configure(Settings(enabled = false)); Thread.sleep(1500) }

    @Test fun escalatesPassesTouchesAndClears() {
        configure(testMode(mapOf(FAKE to 15)))
        openOwnApp()
        openFake()
        val opened = SystemClock.uptimeMillis()
        // A second copy of the same screen: the first one stops late and must not look like leaving.
        sh("am start -W -f 0x18000000 -n $FAKE/$FAKE.FakeSocialActivity")
        Thread.sleep(6000)
        assertFalse("effects before the limit", showing())
        assertTrue(WatchService.lastSeen.value, WatchService.lastSeen.value.contains("0:10 limit"))
        waitFor("effects after the limit", 12_000) { showing() }
        for (at in listOf(16, 28, 40, 55)) {
            Thread.sleep((opened + at * 1000 - SystemClock.uptimeMillis()).coerceAtLeast(0))
            shot("live_${app.resources.configuration.screenWidthDp}_${at}s")
        }

        // At full damage, taps still reach the app below.
        repeat(5) { device.click(device.displayWidth / 2, device.displayHeight / 2); Thread.sleep(500) }
        assertTrue("taps were blocked: " + device.findObject(By.textStartsWith("taps="))?.text, device.wait(Until.hasObject(By.text("taps=5")), 3000))

        device.pressHome()
        waitFor("clear on leaving", 3500) { !showing() }
        openFake()
        waitFor("damage kept after a quick reopen", 4000) { showing() }

        action("Snooze")
        waitFor("snooze", 1500) { !showing() }
        Thread.sleep(3000)
        assertFalse("came back while snoozed", showing())
        Store.update { it.copy(snoozedUntil = 0) }
        waitFor("back after snooze", 4000) { showing() }

        openOwnApp()
        assertTrue(device.wait(Until.hasObject(By.textContains("Watcher is running")), 6000))
        assertTrue(WatchService.lastSeen.value, WatchService.lastSeen.value.contains("showing"))
        shot("ui_status")
        openFake()
        waitFor("back again", 4000) { showing() }

        action("Stop")
        waitFor("stop", 1500) { !showing() }
        Thread.sleep(2500)
        assertFalse(showing())
        assertFalse(Store.settings.value.enabled)
    }

    @Test fun neverCoversSettings() {
        configure(testMode(mapOf("com.android.settings" to 1)))
        openOwnApp()
        sh("am start -W -a android.settings.SETTINGS")
        repeat(16) { Thread.sleep(1000); assertFalse(showing()) }
    }

    @Test fun everyPreviewDraws() {
        configure(Settings(enabled = false, customRoasts = listOf("Custom: {min} min of {app}?")))
        openOwnApp()
        assertTrue(device.wait(Until.hasObject(By.text("Touch Grass")), 10_000))
        Thread.sleep(1500)
        shot("ui_home")
        for (type in EffectType.entries) {
            onMain { Overlay.startPreview(app, listOf(type), Store.settings.value) }
            if (type == EffectType.CAT) { Thread.sleep(2500); shot("preview_CAT_walking"); Thread.sleep(5500) }
            else if (type == EffectType.CRACK) { repeat(4) { Thread.sleep(1500); device.click(device.displayWidth / 5, device.displayHeight / 25) }; Thread.sleep(1500) }
            else Thread.sleep(if (type == EffectType.ROAST) 2500 else 8000)
            assertTrue("$type", showing())
            shot("preview_$type")
            waitFor("$type ends", 10_000) { !showing() }
        }
        onMain { Overlay.startPreview(app, EffectType.entries, Store.settings.value) }
        Thread.sleep(500); assertTrue(showing())
        device.pressHome()
        waitFor("preview stops on leaving", 2000) { !showing() }
    }

    @Test fun setupAndPickerScreens() {
        configure(Settings(enabled = false))
        openOwnApp()
        repeat(12) { if (!device.hasObject(By.text("Permissions"))) device.swipe(device.displayWidth / 2, device.displayHeight * 3 / 4, device.displayWidth / 2, device.displayHeight / 4, 12) }
        device.findObject(By.text("Permissions")).click()
        assertTrue(device.wait(Until.hasObject(By.text("Usage access")), 5000))
        Thread.sleep(800); shot("ui_setup")
        device.pressBack()
        assertTrue(device.wait(Until.hasObject(By.text("Touch Grass")), 5000) || device.hasObject(By.text("Permissions")))
        repeat(6) { if (!device.hasObject(By.text("Choose apps"))) device.swipe(device.displayWidth / 2, device.displayHeight / 3, device.displayWidth / 2, device.displayHeight * 2 / 3, 12) }
        device.findObject(By.text("Choose apps")).click()
        assertTrue(device.wait(Until.hasObject(By.text("Done")), 10_000))
        Thread.sleep(800); shot("ui_apps")
    }

    @Test fun settingsSurviveSaving() {
        val s = Settings(false, mapOf("a.b" to 3), 4, 5, 6, false, false,
            EffectType.entries.associateWith { EffectConfig(it.ordinal % 2 == 0, 0.5f) }, listOf("x\"y", "z"), true, 7, 8, true)
        assertEquals(s, Store.decode(Store.encode(s)))
    }
}
