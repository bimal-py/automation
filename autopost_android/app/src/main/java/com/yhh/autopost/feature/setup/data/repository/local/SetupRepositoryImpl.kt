package com.yhh.autopost.feature.setup.data.repository.local

import com.yhh.autopost.core.util.DeviceHelper
import com.yhh.autopost.core.util.PackageHelper
import com.yhh.autopost.feature.post.util.PlatformSpecs
import com.yhh.autopost.feature.setup.domain.entity.SetupCheckEntity
import com.yhh.autopost.feature.setup.domain.entity.SetupCheckId
import com.yhh.autopost.feature.setup.domain.repository.SetupRepository
import com.yhh.autopost.core.accessibility.domain.repository.AccessibilityRepository
import com.yhh.autopost.core.notification.domain.entity.NotificationPermissionStatusEntity
import com.yhh.autopost.core.notification.domain.repository.local.LocalNotificationsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class SetupRepositoryImpl @Inject constructor(
    private val accessibility: AccessibilityRepository,
    private val notifications: LocalNotificationsRepository,
    private val packages: PackageHelper,
    private val device: DeviceHelper,
) : SetupRepository {

    override suspend fun checks(): List<SetupCheckEntity> {
        val a11y = accessibility.status()
        val notificationsOn = notifications.permissionStatus() == NotificationPermissionStatusEntity.GRANTED
        val batteryOk = device.ignoresBatteryOptimizations()
        val restricted = device.isBackgroundRestricted()

        fun app(id: SetupCheckId, name: String, pkgs: List<String>): SetupCheckEntity {
            val found = pkgs.firstOrNull(packages::isInstalled)
            return SetupCheckEntity(
                id = id,
                title = "$name installed",
                ok = found != null,
                detail = found ?: "Not installed: it will be skipped. Log in once inside the app before posting.",
                required = false,
            )
        }

        return listOf(
            SetupCheckEntity(
                id = SetupCheckId.ACCESSIBILITY,
                title = "Accessibility: 'AutoPost poster'",
                ok = a11y.connected,
                detail = when {
                    a11y.connected -> "On. AutoPost can read and tap other apps."
                    a11y.enabledInSettings -> "Switched on, waiting for Android to start it. If this stays, switch it off and on again."
                    else -> "Off. Settings > Accessibility > Installed apps > AutoPost poster > On. " +
                        "If the switch is greyed out: App info > ⋮ (top right) > Allow restricted settings, then try again."
                },
                required = true,
            ),
            SetupCheckEntity(
                id = SetupCheckId.BACKGROUND,
                title = "Background use allowed",
                ok = !restricted,
                detail = if (restricted) {
                    "AutoPost's battery setting is 'Restricted', so Android may stop a run. App info > Battery > Unrestricted."
                } else {
                    "AutoPost may keep running while another app is in front."
                },
                required = true,
            ),
            SetupCheckEntity(
                id = SetupCheckId.NOTIFICATIONS,
                title = "Notifications",
                ok = notificationsOn,
                detail = if (notificationsOn) "On. You'll see progress and a 'done' message." else "Off. You won't see progress while another app is in front.",
                required = false,
            ),
            SetupCheckEntity(
                id = SetupCheckId.BATTERY,
                title = "Battery: not restricted",
                ok = batteryOk,
                detail = if (batteryOk) {
                    "Android won't pause AutoPost in the middle of a run."
                } else {
                    "Android may pause AutoPost during a run. Also allow 'Autostart' on Xiaomi / OnePlus / Oppo."
                },
                required = false,
            ),
            app(SetupCheckId.APP_TIKTOK, "TikTok", PlatformSpecs.tiktok.packages),
            app(SetupCheckId.APP_INSTAGRAM, "Instagram", PlatformSpecs.instagram.packages),
            app(SetupCheckId.APP_FACEBOOK, "Facebook", PlatformSpecs.facebook.packages),
        )
    }

    override fun watchAccessibility(): Flow<Boolean> =
        accessibility.watchStatus().map { it.connected }.distinctUntilChanged()
}
