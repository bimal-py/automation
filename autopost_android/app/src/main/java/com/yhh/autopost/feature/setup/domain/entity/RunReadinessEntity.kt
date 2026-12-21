package com.yhh.autopost.feature.setup.domain.entity

import com.yhh.autopost.feature.post.domain.entity.PlatformId

/** The pre-flight check done when you press Start. */
data class RunReadinessEntity(
    /** Must be fixed first; the run does not start. */
    val blockers: List<String>,
    /** The run starts, but you should know (e.g. one chosen app is not installed). */
    val warnings: List<String>,
    /** The required checks that failed (accessibility, background use), each fixable in Android's settings. */
    val setupProblems: List<SetupCheckEntity> = emptyList(),
    /** Chosen apps that are not on the phone (they are skipped). */
    val missingApps: List<PlatformId> = emptyList(),
) {
    val canRun: Boolean get() = blockers.isEmpty()
}
