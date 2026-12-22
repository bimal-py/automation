package com.yhh.autopost.feature.settings.domain.usecase

import com.yhh.autopost.core.usecase.UseCase
import com.yhh.autopost.feature.settings.domain.entity.ThemeMode
import com.yhh.autopost.feature.settings.domain.repository.AppSettingsRepository
import javax.inject.Inject

/** Light, dark, or follow the phone. */
class SetThemeModeUseCase @Inject constructor(
    private val repository: AppSettingsRepository,
) : UseCase<Unit, SetThemeModeUseCaseParams> {
    override suspend operator fun invoke(params: SetThemeModeUseCaseParams) = repository.setThemeMode(params.mode)
}

data class SetThemeModeUseCaseParams(val mode: ThemeMode)
