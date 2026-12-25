package com.yg.installerx

import android.content.Intent
import android.content.pm.PackageInstaller
import android.view.View
import android.view.ViewGroup
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import org.robolectric.annotation.SQLiteMode
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowToast

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@SQLiteMode(SQLiteMode.Mode.LEGACY)
@Config(manifest = Config.NONE, sdk = [34], application = InstallerXApp::class)
class SettingsUiTest {
    private fun View.descendants(): List<View> = if (this is ViewGroup) {
        (0 until childCount).flatMap { getChildAt(it).descendants() }
    } else listOf(this)

    @Test fun offlinePageIsReadableAndReadOnly() {
        Robolectric.buildActivity(MainActivity::class.java).setup().use { controller ->
            val scroll = controller.get().findViewById<ScrollView>(android.R.id.list)
            val views = scroll.descendants()
            assertTrue(views.filterIsInstance<TextView>().any { it.text.contains("未连接") })
            val switches = views.filterIsInstance<Switch>()
            assertEquals(22, switches.size)
            assertEquals(3, switches.count { it.isChecked })
            assertTrue(switches.none { it.isEnabled || it.isSaveEnabled })
            assertTrue(switches.all { it.text.contains('\n') && it.minHeight >= 48 })
        }
    }

    @Test @Config(qualifiers = "w320dp-h640dp-night")
    fun darkSmallScreenSurvivesRecreation() {
        Robolectric.buildActivity(MainActivity::class.java).setup().use { controller ->
            controller.recreate()
            val scroll = controller.get().findViewById<ScrollView>(android.R.id.list)
            val control = scroll.descendants().filterIsInstance<Switch>().first()
            assertTrue(android.graphics.Color.red(control.currentTextColor) > 200)
            assertFalse(control.isEnabled)
        }
    }

    @Test fun connectionRefreshKeepsTheViewAndCommitsOnlyOnUserInput() {
        Robolectric.buildActivity(MainActivity::class.java).setup().use { controller ->
            val activity = controller.get()
            val store = (activity.application as InstallerXApp).settings
            val service = Any()
            val scroll = activity.findViewById<ScrollView>(android.R.id.list)
            val keep = scroll.descendants().filterIsInstance<Switch>().single { it.text.startsWith("保留安装包") }
            val calls = mutableListOf<Pair<String, Boolean>>()
            fun awaitReady() {
                repeat(300) {
                    if (store.state.phase == SettingsStore.Phase.READY) return
                    Thread.sleep(10)
                    ShadowLooper.idleMainLooper()
                }
                assertEquals(SettingsStore.Phase.READY, store.state.phase)
            }
            store.bind(service) {
                object : SettingsStore.Storage {
                    override fun read() = mapOf("keep_apk_after_install" to false)
                    override fun write(key: String, value: Boolean): Boolean {
                        calls.add(key to value)
                        return true
                    }
                }
            }
            awaitReady()
            assertTrue(keep.isEnabled)
            assertFalse(keep.isChecked)
            assertTrue(calls.isEmpty())
            keep.performClick()
            assertFalse(keep.isChecked)
            awaitReady()
            assertTrue(keep.isChecked)
            assertEquals(listOf("keep_apk_after_install" to true), calls)
            store.disconnect(service)
            assertFalse(keep.isEnabled)
            assertSame(scroll, controller.get().findViewById<ScrollView>(android.R.id.list))
        }
    }

    @Test fun notificationsIgnoreInvalidResultsAndDistinguishPending() {
        val receiver = InstallResultReceiver()
        val context = RuntimeEnvironment.getApplication()
        val action = "com.yg.installerx.INSTALL_RESULT"
        receiver.onReceive(context, Intent(action))
        receiver.onReceive(context, Intent("wrong").putExtra(PackageInstaller.EXTRA_STATUS, 0))
        assertEquals(0, ShadowToast.shownToastCount())
        receiver.onReceive(context, Intent(action).putExtra(PackageInstaller.EXTRA_STATUS,
            PackageInstaller.STATUS_PENDING_USER_ACTION))
        assertTrue(ShadowToast.getTextOfLatestToast().contains("等待用户确认"))
    }
}
