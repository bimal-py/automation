package com.yhh.autopost.feature.post.domain.usecase

import com.yhh.autopost.core.usecase.NoParams
import com.yhh.autopost.core.usecase.StreamUseCase
import com.yhh.autopost.feature.post.domain.entity.PostDraftEntity
import com.yhh.autopost.feature.post.domain.repository.PostDraftRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class WatchPostDraftUseCase @Inject constructor(
    private val repository: PostDraftRepository,
) : StreamUseCase<PostDraftEntity, NoParams> {
    override operator fun invoke(params: NoParams): Flow<PostDraftEntity> = repository.drafts()
}
