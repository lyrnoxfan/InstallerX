package com.yg.installerx.appdetail

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import com.yg.installerx.Config
import com.yg.installerx.UiAutomation
import com.yg.installerx.XposedHelper
import com.yg.installerx.hook.SilentInstallSystem

object PackageInstallerHooks {
    private const val PKG = "com.android.packageinstaller"

    fun install(cl: ClassLoader) {
        XposedHelper.setHostClassLoader(cl)
        XposedHelper.log("PackageInstallerHooks installing for $PKG, disableRedirect=${Config.isDisableAppdetailRedirectEnabled()}, silent=${Config.isSilentInstallEnabled()}")
        // Also keep the installer shell offline.
        AppDetailHooks.installNetworkBlock(cl)
        UiAutomation.installActivityAndDialogHooks(cl)
        installDisableAppDetailRedirect(cl)
        installSilentInstallHook(cl)
        installKeepApkHook(cl)
        installInfoAndFlagsHook(cl)
    }

    private fun installDisableAppDetailRedirect(cl: ClassLoader) {
        try {
            val x5 = cl.loadClass("x5")
            val a = x5.declaredMethods.firstOrNull {
                it.name == "a" && it.parameterCount == 1 && it.parameterTypes[0] == Context::class.java
            }
            if (a != null) {
                XposedHelper.hookBefore(a) { cb ->
                    if (Config.isDisableAppdetailRedirectEnabled()) {
                        XposedHelper.log("disable AppDetail redirect: x5.a -> 1")
                        cb.returnAndSkip(1)
                    }
                }
                XposedHelper.log("hooked x5.a")
            }
            val f = x5.declaredMethods.firstOrNull {
                it.name == "f" && it.parameterCount == 2 &&
                    it.parameterTypes[0] == Activity::class.java && it.parameterTypes[1] == Boolean::class.javaPrimitiveType
            }
            if (f != null) {
                XposedHelper.hookBefore(f) { cb ->
                    if (Config.isDisableAppdetailRedirectEnabled()) {
                        val isInstall = cb.args.getOrNull(1) as? Boolean ?: true
                        val result = if (isInstall) 11 else 12
                        XposedHelper.log("disable AppDetail redirect: x5.f -> $result")
                        cb.returnAndSkip(result)
                    }
                }
                XposedHelper.log("hooked x5.f")
            }
        } catch (t: Throwable) {
            XposedHelper.log("hook appdetail redirect failed", t)
        }
    }

    private fun installSilentInstallHook(cl: ClassLoader) {
        try {
            val receiver = cl.loadClass("com.android.packageinstaller.oplus.receiver.OppoPackageInstallerReceiver")
            val onReceive = receiver.getDeclaredMethod(
                "onReceive", Context::class.java, Intent::class.java
            )
            XposedHelper.hookBefore(onReceive) { cb ->
                if (!Config.isSilentInstallEnabled()) return@hookBefore
                val intent = cb.args.getOrNull(1) as? Intent ?: return@hookBefore
                if (!intent.getBooleanExtra(SilentInstall.EXTRA_SILENT, false)) return@hookBefore
                if (intent.getBooleanExtra(SilentInstallSystem.BYPASS_EXTRA, false)) return@hookBefore
                val context = cb.args.getOrNull(0) as? Context ?: return@hookBefore
                val orig = intent.getParcelableExtra<Intent>(SilentInstall.EXTRA_ORIG)
                    ?: Intent(Intent.ACTION_VIEW).setDataAndType(intent.data, intent.type)
                if (orig.data == null) return@hookBefore
                XposedHelper.log("receiver silent install: uri=${orig.data}")
                SilentInstall.start(context, orig)
                cb.returnAndSkip(null)
            }
            XposedHelper.log("hooked OppoPackageInstallerReceiver.onReceive")
        } catch (t: Throwable) {
            XposedHelper.log("hook OppoPackageInstallerReceiver failed", t)
        }
        try {
            val installStart = cl.loadClass("com.android.packageinstaller.InstallStart")
            val a = installStart.declaredMethods.firstOrNull {
                it.name == "a" && it.parameterCount == 2 &&
                    it.parameterTypes[0] == Boolean::class.javaPrimitiveType &&
                    it.parameterTypes[1] == Intent::class.java
            }
            if (a != null) {
                XposedHelper.hookBefore(a) { cb ->
                    if (!Config.isSilentInstallEnabled()) return@hookBefore
                    val activity = cb.thisObject as? Activity ?: return@hookBefore
                    val intent = cb.args[1] as? Intent ?: return@hookBefore
                    if (intent.getBooleanExtra(SilentInstallSystem.BYPASS_EXTRA, false)) return@hookBefore
                    if (intent.data == null) return@hookBefore
                    SilentInstall.start(activity, intent)
                    cb.returnAndSkip(null)
                }
                XposedHelper.log("hooked InstallStart.a for silent install")
            }
        } catch (t: Throwable) {
            XposedHelper.log("hook InstallStart.a failed", t)
        }
        try {
            val m1 = Activity::class.java.getDeclaredMethod(
                "startActivityForResult", Intent::class.java, Int::class.javaPrimitiveType
            )
            XposedHelper.hookBefore(m1) { cb ->
                if (!Config.isSilentInstallEnabled()) return@hookBefore
                val activity = cb.thisObject as? Activity ?: return@hookBefore
                if (!activity.javaClass.name.endsWith("InstallStart")) return@hookBefore
                val intent = cb.args[0] as? Intent ?: return@hookBefore
                if (intent.getBooleanExtra(SilentInstallSystem.BYPASS_EXTRA, false)) return@hookBefore
                if (intent.data == null) return@hookBefore
                XposedHelper.log("intercept InstallStart.startActivityForResult for silent install")
                SilentInstall.start(activity, intent)
                cb.returnAndSkip(null)
            }
        } catch (t: Throwable) {
            XposedHelper.log("hook startActivityForResult(2) failed", t)
        }
        try {
            val m2 = Activity::class.java.getDeclaredMethod(
                "startActivityForResult", Intent::class.java, Int::class.javaPrimitiveType, android.os.Bundle::class.java
            )
            XposedHelper.hookBefore(m2) { cb ->
                if (!Config.isSilentInstallEnabled()) return@hookBefore
                val activity = cb.thisObject as? Activity ?: return@hookBefore
                if (!activity.javaClass.name.endsWith("InstallStart")) return@hookBefore
                val intent = cb.args[0] as? Intent ?: return@hookBefore
                if (intent.getBooleanExtra(SilentInstallSystem.BYPASS_EXTRA, false)) return@hookBefore
                if (intent.data == null) return@hookBefore
                XposedHelper.log("intercept InstallStart.startActivityForResult(3) for silent install")
                SilentInstall.start(activity, intent)
                cb.returnAndSkip(null)
            }
        } catch (_: Throwable) {
        }
    }

    private fun installKeepApkHook(cl: ClassLoader) {
        try {
            val fileCls = cl.loadClass("java.io.File")
            val delete = fileCls.getDeclaredMethod("delete")
            XposedHelper.hookBefore(delete) { cb ->
                if (!Config.isKeepApkEnabled()) return@hookBefore
                val f = cb.thisObject as? java.io.File ?: return@hookBefore
                val p = f.absolutePath
                if (p.endsWith(".apk", ignoreCase = true) &&
                    (p.startsWith("/sdcard/") || p.startsWith("/storage/") || p.startsWith("/mnt/"))) {
                    XposedHelper.log("blocked delete of source APK: $p")
                    cb.returnAndSkip(true)
                }
            }
        } catch (t: Throwable) {
            XposedHelper.log("hook File.delete failed", t)
        }
    }

    private fun installInfoAndFlagsHook(cl: ClassLoader) {
        try {
            val onResume = Activity::class.java.getDeclaredMethod("onResume")
            XposedHelper.hookAfter(onResume) { cb ->
                val a = cb.thisObject as? Activity ?: return@hookAfter
                val cn = a.javaClass.name
                if (!cn.contains("OPlusPackageInstallerActivity") && !cn.contains("PackageInstallerActivity")) return@hookAfter
                if (Config.isKeepApkEnabled()) {
                    try {
                        val f = a.javaClass.getDeclaredField("o1")
                        f.isAccessible = true
                        f.setBoolean(a, false)
                    } catch (_: Throwable) {
                    }
                }
                if (Config.isShowPackageInfoEnabled()) {
                    try {
                        val text = buildApkInfo(a)
                        if (!text.isNullOrEmpty()) UiAutomation.showOverlay(a, text)
                    } catch (t: Throwable) {
                        XposedHelper.log("buildApkInfo failed", t)
                    }
                }
            }
        } catch (t: Throwable) {
            XposedHelper.log("hook packageinstaller info failed", t)
        }
    }

    private fun buildApkInfo(activity: Activity): String? {
        var apkInfo: Any? = null
        try {
            val f = activity.javaClass.getDeclaredField("k1")
            f.isAccessible = true
            apkInfo = f.get(activity)
        } catch (_: Throwable) {
        }
        val sb = StringBuilder()
        if (apkInfo != null) {
            fun str(name: String): String? = try {
                val f = apkInfo!!.javaClass.getDeclaredField(name)
                f.isAccessible = true
                f.get(apkInfo)?.toString()
            } catch (_: Throwable) {
                null
            }
            val appName = str("h")
            val verName = str("i")
            val pkg = str("j")
            val verCode = str("k")
            val size = try {
                val f = apkInfo!!.javaClass.getDeclaredField("l")
                f.isAccessible = true
                (f.get(apkInfo) as? Number)?.toLong() ?: 0L
            } catch (_: Throwable) {
                0L
            }
            if (!appName.isNullOrEmpty()) sb.append("应用: ").append(appName).append('\n')
            sb.append("包名: ").append(pkg ?: "未知")
            sb.append("\n版本: ").append(verName ?: "未知").append(" (").append(verCode ?: "?").append(")")
            if (size > 0) sb.append("  大小: ").append(formatSize(size))
        }
        try {
            val f = activity.javaClass.getDeclaredField("x2")
            f.isAccessible = true
            val caller = f.get(activity)?.toString()
            if (!caller.isNullOrEmpty()) sb.append("\n来源: ").append(caller)
        } catch (_: Throwable) {
        }
        return if (sb.isEmpty()) null else sb.toString()
    }

    private fun formatSize(b: Long): String = when {
        b >= 1024L * 1024 * 1024 -> String.format("%.2f GB", b / 1024.0 / 1024 / 1024)
        b >= 1024L * 1024 -> String.format("%.1f MB", b / 1024.0 / 1024)
        b >= 1024L -> String.format("%.1f KB", b / 1024.0)
        else -> "$b B"
    }
}
