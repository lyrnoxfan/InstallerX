package com.yg.installerx.hook

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import com.yg.installerx.XposedHelper
import com.yg.installerx.appdetail.SilentInstall

object SilentInstallSystem {
    const val ACTION = "com.yg.installerx.SILENT_INSTALL"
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

    /**
     * system_server 进程没有 /sdcard 读取权限，也不能用 system uid 自己签发 content URI 授权。
     * 所以这里用原始调用方的 uid 给 com.android.packageinstaller 补上 URI 读授权，
     * 再把安装请求通过显式广播交给 packageinstaller 进程内的静默安装 hook 处理。
     * 整个过程不启动任何 Activity。
     */
    fun start(context: Context, intent: Intent, callingUid: Int) {
        val uri = intent.data ?: return
        XposedHelper.log("system silent install route: uri=$uri callerUid=$callingUid")
        try {
            grantUriToPackageInstaller(intent, callingUid)
        } catch (t: Throwable) {
            XposedHelper.log("grant uri to packageinstaller failed", t)
        }
        try {
            val broadcast = Intent(ACTION)
            broadcast.component = ComponentName(
                "com.android.packageinstaller",
                "com.android.packageinstaller.oplus.receiver.OppoPackageInstallerReceiver"
            )
            broadcast.addFlags(
                Intent.FLAG_INCLUDE_STOPPED_PACKAGES or
                    Intent.FLAG_RECEIVER_FOREGROUND
            )
            broadcast.putExtra(SilentInstall.EXTRA_SILENT, true)
            broadcast.putExtra(SilentInstall.EXTRA_ORIG, Intent(intent))
            broadcast.setDataAndType(intent.data, intent.type)
            context.sendBroadcast(broadcast)
            XposedHelper.log("system silent install broadcast sent")
        } catch (t: Throwable) {
            XposedHelper.log("system silent install broadcast failed", t)
        }
    }

    private fun grantUriToPackageInstaller(intent: Intent, callingUid: Int) {
        val localServices = Class.forName("com.android.server.LocalServices")
        val getService = localServices.getMethod("getService", Class::class.java)
        val ugmClass = Class.forName("com.android.server.uri.UriGrantsManagerInternal")
        val ugm = getService.invoke(null, ugmClass) ?: return
        val neededClass = Class.forName("com.android.server.uri.NeededUriGrants")
        val check = ugmClass.getMethod(
            "checkGrantUriPermissionFromIntent",
            Intent::class.java,
            Int::class.javaPrimitiveType,
            String::class.java,
            Int::class.javaPrimitiveType
        )
        val needed = check.invoke(ugm, intent, callingUid, "com.android.packageinstaller", 0)
        if (needed == null) {
            XposedHelper.log("no needed uri grants (callerUid=$callingUid)")
            return
        }
        val grant = ugmClass.getMethod(
            "grantUriPermissionUncheckedFromIntent",
            neededClass,
            Class.forName("com.android.server.uri.UriPermissionOwner")
        )
        grant.invoke(ugm, needed, null)
        XposedHelper.log("granted uri permission to packageinstaller")
    }
}
