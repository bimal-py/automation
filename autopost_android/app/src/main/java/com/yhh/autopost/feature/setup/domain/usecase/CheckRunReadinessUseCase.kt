package com.yhh.autopost.feature.setup.domain.usecase

import com.yhh.autopost.core.usecase.UseCase
import com.yhh.autopost.feature.post.domain.entity.PlatformId
import com.yhh.autopost.feature.setup.domain.entity.RunReadinessEntity
import com.yhh.autopost.feature.setup.domain.entity.SetupCheckId
import com.yhh.autopost.feature.setup.domain.repository.SetupRepository
import javax.inject.Inject

/**
 * Runs every setup check right before a run, so a missing permission is caught
 * here instead of halfway through posting.
 */
class CheckRunReadinessUseCase @Inject constructor(
    private val repository: SetupRepository,
) : UseCase<RunReadinessEntity, CheckRunReadinessUseCaseParams> {

    override suspend operator fun invoke(params: CheckRunReadinessUseCaseParams): RunReadinessEntity {
        val checks = repository.checks()
        val setupProblems = checks.filter { it.required && !it.ok }
        val blockers = setupProblems.map { it.title }.toMutableList()

        val missing = params.platforms.filter { platform ->
            checks.firstOrNull { it.id == platform.checkId() }?.ok == false
        }
        val warnings = mutableListOf<String>()
        when {
            params.platforms.isNotEmpty() && missing.size == params.platforms.size ->
                blockers += "None of the chosen apps is installed (${missing.joinToString { it.label }})"
            missing.isNotEmpty() ->
                warnings += "${missing.joinToString { it.label }} not installed, will be skipped"
        }
        return RunReadinessEntity(blockers, warnings, setupProblems = setupProblems, missingApps = missing)
    }

    private fun PlatformId.checkId() = when (this) {
        PlatformId.TIKTOK -> SetupCheckId.APP_TIKTOK
        PlatformId.INSTAGRAM -> SetupCheckId.APP_INSTAGRAM
        PlatformId.FACEBOOK -> SetupCheckId.APP_FACEBOOK
        PlatformId.YOUTUBE -> SetupCheckId.APP_YOUTUBE
        PlatformId.PINTEREST -> SetupCheckId.APP_PINTEREST
        PlatformId.LINKEDIN -> SetupCheckId.APP_LINKEDIN
        PlatformId.REDDIT -> SetupCheckId.APP_REDDIT
    }
}

data class CheckRunReadinessUseCaseParams(val platforms: Collection<PlatformId>)
