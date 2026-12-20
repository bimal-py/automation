package com.yhh.autopost.core.notification.domain.usecase

import com.yhh.autopost.core.usecase.NoParams
import com.yhh.autopost.core.usecase.UseCase
import com.yhh.autopost.core.notification.domain.entity.NotificationPermissionStatusEntity
import com.yhh.autopost.core.notification.domain.repository.local.LocalNotificationsRepository
import javax.inject.Inject

class GetNotificationPermissionStatusUseCase @Inject constructor(
    private val repository: LocalNotificationsRepository,
) : UseCase<NotificationPermissionStatusEntity, NoParams> {
    override suspend operator fun invoke(params: NoParams) = repository.permissionStatus()
}
