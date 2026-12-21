package com.yhh.autopost.feature.post.domain.usecase

import com.yhh.autopost.core.usecase.NoParams
import com.yhh.autopost.core.usecase.UseCase
import com.yhh.autopost.feature.post.domain.repository.PlatformConfigRepository
import javax.inject.Inject

/** Puts an editable platforms.json in the app's folder on the phone; returns its path. */
class MakeEditableConfigUseCase @Inject constructor(
    private val repository: PlatformConfigRepository,
) : UseCase<String, NoParams> {
    override suspend operator fun invoke(params: NoParams) = repository.makeEditableCopy()
}
