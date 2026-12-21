package com.yhh.autopost.feature.post.domain.usecase

import com.yhh.autopost.core.usecase.UseCase
import com.yhh.autopost.feature.post.domain.entity.PostDraftEntity
import com.yhh.autopost.feature.post.domain.repository.PostDraftRepository
import javax.inject.Inject

class SendPostDraftUseCase @Inject constructor(
    private val repository: PostDraftRepository,
) : UseCase<Unit, SendPostDraftUseCaseParams> {
    override suspend operator fun invoke(params: SendPostDraftUseCaseParams) = repository.send(params.draft)
}

data class SendPostDraftUseCaseParams(val draft: PostDraftEntity)
