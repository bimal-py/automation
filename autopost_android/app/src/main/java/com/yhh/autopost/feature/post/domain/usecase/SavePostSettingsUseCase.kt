package com.yhh.autopost.feature.post.domain.usecase

import com.yhh.autopost.core.usecase.UseCase
import com.yhh.autopost.feature.post.domain.entity.PostSettingsEntity
import com.yhh.autopost.feature.post.domain.repository.PostSettingsRepository
import javax.inject.Inject

class SavePostSettingsUseCase @Inject constructor(
    private val repository: PostSettingsRepository,
) : UseCase<Unit, SavePostSettingsUseCaseParams> {
    override suspend operator fun invoke(params: SavePostSettingsUseCaseParams) = repository.save(params.settings)
}

data class SavePostSettingsUseCaseParams(val settings: PostSettingsEntity)
