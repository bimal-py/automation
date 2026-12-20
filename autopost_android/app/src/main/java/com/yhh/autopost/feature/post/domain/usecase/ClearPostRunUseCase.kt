package com.yhh.autopost.feature.post.domain.usecase

import com.yhh.autopost.core.usecase.NoParams
import com.yhh.autopost.core.usecase.UseCase
import com.yhh.autopost.feature.post.domain.repository.PostRepository
import javax.inject.Inject

class ClearPostRunUseCase @Inject constructor(
    private val repository: PostRepository,
) : UseCase<Unit, NoParams> {
    override suspend operator fun invoke(params: NoParams) = repository.clear()
}
