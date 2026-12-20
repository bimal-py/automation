package com.yhh.autopost.core.notification.data.mapper

import com.yhh.autopost.core.notification.data.model.NotificationPayloadModel
import com.yhh.autopost.core.notification.domain.entity.NotificationPayloadEntity
import com.yhh.autopost.core.notification.domain.entity.NotificationPriority
import javax.inject.Inject

/** entity ⇄ model, the only place the two shapes meet (as in hamropoints). */
class NotificationPayloadMapper @Inject constructor() {
    fun toModel(entity: NotificationPayloadEntity) = NotificationPayloadModel(
        id = entity.id,
        title = entity.title,
        body = entity.body,
        channel = entity.channel,
        priority = entity.priority.name,
        data = entity.data,
    )

    fun toEntity(model: NotificationPayloadModel) = NotificationPayloadEntity(
        id = model.id,
        title = model.title,
        body = model.body,
        channel = model.channel,
        priority = runCatching { NotificationPriority.valueOf(model.priority) }
            .getOrDefault(NotificationPriority.NORMAL),
        data = model.data,
    )
}
