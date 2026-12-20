package com.yhh.autopost.core.notification.domain.entity

/** A notification (or one of its buttons, then [actionId] is set) was tapped. */
data class NotificationTapEventEntity(
    val payload: NotificationPayloadEntity,
    val actionId: String? = null,
)
