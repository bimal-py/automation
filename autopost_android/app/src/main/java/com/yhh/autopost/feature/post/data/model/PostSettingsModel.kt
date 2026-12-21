package com.yhh.autopost.feature.post.data.model

import kotlinx.serialization.Serializable

/** The JSON form of the remembered form choices (kept in SharedPreferences). */
@Serializable
data class PostSettingsModel(
    val platforms: List<String> = emptyList(),
    /** app key → (option id → value). */
    val options: Map<String, Map<String, String>> = emptyMap(),
)
