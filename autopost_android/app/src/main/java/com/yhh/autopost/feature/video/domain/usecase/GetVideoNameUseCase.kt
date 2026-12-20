package com.yhh.autopost.feature.video.domain.usecase

import com.yhh.autopost.core.usecase.UseCase
import com.yhh.autopost.feature.video.domain.repository.VideoRepository
import javax.inject.Inject

/** The file name of a picked video, e.g. "IMG_4821.MOV", for the screen. */
class GetVideoNameUseCase @Inject constructor(
    private val repository: VideoRepository,
) : UseCase<String, GetVideoNameUseCaseParams> {
    override suspend operator fun invoke(params: GetVideoNameUseCaseParams) = repository.displayName(params.uri)
}

data class GetVideoNameUseCaseParams(val uri: String)
