package com.yg.installerx

import com.yg.installerx.appdetail.AppDetailHooks
import com.yg.installerx.appdetail.PackageInstallerHooks
import com.yg.installerx.hook.AdbInstallHook
import com.yg.installerx.hook.ApkSignatureVerifierHook
import com.yg.installerx.hook.ApkSigningBlockUtilsHook
import com.yg.installerx.hook.ApplicationInfoHook
import com.yg.installerx.hook.AssetManagerHook
import com.yg.installerx.hook.FrameworkParsingPackageUtilsHook
import com.yg.installerx.hook.InstallPackageHelperHook
import com.yg.installerx.hook.KeySetManagerServiceHook
import com.yg.installerx.hook.MessageDigestHook
import com.yg.installerx.hook.NtConfigListServiceImplHook
import com.yg.installerx.hook.PackageInstallerSessionHook
import com.yg.installerx.hook.PackageManagerServiceHook
import com.yg.installerx.hook.PackageManagerServiceImplHook
import com.yg.installerx.hook.PackageManagerServiceUtilsHook
import com.yg.installerx.hook.ReconcilePackageUtilsHook
import com.yg.installerx.hook.ScanPackageUtilsHook
import com.yg.installerx.hook.SharedUserSettingHook
import com.yg.installerx.hook.SigningDetailsHook
import com.yg.installerx.hook.SilentInstallSystemHook
import com.yg.installerx.hook.StrictJarVerifierHook
import com.yg.installerx.hook.VerificationParamsHook
import com.yg.installerx.hook.VerifyingSessionHook
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface
import java.util.Collections
import java.util.WeakHashMap

class XposedMain : XposedModule() {
    private val installed = Collections.newSetFromMap(WeakHashMap<ClassLoader, Boolean>())

    override fun onModuleLoaded(param: XposedModuleInterface.ModuleLoadedParam) {
        super.onModuleLoaded(param)
        XposedHelper.setXposedModule(this)
    }

    override fun onPackageReady(param: XposedModuleInterface.PackageReadyParam) {
        super.onPackageReady(param)
        val pkg = param.packageName
        if (pkg != "com.oplus.appdetail" && pkg != "com.android.packageinstaller") return
        if (!installed.add(param.classLoader)) return
        XposedHelper.setXposedModule(this)
        when (pkg) {
            "com.oplus.appdetail" -> AppDetailHooks.install(param.classLoader)
            "com.android.packageinstaller" -> PackageInstallerHooks.install(param.classLoader)
        }
    }

    override fun onSystemServerStarting(param: XposedModuleInterface.SystemServerStartingParam) {
        super.onSystemServerStarting(param)
        XposedHelper.setXposedModule(this)
        XposedHelper.setHostClassLoader(param.classLoader)
        XposedHelper.log("onSystemServerStarting: sdk=${android.os.Build.VERSION.SDK_INT}")
        Config.printAllConfig()
        val hooks = listOf(
            ApkSignatureVerifierHook,
            ApkSigningBlockUtilsHook,
            ApplicationInfoHook,
            AssetManagerHook,
            FrameworkParsingPackageUtilsHook,
            InstallPackageHelperHook,
            KeySetManagerServiceHook,
            MessageDigestHook,
            NtConfigListServiceImplHook,
            PackageInstallerSessionHook,
            PackageManagerServiceHook,
            PackageManagerServiceImplHook,
            PackageManagerServiceUtilsHook,
            ReconcilePackageUtilsHook,
            ScanPackageUtilsHook,
            SharedUserSettingHook,
            SigningDetailsHook,
            StrictJarVerifierHook,
            VerificationParamsHook,
            VerifyingSessionHook,
            AdbInstallHook,
            SilentInstallSystemHook
        )
        hooks.forEach { it.init() }
    }
}
