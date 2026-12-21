package com.yhh.autopost.feature.post.domain.usecase

import com.yhh.autopost.core.usecase.NoParams
import com.yhh.autopost.core.usecase.StreamUseCase
import com.yhh.autopost.feature.post.domain.entity.PlatformConfigEntity
import com.yhh.autopost.feature.post.domain.repository.PlatformConfigRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class WatchPlatformConfigUseCase @Inject constructor(
    private val repository: PlatformConfigRepository,
) : StreamUseCase<PlatformConfigEntity, NoParams> {
    override operator fun invoke(params: NoParams): Flow<PlatformConfigEntity> = repository.watch()
}
