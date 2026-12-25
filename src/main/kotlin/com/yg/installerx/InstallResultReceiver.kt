package com.yg.installerx

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.widget.Toast

class InstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != "com.yg.installerx.INSTALL_RESULT") return
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, Int.MIN_VALUE)
        if (status == Int.MIN_VALUE) return
        val msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)?.lineSequence()?.firstOrNull()?.take(120)
        val pkg = intent.getStringExtra(PackageInstaller.EXTRA_PACKAGE_NAME)?.lineSequence()?.firstOrNull()?.take(120)
        val text = when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> "安装尚未完成，等待用户确认"
            PackageInstaller.STATUS_SUCCESS -> "静默安装成功" + (if (!pkg.isNullOrEmpty()) ": $pkg" else "")
            PackageInstaller.STATUS_FAILURE_ABORTED -> "静默安装已取消" + (if (!msg.isNullOrEmpty()) " ($msg)" else "")
            PackageInstaller.STATUS_FAILURE_CONFLICT -> "静默安装冲突" + (if (!msg.isNullOrEmpty()) " ($msg)" else "")
            PackageInstaller.STATUS_FAILURE_STORAGE -> "静默安装存储不足" + (if (!msg.isNullOrEmpty()) " ($msg)" else "")
            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> "静默安装不兼容" + (if (!msg.isNullOrEmpty()) " ($msg)" else "")
            PackageInstaller.STATUS_FAILURE_INVALID -> "静默安装包无效" + (if (!msg.isNullOrEmpty()) " ($msg)" else "")
            else -> "静默安装失败($status)" + (if (!msg.isNullOrEmpty()) ": $msg" else "")
        }
        Toast.makeText(context, text, Toast.LENGTH_LONG).show()
    }
}
