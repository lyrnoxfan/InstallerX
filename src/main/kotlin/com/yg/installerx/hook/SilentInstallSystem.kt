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
import com.yg.installerx.XposedHelper

object SilentInstallSystem {
    const val BYPASS_EXTRA = "installerx_system_bypass"

    fun isInstallIntent(intent: Intent?): Boolean {
        if (intent == null) return false
        if (intent.getBooleanExtra(BYPASS_EXTRA, false)) return false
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
        XposedHelper.log("system silent install start: uri=$uri")
        Thread({
            var session: PackageInstaller.Session? = null
            try {
                val resolver = context.contentResolver
                // system_server 的 Context 属于 "android" 包，没有 cacheDir，
                // 因此不能再落地临时文件，直接把输入流写入安装会话。
                // 同时给 system uid 和安装器补上临时读权限，避免 provider 拒绝。
                try {
                    context.grantUriPermission("android", uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                } catch (t: Throwable) {
                    XposedHelper.log("grant to android failed", t)
                }
                try {
                    context.grantUriPermission("com.android.packageinstaller", uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                } catch (t: Throwable) {
                    XposedHelper.log("grant to packageinstaller failed", t)
                }
                var size = -1L
                try {
                    resolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                        size = afd.length
                    }
                } catch (t: Throwable) {
                    XposedHelper.log("query uri size failed", t)
                }
                val installer = context.packageManager.packageInstaller
                val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
                if (size > 0) params.setSize(size)
                try {
                    params.setInstallerPackageName("com.android.packageinstaller")
                } catch (_: Throwable) {
                }
                try {
                    params.setInstallReason(PackageManager.INSTALL_REASON_USER)
                } catch (_: Throwable) {
                }
                val sessionId = installer.createSession(params)
                session = installer.openSession(sessionId)
                val input = resolver.openInputStream(uri)
                    ?: throw IllegalStateException("cannot open input stream: $uri")
                var written = 0L
                input.use { inp ->
                    session.openWrite("base.apk", 0, size).use { out ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val n = inp.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            written += n
                        }
                        session.fsync(out)
                    }
                }
                val piIntent = Intent("com.yg.installerx.INSTALL_RESULT")
                piIntent.component = ComponentName("com.yg.installerx", "com.yg.installerx.InstallResultReceiver")
                piIntent.putExtra("from", "system")
                val pending = PendingIntent.getBroadcast(
                    context, sessionId, piIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
                )
                session.commit(pending.intentSender)
                session.close()
                session = null
                XposedHelper.log("system silent install committed: session=$sessionId size=$size written=$written")
            } catch (t: Throwable) {
                XposedHelper.log("system silent install failed", t)
                try {
                    session?.close()
                } catch (_: Throwable) {
                }
                // 读取 URI 失败时退回 packageinstaller 进程内静默安装（可能有一次极短切换）。
                try {
                    val fallback = Intent(intent)
                    fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    fallback.putExtra(BYPASS_EXTRA, true)
                    context.startActivity(fallback)
                    XposedHelper.log("system silent install fallback to InstallStart")
                } catch (t2: Throwable) {
                    XposedHelper.log("system silent install fallback failed", t2)
                    try {
                        Handler(Looper.getMainLooper()).post {
                            Toast.makeText(context, "静默安装失败: ${t.message}", Toast.LENGTH_LONG).show()
                        }
                    } catch (_: Throwable) {
                    }
                }
            }
        }, "InstallerX-SystemSilentInstall").start()
    }
}
