package com.yhh.autopost.feature.post.data.repository.local

import android.graphics.Rect
import com.yhh.autopost.core.accessibility.data.driver.Selector
import com.yhh.autopost.core.accessibility.data.driver.UiNode

/** A question an app shows (a dialog): its title and its 1-4 buttons. */
class AppQuestion(val title: String, val buttons: List<UiNode>) {
    val labels: List<String> get() = buttons.map { it.label }

    /** The button that platforms.json "confirm" says to tap, or null. */
    fun answerFrom(confirm: List<Selector>): UiNode? = buttons.firstOrNull { b -> confirm.any { it.matches(b) } }

    override fun toString() = "“$title” [${labels.joinToString(" / ")}]"
}

/** How apps name their dialogs (TikTok: desc "Dialogue"). */
private val DIALOG = Regex("dialog|dialogue|alert|popup|modal", RegexOption.IGNORE_CASE)

/**
 * Is [pkg] showing a question right now? Yes when 1-4 named buttons sit in a
 * small area under some text, or the app marks it as a dialog. A normal app
 * screen has many more buttons.
 */
fun findQuestion(nodes: List<UiNode>, pkg: String): AppQuestion? {
    val mine = nodes.filter { it.isVisible && it.packageName == pkg }
    val buttons = mine.filter { it.isClickable && !it.isEditable && (it.text.isNotBlank() || it.desc.isNotBlank()) }
    if (buttons.size !in 1..4) return null
    val screenHeight = mine.maxOf { it.bounds.bottom }.coerceAtLeast(1)
    val box = Rect(buttons.first().bounds).apply { buttons.forEach { union(it.bounds) } }
    val marked = mine.any { n -> listOf(n.desc, n.viewId, n.className).any { DIALOG.containsMatchIn(it) } }
    val texts = mine.filter {
        !it.isClickable && it.text.isNotBlank() &&
            it.bounds.bottom <= box.top + 8 && it.bounds.top >= box.top - screenHeight * 0.4
    }
    if (!marked && (texts.isEmpty() || box.height() > screenHeight / 3)) return null
    val title = texts.minByOrNull { it.bounds.top }?.text ?: buttons.joinToString(" / ") { it.label }
    return AppQuestion(title.replace(Regex("\\s+"), " ").take(200), buttons)
}
