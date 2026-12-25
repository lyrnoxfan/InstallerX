package com.yg.installerx

import android.app.Application
import android.content.Context
import android.os.Handler
import android.os.Looper
import io.github.libxposed.service.XposedService
import io.github.libxposed.service.XposedServiceHelper
import java.util.concurrent.Executors

class InstallerXApp : Application(), XposedServiceHelper.OnServiceListener {
    private val main = Handler(Looper.getMainLooper())
    internal val settings = SettingsStore(Executors.newSingleThreadExecutor()) { main.post(it) }

    override fun attachBaseContext(base: Context?) {
        super.attachBaseContext(base)
        XposedServiceHelper.registerListener(this)
    }

    override fun onServiceBind(service: XposedService) {
        main.post {
            settings.bind(service) {
                val prefs = service.getRemotePreferences("conf")
                object : SettingsStore.Storage {
                    override fun read() = prefs.all
                    override fun write(key: String, value: Boolean) =
                        prefs.edit().putBoolean(key, value).commit()
                }
            }
        }
    }

    override fun onServiceDied(service: XposedService) {
        main.post { settings.disconnect(service) }
    }
}
