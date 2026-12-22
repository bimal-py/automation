package com.yhh.autopost.core.di

import com.yhh.autopost.feature.history.data.repository.local.HistoryStore
import com.yhh.autopost.feature.history.domain.repository.HistoryRepository
import com.yhh.autopost.feature.post.data.repository.local.PlatformConfigStore
import com.yhh.autopost.feature.post.data.repository.local.PostDraftStore
import com.yhh.autopost.feature.post.domain.repository.PostDraftRepository
import com.yhh.autopost.feature.post.data.repository.local.PostRepositoryImpl
import com.yhh.autopost.feature.post.data.repository.local.PostSettingsStore
import com.yhh.autopost.feature.post.data.repository.local.WorkflowMemoryStore
import com.yhh.autopost.feature.post.domain.repository.WorkflowMemoryRepository
import com.yhh.autopost.feature.post.domain.repository.PlatformConfigRepository
import com.yhh.autopost.feature.post.domain.repository.PostRepository
import com.yhh.autopost.feature.post.domain.repository.PostSettingsRepository
import com.yhh.autopost.feature.setup.data.repository.local.SetupRepositoryImpl
import com.yhh.autopost.feature.setup.domain.repository.SetupRepository
import com.yhh.autopost.feature.media.data.repository.local.MediaRepositoryImpl
import com.yhh.autopost.feature.media.domain.repository.MediaRepository
import com.yhh.autopost.core.accessibility.data.repository.local.AccessibilityRepositoryImpl
import com.yhh.autopost.core.accessibility.domain.repository.AccessibilityRepository
import com.yhh.autopost.core.notification.data.repository.local.LocalNotificationsRepositoryImpl
import com.yhh.autopost.core.notification.domain.repository.local.LocalNotificationsRepository
import com.yhh.autopost.feature.settings.data.repository.local.AppSettingsStore
import com.yhh.autopost.feature.settings.domain.repository.AppSettingsRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/**
 * "When someone asks for the interface, give them this implementation."
 * The Hilt version of injectable's `@LazySingleton(as: Repository)`.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {
    @Binds abstract fun notifications(impl: LocalNotificationsRepositoryImpl): LocalNotificationsRepository
    @Binds abstract fun accessibility(impl: AccessibilityRepositoryImpl): AccessibilityRepository
    @Binds abstract fun setup(impl: SetupRepositoryImpl): SetupRepository
    @Binds abstract fun media(impl: MediaRepositoryImpl): MediaRepository
    @Binds abstract fun post(impl: PostRepositoryImpl): PostRepository
    @Binds abstract fun platformConfig(impl: PlatformConfigStore): PlatformConfigRepository
    @Binds abstract fun postSettings(impl: PostSettingsStore): PostSettingsRepository
    @Binds abstract fun history(impl: HistoryStore): HistoryRepository
    @Binds abstract fun postDraft(impl: PostDraftStore): PostDraftRepository
    @Binds abstract fun appSettings(impl: AppSettingsStore): AppSettingsRepository
    @Binds abstract fun workflowMemory(impl: WorkflowMemoryStore): WorkflowMemoryRepository
}
