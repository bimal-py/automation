package com.yhh.autopost.debug

import android.util.Log
import com.yhh.autopost.core.accessibility.data.service.AccessibilityBridge
import com.yhh.autopost.core.vision.ScreenTextReader

/**
 * DEBUG BUILDS ONLY. Remote control for exploring other apps' screens from the
 * Mac without uiautomator: acts on the app in front, then logs its elements
 * (adb logcat -s AutoPostTest). Never use it on Post / Share in a test.
 * Started by TestRunActivity (--es remote) or, without touching the screen
 * (YouTube closes its Create screens when another screen opens), by RemoteReceiver.
 */
class DebugRemote(
    private val bridge: AccessibilityBridge,
    private val reader: ScreenTextReader,
) {
    fun run(command: String, startDelayMs: Long) {
        val driver = bridge.driverOrNull() ?: return Log.i(TAG, "remote: accessibility is off").let { }
        Thread {
            Thread.sleep(startDelayMs) // the invisible test screen (if used) closes first
            val nodes = driver.nodes()
            val done = when {
                command == "list" -> "listed"
                command.startsWith("tapocr:") -> kotlinx.coroutines.runBlocking {
                    val re = Regex(command.removePrefix("tapocr:"), RegexOption.IGNORE_CASE)
                    val shot = driver.capture() ?: return@runBlocking "tapocr: no screenshot"
                    val word = reader.read(shot).firstOrNull { re.containsMatchIn(it.text) }
                        ?: return@runBlocking "tapocr: nothing matches"
                    val tapped = driver.tap(word.bounds.exactCenterX(), word.bounds.exactCenterY())
                    val seen = (1..6).map { kotlinx.coroutines.delay(500); driver.describeFocus() }.distinct()
                    Log.i(TAG, "remote: focus over 3 s: $seen")
                    val box = driver.focusedTextBox()
                    "tapocr '${word.text}' ${word.bounds} tapped=$tapped focus=" +
                        (box?.let { "'${it.typedText}' ${it.viewId} ${it.bounds} editable=${it.isEditable}" } ?: "NONE")
                }
                command.startsWith("fill:") -> kotlinx.coroutines.runBlocking {
                    // fill:<regex of the words to tap>|<text to type with the keyboard>
                    val (what, text) = command.removePrefix("fill:").split("|", limit = 2)
                    val re = Regex(what, RegexOption.IGNORE_CASE)
                    val shot = driver.capture() ?: return@runBlocking "fill: no screenshot"
                    val word = reader.read(shot).firstOrNull { re.containsMatchIn(it.text) }
                        ?: return@runBlocking "fill: nothing matches"
                    driver.tap(word.bounds.exactCenterX(), word.bounds.exactCenterY())
                    kotlinx.coroutines.delay(1000)
                    val typed = driver.typeWithKeyboard(text)
                    val after = driver.capture()?.let { reader.read(it) }.orEmpty()
                        .filter { it.text.contains(text.take(8), ignoreCase = true) }
                    "fill '${word.text}' typed=$typed onScreen=${after.map { "'${it.text}' ${it.bounds}" }}"
                }
                command.startsWith("type:") -> kotlinx.coroutines.runBlocking {
                    val box = driver.focusedTextBox() ?: return@runBlocking "type: no focused box"
                    val ok = box.info.performAction(
                        android.view.accessibility.AccessibilityNodeInfo.ACTION_SET_TEXT,
                        android.os.Bundle().apply {
                            putCharSequence(
                                android.view.accessibility.AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,
                                command.removePrefix("type:"),
                            )
                        },
                    )
                    kotlinx.coroutines.delay(800)
                    "type=$ok now='${driver.focusedTextBox()?.typedText}'"
                }
                command == "windows" -> driver.describeWindows().joinToString("\n  ", "windows:\n  ")
                command == "ocr" -> kotlinx.coroutines.runBlocking {
                    val shot = driver.capture() ?: return@runBlocking "ocr: no screenshot"
                    reader.read(shot).joinToString("\n  ", "ocr:\n  ") { "'${it.text}' ${it.bounds}" }
                }
                command == "back" -> "back=${driver.back()}"
                command == "scroll" -> "scroll=${driver.scrollForward(nodes)}"
                command == "scrollback" -> nodes.filter { it.isVisible && it.isScrollable }
                    .maxByOrNull { it.bounds.width().toLong() * it.bounds.height() }
                    ?.info?.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)
                    .let { "scrollback=$it" }
                command.startsWith("tap:") -> {
                    val re = Regex(command.removePrefix("tap:"), RegexOption.IGNORE_CASE)
                    val node = nodes.firstOrNull { it.isVisible && (re.matches(it.text) || re.matches(it.desc)) }
                    if (node == null) "tap: nothing matches" else {
                        // Tap the element, or the nearest tappable parent.
                        var n: android.view.accessibility.AccessibilityNodeInfo? = node.info
                        while (n != null && !n.isClickable) n = n.parent
                        "tap '${node.label}'=${(n ?: node.info).performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK)}"
                    }
                }
                else -> "unknown command"
            }
            Thread.sleep(1500)
            done.lines().forEach { Log.i(TAG, "remote: $it") }
            Log.i(TAG, "remote: app=${driver.currentPackage()} screen=${driver.screenName()}")
            driver.nodes().filter { it.isVisible && (it.text.isNotBlank() || it.desc.isNotBlank() || it.isClickable) }.forEach { n ->
                val b = n.bounds
                val flags = (if (n.isClickable) "C" else "-") + (if (n.isScrollable) "S" else "-") +
                    (n.checkedState?.let { if (it) "on" else "off" } ?: "")
                Log.i(TAG, "remote: [$flags] '${n.text}' desc='${n.desc}' ${n.className.substringAfterLast('.')} " +
                    "${n.viewId.substringAfter(":id/", "")} [${b.left},${b.top}][${b.right},${b.bottom}]")
            }
        }.start()
    }

    private companion object {
        const val TAG = "AutoPostTest"
    }
}
