package com.yhh.autopost.core.notification.util

import androidx.compose.ui.graphics.toArgb
import com.yhh.autopost.R
import com.yhh.autopost.core.designsystem.theme.color.AppColors

object NotificationConstants {
    /** Same file name as hamropoints: res/drawable/ic_stat_notification.xml. */
    val androidIcon: Int = R.drawable.ic_stat_notification
    val androidColor: Int = AppColors.primary.toArgb()

    const val EXTRA_PAYLOAD = "com.yhh.autopost.notification.PAYLOAD"
    const val EXTRA_ACTION_ID = "com.yhh.autopost.notification.ACTION_ID"
    const val ACTION_BUTTON = "com.yhh.autopost.notification.BUTTON"
}
