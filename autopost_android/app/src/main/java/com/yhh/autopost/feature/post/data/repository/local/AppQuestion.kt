package com.yhh.autopost.feature.post.data.repository.local

import android.graphics.Rect
import com.yhh.autopost.core.accessibility.data.driver.Selector
import com.yhh.autopost.core.accessibility.data.driver.UiNode

/**
 * A question an app shows (a dialog): its title and its 1-4 buttons.
 * [overScreen]: it sits on a dimmed backdrop over another screen (a pop-up
 * sheet), so the screen behind it is still in the tree but can't be used.
 */
class AppQuestion(val title: String, val buttons: List<UiNode>, val overScreen: Boolean = false) {
    val labels: List<String> get() = buttons.map { it.label }

    /** The button that platforms.json "confirm" says to tap, or null. */
    fun answerFrom(confirm: List<Selector>): UiNode? = buttons.firstOrNull { b -> confirm.any { it.matches(b) } }

    override fun toString() = "“$title” [${labels.joinToString(" / ")}]"
}

/** How apps name their dialogs (TikTok: desc "Dialogue"). */
private val DIALOG = Regex("dialog|dialogue|alert|popup|modal", RegexOption.IGNORE_CASE)

/** The dimmed backdrop behind a pop-up (Instagram: id background_dimmer, desc "Dismiss"). */
private val SCRIM_ID = Regex("dimmer|scrim|touch_outside", RegexOption.IGNORE_CASE)
private val SCRIM_LABEL = Regex("dismiss|close", RegexOption.IGNORE_CASE)

/**
 * Is [pkg] showing a question right now? Yes when 1-4 named buttons sit in a
 * small area under some text, or the app marks it as a dialog. A normal app
 * screen has many more buttons.
 */
fun findQuestion(nodes: List<UiNode>, pkg: String): AppQuestion? {
    val all = nodes.filter { it.isVisible && it.packageName == pkg }
    val popup = popupOf(all)
    val mine = popup ?: all
    val buttons = mine.filter { it.isClickable && !it.isEditable && (it.text.isNotBlank() || it.desc.isNotBlank()) }
    if (buttons.size !in 1..4) return null
    val screenHeight = mine.maxOf { it.bounds.bottom }.coerceAtLeast(1)
    val box = Rect(buttons.first().bounds).apply { buttons.forEach { union(it.bounds) } }
    val marked = mine.any { n -> listOf(n.desc, n.viewId, n.className).any { DIALOG.containsMatchIn(it) } }
    val texts = mine.filter {
        !it.isClickable && it.text.isNotBlank() &&
            it.bounds.bottom <= box.top + 8 && it.bounds.top >= box.top - screenHeight * 0.4
    }
    if (popup == null && !marked && (texts.isEmpty() || box.height() > screenHeight / 3)) return null
    val title = texts.minByOrNull { it.bounds.top }?.text ?: buttons.joinToString(" / ") { it.label }
    return AppQuestion(title.replace(Regex("\\s+"), " ").take(200), buttons, overScreen = popup != null)
}

/**
 * A pop-up over a dimmed backdrop: the nodes inside the box that comes right
 * after the backdrop (the screen behind it is left out), or null if there is
 * no backdrop. The backdrop is a tappable, nearly full-screen view named
 * like a dimmer or "Dismiss".
 */
private fun popupOf(mine: List<UiNode>): List<UiNode>? {
    if (mine.isEmpty()) return null
    val screen = Rect(mine.first().bounds).apply { mine.forEach { union(it.bounds) } }
    val screenArea = screen.width().toLong() * screen.height()
    val scrim = mine.indexOfLast { n ->
        n.isClickable && n.text.isBlank() &&
            n.bounds.width().toLong() * n.bounds.height() >= screenArea * 8 / 10 &&
            (SCRIM_ID.containsMatchIn(n.viewId) || SCRIM_LABEL.matches(n.desc))
    }
    if (scrim < 0) return null
    val after = mine.drop(scrim + 1)
    val box = after.firstOrNull()?.bounds ?: return null
    val scrimBox = mine[scrim].bounds
    val inside = if (box.height() >= scrimBox.height() * 9 / 10) after else after.filter { box.contains(it.bounds) }
    return inside.ifEmpty { null }
}
