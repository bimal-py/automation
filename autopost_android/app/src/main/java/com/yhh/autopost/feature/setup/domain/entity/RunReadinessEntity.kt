package com.yhh.autopost.feature.setup.domain.entity

/** The pre-flight check done when you press Start. */
data class RunReadinessEntity(
    /** Must be fixed first; the run does not start. */
    val blockers: List<String>,
    /** The run starts, but you should know (e.g. one chosen app is not installed). */
    val warnings: List<String>,
) {
    val canRun: Boolean get() = blockers.isEmpty()
}
