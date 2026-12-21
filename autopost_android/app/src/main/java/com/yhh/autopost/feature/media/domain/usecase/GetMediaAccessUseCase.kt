package com.yhh.autopost.feature.media.domain.usecase

import com.yhh.autopost.core.usecase.NoParams
import com.yhh.autopost.core.usecase.UseCase
import com.yhh.autopost.feature.media.domain.entity.MediaAccess
import com.yhh.autopost.feature.media.domain.repository.MediaRepository
import javax.inject.Inject

class GetMediaAccessUseCase @Inject constructor(
    private val repository: MediaRepository,
) : UseCase<MediaAccess, NoParams> {
    override suspend operator fun invoke(params: NoParams) = repository.access()
}
