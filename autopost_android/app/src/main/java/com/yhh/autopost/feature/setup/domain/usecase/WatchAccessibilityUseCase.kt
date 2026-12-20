package com.yhh.autopost.feature.setup.domain.usecase

import com.yhh.autopost.core.usecase.NoParams
import com.yhh.autopost.core.usecase.StreamUseCase
import com.yhh.autopost.feature.setup.domain.repository.SetupRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class WatchAccessibilityUseCase @Inject constructor(
    private val repository: SetupRepository,
) : StreamUseCase<Boolean, NoParams> {
    override operator fun invoke(params: NoParams): Flow<Boolean> = repository.watchAccessibility()
}
