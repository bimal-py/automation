package com.yhh.autopost.core.notification.presentation.viewmodel

import com.yhh.autopost.core.notification.domain.entity.NotificationPermissionStatusEntity

data class NotificationPermissionUiState(
    val status: NotificationPermissionStatusEntity = NotificationPermissionStatusEntity.NOT_DETERMINED,
    /** False until the first real status has been read (avoids a wrong first frame). */
    val isLoaded: Boolean = false,
) {
    val isGranted: Boolean get() = status == NotificationPermissionStatusEntity.GRANTED
}
