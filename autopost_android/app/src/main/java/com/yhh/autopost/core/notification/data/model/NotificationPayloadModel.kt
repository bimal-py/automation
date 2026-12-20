package com.yhh.autopost.core.notification.data.model

import kotlinx.serialization.Serializable

/**
 * The JSON shape stored inside a notification's tap Intent, so a tap can be
 * turned back into a [com.yhh.autopost.core.notification.domain.entity.NotificationPayloadEntity].
 */
@Serializable
data class NotificationPayloadModel(
    val id: Int,
    val title: String,
    val body: String,
    val channel: String,
    val priority: String,
    val data: Map<String, String> = emptyMap(),
)
