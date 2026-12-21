package com.yhh.autopost.feature.post.domain.usecase

import com.yhh.autopost.core.usecase.NoParams
import com.yhh.autopost.core.usecase.StreamUseCase
import com.yhh.autopost.feature.post.domain.entity.LearnedWorkflowEntity
import com.yhh.autopost.feature.post.domain.repository.WorkflowMemoryRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

/** The paths each app took the last time posting worked. */
class WatchLearnedWorkflowsUseCase @Inject constructor(
    private val repository: WorkflowMemoryRepository,
) : StreamUseCase<List<LearnedWorkflowEntity>, NoParams> {
    override operator fun invoke(params: NoParams): Flow<List<LearnedWorkflowEntity>> = repository.watch()
}
