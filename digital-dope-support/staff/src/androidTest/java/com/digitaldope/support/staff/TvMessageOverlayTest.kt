package com.digitaldope.support.staff

import android.content.Intent
import android.provider.Settings
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import com.digitaldope.support.background.TvMessageOverlay
import com.digitaldope.support.background.TvPopupPrefs
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.Assume.assumeTrue
import org.junit.Assume.assumeFalse
import java.io.File

class TvMessageOverlayTest {
    @Test fun overlayAboveLauncherClosesWithRemoteBackAndOk() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        assumeTrue(Settings.canDrawOverlays(context))
        val device = UiDevice.getInstance(instrumentation)
        val previous = TvPopupPrefs.enabled(context)
        lateinit var overlay: TvMessageOverlay
        try {
            context.startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            device.waitForIdle()
            instrumentation.runOnMainSync {
                overlay = TvMessageOverlay(context)
                TvPopupPrefs.setEnabled(context, false)
                assertFalse(overlay.show("TEST OVERLAY", "TEST MESSAGE"))
                TvPopupPrefs.setEnabled(context, true)
                assertTrue(overlay.show("TEST OVERLAY", "TEST MESSAGE"))
            }
            assertNotNull(device.wait(Until.findObject(By.text("TEST MESSAGE")), 5000))
            assertTrue(device.takeScreenshot(File(context.getExternalFilesDir(null), "tv-overlay-test.png")))
            device.pressBack()
            assertTrue(device.wait(Until.gone(By.text("TEST MESSAGE")), 5000))
            instrumentation.runOnMainSync { assertTrue(overlay.show("TEST OVERLAY", "TEST MESSAGE")) }
            assertNotNull(device.wait(Until.findObject(By.text("TEST MESSAGE")), 5000))
            device.pressDPadCenter()
            assertTrue(device.wait(Until.gone(By.text("TEST MESSAGE")), 5000))
        } finally {
            instrumentation.runOnMainSync { runCatching { overlay.dismiss() } }
            TvPopupPrefs.setEnabled(context, previous)
        }
    }

    @Test fun deniedSystemPermissionPreventsOverlayEvenWhenOptedIn() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        assumeFalse(Settings.canDrawOverlays(context))
        val previous = TvPopupPrefs.enabled(context)
        try {
            instrumentation.runOnMainSync {
                TvPopupPrefs.setEnabled(context, true)
                assertFalse(TvMessageOverlay(context).show("TEST OVERLAY", "TEST MESSAGE"))
            }
        } finally {
            TvPopupPrefs.setEnabled(context, previous)
        }
    }

    @Test fun overlayDismissesAfterOneMinute() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        assumeTrue(Settings.canDrawOverlays(context))
        val device = UiDevice.getInstance(instrumentation)
        val previous = TvPopupPrefs.enabled(context)
        lateinit var overlay: TvMessageOverlay
        try {
            device.pressHome()
            device.waitForIdle()
            instrumentation.runOnMainSync {
                overlay = TvMessageOverlay(context)
                TvPopupPrefs.setEnabled(context, true)
                assertTrue(overlay.show("TEST TIMEOUT", "TEST TIMEOUT MESSAGE"))
            }
            assertNotNull(device.wait(Until.findObject(By.text("TEST TIMEOUT MESSAGE")), 5000))
            assertTrue(device.wait(Until.gone(By.text("TEST TIMEOUT MESSAGE")), 65_000))
        } finally {
            instrumentation.runOnMainSync { runCatching { overlay.dismiss() } }
            TvPopupPrefs.setEnabled(context, previous)
        }
    }
}
