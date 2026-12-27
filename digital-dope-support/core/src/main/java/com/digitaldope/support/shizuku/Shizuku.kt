package com.digitaldope.support.shizuku

import android.content.Context
import android.os.Build
import androidx.core.content.pm.PackageInfoCompat

/** Package name of the official Shizuku manager app (RikkaApps). */
const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"

/** Official download page (maintained by RikkaApps). */
const val SHIZUKU_DOWNLOAD_URL = "https://shizuku.rikka.app/download/"

/** Official GitHub releases (source of truth). */
const val SHIZUKU_GITHUB_RELEASES_URL = "https://github.com/RikkaApps/Shizuku/releases"

data class ShizukuStatus(
    val installed: Boolean,
    val packageName: String = SHIZUKU_PACKAGE,
    val versionName: String? = null,
    val versionCode: Long? = null,
    val installerPackage: String? = null,
)

/** True when the Shizuku manager app is installed on this device. */
fun shizukuInstalled(context: Context): Boolean = shizukuStatus(context).installed

/** Returns basic install/version details to help the user check compatibility and source. */
fun shizukuStatus(context: Context): ShizukuStatus {
    val info = runCatching { context.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0) }.getOrNull()
        ?: return ShizukuStatus(installed = false)
    val installer = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            context.packageManager.getInstallSourceInfo(SHIZUKU_PACKAGE).installingPackageName
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.getInstallerPackageName(SHIZUKU_PACKAGE)
        }
    }.getOrNull()
    return ShizukuStatus(
        installed = true,
        versionName = info.versionName,
        versionCode = PackageInfoCompat.getLongVersionCode(info),
        installerPackage = installer,
    )
}
