package com.yg.installerx

import android.app.Activity
import android.app.AlertDialog
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import com.yg.installerx.SettingsStore.Phase

class MainActivity : Activity() {
    private val store get() = (application as InstallerXApp).settings
    private val observe: (SettingsStore.State) -> Unit = ::render
    private val switches = linkedMapOf<Item, Switch>()
    private lateinit var status: TextView
    private lateinit var detail: TextView
    private var binding = false
    private var confirmation: AlertDialog? = null
    private val night get() = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
    private val colors by lazy { if (night) dark else light }

    private data class Palette(val page: Int, val surface: Int, val ink: Int, val muted: Int,
                               val accent: Int, val tint: Int, val warning: Int, val divider: Int)

    private companion object {
        val light = Palette(0xfff3f6f9.toInt(), Color.WHITE, 0xff162534.toInt(), 0xff506171.toInt(),
            0xff00695f.toInt(), 0xffd9f4ed.toInt(), 0xff994315.toInt(), 0xffe1e8ed.toInt())
        val dark = Palette(0xff101518.toInt(), 0xff1b2329.toInt(), 0xffedf3f8.toInt(), 0xffb9c7d2.toInt(),
            0xff76ddcc.toInt(), 0xff133b38.toInt(), 0xffffbc89.toInt(), 0xff334047.toInt())
    }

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

    private val displayItems = listOf(
        Item(Config.KEEP_APK, "保留安装包", "安装成功后保留原始 APK 文件"),
        Item(Config.SHOW_PACKAGE_INFO, "显示安装包信息", "在安装页显示包名、版本、来源和文件路径"),
        Item(Config.REMOVE_INSTALL_ADS, "隐藏推荐内容", "隐藏安装完成页和卸载页的推荐卡片")
    )

    private val installerItems = listOf(
        Item(Config.DISABLE_APPDETAIL_REDIRECT, "禁用启动 AppDetail", "跳过定制安装器 AppDetail 扫描，改用系统安装器界面"),
        Item(Config.SKIP_APK_SCAN, "跳过 APK 扫描", "跳过应用安装器的病毒/风险扫描页"),
        Item(Config.SILENT_INSTALL, "后台静默安装", "打开 APK 后在后台直接安装，不显示安装器界面"),
        Item(Config.AUTO_CLICK_INSTALL, "自动点击安装按钮", "安装确认页自动点击安装/继续安装"),
        Item(Config.AUTO_CLICK_UNINSTALL, "自动点击卸载按钮", "卸载确认页自动点击卸载/确定卸载"),
        Item(Config.REMOVE_ADB_INSTALL_CONFIRM, "移除 ADB 安装确认", "自动确认 ADB 安装并跳过验证确认"),
        Item(Config.BLOCK_APPDETAIL_NETWORK, "限制安装器联网", "仅拦截安装器进程内的部分网络请求，不会撤销系统权限")
    )

    @Suppress("DEPRECATION")
    override fun onCreate(savedInstanceState: Bundle?) {
        if (night) setTheme(android.R.style.Theme_Material_NoActionBar)
        super.onCreate(savedInstanceState)
        val root = column().apply { setPadding(dp(16), dp(20), dp(16), dp(32)) }
        val scroll = ScrollView(this).apply {
            id = android.R.id.list // Stable ID lets Android restore scroll position after rotation.
            setBackgroundColor(colors.page)
            addView(root, MATCH_PARENT, WRAP_CONTENT)
        }
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false)
            scroll.setOnApplyWindowInsetsListener { view, insets ->
                val safe = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                val margin = ((view.width - safe.left - safe.right - dp(680)) / 2).coerceAtLeast(0)
                view.setPadding(safe.left + margin, safe.top, safe.right + margin, safe.bottom)
                insets
            }
            scroll.addOnLayoutChangeListener { view, left, _, right, _, oldLeft, _, oldRight, _ ->
                if (right - left != oldRight - oldLeft) view.requestApplyInsets()
            }
            window.statusBarColor = Color.TRANSPARENT
            window.navigationBarColor = Color.TRANSPARENT
        }
        root.addView(label("InstallerX", 30, colors.ink, true).apply {
            setPadding(dp(4), 0, dp(4), dp(14))
        })
        status = label("", 17, colors.accent, true).apply {
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        detail = label("", 14, colors.muted).apply { setPadding(0, dp(4), 0, 0) }
        root.addView(column().apply {
            background = rounded(colors.tint)
            setPadding(dp(18), dp(16), dp(18), dp(16))
            addView(status)
            addView(detail)
        })
        section(root, "显示与文件", displayItems)
        section(root, "安装与卸载", installerItems)
        section(root, "系统兼容性与校验", coreItems)
        root.addView(label("32 位支持尚未实现。部分系统设置需重启相关进程后才会生效。", 13, colors.muted).apply {
            setPadding(dp(6), dp(18), dp(6), 0)
        })
        setContentView(scroll)
        if (Build.VERSION.SDK_INT >= 30) {
            // PhoneWindow needs its DecorView before accessing the insets controller.
            val bars = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            window.insetsController?.setSystemBarsAppearance(if (night) 0 else bars, bars)
        }
    }

    override fun onStart() {
        super.onStart()
        store.observe(observe)
    }

    override fun onStop() {
        store.remove(observe)
        confirmation?.dismiss()
        super.onStop()
    }

    private fun section(parent: LinearLayout, name: String, items: List<Item>) {
        parent.addView(label(name, 15, colors.accent, true).apply {
            isAccessibilityHeading = true
            setPadding(dp(6), dp(22), dp(6), dp(8))
        })
        val card = column().apply { background = rounded(colors.surface); clipToOutline = true }
        items.forEachIndexed { index, item ->
            if (index > 0) card.addView(View(this).apply { setBackgroundColor(colors.divider) },
                LinearLayout.LayoutParams(MATCH_PARENT, 1).apply { marginStart = dp(16); marginEnd = dp(16) })
            val control = Switch(this).apply {
                isSaveEnabled = false // The framework snapshot, not saved view state, owns the value.
                isEnabled = false
                setSingleLine(false)
                setTextColor(colors.ink)
                textSize = 16f
                text = item.caption()
                switchPadding = dp(12)
                minHeight = dp(64)
                setPadding(dp(16), dp(14), dp(16), dp(14))
                thumbTintList = tint(colors.accent, colors.muted)
                trackTintList = tint(colors.accent, colors.muted).withAlpha(85)
                setOnCheckedChangeListener { button, checked ->
                    if (binding) return@setOnCheckedChangeListener
                    val snapshot = store.state
                    // Keep the last confirmed value while waiting for acknowledgement.
                    button.isChecked = snapshot.value(item.key) == true
                    if (snapshot.phase != Phase.READY) return@setOnCheckedChangeListener
                    if (checked && item !in displayItems) {
                        confirmation = AlertDialog.Builder(this@MainActivity)
                            .setTitle(item.title)
                            .setMessage("这项设置可能减少安装保护或影响其他应用。请确认你了解影响。")
                            .setNegativeButton(android.R.string.cancel, null)
                            .setPositiveButton(android.R.string.ok) { _, _ -> store.save(snapshot, item.key, true) }
                            .show()
                    } else store.save(snapshot, item.key, checked)
                }
            }
            switches[item] = control
            card.addView(control, MATCH_PARENT, WRAP_CONTENT)
        }
        parent.addView(card, MATCH_PARENT, WRAP_CONTENT)
    }

    private fun render(state: SettingsStore.State) {
        confirmation?.dismiss()
        confirmation = null
        val invalid = switches.keys.count { state.value(it.key) == null }
        val (title, body) = when (state.phase) {
            Phase.OFFLINE -> "未连接 · 只读" to "当前展示默认值。连接配置服务后会自动刷新。"
            Phase.LOADING -> "正在读取设置" to "当前展示默认值，请稍候。"
            Phase.READ_ERROR -> "读取失败 · 只读" to "当前展示默认值，请重新连接配置服务。"
            Phase.SAVING -> "正在保存" to "等待服务确认，暂时保留原值。"
            Phase.WRITE_ERROR -> "保存未确认 · 只读" to "显示上次确认的设置。请重新连接后核对。"
            Phase.READY -> if (invalid > 0) "配置异常" to "有 $invalid 项格式错误，已单独停用。"
                else "配置服务已连接" to "已开启 ${switches.keys.count { state.value(it.key) == true }} / ${switches.size} 项。连接状态不代表功能已生效。"
        }
        if (state.phase == Phase.WRITE_ERROR && status.text != title) {
            Toast.makeText(this, body, Toast.LENGTH_LONG).show()
        }
        status.text = title
        status.setTextColor(if (invalid > 0 || state.phase in listOf(Phase.READ_ERROR, Phase.WRITE_ERROR))
            colors.warning else colors.accent)
        detail.text = body
        binding = true
        try {
            for ((item, control) in switches) {
                val value = state.value(item.key)
                control.isChecked = value == true
                control.isEnabled = state.phase == Phase.READY && value != null
                control.alpha = if (control.isEnabled || item.key == state.pending) 1f else 0.68f
                val note = when {
                    value == null -> "格式错误，已停用"
                    item.key == state.pending -> "正在保存…"
                    else -> null
                }
                if (control.tag != note) {
                    control.tag = note
                    control.text = item.caption(note)
                }
            }
        } finally { binding = false }
    }

    private fun Item.caption(note: String? = null) = SpannableString("$title\n${note ?: summary}").apply {
        val color = if (note == null) colors.muted else colors.warning
        setSpan(ForegroundColorSpan(color), title.length + 1, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        setSpan(RelativeSizeSpan(0.85f), title.length + 1, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }

    private fun tint(on: Int, off: Int) = ColorStateList(
        arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()), intArrayOf(on, off))
    private fun dp(value: Int) = (resources.displayMetrics.density * value + 0.5f).toInt()
    private fun rounded(color: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(20).toFloat()
    }
    private fun column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    private fun label(value: String, size: Int, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = value
        textSize = size.toFloat()
        setTextColor(color)
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }
}
