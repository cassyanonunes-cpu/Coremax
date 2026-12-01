package com.coremax.engine

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.provider.Settings
import android.provider.Telephony
import android.telecom.TelecomManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class InstalledApp(
    val packageName: String,
    val label: String,
    val isSystem: Boolean,
    val isUpdatedSystem: Boolean,
    val enabled: Boolean,
    val isGame: Boolean,
    val launchComponent: String?,
    val protectionReason: String?,
)

/** Detalhes lidos via Shizuku no momento em que o usuário abre um app. */
data class AppRuntimeState(
    val backgroundMode: String?,
    val standbyBucket: StandbyBucketLevel?,
    val compilerFilter: String?,
)

class AppRepository(context: Context, private val access: SystemStateAccess) {

    private val appContext = context.applicationContext
    private val pm = appContext.packageManager

    suspend fun installedApps(): List<InstalledApp> = withContext(Dispatchers.IO) {
        val defaults = defaultApps()
        @Suppress("DEPRECATION")
        val apps = pm.getInstalledApplications(PackageManager.GET_META_DATA)
        apps.map { info ->
            val isSystem = info.flags and ApplicationInfo.FLAG_SYSTEM != 0
            val persistent = info.flags and ApplicationInfo.FLAG_PERSISTENT != 0
            InstalledApp(
                packageName = info.packageName,
                label = info.loadLabel(pm).toString(),
                isSystem = isSystem,
                isUpdatedSystem = info.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP != 0,
                enabled = info.enabled,
                isGame = info.category == ApplicationInfo.CATEGORY_GAME,
                launchComponent = pm.getLaunchIntentForPackage(info.packageName)?.component?.flattenToShortString(),
                protectionReason = ProtectedPackages.reason(info.packageName, appContext.packageName, persistent, defaults),
            )
        }.sortedWith(compareBy<InstalledApp> { it.isSystem }.thenBy { it.label.lowercase() })
    }

    suspend fun runtimeState(pkg: String): AppRuntimeState = AppRuntimeState(
        backgroundMode = access.read(TargetRef.AppOp(pkg, OP_RUN_ANY_IN_BACKGROUND)).getOrNull()?.value,
        standbyBucket = access.read(TargetRef.StandbyBucket(pkg)).getOrNull()?.value?.toIntOrNull()
            ?.let { StandbyBucketLevel.fromValue(it) },
        compilerFilter = access.read(TargetRef.Compilation(pkg)).getOrNull()?.value,
    )

    /** Apps padrão que nunca devem ser restringidos: tela inicial, teclado, discador e SMS. */
    private fun defaultApps(): Set<String> {
        val set = mutableSetOf<String>()
        runCatching {
            val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            @Suppress("DEPRECATION")
            pm.resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName?.let { set += it }
        }
        runCatching {
            Settings.Secure.getString(appContext.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
                ?.substringBefore('/')?.let { set += it }
        }
        runCatching { Telephony.Sms.getDefaultSmsPackage(appContext)?.let { set += it } }
        runCatching {
            appContext.getSystemService(TelecomManager::class.java)?.defaultDialerPackage?.let { set += it }
        }
        return set
    }

    companion object {
        const val OP_RUN_ANY_IN_BACKGROUND = "RUN_ANY_IN_BACKGROUND"
    }
}
