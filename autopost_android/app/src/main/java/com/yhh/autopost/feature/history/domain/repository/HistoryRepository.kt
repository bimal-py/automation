package com.yhh.autopost.feature.history.domain.repository

import com.yhh.autopost.feature.history.domain.entity.RunRecordEntity
import kotlinx.coroutines.flow.Flow

/** Past runs (the last 30), newest first. */
interface HistoryRepository {
    fun watch(): Flow<List<RunRecordEntity>>
    suspend fun get(id: String): RunRecordEntity?

    /** Deletes the run and its folder (log, screenshots). */
    suspend fun delete(id: String)

    /** Deletes every finished run. */
    suspend fun clear()
}
