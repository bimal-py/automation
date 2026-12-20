package com.yhh.autopost.core.di

import com.yhh.autopost.feature.post.data.repository.local.PostRepositoryImpl
import com.yhh.autopost.feature.post.domain.repository.PostRepository
import com.yhh.autopost.feature.setup.data.repository.local.SetupRepositoryImpl
import com.yhh.autopost.feature.setup.domain.repository.SetupRepository
import com.yhh.autopost.feature.video.data.repository.local.VideoRepositoryImpl
import com.yhh.autopost.feature.video.domain.repository.VideoRepository
import com.yhh.autopost.core.accessibility.data.repository.local.AccessibilityRepositoryImpl
import com.yhh.autopost.core.accessibility.domain.repository.AccessibilityRepository
import com.yhh.autopost.core.notification.data.repository.local.LocalNotificationsRepositoryImpl
import com.yhh.autopost.core.notification.domain.repository.local.LocalNotificationsRepository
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
    @Binds abstract fun video(impl: VideoRepositoryImpl): VideoRepository
    @Binds abstract fun post(impl: PostRepositoryImpl): PostRepository
}
