package com.yhh.autopost.feature.history.domain.usecase

import com.yhh.autopost.core.usecase.UseCase
import com.yhh.autopost.feature.history.domain.entity.RunRecordEntity
import com.yhh.autopost.feature.history.domain.repository.HistoryRepository
import javax.inject.Inject

class GetRunRecordUseCase @Inject constructor(
    private val repository: HistoryRepository,
) : UseCase<RunRecordEntity?, RunRecordUseCaseParams> {
    override suspend operator fun invoke(params: RunRecordUseCaseParams) = repository.get(params.id)
}

data class RunRecordUseCaseParams(val id: String)
