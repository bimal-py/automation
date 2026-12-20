package com.yhh.autopost.feature.post.domain.usecase

import com.yhh.autopost.core.usecase.UseCase
import com.yhh.autopost.feature.post.domain.entity.PostJobEntity
import com.yhh.autopost.feature.post.domain.repository.PostRepository
import javax.inject.Inject

class StartPostUseCase @Inject constructor(
    private val repository: PostRepository,
) : UseCase<Unit, StartPostUseCaseParams> {
    override suspend operator fun invoke(params: StartPostUseCaseParams) = repository.start(params.job)
}

data class StartPostUseCaseParams(val job: PostJobEntity)
