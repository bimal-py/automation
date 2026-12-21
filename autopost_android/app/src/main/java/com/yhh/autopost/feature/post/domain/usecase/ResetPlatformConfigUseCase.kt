package com.yhh.autopost.feature.post.domain.usecase

import com.yhh.autopost.core.usecase.NoParams
import com.yhh.autopost.core.usecase.UseCase
import com.yhh.autopost.feature.post.domain.repository.PlatformConfigRepository
import javax.inject.Inject

/** Deletes the edited platforms.json, so the built-in one is used again. */
class ResetPlatformConfigUseCase @Inject constructor(
    private val repository: PlatformConfigRepository,
) : UseCase<Unit, NoParams> {
    override suspend operator fun invoke(params: NoParams) = repository.removeEditableCopy()
}
