package com.yg.installerx

object Config {
    const val BYPASS_DOWNGRADE = "downgrade"
    const val BYPASS_MIN_SDK = "bypass_min_sdk"
    const val BYPASS_VERIFICATION = "bypass_verification"
    const val BYPASS_RESOURCE_ARSC_RESTRICTIONS = "bypass_resource_arsc_restrictions"
    const val BYPASS_DIGEST = "bypass_digest"
    const val BYPASS_EXACT_SIGNATURE_MATCH = "bypass_exact_sig_match"
    const val USE_PREVIOUS_SIGNATURES = "use_previous_signatures"
    const val ALLOW_HIDDEN_APIS_FOR_SYSTEM_APPS = "allow_hidden_apis_for_system_apps"
    const val BYPASS_SHARED_USER = "bypass_shared_user"
    const val DISABLE_VERIFICATION_AGENT = "disable_verification_agent"
    const val DISABLE_DEVELOPER_VERIFICATION = "disable_developer_verification"
    const val DISABLE_HYPEROS_ADB_INSTALL_RESTRICTIONS = "disable_hyperos_adb_install_restrictions"
    const val BYPASS_BLOCK = "bypass_block"

    // Installer UI / appdetail features
    const val AUTO_CLICK_INSTALL = "auto_click_install"
    const val AUTO_CLICK_UNINSTALL = "auto_click_uninstall"
    const val SKIP_APK_SCAN = "skip_apk_scan"
    const val REMOVE_INSTALL_ADS = "remove_install_ads"
    const val SHOW_PACKAGE_INFO = "show_package_info"
    const val DISABLE_APPDETAIL_REDIRECT = "disable_appdetail_redirect"
    const val BLOCK_APPDETAIL_NETWORK = "block_appdetail_network"
    const val REMOVE_ADB_INSTALL_CONFIRM = "remove_adb_install_confirm"
    const val FORCE_32BIT_SUPPORT = "force_32bit_support"
    const val SILENT_INSTALL = "silent_install"
    const val KEEP_APK = "keep_apk_after_install"

    val allKeys = arrayOf(
        BYPASS_DOWNGRADE,
        BYPASS_MIN_SDK,
        BYPASS_VERIFICATION,
        BYPASS_RESOURCE_ARSC_RESTRICTIONS,
        BYPASS_DIGEST,
        BYPASS_EXACT_SIGNATURE_MATCH,
        USE_PREVIOUS_SIGNATURES,
        ALLOW_HIDDEN_APIS_FOR_SYSTEM_APPS,
        BYPASS_SHARED_USER,
        DISABLE_VERIFICATION_AGENT,
        DISABLE_DEVELOPER_VERIFICATION,
        DISABLE_HYPEROS_ADB_INSTALL_RESTRICTIONS,
        BYPASS_BLOCK,
        AUTO_CLICK_INSTALL,
        AUTO_CLICK_UNINSTALL,
        SKIP_APK_SCAN,
        REMOVE_INSTALL_ADS,
        SHOW_PACKAGE_INFO,
        DISABLE_APPDETAIL_REDIRECT,
        BLOCK_APPDETAIL_NETWORK,
        REMOVE_ADB_INSTALL_CONFIRM,
        FORCE_32BIT_SUPPORT,
        SILENT_INSTALL,
        KEEP_APK
    )

    // All features requested by the user are enabled by default except the two
    // dangerous / hardware-dependent switches that are off in the reference UI.
    fun defaultOf(key: String): Boolean = when (key) {
        USE_PREVIOUS_SIGNATURES -> false
        FORCE_32BIT_SUPPORT -> false
        else -> true
    }

    private fun get(key: String): Boolean = try {
        XposedHelper.prefs.getBoolean(key, defaultOf(key))
    } catch (_: Throwable) {
        defaultOf(key)
    }

    fun printAllConfig() {
        allKeys.forEach { XposedHelper.log("$it: ${get(it)}") }
    }

    fun isBypassDowngradeEnabled() = get(BYPASS_DOWNGRADE)
    fun isBypassMinSdkEnabled() = get(BYPASS_MIN_SDK)
    fun isBypassVerificationEnabled() = get(BYPASS_VERIFICATION)
    fun isBypassResourceArscRestrictionsEnabled() = get(BYPASS_RESOURCE_ARSC_RESTRICTIONS)
    fun isBypassDigestEnabled() = get(BYPASS_DIGEST)
    fun isBypassExactSignatureMatch() = get(BYPASS_EXACT_SIGNATURE_MATCH)
    fun isUsePreviousSignaturesEnabled() = get(USE_PREVIOUS_SIGNATURES)
    fun isAllowHiddenApisForSystemAppsEnabled() = get(ALLOW_HIDDEN_APIS_FOR_SYSTEM_APPS)
    fun isBypassSharedUserEnabled() = get(BYPASS_SHARED_USER)
    fun isDisableVerificationAgentEnabled() = get(DISABLE_VERIFICATION_AGENT)
    fun isDisableDeveloperVerificationEnabled() = get(DISABLE_DEVELOPER_VERIFICATION)
    fun isDisableHyperOsAdbInstallRestrictionsEnabled() = get(DISABLE_HYPEROS_ADB_INSTALL_RESTRICTIONS)
    fun isBypassBlockEnabled() = get(BYPASS_BLOCK)

    fun isAutoClickInstallEnabled() = get(AUTO_CLICK_INSTALL)
    fun isAutoClickUninstallEnabled() = get(AUTO_CLICK_UNINSTALL)
    fun isSkipApkScanEnabled() = get(SKIP_APK_SCAN)
    fun isRemoveInstallAdsEnabled() = get(REMOVE_INSTALL_ADS)
    fun isShowPackageInfoEnabled() = get(SHOW_PACKAGE_INFO)
    fun isDisableAppdetailRedirectEnabled() = get(DISABLE_APPDETAIL_REDIRECT)
    fun isBlockAppdetailNetworkEnabled() = get(BLOCK_APPDETAIL_NETWORK)
    fun isRemoveAdbInstallConfirmEnabled() = get(REMOVE_ADB_INSTALL_CONFIRM)
    fun isForce32BitSupportEnabled() = get(FORCE_32BIT_SUPPORT)
    fun isSilentInstallEnabled() = get(SILENT_INSTALL)
    fun isKeepApkEnabled() = get(KEEP_APK)
}
