package com.coremax.feature.dashboard

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import com.coremax.core.privileged.ShizukuShell

/** Atalhos para telas do sistema e do Shizuku, com alternativa quando a tela não existe. */
object SystemIntents {

    fun openSettings(context: Context, action: String) {
        val tried = runCatching { context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        if (tried.isFailure) {
            runCatching { context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
    }

    fun openShizuku(context: Context) {
        val intent = context.packageManager.getLaunchIntentForPackage(ShizukuShell.SHIZUKU_PACKAGE)
        if (intent != null) context.startActivity(intent) else installShizuku(context)
    }

    /** Play Store quando disponível; senão, a página oficial de download. */
    fun installShizuku(context: Context) {
        try {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=${ShizukuShell.SHIZUKU_PACKAGE}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        } catch (e: ActivityNotFoundException) {
            openUrl(context, "https://shizuku.rikka.app/download/")
        }
    }

    fun openUrl(context: Context, url: String) {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}
