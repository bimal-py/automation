package com.yhh.autopost.feature.setup.domain.usecase

import com.yhh.autopost.core.usecase.NoParams
import com.yhh.autopost.core.usecase.UseCase
import com.yhh.autopost.feature.setup.domain.entity.SetupCheckEntity
import com.yhh.autopost.feature.setup.domain.repository.SetupRepository
import javax.inject.Inject

class GetSetupChecksUseCase @Inject constructor(
    private val repository: SetupRepository,
) : UseCase<List<SetupCheckEntity>, NoParams> {
    override suspend operator fun invoke(params: NoParams) = repository.checks()
}
