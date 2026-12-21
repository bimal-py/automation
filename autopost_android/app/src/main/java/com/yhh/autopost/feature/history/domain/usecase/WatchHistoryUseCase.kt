package com.yhh.autopost.feature.history.domain.usecase

import com.yhh.autopost.core.usecase.NoParams
import com.yhh.autopost.core.usecase.StreamUseCase
import com.yhh.autopost.feature.history.domain.entity.RunRecordEntity
import com.yhh.autopost.feature.history.domain.repository.HistoryRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class WatchHistoryUseCase @Inject constructor(
    private val repository: HistoryRepository,
) : StreamUseCase<List<RunRecordEntity>, NoParams> {
    override operator fun invoke(params: NoParams): Flow<List<RunRecordEntity>> = repository.watch()
}
