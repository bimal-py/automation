package com.yhh.autopost.core.accessibility.data.driver

/**
 * How to recognise an element, like a uiautomator2 selector
 * (`textMatches=`, `descriptionMatches=`, `classNameMatches=`, `resourceId=`).
 * Every field that is set must match. Regexes must match the WHOLE value.
 */
data class Selector(
    /** Matched against the text, and against the hint of an empty text box. */
    val text: Regex? = null,
    val desc: Regex? = null,
    val className: Regex? = null,
    val viewId: String? = null,
) {
    fun matches(node: UiNode): Boolean {
        if (className != null && !className.matches(node.className)) return false
        if (viewId != null && node.viewId != viewId) return false
        if (text != null && !(text.matches(node.text) || (node.hint.isNotEmpty() && text.matches(node.hint)))) {
            return false
        }
        if (desc != null && !desc.matches(node.desc)) return false
        return true
    }

    /** The words this selector looks for, for messages ("'Post'/'Share now'"). */
    fun describe(): String = (text ?: desc)?.pattern
        ?.replace("( now)?", " (now)")
        ?.removePrefix("^")?.removeSuffix("$")?.removePrefix("(")?.removeSuffix(")")
        ?.split("|")?.joinToString("/") { "'$it'" }
        ?: viewId ?: className?.pattern ?: "?"

    companion object {
        /** Case-insensitive, and `.` also matches line breaks (captions have them). */
        fun rx(pattern: String) = Regex(pattern, setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))

        /** A button that may be a text label OR an icon with a description. */
        fun btn(pattern: String): List<Selector> =
            listOf(Selector(text = rx(pattern)), Selector(desc = rx(pattern)))
    }
}
