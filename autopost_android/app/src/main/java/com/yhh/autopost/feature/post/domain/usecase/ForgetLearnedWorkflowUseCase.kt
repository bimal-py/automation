package com.yhh.autopost.feature.post.domain.usecase

import com.yhh.autopost.core.usecase.UseCase
import com.yhh.autopost.feature.post.domain.entity.PlatformId
import com.yhh.autopost.feature.post.domain.repository.WorkflowMemoryRepository
import javax.inject.Inject

/** Forgets the learned path of one app (it is learned again on the next run that works). */
class ForgetLearnedWorkflowUseCase @Inject constructor(
    private val repository: WorkflowMemoryRepository,
) : UseCase<Unit, ForgetLearnedWorkflowUseCaseParams> {
    override suspend operator fun invoke(params: ForgetLearnedWorkflowUseCaseParams) = repository.forget(params.platform)
}

data class ForgetLearnedWorkflowUseCaseParams(val platform: PlatformId)
