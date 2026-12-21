package com.yhh.autopost.feature.media.domain.usecase

import com.yhh.autopost.core.usecase.NoParams
import com.yhh.autopost.core.usecase.UseCase
import com.yhh.autopost.feature.media.domain.entity.DeviceMediaEntity
import com.yhh.autopost.feature.media.domain.repository.MediaRepository
import javax.inject.Inject

/** The phone's photos and videos for AutoPost's grid, newest first. */
class GetDeviceMediaUseCase @Inject constructor(
    private val repository: MediaRepository,
) : UseCase<List<DeviceMediaEntity>, NoParams> {
    override suspend operator fun invoke(params: NoParams) = repository.deviceMedia()
}
