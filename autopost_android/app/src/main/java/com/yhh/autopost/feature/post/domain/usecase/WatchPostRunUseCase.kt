package com.yhh.autopost.feature.post.domain.usecase

import com.yhh.autopost.core.usecase.NoParams
import com.yhh.autopost.core.usecase.StreamUseCase
import com.yhh.autopost.feature.post.domain.entity.PostRunStateEntity
import com.yhh.autopost.feature.post.domain.repository.PostRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class WatchPostRunUseCase @Inject constructor(
    private val repository: PostRepository,
) : StreamUseCase<PostRunStateEntity, NoParams> {
    override operator fun invoke(params: NoParams): Flow<PostRunStateEntity> = repository.watchRun()
}
