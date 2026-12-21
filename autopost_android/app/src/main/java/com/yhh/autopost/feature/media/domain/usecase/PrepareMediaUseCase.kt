package com.yhh.autopost.feature.media.domain.usecase

import com.yhh.autopost.core.usecase.UseCase
import com.yhh.autopost.feature.media.domain.entity.PreparedMediaEntity
import com.yhh.autopost.feature.media.domain.entity.MediaProgressEntity
import com.yhh.autopost.feature.media.domain.repository.MediaRepository
import javax.inject.Inject

class PrepareMediaUseCase @Inject constructor(
    private val repository: MediaRepository,
) : UseCase<PreparedMediaEntity, PrepareMediaUseCaseParams> {
    override suspend operator fun invoke(params: PrepareMediaUseCaseParams) =
        repository.prepare(params.sourceUri, params.onProgress)
}

data class PrepareMediaUseCaseParams(
    val sourceUri: String,
    val onProgress: (MediaProgressEntity) -> Unit = {},
)
