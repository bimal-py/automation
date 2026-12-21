package com.yhh.autopost.feature.post.domain.usecase

import com.yhh.autopost.core.usecase.NoParams
import com.yhh.autopost.core.usecase.UseCase
import com.yhh.autopost.feature.post.domain.entity.PlatformConfigEntity
import com.yhh.autopost.feature.post.domain.repository.PlatformConfigRepository
import javax.inject.Inject

class ReloadPlatformConfigUseCase @Inject constructor(
    private val repository: PlatformConfigRepository,
) : UseCase<PlatformConfigEntity, NoParams> {
    override suspend operator fun invoke(params: NoParams) = repository.reload()
}
