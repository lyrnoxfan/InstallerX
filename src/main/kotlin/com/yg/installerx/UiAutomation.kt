package com.yg.installerx

import android.app.Activity
import android.app.Dialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import java.lang.reflect.Field
import java.lang.reflect.Modifier
import java.util.Collections
import java.util.IdentityHashMap
import java.util.WeakHashMap

object UiAutomation {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val clicked = Collections.newSetFromMap(WeakHashMap<View, Boolean>())
    private val infoViews = WeakHashMap<Activity, TextView>()

    private val installExclude = arrayOf(
        "取消", "刪除", "删除", "完成", "打开", "開啟", "暂不", "暫不", "保留", "关闭", "關閉",
        "返回", "设置", "設定", "应用详情", "應用詳情", "安装包", "安裝包", "卸载", "卸載",
        "推荐", "推薦", "详情", "詳情", "知道了", "我知道了", "跳过", "跳過"
    )
    private val uninstallExclude = arrayOf(
        "取消", "保留", "完成", "打开", "開啟", "删除", "刪除", "安装", "安裝", "暂不", "暫不",
        "关闭", "關閉", "返回", "设置", "設定", "详情", "詳情", "残留", "殘留", "推荐", "推薦"
    )
    private val installWords = arrayOf("安装", "安裝", "继续安装", "繼續安裝", "立即安装", "確定安裝", "确定安装", "仍要安装", "继续", "繼續", "确定", "確定")
    private val uninstallWords = arrayOf("卸载", "卸載", "继续卸载", "繼續卸載", "确定卸载", "確定卸載", "仍要卸载", "仍要卸載", "继续", "繼續", "确定", "確定")

    fun installActivityAndDialogHooks(cl: ClassLoader) {
        try {
            val onResume = Activity::class.java.getDeclaredMethod("onResume")
            XposedHelper.hookAfter(onResume) { cb ->
                val activity = cb.thisObject as? Activity ?: return@hookAfter
                schedule(activity.window?.decorView, 250, 900, 1800, 3000, 4500)
            }
        } catch (t: Throwable) {
            XposedHelper.log("hook Activity.onResume failed", t)
        }
        try {
            val show = Dialog::class.java.getDeclaredMethod("show")
            XposedHelper.hookAfter(show) { cb ->
                val dialog = cb.thisObject as? Dialog ?: return@hookAfter
                schedule(dialog.window?.decorView, 150, 500, 1200, 2200)
            }
        } catch (t: Throwable) {
            XposedHelper.log("hook Dialog.show failed", t)
        }
    }

    fun schedule(root: View?, vararg delays: Long) {
        if (root == null) return
        for (d in delays) {
            mainHandler.postDelayed({
                try {
                    tryClick(root)
                } catch (t: Throwable) {
                    XposedHelper.log("auto click failed", t)
                }
            }, d)
        }
    }

    private fun tryClick(root: View) {
        val allowInstall = Config.isAutoClickInstallEnabled() || Config.isRemoveAdbInstallConfirmEnabled()
        val allowUninstall = Config.isAutoClickUninstallEnabled()
        if (!allowInstall && !allowUninstall) return
        val all = ArrayList<View>(64)
        collect(root, all)
        // Tick required checkboxes first (e.g. "已阅读并同意").
        if (allowInstall || allowUninstall) {
            for (v in all) {
                if (!v.isShown || !v.isEnabled) continue
                val cn = v.javaClass.name
                if (cn.contains("CheckBox", ignoreCase = true) || cn.contains("Switch", ignoreCase = true)) {
                    try {
                        val m = v.javaClass.getMethod("isChecked")
                        if (m.invoke(v) == false) {
                            val set = v.javaClass.getMethod("setChecked", Boolean::class.javaPrimitiveType)
                            set.invoke(v, true)
                        }
                    } catch (_: Throwable) {
                    }
                }
            }
        }
        for (v in all) {
            if (!v.isShown || !v.isEnabled || !v.isClickable) continue
            if (clicked.contains(v)) continue
            val text = textOf(v) ?: continue
            val compact = text.replace(" ", "").replace("\n", "")
            if (compact.isEmpty() || compact.length > 16) continue
            val hitInstall = allowInstall && installWords.any { compact.contains(it) } && installExclude.none { compact.contains(it) }
            val hitUninstall = allowUninstall && uninstallWords.any { compact.contains(it) } && uninstallExclude.none { compact.contains(it) }
            if (hitInstall || hitUninstall) {
                clicked.add(v)
                XposedHelper.log("auto click: $compact (${v.javaClass.name})")
                v.performClick()
                return
            }
        }
    }

    private fun collect(v: View, out: MutableList<View>) {
        out.add(v)
        if (v is ViewGroup) {
            for (i in 0 until v.childCount) {
                collect(v.getChildAt(i), out)
            }
        }
    }

    private fun textOf(v: View): String? {
        if (v is TextView) return v.text?.toString()
        try {
            val m = v.javaClass.getMethod("getText")
            val r = m.invoke(v)
            if (r is CharSequence) return r.toString()
        } catch (_: Throwable) {
        }
        if (v.contentDescription is CharSequence) return v.contentDescription.toString()
        return null
    }

    // ---------- package info overlay ----------

    fun showPackageInfo(activity: Activity) {
        if (!Config.isShowPackageInfoEnabled()) return
        val cn = activity.javaClass.name
        if (!cn.contains("InstallGuideActivity") && !cn.contains("PackageParsingV2Activity") &&
            !cn.contains("InstallFinishActivity") && !cn.contains("UninstallPackageActivity")) return
        try {
            val param = findExtJumpParam(activity) ?: return
            val pkg = callGetter(param, "getPkg")
            val verName = callGetter(param, "getAppVerName")
            val verCode = callGetter(param, "getAppVerCode")
            val appName = callGetter(param, "getAppName")
            val apkPath = callGetter(param, "getApkFilePath") ?: callGetter(param, "getAppFilePath")
            val channelPkg = callGetter(param, "getChannelPkg")
            val channelName = callGetter(param, "getChannelName")
            val size = callGetterLong(param, "getAppSize")

            var vn = verName
            var vc = verCode
            var label = appName
            if ((vn.isNullOrEmpty() || vc.isNullOrEmpty() || label.isNullOrEmpty()) && !apkPath.isNullOrEmpty()) {
                try {
                    @Suppress("DEPRECATION")
                    val pi = activity.packageManager.getPackageArchiveInfo(apkPath, 0)
                    if (pi != null) {
                        if (vn.isNullOrEmpty()) vn = pi.versionName
                        if (vc.isNullOrEmpty()) vc = pi.versionCode.toString()
                        if (label.isNullOrEmpty()) {
                            pi.applicationInfo?.let {
                                it.sourceDir = apkPath
                                it.publicSourceDir = apkPath
                                label = it.loadLabel(activity.packageManager).toString()
                            }
                        }
                    }
                } catch (_: Throwable) {
                }
            }
            if (pkg.isNullOrEmpty() && vn.isNullOrEmpty()) return
            val sb = StringBuilder()
            if (!label.isNullOrEmpty()) sb.append("应用: ").append(label).append('\n')
            sb.append("包名: ").append(pkg ?: "未知")
            sb.append("\n版本: ").append(vn ?: "未知").append(" (").append(vc ?: "?").append(")")
            if (size > 0) sb.append("  大小: ").append(formatSize(size))
            if (!channelPkg.isNullOrEmpty() || !channelName.isNullOrEmpty()) {
                sb.append("\n来源: ").append(channelPkg ?: "").append(if (!channelName.isNullOrEmpty()) " / $channelName" else "")
            }
            if (!apkPath.isNullOrEmpty()) sb.append("\nAPK: ").append(apkPath)

            showOverlay(activity, sb.toString())
        } catch (t: Throwable) {
            XposedHelper.log("showPackageInfo failed", t)
        }
    }

    fun showOverlay(activity: Activity, text: String) {
        try {
            val decor = activity.window?.decorView as? ViewGroup ?: return
            var tv = infoViews[activity]
            if (tv == null || tv.parent == null) {
                tv = TextView(activity)
                tv.tag = "installerx_info_overlay"
                tv.setTextColor(Color.WHITE)
                tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                tv.setBackgroundColor(Color.argb(220, 0, 0, 0))
                val pad = dp(activity, 8)
                tv.setPadding(pad, pad, pad, pad)
                tv.setTextIsSelectable(true)
                tv.elevation = dp(activity, 12).toFloat()
                val lp = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.TOP or Gravity.START
                )
                lp.topMargin = statusBarHeight(activity) + dp(activity, 56)
                lp.leftMargin = dp(activity, 8)
                lp.rightMargin = dp(activity, 8)
                decor.addView(tv, lp)
                infoViews[activity] = tv
            }
            tv.text = text
            tv.visibility = View.VISIBLE
        } catch (t: Throwable) {
            XposedHelper.log("showOverlay failed", t)
        }
    }

    private fun dp(a: Activity, v: Int): Int = (v * a.resources.displayMetrics.density + 0.5f).toInt()

    private fun statusBarHeight(a: Activity): Int {
        val id = a.resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (id > 0) a.resources.getDimensionPixelSize(id) else 0
    }

    private fun formatSize(b: Long): String {
        return when {
            b >= 1024L * 1024 * 1024 -> String.format("%.2f GB", b / 1024.0 / 1024 / 1024)
            b >= 1024L * 1024 -> String.format("%.1f MB", b / 1024.0 / 1024)
            b >= 1024L -> String.format("%.1f KB", b / 1024.0)
            else -> "$b B"
        }
    }

    fun findExtJumpParam(activity: Activity): Any? {
        val visited = IdentityHashMap<Any, Boolean>()
        return search(activity, 3, visited)
    }

    private fun search(obj: Any?, depth: Int, visited: IdentityHashMap<Any, Boolean>): Any? {
        if (obj == null) return null
        val cls = obj.javaClass
        if (cls.name.endsWith("ExtJumpParam") || cls.name.contains("ExtJumpParam")) return obj
        if (depth <= 0) return null
        if (cls.name.startsWith("android.") || cls.name.startsWith("java.") || cls.name.startsWith("kotlin.")) return null
        if (visited.put(obj, true) != null) return null
        var c: Class<*>? = cls
        while (c != null && c != Any::class.java) {
            for (f in c.declaredFields) {
                if (Modifier.isStatic(f.modifiers)) continue
                try {
                    f.isAccessible = true
                    val v = f.get(obj)
                    if (v == null) continue
                    val r = search(v, depth - 1, visited)
                    if (r != null) return r
                } catch (_: Throwable) {
                }
            }
            c = c.superclass
        }
        return null
    }

    private fun callGetter(obj: Any, name: String): String? {
        return try {
            val m = obj.javaClass.getMethod(name)
            m.invoke(obj)?.toString()
        } catch (_: Throwable) {
            null
        }
    }

    private fun callGetterLong(obj: Any, name: String): Long {
        return try {
            val m = obj.javaClass.getMethod(name)
            (m.invoke(obj) as? Number)?.toLong() ?: 0L
        } catch (_: Throwable) {
            0L
        }
    }

    // ---------- hide ads ----------

    fun hideAdViews(activity: Activity) {
        if (!Config.isRemoveInstallAdsEnabled()) return
        val cn = activity.javaClass.name
        if (!cn.contains("InstallFinishActivity") && !cn.contains("UninstallPackageActivity")) return
        try {
            val decor = activity.window?.decorView as? ViewGroup ?: return
            val list = ArrayList<View>()
            collect(decor, list)
            for (v in list) {
                val id = v.id
                if (id == 0) continue
                val name = try {
                    activity.resources.getResourceEntryName(id)
                } catch (_: Throwable) {
                    ""
                }
                if (name.isNullOrEmpty()) continue
                val lower = name.lowercase()
                if (lower.contains("recommend") || lower.contains("suggest") || lower.contains("ad_")) {
                    if (v.visibility != View.GONE) v.visibility = View.GONE
                }
            }
        } catch (_: Throwable) {
        }
    }
}
