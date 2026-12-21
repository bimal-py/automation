package com.yhh.autopost.feature.history.domain.usecase

import com.yhh.autopost.core.usecase.NoParams
import com.yhh.autopost.core.usecase.UseCase
import com.yhh.autopost.feature.history.domain.repository.HistoryRepository
import javax.inject.Inject

class ClearHistoryUseCase @Inject constructor(
    private val repository: HistoryRepository,
) : UseCase<Unit, NoParams> {
    override suspend operator fun invoke(params: NoParams) = repository.clear()
}
