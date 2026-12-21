package com.yhh.autopost.feature.history.domain.usecase

import com.yhh.autopost.core.usecase.UseCase
import com.yhh.autopost.feature.history.domain.repository.HistoryRepository
import javax.inject.Inject

class DeleteRunRecordUseCase @Inject constructor(
    private val repository: HistoryRepository,
) : UseCase<Unit, RunRecordUseCaseParams> {
    override suspend operator fun invoke(params: RunRecordUseCaseParams) = repository.delete(params.id)
}
