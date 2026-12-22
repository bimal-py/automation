package com.yhh.autopost.feature.settings.domain.usecase

import com.yhh.autopost.core.usecase.UseCase
import com.yhh.autopost.feature.settings.domain.repository.AppSettingsRepository
import javax.inject.Inject

/** Use the wallpaper's colours (Android 12+) instead of the burgundy brand colours. */
class SetWallpaperColorsUseCase @Inject constructor(
    private val repository: AppSettingsRepository,
) : UseCase<Unit, SetWallpaperColorsUseCaseParams> {
    override suspend operator fun invoke(params: SetWallpaperColorsUseCaseParams) = repository.setWallpaperColors(params.on)
}

data class SetWallpaperColorsUseCaseParams(val on: Boolean)
