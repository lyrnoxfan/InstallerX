package com.yg.installerx.appdetail

import android.app.Activity
import android.app.Dialog
import android.view.View
import com.yg.installerx.Config
import com.yg.installerx.UiAutomation
import com.yg.installerx.XposedHelper
import java.io.IOException
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.net.SocketAddress
import java.net.UnknownHostException

object AppDetailHooks {
    private const val APPDETAIL = "com.oplus.appdetail"

    fun install(cl: ClassLoader) {
        XposedHelper.setHostClassLoader(cl)
        XposedHelper.log("AppDetailHooks installing for $APPDETAIL")
        installNetworkBlock(cl)
        installUiHooks(cl)
        installRemoveAdsHooks(cl)
        installSkipScanHook(cl)
        installKeepApkHooks(cl)
    }

    // ---------------- network block ----------------

    fun installNetworkBlock(cl: ClassLoader) {
        try {
            val socket = cl.loadClass("java.net.Socket")
            for (m in socket.declaredMethods) {
                if (!Modifier.isAbstract(m.modifiers) && m.name == "connect" && m.parameterCount >= 1) {
                    XposedHelper.hookBefore(m) { cb ->
                        if (Config.isBlockAppdetailNetworkEnabled()) {
                            cb.throwAndSkip(IOException("network disabled by InstallerX"))
                        }
                    }
                }
            }
        } catch (t: Throwable) {
            XposedHelper.log("hook Socket.connect failed", t)
        }
        try {
            val sc = cl.loadClass("java.nio.channels.SocketChannel")
            for (m in sc.declaredMethods) {
                if (!Modifier.isAbstract(m.modifiers) && (m.name == "connect" || (m.name == "open" && m.parameterCount == 1))) {
                    XposedHelper.hookBefore(m) { cb ->
                        if (Config.isBlockAppdetailNetworkEnabled()) {
                            cb.throwAndSkip(IOException("network disabled by InstallerX"))
                        }
                    }
                }
            }
        } catch (t: Throwable) {
            XposedHelper.log("hook SocketChannel failed", t)
        }
        try {
            val inet = cl.loadClass("java.net.InetAddress")
            for (m in inet.declaredMethods) {
                if (!Modifier.isAbstract(m.modifiers) && (m.name == "getByName" || m.name == "getAllByName" || m.name == "getByAddress") &&
                    m.parameterTypes.isNotEmpty() && m.parameterTypes[0] == String::class.java) {
                    if (m.name == "getByAddress") continue
                    XposedHelper.hookBefore(m) { cb ->
                        if (Config.isBlockAppdetailNetworkEnabled()) {
                            cb.throwAndSkip(UnknownHostException("network disabled by InstallerX"))
                        }
                    }
                }
            }
        } catch (t: Throwable) {
            XposedHelper.log("hook InetAddress failed", t)
        }
        try {
            val url = cl.loadClass("java.net.URL")
            for (m in url.declaredMethods) {
                if (!Modifier.isAbstract(m.modifiers) && m.name == "openConnection" && m.parameterCount <= 1) {
                    XposedHelper.hookBefore(m) { cb ->
                        if (Config.isBlockAppdetailNetworkEnabled()) {
                            cb.throwAndSkip(IOException("network disabled by InstallerX"))
                        }
                    }
                }
            }
        } catch (t: Throwable) {
            XposedHelper.log("hook URL.openConnection failed", t)
        }
        try {
            val web = cl.loadClass("android.webkit.WebView")
            for (m in web.declaredMethods) {
                if (!Modifier.isAbstract(m.modifiers) && (m.name == "loadUrl" || m.name == "postUrl") && m.parameterCount >= 1) {
                    XposedHelper.hookBefore(m) { cb ->
                        if (Config.isBlockAppdetailNetworkEnabled()) {
                            XposedHelper.log("blocked WebView.${m.name}")
                            cb.returnAndSkip(null)
                        }
                    }
                }
            }
        } catch (t: Throwable) {
            XposedHelper.log("hook WebView failed", t)
        }
    }

    // ---------------- UI hooks ----------------

    private fun installUiHooks(cl: ClassLoader) {
        UiAutomation.installActivityAndDialogHooks(cl)
        try {
            val onResume = Activity::class.java.getDeclaredMethod("onResume")
            XposedHelper.hookAfter(onResume) { cb ->
                val a = cb.thisObject as? Activity ?: return@hookAfter
                UiAutomation.showPackageInfo(a)
                UiAutomation.hideAdViews(a)
            }
        } catch (t: Throwable) {
            XposedHelper.log("hook appdetail onResume failed", t)
        }
        // Hook GuideBottomView.d(COUIButton, te.d) so the install button is clicked
        // as soon as the guide binds its click listener.
        try {
            val cls = cl.loadClass("com.oplus.appdetail.modelv2.guide.view.GuideBottomView")
            val m = cls.declaredMethods.firstOrNull {
                it.name == "d" && it.parameterCount == 2 && View::class.java.isAssignableFrom(it.parameterTypes[0])
            }
            if (m != null) {
                XposedHelper.hookAfter(m) { cb ->
                    if (!Config.isAutoClickInstallEnabled() && !Config.isRemoveAdbInstallConfirmEnabled()) return@hookAfter
                    val btn = cb.args.getOrNull(0) as? View ?: return@hookAfter
                    UiAutomation.schedule(btn, 200, 600, 1400)
                }
                XposedHelper.log("hooked GuideBottomView.d")
            }
        } catch (t: Throwable) {
            XposedHelper.log("hook GuideBottomView failed", t)
        }
    }

    // ---------------- remove install finish ads ----------------

    private fun installRemoveAdsHooks(cl: ClassLoader) {
        try {
            val cls = cl.loadClass("com.oplus.appdetail.model.finish.card.inflater.CardInflater")
            for (m in cls.declaredMethods) {
                if (m.name == "inflateCard" || m.name == "inflateExtraCard") {
                    XposedHelper.hookBefore(m) { cb ->
                        if (Config.isRemoveInstallAdsEnabled()) {
                            cb.returnAndSkip(null)
                        }
                    }
                }
            }
            XposedHelper.log("hooked CardInflater")
        } catch (t: Throwable) {
            XposedHelper.log("hook CardInflater failed", t)
        }
    }

    // ---------------- skip APK risk scan ----------------

    private fun installSkipScanHook(cl: ClassLoader) {
        try {
            val guide = cl.loadClass("com.oplus.appdetail.model.guide.ui.InstallGuideActivity")
            val t = guide.declaredMethods.firstOrNull {
                it.name == "t" && it.parameterCount == 1 && it.parameterTypes[0] == guide
            }
            if (t != null) {
                XposedHelper.hookBefore(t) { cb ->
                    if (!Config.isSkipApkScanEnabled() && !Config.isKeepApkEnabled()) return@hookBefore
                    val activity = cb.args[0] as? Activity ?: return@hookBefore
                    try {
                        val param = UiAutomation.findExtJumpParam(activity) ?: return@hookBefore
                        if (Config.isKeepApkEnabled()) {
                            try {
                                param.javaClass.getMethod("setAutoDeleteApkSwith", Boolean::class.javaPrimitiveType).invoke(param, false)
                                param.javaClass.getMethod("setShowAutoDeleteApk", Boolean::class.javaPrimitiveType).invoke(param, false)
                            } catch (_: Throwable) {
                            }
                        }
                        if (Config.isSkipApkScanEnabled()) {
                            val setter = param.javaClass.getMethod("setPackageUri", String::class.java)
                            setter.invoke(param, null as String?)
                            XposedHelper.log("skip APK scan: cleared packageUri to force NoScanningGuide")
                        }
                    } catch (t2: Throwable) {
                        XposedHelper.log("skip APK scan failed", t2)
                    }
                }
                XposedHelper.log("hooked InstallGuideActivity.t")
            }
        } catch (t: Throwable) {
            XposedHelper.log("hook InstallGuideActivity.t failed", t)
        }
    }

    // ---------------- keep source APK ----------------

    private fun installKeepApkHooks(cl: ClassLoader) {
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
        try {
            val taskCls = cl.loadClass("com.oplus.appdetail.install.task.AppInstallTask")
            val m = taskCls.declaredMethods.firstOrNull {
                it.name == "runClearCacheAndSourceApk" && it.parameterCount >= 4
            }
            if (m != null) {
                XposedHelper.hookBefore(m) { cb ->
                    if (Config.isKeepApkEnabled()) {
                        XposedHelper.log("skip AppInstallTask.runClearCacheAndSourceApk")
                        cb.returnAndSkip(null)
                    }
                }
                XposedHelper.log("hooked AppInstallTask.runClearCacheAndSourceApk")
            }
        } catch (t: Throwable) {
            XposedHelper.log("hook runClearCacheAndSourceApk failed", t)
        }
    }
}
