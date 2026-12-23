package com.yhh.autopost.feature.post.data.repository.local

import com.yhh.autopost.core.accessibility.data.driver.Selector
import com.yhh.autopost.core.accessibility.data.driver.UiDriver
import com.yhh.autopost.core.accessibility.data.driver.UiDriver.Companion.pause
import com.yhh.autopost.core.accessibility.data.driver.UiNode
import com.yhh.autopost.feature.post.domain.entity.OptionType
import com.yhh.autopost.feature.post.domain.entity.PlatformOptionEntity
import com.yhh.autopost.feature.post.domain.entity.StepLevel
import com.yhh.autopost.feature.post.util.OptionSpec
import com.yhh.autopost.feature.post.util.PlatformSpec
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * Sets the settings chosen in an app's "Customize" popup, on that app's post
 * screen, right before Post. For each one:
 *
 *   1. find it on the screen; if it is not there, tap its "open" button
 *      (e.g. "More options") and look again, scrolling the sheet if needed
 *   2. switch: read on/off and tap only if it differs, then check it changed
 *      choice: tap the wanted choice
 *   3. leave the sheet ("Done", or Back) so the Post button is reachable again;
 *      switches behind the same button share one visit to the sheet
 *
 * A setting that can't be set stops that app (the caller fails it with a
 * screenshot), so e.g. "Only you" is never silently posted to everyone.
 */
class PlatformOptionApplier(
    private val driver: UiDriver,
    private val report: RunReporter,
) {
    /** Null when every chosen setting is in place, else why not. */
    suspend fun apply(spec: PlatformSpec, values: Map<String, String>): String? {
        // Text settings (a Pinterest board name) are used by the run itself, not set on a screen.
        // Settings read from a screenshot (readWord) are set by the run on that hidden screen.
        val chosen = spec.options.filter { it.type != OptionType.TEXT && it.readWord == null }.mapNotNull { option -> values[option.id]?.let { option to it } }
        if (chosen.isEmpty()) return null
        report.log(
            StepLevel.STEP,
            "app settings: " + chosen.joinToString { (o, v) -> "${o.label} → ${valueLabel(o, v)}" },
        )
        // Switches behind the same button ("More options") are set in one go:
        // the sheet stays open between them and is closed once at the end.
        var openSheet: OptionSpec? = null
        for ((option, value) in chosen) {
            currentCoroutineContext().ensureActive()
            report.status("${spec.id.label} · ${option.label}", "Setting it to ${valueLabel(option, value)}")
            val sameSheet = openSheet != null && option.type == OptionType.SWITCH && sameButton(openSheet.open, option.open)
            if (openSheet != null && !sameSheet) {
                closeSheet(openSheet)
                openSheet = null
            }
            var opened = false
            val problem = when (option.type) {
                OptionType.SWITCH -> setSwitch(option, value == PlatformOptionEntity.ON, if (sameSheet) openSheet else null) { opened = true }
                OptionType.CHOICE -> pickChoice(option, value) { opened = true }
                OptionType.TEXT -> null
            }
            when {
                option.type == OptionType.CHOICE && opened -> closeSheet(option)
                opened || sameSheet -> openSheet = option
            }
            if (problem != null) {
                openSheet?.let { closeSheet(it) }
                return "could not set '${option.label}': $problem"
            }
        }
        openSheet?.let { closeSheet(it) }
        return null
    }

    /** [openSheet]: the earlier switch whose sheet is still open (the same sheet this one is in), or null. */
    private suspend fun setSwitch(option: OptionSpec, want: Boolean, openSheet: OptionSpec?, onOpened: () -> Unit): String? {
        // In the open sheet first (scrolling down); if it isn't there, close that sheet and start over.
        val inSheet = openSheet?.let { driver.findScrolling(option.target) }
        if (openSheet != null && inSheet == null) closeSheet(openSheet)
        val label = inSheet ?: reach(option, option.target, onOpened)
            ?: return "${names(option.target)} is not on the screen${openHint(option)}"
        val switch = driver.switchFor(label)
            ?: return "found '${label.label}' but no on/off switch next to it"
        val now = switch.checkedState ?: return "can't tell whether '${label.label}' is on or off"
        if (now == want) {
            report.log(StepLevel.OK, "'${option.label}' is already ${onOff(want)}")
            return null
        }
        report.log(StepLevel.STEP, "switching '${option.label}' ${onOff(want)}")
        driver.click(switch)
        pause(700, 1100)
        driver.waitForIdle()
        val after = switch.takeIf { it.refresh() }?.checkedState
            ?: driver.find(option.target)?.let(driver::switchFor)?.checkedState
        if (after != want) return "tapped it, but it still shows ${after?.let(::onOff) ?: "an unknown state"}"
        report.log(StepLevel.OK, "'${option.label}' is now ${onOff(want)}")
        return null
    }

    private suspend fun pickChoice(option: OptionSpec, value: String, onOpened: () -> Unit): String? {
        val choice = option.choices.firstOrNull { it.value == value }
            ?: return "'$value' is not one of its choices in platforms.json"
        // The choices are usually in a sheet: open it first unless the wanted one is already showing.
        val node = reach(option, choice.select, onOpened, openFirst = true)
            ?: return "${names(choice.select)} is not on the screen${openHint(option)}"
        if (node.checkedState == true) {
            report.log(StepLevel.OK, "'${option.label}' is already '${choice.label}'")
            return null
        }
        report.log(StepLevel.STEP, "choosing '${choice.label}' for '${option.label}'")
        driver.click(node)
        pause()
        driver.waitForIdle()
        report.log(StepLevel.OK, "'${option.label}' set to '${choice.label}'")
        return null
    }

    /**
     * Finds [targets]: on the screen as it is, or after tapping the option's
     * "open" button. [openFirst] taps "open" before looking (for choices,
     * whose sheet must be open even when the current value shows on screen).
     */
    private suspend fun reach(
        option: OptionSpec,
        targets: List<Selector>,
        onOpened: () -> Unit,
        openFirst: Boolean = false,
    ): UiNode? {
        if (!openFirst || option.open.isEmpty()) {
            driver.find(targets)?.let { return it }
        }
        if (option.open.isEmpty()) return driver.findScrolling(targets)

        val opener = driver.findScrolling(option.open) ?: run {
            report.log(StepLevel.INFO, "${names(option.open)} not found on the screen")
            return driver.findScrolling(targets)
        }
        report.log(StepLevel.STEP, "tap '${opener.label}' (to reach '${option.label}')")
        driver.click(opener)
        onOpened()
        pause()
        driver.waitForIdle()
        return driver.findScrolling(targets)
    }

    /**
     * Leaves the sheet the option opened: its "close" button if there is one,
     * else Back. At most two tries, so we never back out of the post screen.
     */
    private suspend fun closeSheet(option: OptionSpec) {
        repeat(2) {
            if (!sheetLooksOpen(option)) return
            val close = option.close.takeIf { it.isNotEmpty() }?.let { driver.find(it) }
            if (close != null) {
                report.log(StepLevel.INFO, "tap '${close.label}' (leave the settings sheet)")
                driver.click(close)
            } else {
                report.log(StepLevel.INFO, "press Back (leave the settings sheet)")
                driver.back()
            }
            pause()
            driver.waitForIdle()
        }
    }

    /**
     * A switch's sheet is open while its label is still showing. A choice
     * sheet is open while two or more of its choices show (the post screen
     * itself only shows the current one).
     */
    private fun sheetLooksOpen(option: OptionSpec): Boolean {
        val screen = driver.nodes()
        return when (option.type) {
            OptionType.SWITCH -> driver.find(option.target, screen) != null
            OptionType.CHOICE -> option.choices.count { driver.find(it.select, screen) != null } >= 2
            OptionType.TEXT -> true
        }
    }

    /** Regex has no equals(), so two selectors are compared by their patterns. */
    private fun sameButton(a: List<Selector>, b: List<Selector>): Boolean {
        fun key(list: List<Selector>) = list.map { listOf(it.text?.pattern, it.desc?.pattern, it.className?.pattern, it.viewId) }
        return a.isNotEmpty() && key(a) == key(b)
    }

    private fun valueLabel(option: OptionSpec, value: String): String = when (option.type) {
        OptionType.SWITCH -> onOff(value == PlatformOptionEntity.ON)
        OptionType.CHOICE -> option.choices.firstOrNull { it.value == value }?.label ?: value
        OptionType.TEXT -> value
    }

    private fun onOff(on: Boolean) = if (on) "on" else "off"

    private fun openHint(option: OptionSpec) =
        if (option.open.isEmpty()) "" else " (also looked behind ${names(option.open)})"

    private fun names(selectors: List<Selector>) = selectors.firstOrNull()?.describe() ?: "it"
}
