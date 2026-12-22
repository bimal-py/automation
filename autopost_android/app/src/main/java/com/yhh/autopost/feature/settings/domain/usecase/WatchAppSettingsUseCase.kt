package com.yhh.autopost.feature.settings.domain.usecase

import com.yhh.autopost.core.usecase.NoParams
import com.yhh.autopost.core.usecase.StreamUseCase
import com.yhh.autopost.feature.settings.domain.entity.AppSettingsEntity
import com.yhh.autopost.feature.settings.domain.repository.AppSettingsRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

/** The theme and other app-wide settings, updated as they change. */
class WatchAppSettingsUseCase @Inject constructor(
    private val repository: AppSettingsRepository,
) : StreamUseCase<AppSettingsEntity, NoParams> {
    override operator fun invoke(params: NoParams): Flow<AppSettingsEntity> = repository.watch()
}
