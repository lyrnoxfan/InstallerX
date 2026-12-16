package com.yg.installerx.appdetail

import android.app.Activity
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import com.yg.installerx.Config
import com.yg.installerx.XposedHelper
import java.io.File

object SilentInstall {
    fun start(activity: Activity, intent: Intent) {
        val uri = intent.data
        if (uri == null) {
            activity.finish()
            return
        }
        val handler = Handler(Looper.getMainLooper())
        val appContext = activity.applicationContext
        XposedHelper.log("silent install start: uri=$uri")
        Thread({
            var tmp: File? = null
            try {
                tmp = File(activity.cacheDir, "installerx_silent_${System.currentTimeMillis()}.apk")
                val input = activity.contentResolver.openInputStream(uri)
                if (input == null) throw IllegalStateException("cannot open input stream")
                input.use { inp ->
                    tmp.outputStream().use { out -> inp.copyTo(out) }
                }
                val installer = activity.packageManager.packageInstaller
                val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
                params.setSize(tmp.length())
                try {
                    params.setInstallerPackageName(activity.packageName)
                } catch (_: Throwable) {
                }
                try {
                    params.setInstallReason(PackageManager.INSTALL_REASON_USER)
                } catch (_: Throwable) {
                }
                val sessionId = installer.createSession(params)
                val session = installer.openSession(sessionId)
                session.openWrite("base.apk", 0, tmp.length()).use { out ->
                    tmp.inputStream().use { inp -> inp.copyTo(out) }
                    session.fsync(out)
                }
                val piIntent = Intent("com.yg.installerx.INSTALL_RESULT")
                piIntent.component = ComponentName("com.yg.installerx", "com.yg.installerx.InstallResultReceiver")
                piIntent.putExtra("from", activity.packageName)
                val pending = PendingIntent.getBroadcast(
                    activity, sessionId, piIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
                )
                session.commit(pending.intentSender)
                session.close()
                XposedHelper.log("silent install committed: session=$sessionId size=${tmp.length()}")
            } catch (t: Throwable) {
                XposedHelper.log("silent install failed", t)
                handler.post {
                    Toast.makeText(appContext, "静默安装失败: ${t.message}", Toast.LENGTH_LONG).show()
                }
            } finally {
                try {
                    tmp?.delete()
                } catch (_: Throwable) {
                }
                handler.post { activity.finish() }
            }
        }, "InstallerX-SilentInstall").start()
    }
}
