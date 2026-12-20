package com.yhh.autopost.feature.video.domain.usecase

import com.yhh.autopost.core.usecase.UseCase
import com.yhh.autopost.feature.video.domain.entity.PreparedVideoEntity
import com.yhh.autopost.feature.video.domain.entity.VideoProgressEntity
import com.yhh.autopost.feature.video.domain.repository.VideoRepository
import javax.inject.Inject

class PrepareVideoUseCase @Inject constructor(
    private val repository: VideoRepository,
) : UseCase<PreparedVideoEntity, PrepareVideoUseCaseParams> {
    override suspend operator fun invoke(params: PrepareVideoUseCaseParams) =
        repository.prepare(params.sourceUri, params.onProgress)
}

data class PrepareVideoUseCaseParams(
    val sourceUri: String,
    val onProgress: (VideoProgressEntity) -> Unit = {},
)
