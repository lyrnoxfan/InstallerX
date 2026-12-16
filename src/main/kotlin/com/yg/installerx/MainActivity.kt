package com.yg.installerx

import android.app.Activity
import android.content.SharedPreferences
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView

class MainActivity : Activity() {
    private lateinit var prefs: SharedPreferences

    private data class Item(val key: String, val title: String, val summary: String)

    private val coreItems = listOf(
        Item(Config.BYPASS_DOWNGRADE, "允许降级安装应用", "允许应用在安装新版本的情况下直接覆盖安装旧版本"),
        Item(Config.BYPASS_VERIFICATION, "禁用软件包管理器签名验证", "关闭安装应用时的签名验证，可以安装被篡改的应用"),
        Item(Config.BYPASS_RESOURCE_ARSC_RESTRICTIONS, "绕过 resources.arsc 对齐限制", "允许安装 resources.arsc 已压缩或未按 4 字节对齐的 APK"),
        Item(Config.BYPASS_DIGEST, "禁用 APK 签名验证", "允许直接覆盖安装同包名不同签名的应用"),
        Item(Config.BYPASS_EXACT_SIGNATURE_MATCH, "禁用唯一签名匹配", "禁用多个 APK 之间的唯一签名匹配，允许分包 APK 使用不同签名"),
        Item(Config.USE_PREVIOUS_SIGNATURES, "安装时始终使用已装 APP 的签名", "不是一般的危险，仅在绝对需要时启用"),
        Item(Config.ALLOW_HIDDEN_APIS_FOR_SYSTEM_APPS, "允许系统应用使用隐藏 API", "允许与平台签名不一致的系统应用任意使用隐藏 API"),
        Item(Config.BYPASS_SHARED_USER, "绕过共享用户签名验证", "允许安装与其共享用户签名不同的 app（需要同时打开“禁用 APK 签名验证”）"),
        Item(Config.DISABLE_VERIFICATION_AGENT, "禁用安装包验证代理", "如 Play 商店的保护机制"),
        Item(Config.DISABLE_DEVELOPER_VERIFICATION, "禁用 Android 开发者验证", "跳过安装时的开发者身份验证"),
        Item(Config.BYPASS_BLOCK, "绕过黑名单", "绕过某些设备如 Nothing Phone 上的黑名单"),
        Item(Config.BYPASS_MIN_SDK, "绕过最低 SDK 版本限制", "允许安装 minSdkVersion 高于当前系统版本的 APK")
    )

    private val installerItems = listOf(
        Item(Config.DISABLE_APPDETAIL_REDIRECT, "禁用启动 AppDetail", "跳过定制安装器 AppDetail 扫描，改用系统安装器界面"),
        Item(Config.SKIP_APK_SCAN, "跳过 APK 扫描", "跳过应用安装器的病毒/风险扫描页"),
        Item(Config.REMOVE_INSTALL_ADS, "移除安装完成广告", "隐藏安装完成页和卸载页的推荐广告卡片"),
        Item(Config.SILENT_INSTALL, "后台静默安装", "打开 APK 后在后台直接安装，不显示安装器界面"),
        Item(Config.KEEP_APK, "安装成功后不删除安装包", "阻止安装器在安装完成后删除源 APK 文件"),
        Item(Config.AUTO_CLICK_INSTALL, "自动点击安装按钮", "安装确认页自动点击安装/继续安装"),
        Item(Config.AUTO_CLICK_UNINSTALL, "自动点击卸载按钮", "卸载确认页自动点击卸载/确定卸载"),
        Item(Config.SHOW_PACKAGE_INFO, "显示更多安装包信息", "在安装页面顶部显示包名、版本、来源和 APK 路径"),
        Item(Config.REMOVE_ADB_INSTALL_CONFIRM, "移除 ADB 安装确认", "自动确认 ADB 安装并跳过验证确认"),
        Item(Config.BLOCK_APPDETAIL_NETWORK, "禁用应用安装器联网", "永久阻断 com.oplus.appdetail 的网络访问（模块级拦截 + 权限回收）"),
        Item(Config.FORCE_32BIT_SUPPORT, "强制启用 32 位支持", "当前设备为纯 64 位（无 32 位 zygote），此项需要 ROM 底层支持并重启")
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        InstallerXApp.reloadListener = {
            runOnUiThread {
                if (!isFinishing) recreate()
            }
        }
        prefs = InstallerXApp.rwPrefs ?: getSharedPreferences("conf", MODE_PRIVATE)
        val density = resources.displayMetrics.density
        val dp: (Int) -> Int = { v -> (v * density + 0.5f).toInt() }

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setPadding(dp(16), dp(20), dp(16), dp(24))
        root.setBackgroundColor(Color.WHITE)

        val title = TextView(this)
        title.text = "InstallerX"
        title.textSize = 22f
        title.setTextColor(Color.BLACK)
        root.addView(title)

        val subtitle = TextView(this)
        subtitle.text = "ColorOS / Realme 应用安装器扩展\n核心破解 (system_server) + com.oplus.appdetail 安装器界面 + 联网禁用"
        subtitle.textSize = 12f
        subtitle.setTextColor(Color.DKGRAY)
        subtitle.setPadding(0, dp(4), 0, dp(12))
        root.addView(subtitle)

        addSection(root, "核心破解", coreItems, dp)
        addSection(root, "应用安装相关", installerItems, dp)

        val hint = TextView(this)
        hint.text = "提示：所有开关默认开启（安装时始终使用已装签名、32 位支持除外）。修改后立即生效；核心破解作用于 system_server，部分变更建议重启目标应用或系统。"
        hint.textSize = 11f
        hint.setTextColor(Color.GRAY)
        hint.setPadding(0, dp(12), 0, 0)
        root.addView(hint)

        val scroll = ScrollView(this)
        scroll.addView(root)
        setContentView(scroll)
    }

    private fun addSection(parent: LinearLayout, title: String, items: List<Item>, dp: (Int) -> Int) {
        val header = TextView(this)
        header.text = title
        header.textSize = 16f
        header.setTextColor(Color.parseColor("#3F51B5"))
        header.setPadding(0, dp(16), 0, dp(6))
        parent.addView(header)

        for (item in items) {
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            row.setPadding(0, dp(10), 0, dp(10))

            val texts = LinearLayout(this)
            texts.orientation = LinearLayout.VERTICAL
            val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            texts.layoutParams = lp

            val t = TextView(this)
            t.text = item.title
            t.textSize = 15f
            t.setTextColor(Color.BLACK)
            texts.addView(t)

            val s = TextView(this)
            s.text = item.summary
            s.textSize = 11f
            s.setTextColor(Color.GRAY)
            texts.addView(s)

            val sw = Switch(this)
            sw.isChecked = prefs.getBoolean(item.key, Config.defaultOf(item.key))
            sw.setOnCheckedChangeListener { _, checked ->
                val p = InstallerXApp.rwPrefs ?: getSharedPreferences("conf", MODE_PRIVATE)
                p.edit().putBoolean(item.key, checked).apply()
            }
            row.addView(texts)
            row.addView(sw)
            parent.addView(row)

            val divider = TextView(this)
            divider.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1))
            divider.setBackgroundColor(Color.parseColor("#22000000"))
            parent.addView(divider)
        }
    }
}
