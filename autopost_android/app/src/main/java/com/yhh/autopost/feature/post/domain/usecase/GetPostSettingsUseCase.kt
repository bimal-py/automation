package com.yhh.autopost.feature.post.domain.usecase

import com.yhh.autopost.core.usecase.NoParams
import com.yhh.autopost.core.usecase.UseCase
import com.yhh.autopost.feature.post.domain.entity.PostSettingsEntity
import com.yhh.autopost.feature.post.domain.repository.PostSettingsRepository
import javax.inject.Inject

class GetPostSettingsUseCase @Inject constructor(
    private val repository: PostSettingsRepository,
) : UseCase<PostSettingsEntity, NoParams> {
    override suspend operator fun invoke(params: NoParams) = repository.load()
}
