package com.yg.installerx.appdetail

import android.app.Activity
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import com.yg.installerx.XposedHelper
import com.yg.installerx.hook.SilentInstallSystem
import java.io.File

object SilentInstall {
    const val EXTRA_SILENT = "installerx_silent_broadcast"
    const val EXTRA_ORIG = "installerx_orig_intent"

    fun start(context: Context, intent: Intent) {
        val uri = intent.data
        if (uri == null) {
            if (context is Activity) context.finish()
            return
        }
        val handler = Handler(Looper.getMainLooper())
        val appContext = context.applicationContext ?: context
        XposedHelper.log("silent install start: uri=$uri from=${context.javaClass.name}")
        Thread({
            var tmp: File? = null
            try {
                tmp = File.createTempFile("installerx_silent_", ".apk", appContext.cacheDir)
                val input = appContext.contentResolver.openInputStream(uri)
                if (input == null) throw IllegalStateException("cannot open input stream: $uri")
                input.use { inp ->
                    tmp.outputStream().use { out -> inp.copyTo(out) }
                }
                val installer = appContext.packageManager.packageInstaller
                val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
                params.setSize(tmp.length())
                try {
                    params.setInstallerPackageName(appContext.packageName)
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
                piIntent.addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES)
                piIntent.putExtra("from", appContext.packageName)
                val pending = PendingIntent.getBroadcast(
                    appContext, sessionId, piIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
                )
                session.commit(pending.intentSender)
                session.close()
                XposedHelper.log("silent install committed: session=$sessionId size=${tmp.length()}")
            } catch (t: Throwable) {
                XposedHelper.log("silent install failed", t)
                handler.post {
                    Toast.makeText(appContext, "静默安装失败: ${t.message}", Toast.LENGTH_LONG).show()
                    fallbackToNormalUi(appContext, intent)
                }
            } finally {
                try {
                    tmp?.delete()
                } catch (_: Throwable) {
                }
                if (context is Activity) {
                    handler.post { context.finish() }
                }
            }
        }, "InstallerX-SilentInstall").start()
    }

    private fun fallbackToNormalUi(context: Context, intent: Intent) {
        try {
            val fallback = Intent(intent)
            fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            fallback.putExtra(SilentInstallSystem.BYPASS_EXTRA, true)
            context.startActivity(fallback)
            XposedHelper.log("silent install fallback to normal installer UI")
        } catch (t: Throwable) {
            XposedHelper.log("fallback to normal installer UI failed", t)
        }
    }
}
