package com.yg.installerx.hook

import android.content.Context
import android.content.Intent
import android.os.Binder
import com.yg.installerx.Config
import com.yg.installerx.XposedHelper
import java.lang.reflect.Modifier

object SilentInstallSystemHook : BaseHook() {
    override val name = "SilentInstallSystemHook"

    override fun hook() {
        val cls = XposedHelper.findClassIfExists("com.android.server.wm.ActivityTaskManagerService") ?: return
        val methods = cls.declaredMethods.filter {
            !Modifier.isAbstract(it.modifiers) && !Modifier.isNative(it.modifiers) &&
                (it.name == "startActivity" || it.name == "startActivityAsUser" || it.name == "startActivityAsCaller") &&
                it.parameterTypes.any { p -> p == Intent::class.java }
        }
        for (m in methods) {
            val idx = m.parameterTypes.indexOfFirst { it == Intent::class.java }
            if (idx < 0) continue
            XposedHelper.hookBefore(m) { cb ->
                if (!Config.isSilentInstallEnabled()) return@hookBefore
                val intent = cb.args.getOrNull(idx) as? Intent ?: return@hookBefore
                if (!SilentInstallSystem.isInstallIntent(intent)) return@hookBefore
                val svc = cb.thisObject ?: return@hookBefore
                val ctx = getContext(svc) ?: return@hookBefore
                XposedHelper.log("intercept system startActivity for silent install: ${intent.action} ${intent.data}")
                SilentInstallSystem.start(ctx, intent, Binder.getCallingUid())
                cb.returnAndSkip(0)
            }
            XposedHelper.log("hooked ActivityTaskManagerService.${m.name}(${m.parameterCount})")
        }
    }

    private fun getContext(svc: Any): Context? {
        try {
            var c: Class<*>? = svc.javaClass
            while (c != null) {
                try {
                    val f = c.getDeclaredField("mContext")
                    f.isAccessible = true
                    val v = f.get(svc)
                    if (v is Context) return v
                } catch (_: Throwable) {
                }
                c = c.superclass
            }
        } catch (_: Throwable) {
        }
        return null
    }
}
