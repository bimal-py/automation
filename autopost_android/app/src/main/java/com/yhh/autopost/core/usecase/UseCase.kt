package com.yhh.autopost.core.usecase

import kotlinx.coroutines.flow.Flow

/**
 * One class per action, like hamropoints' `UseCase<ReturnType, Params>`.
 *
 * Android style: the action is `operator fun invoke`, so a use case is called
 * like a function: `getSetupChecks(NoParams)` instead of `.execute(...)`.
 * Parameters go in a `<UseCase>Params` class, or [NoParams].
 */
interface UseCase<out ReturnType, in Params> {
    suspend operator fun invoke(params: Params): ReturnType
}

/** A use case that returns a stream (hamropoints' `StreamUseCase`). */
interface StreamUseCase<out ReturnType, in Params> {
    operator fun invoke(params: Params): Flow<ReturnType>
}

data object NoParams
