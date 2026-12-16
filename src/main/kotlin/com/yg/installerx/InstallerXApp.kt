package com.yg.installerx

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import io.github.libxposed.service.XposedService
import io.github.libxposed.service.XposedServiceHelper

class InstallerXApp : Application(), XposedServiceHelper.OnServiceListener {
    companion object {
        @Volatile
        var rwPrefs: SharedPreferences? = null
        @Volatile
        var reloadListener: (() -> Unit)? = null
    }

    override fun attachBaseContext(base: Context?) {
        super.attachBaseContext(base)
        XposedServiceHelper.registerListener(this)
    }

    override fun onServiceBind(service: XposedService) {
        rwPrefs = service.getRemotePreferences("conf")
        reloadListener?.invoke()
    }

    override fun onServiceDied(service: XposedService) {
        rwPrefs = null
        reloadListener?.invoke()
    }
}
