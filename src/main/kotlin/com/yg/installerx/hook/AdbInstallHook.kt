package com.yg.installerx.hook

import android.content.Context
import com.yg.installerx.Config
import com.yg.installerx.XposedHelper

object AdbInstallHook : BaseHook() {
    override val name = "AdbInstallHook"

    override fun hook() {
        val cls = XposedHelper.findClassIfExists("com.android.server.pm.PackageInstallerSession") ?: return
        val m = cls.declaredMethods.firstOrNull {
            it.name == "shouldSendUserActionForVerification" && it.parameterCount == 1
        } ?: return
        XposedHelper.hookBefore(m) { cb ->
            if (!Config.isRemoveAdbInstallConfirmEnabled()) return@hookBefore
            val self = cb.thisObject ?: return@hookBefore
            val isAdb = try {
                self.javaClass.getMethod("isAdbInstall").invoke(self) as? Boolean ?: false
            } catch (_: Throwable) {
                false
            }
            if (isAdb) {
                XposedHelper.log("skip ADB install verification user action")
                cb.returnAndSkip(false)
            }
        }
    }
}
