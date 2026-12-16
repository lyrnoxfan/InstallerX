package com.yg.installerx.hook

import android.content.Context
import com.yg.installerx.Config
import com.yg.installerx.XposedHelper.findClassIfExists
import com.yg.installerx.XposedHelper.hookBefore

object PackageManagerServiceImplHook : BaseHook() {
    override val name = "PackageManagerServiceImplHook"

    override fun hook() {
        val packageManagerServiceImplClazz =
            findClassIfExists("com.android.server.pm.PackageManagerServiceImpl") ?: return
        val verifyInstallFromShellMethod = packageManagerServiceImplClazz.getDeclaredMethod(
            "verifyInstallFromShell",
            Context::class.java,
            Int::class.javaPrimitiveType,
            String::class.java
        )
        hookBefore(verifyInstallFromShellMethod) { callback ->
            if (Config.isDisableHyperOsAdbInstallRestrictionsEnabled()) {
                callback.returnAndSkip(null)
            }
        }
    }
}
