package com.yhh.autopost.core.util

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Questions about installed apps (the Mac tool's `installed_packages`, `share_targets`, `home_package`). */
@Singleton
class PackageHelper @Inject constructor(@ApplicationContext private val context: Context) {
    private val pm: PackageManager get() = context.packageManager

    // The int-flag PackageManager calls are deprecated on Android 13+, but they
    // are the only ones that exist on Android 11-12 (our minSdk is 30).
    @Suppress("DEPRECATION")
    fun isInstalled(packageName: String): Boolean =
        runCatching { pm.getPackageInfo(packageName, 0) }.isSuccess

    /** Share screens an app offers for [mime] (one item, or [multiple] items), as "pkg/full.ActivityName". */
    @Suppress("DEPRECATION")
    fun shareTargets(packageName: String, mime: String, multiple: Boolean = false): List<String> {
        val action = if (multiple) Intent.ACTION_SEND_MULTIPLE else Intent.ACTION_SEND
        val intent = Intent(action).setType(mime).setPackage(packageName)
        return pm.queryIntentActivities(intent, 0)
            .map { "${it.activityInfo.packageName}/${it.activityInfo.name}" }
    }

    /** Does the app have this screen ("pkg/full.ActivityName"), listed for a type or not? */
    @Suppress("DEPRECATION")
    fun hasActivity(component: String): Boolean {
        val name = ComponentName.unflattenFromString(component) ?: return false
        return runCatching { pm.getActivityInfo(name, 0) }.isSuccess
    }

    /** The app's version, like "48.2.4", or "" if it is not installed. */
    @Suppress("DEPRECATION")
    fun versionName(packageName: String): String =
        runCatching { pm.getPackageInfo(packageName, 0).versionName }.getOrNull().orEmpty()

    /** The launcher's package (Xiaomi: com.miui.home, Pixel: ...nexuslauncher). */
    @Suppress("DEPRECATION")
    fun homePackage(): String? {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        return pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
            ?.activityInfo?.packageName
    }
}
