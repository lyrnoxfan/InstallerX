package com.yg.installerx.hook

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import com.yg.installerx.Config
import com.yg.installerx.XposedHelper
import java.io.File

object SilentInstallSystem {
    fun isInstallIntent(intent: Intent?): Boolean {
        if (intent == null) return false
        val action = intent.action
        if (action != Intent.ACTION_VIEW && action != "android.intent.action.INSTALL_PACKAGE") return false
        val type = intent.type
        val comp = intent.component
        if (type == "application/vnd.android.package-archive") return true
        if (comp != null && comp.packageName == "com.android.packageinstaller" &&
            comp.className.endsWith("InstallStart")) return true
        return false
    }

    fun start(context: Context, intent: Intent) {
        val uri = intent.data ?: return
        val appContext = context.applicationContext ?: context
        XposedHelper.log("system silent install start: uri=$uri")
        Thread({
            var tmp: File? = null
            try {
                val cacheDir = appContext.cacheDir
                tmp = File.createTempFile("installerx_sys_", ".apk", cacheDir)
                var input = try {
                    appContext.contentResolver.openInputStream(uri)
                } catch (t: Throwable) {
                    XposedHelper.log("openInputStream failed, try grantUriPermission", t)
                    try {
                        appContext.grantUriPermission("android", uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    } catch (_: Throwable) {
                    }
                    appContext.contentResolver.openInputStream(uri)
                }
                if (input == null) throw IllegalStateException("cannot open input stream: $uri")
                input.use { inp -> tmp.outputStream().use { out -> inp.copyTo(out) } }
                val installer = appContext.packageManager.packageInstaller
                val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
                params.setSize(tmp.length())
                try {
                    params.setInstallerPackageName("com.android.packageinstaller")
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
                piIntent.putExtra("from", "system")
                val pending = PendingIntent.getBroadcast(
                    appContext, sessionId, piIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
                )
                session.commit(pending.intentSender)
                session.close()
                XposedHelper.log("system silent install committed: session=$sessionId size=${tmp.length()}")
            } catch (t: Throwable) {
                XposedHelper.log("system silent install failed", t)
                try {
                    Handler(Looper.getMainLooper()).post {
                        Toast.makeText(appContext, "静默安装失败: ${t.message}", Toast.LENGTH_LONG).show()
                    }
                } catch (_: Throwable) {
                }
            } finally {
                try {
                    tmp?.delete()
                } catch (_: Throwable) {
                }
            }
        }, "InstallerX-SystemSilentInstall").start()
    }
}
