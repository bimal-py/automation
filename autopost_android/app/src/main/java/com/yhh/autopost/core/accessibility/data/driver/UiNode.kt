package com.yhh.autopost.core.accessibility.data.driver

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo

/**
 * One element on another app's screen (a button, a text box, a label).
 * A thin wrapper over Android's [AccessibilityNodeInfo], which is what
 * uiautomator2 reads too, just from inside the phone.
 */
class UiNode(val info: AccessibilityNodeInfo) {
    /** The visible text. For an empty text box Android reports its hint here. */
    val text: String get() = info.text?.toString()?.trim().orEmpty()

    /** What the user really typed: empty while the box only shows its hint. */
    val typedText: String get() = if (info.isShowingHintText) "" else info.text?.toString().orEmpty()

    val hint: String get() = info.hintText?.toString()?.trim().orEmpty()
    val desc: String get() = info.contentDescription?.toString()?.trim().orEmpty()
    val className: String get() = info.className?.toString().orEmpty()
    val viewId: String get() = info.viewIdResourceName.orEmpty()
    val packageName: String get() = info.packageName?.toString().orEmpty()
    val isClickable: Boolean get() = info.isClickable
    val isEnabled: Boolean get() = info.isEnabled
    val isFocused: Boolean get() = info.isFocused
    val isEditable: Boolean get() = info.isEditable
    val isVisible: Boolean get() = info.isVisibleToUser
    val isScrollable: Boolean get() = info.isScrollable

    /**
     * On / off for a switch, checkbox or radio button; null when this element
     * has no such state. Some apps only say it in words ("On", "Not checked").
     */
    @Suppress("DEPRECATION") // isChecked: the replacement (getChecked) is Android 16+ only
    val checkedState: Boolean?
        get() {
            if (info.isCheckable) return info.isChecked
            return when (info.stateDescription?.toString()?.trim()?.lowercase()) {
                "on", "checked", "selected", "enabled" -> true
                "off", "not checked", "unchecked", "not selected", "disabled" -> false
                else -> null
            }
        }

    val bounds: Rect get() = Rect().also { info.getBoundsInScreen(it) }

    /** A short human name: "Post", "Next", or the class name for icons without one. */
    val label: String
        get() = text.ifBlank { desc }.ifBlank { hint }.ifBlank { className.substringAfterLast('.') }
            .replace(Regex("\\s+"), " ")

    /** Reads the element again from the app. False if it is gone from the screen. */
    fun refresh(): Boolean = runCatching { info.refresh() }.getOrDefault(false)

    override fun toString(): String = "$label (${className.substringAfterLast('.')})"
}
