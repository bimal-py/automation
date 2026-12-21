package com.yhh.autopost.feature.media.domain.usecase

import com.yhh.autopost.core.usecase.UseCase
import com.yhh.autopost.feature.media.domain.entity.DeviceMediaEntity
import com.yhh.autopost.feature.media.domain.repository.MediaRepository
import javax.inject.Inject

/** Name, type and size of a file picked with Android's picker ("Files"). */
class GetMediaInfoUseCase @Inject constructor(
    private val repository: MediaRepository,
) : UseCase<DeviceMediaEntity, GetMediaInfoUseCaseParams> {
    override suspend operator fun invoke(params: GetMediaInfoUseCaseParams) = repository.describe(params.uri)
}

data class GetMediaInfoUseCaseParams(val uri: String)
