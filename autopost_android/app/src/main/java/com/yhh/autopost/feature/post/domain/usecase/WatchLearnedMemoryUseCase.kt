package com.yhh.autopost.feature.post.domain.usecase

import com.yhh.autopost.core.usecase.NoParams
import com.yhh.autopost.core.usecase.StreamUseCase
import com.yhh.autopost.feature.post.domain.entity.LearnedMemoryEntity
import com.yhh.autopost.feature.post.domain.repository.WorkflowMemoryRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

/** Everything AutoPost learned: paths that worked, answers to questions, buttons you showed it. */
class WatchLearnedMemoryUseCase @Inject constructor(
    private val repository: WorkflowMemoryRepository,
) : StreamUseCase<LearnedMemoryEntity, NoParams> {
    override operator fun invoke(params: NoParams): Flow<LearnedMemoryEntity> = repository.watch()
}
