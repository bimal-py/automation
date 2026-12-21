package com.yhh.autopost.feature.post.data.repository.local

import android.content.Context
import androidx.core.content.edit
import com.yhh.autopost.feature.post.data.model.PostSettingsModel
import com.yhh.autopost.feature.post.domain.entity.PlatformId
import com.yhh.autopost.feature.post.domain.entity.PostSettingsEntity
import com.yhh.autopost.feature.post.domain.repository.PostSettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

/** Keeps [PostSettingsEntity] as one JSON string in SharedPreferences. */
@Singleton
class PostSettingsStore @Inject constructor(
    @ApplicationContext private val context: Context,
    private val json: Json,
) : PostSettingsRepository {

    private val prefs get() = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    override suspend fun load(): PostSettingsEntity = withContext(Dispatchers.IO) {
        val text = prefs.getString(KEY, null) ?: return@withContext PostSettingsEntity()
        val model = runCatching { json.decodeFromString(PostSettingsModel.serializer(), text) }.getOrNull()
            ?: return@withContext PostSettingsEntity()
        PostSettingsEntity(
            platforms = model.platforms.mapNotNull(::platformOf).toSet(),
            options = model.options.mapNotNull { (key, values) -> platformOf(key)?.let { it to values } }.toMap(),
        )
    }

    override suspend fun save(settings: PostSettingsEntity) = withContext(Dispatchers.IO) {
        val model = PostSettingsModel(
            platforms = settings.platforms.map { it.key },
            options = settings.options.filterValues { it.isNotEmpty() }.mapKeys { it.key.key },
        )
        prefs.edit { putString(KEY, json.encodeToString(PostSettingsModel.serializer(), model)) }
    }

    private fun platformOf(key: String) = PlatformId.entries.firstOrNull { it.key == key }

    private companion object {
        const val PREFS = "post_settings"
        const val KEY = "settings"
    }
}
