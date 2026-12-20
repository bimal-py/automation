package com.yhh.autopost.core.accessibility.domain.entity

data class AccessibilityStatusEntity(
    /** The switch is on in Settings > Accessibility. */
    val enabledInSettings: Boolean,
    /** Android actually started our service (can take a second after switching on). */
    val connected: Boolean,
) {
    val isReady: Boolean get() = connected
}
