package com.yhh.autopost.core.accessibility.data.driver

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Path
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.view.Display
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import com.yhh.autopost.core.accessibility.data.service.AutoPostAccessibilityService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.random.Random

/**
 * Our own small "uiautomator2", running inside the phone through the
 * accessibility service. Everything the Mac tool did over USB:
 *
 *   uiautomator2 (Mac)            →  UiDriver (phone)
 *   d(textMatches=...)            →  find(Selector.btn(...))
 *   obj.click()                   →  click(node)
 *   set_text / clipboard + paste  →  typeInto(node, text)
 *   d.press("home" / "back")      →  home() / back()
 *   d.screenshot()                →  screenshot(file)
 *   d.dump_hierarchy()            →  dump()
 *   adb shell am start SEND ...   →  share(...)
 */
class UiDriver internal constructor(private val service: AutoPostAccessibilityService) {

    private val ownPackage = service.packageName

    // ---------------------------------------------------------------- reading

    /** Root element of each window a person could interact with, top window first. */
    private fun windowRoots(): List<AccessibilityNodeInfo> {
        val windows = runCatching { service.windows }.getOrNull().orEmpty()
        if (windows.isEmpty()) return listOfNotNull(service.rootInActiveWindow)
        return windows
            .sortedByDescending { it.layer }
            .filter {
                it.type == AccessibilityWindowInfo.TYPE_APPLICATION ||
                    it.type == AccessibilityWindowInfo.TYPE_SYSTEM
            }
            .mapNotNull { it.root }
            .filter {
                val pkg = it.packageName?.toString().orEmpty()
                pkg != ownPackage && !pkg.startsWith("com.android.systemui")
            }
    }

    /** Every element on screen, in reading order (top window first). */
    fun nodes(limit: Int = 4000): List<UiNode> {
        val out = ArrayList<UiNode>()
        for (root in windowRoots()) {
            val stack = ArrayDeque<AccessibilityNodeInfo>()
            stack.addLast(root)
            while (stack.isNotEmpty() && out.size < limit) {
                val n = stack.removeLast()
                out += UiNode(n)
                for (i in n.childCount - 1 downTo 0) n.getChild(i)?.let { stack.addLast(it) }
            }
        }
        return out
    }

    /** First visible element matching the selectors; earlier selectors win. */
    fun find(selectors: List<Selector>, onScreen: List<UiNode> = nodes()): UiNode? {
        val visible = onScreen.filter { it.isVisible }
        for (selector in selectors) visible.firstOrNull(selector::matches)?.let { return it }
        return null
    }

    /** Package of the app in front (like `d.app_current()["package"]`). */
    fun currentPackage(): String {
        val top = runCatching { service.windows }.getOrNull().orEmpty()
            .filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
            .maxByOrNull { it.layer }
        return (top?.root?.packageName ?: service.rootInActiveWindow?.packageName)?.toString().orEmpty()
    }

    /** "ReelShareActivity", or the package if the screen has no activity name. */
    fun screenName(): String = service.lastScreenClass.substringAfterLast('.').ifBlank { currentPackage() }

    fun keyboardShown(): Boolean = runCatching { service.windows }.getOrNull().orEmpty()
        .any { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD }

    /** Labels of the tappable things on screen, e.g. [Next, Audio, Text]. */
    fun screenButtons(limit: Int = 8, onScreen: List<UiNode> = nodes()): List<String> = onScreen
        .asSequence()
        .filter { it.isVisible && (it.isClickable || "Button" in it.className) }
        .map { it.text.ifBlank { it.desc }.replace(Regex("\\s+"), " ") }
        .filter { it.isNotBlank() && it.length <= 30 }
        .distinct()
        .take(limit)
        .toList()

    /** A visible line like "Checking for copyright issues...", or "" if none. */
    fun statusText(onScreen: List<UiNode> = nodes()): String = onScreen
        .asSequence()
        .filter { it.isVisible }
        .map { it.text.replace(Regex("\\s+"), " ") }
        .firstOrNull { it.length in 4..120 && STATUS_WORDS.containsMatchIn(it) }
        ?.take(90)
        .orEmpty()

    /** One line per element with text / description / clickable, for the failure log. */
    fun dump(): String = buildString {
        for (n in nodes()) {
            if (n.text.isEmpty() && n.desc.isEmpty() && !n.isClickable && !n.isEditable) continue
            val flags = (if (n.isClickable) "C" else "-") + (if (n.isEnabled) "E" else "-") +
                (if (n.isEditable) "T" else "-") + (if (n.isVisible) "V" else "-")
            val b = n.bounds
            append("[$flags] ${n.className.substringAfterLast('.').padEnd(16)} ")
            append("text='${n.text.replace("\n", "⏎")}' desc='${n.desc}' hint='${n.hint}' ")
            append("id=${n.viewId} pkg=${n.packageName} [${b.left},${b.top}][${b.right},${b.bottom}]\n")
        }
    }

    // ---------------------------------------------------------------- acting

    /** Taps the element: ACTION_CLICK on it or its nearest clickable parent, else a finger tap. */
    fun click(node: UiNode): Boolean {
        var current: AccessibilityNodeInfo? = node.info
        var depth = 0
        while (current != null && depth < 6) {
            if (current.isClickable && current.isEnabled) {
                if (current.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
                break
            }
            current = current.parent
            depth++
        }
        val b = node.bounds
        return tap(b.exactCenterX(), b.exactCenterY())
    }

    /** A real finger-like tap at screen coordinates. */
    fun tap(x: Float, y: Float): Boolean {
        val path = Path().apply { moveTo(x, y) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 60))
            .build()
        return service.dispatchGesture(gesture, null, null)
    }

    fun back() = service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
    fun home() = service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)

    /** Closes the keyboard (and hashtag suggestions) without leaving the screen. */
    suspend fun hideKeyboard() {
        if (keyboardShown()) {
            back()
            pause(500, 1000)
        }
    }

    /**
     * Types [text] into a text box and checks it landed. Same two methods as the
     * Mac tool: 1) set the text directly, 2) clipboard + paste.
     */
    suspend fun typeInto(node: UiNode, text: String): Boolean {
        click(node)
        pause(500, 1000)
        val want = squash(text).take(15)

        // The box we found by its hint ("Add description...") may be replaced
        // once tapped. The box that has the keyboard focus now is the real one.
        var box = focusedTextBox() ?: node.takeIf { it.refresh() } ?: return false
        fun landed(): Boolean {
            val again = box.takeIf { it.refresh() } ?: focusedTextBox() ?: return false
            box = again
            return want in squash(again.typedText)
        }

        // Method 1: ACTION_SET_TEXT (works in TikTok, Instagram, Facebook).
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        box.info.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        pause()
        if (landed()) return true

        // Method 2: put it on the clipboard and press Paste.
        withContext(Dispatchers.Main) {
            service.getSystemService(ClipboardManager::class.java)
                .setPrimaryClip(ClipData.newPlainText("AutoPost caption", text))
        }
        box.info.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        val old = box.typedText.length
        if (old > 0) {
            box.info.performAction(
                AccessibilityNodeInfo.ACTION_SET_SELECTION,
                Bundle().apply {
                    putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, 0)
                    putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, old)
                },
            )
        }
        box.info.performAction(AccessibilityNodeInfo.ACTION_PASTE)
        pause()
        return landed()
    }

    private fun focusedTextBox(): UiNode? =
        service.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.let(::UiNode)?.takeIf { it.isEditable }

    /**
     * Opens [packageName] with the video attached, like Android's share sheet
     * would. [component] ("pkg/full.ActivityName") picks an exact screen, such
     * as Instagram Reels, so the app does not ask "Feed or Reels?".
     */
    suspend fun share(uri: String, mime: String, packageName: String, component: String?) =
        withContext(Dispatchers.Main) {
            val video = Uri.parse(uri)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mime
                putExtra(Intent.EXTRA_STREAM, video)
                clipData = ClipData.newRawUri("video", video)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                val target = component?.let(ComponentName::unflattenFromString)
                if (target != null) setComponent(target) else setPackage(packageName)
            }
            service.startActivity(intent)
        }

    /** Saves a PNG of the whole screen (Android 11+). False if Android refused. */
    suspend fun screenshot(file: File): Boolean {
        service.overlay.setHiddenForCapture(true)
        delay(200)
        try {
            repeat(2) { attempt ->
                val bitmap = captureOnce()
                if (bitmap != null) {
                    withContext(Dispatchers.IO) {
                        file.parentFile?.mkdirs()
                        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    }
                    return true
                }
                // Android allows about 3 screenshots a second; wait and retry once.
                if (attempt == 0) delay(1000)
            }
            return false
        } finally {
            service.overlay.setHiddenForCapture(false)
        }
    }

    private suspend fun captureOnce(): Bitmap? = withContext(Dispatchers.Main) {
        suspendCancellableCoroutine<Bitmap?> { cont ->
            service.takeScreenshot(
                Display.DEFAULT_DISPLAY,
                service.mainExecutor,
                object : AccessibilityService.TakeScreenshotCallback {
                    override fun onSuccess(result: AccessibilityService.ScreenshotResult) {
                        val buffer = result.hardwareBuffer
                        val bitmap = Bitmap.wrapHardwareBuffer(buffer, result.colorSpace)
                            ?.copy(Bitmap.Config.ARGB_8888, false)
                        buffer.close()
                        if (cont.isActive) cont.resume(bitmap)
                    }

                    override fun onFailure(errorCode: Int) {
                        if (cont.isActive) cont.resume(null)
                    }
                },
            )
        }
    }

    /** Waits until the screen stops changing for [quietMs], at most [timeoutMs]. */
    suspend fun waitForIdle(quietMs: Long = 600, timeoutMs: Long = 4000) {
        val end = SystemClock.uptimeMillis() + timeoutMs
        while (SystemClock.uptimeMillis() < end) {
            if (SystemClock.uptimeMillis() - service.lastEventAt >= quietMs) return
            delay(100)
        }
    }

    /** The floating status pill on top of other apps. */
    fun showStatus(title: String, detail: String? = null) = service.overlay.show(title, detail)
    fun hideStatus() = service.overlay.hide()

    companion object {
        val STATUS_WORDS = Regex("(checking|processing|preparing|uploading|copyright|loading)", RegexOption.IGNORE_CASE)

        /** Random human-like pause (the Mac tool's `pause()`). */
        suspend fun pause(minMs: Long = 800, maxMs: Long = 1600) = delay(Random.nextLong(minMs, maxMs + 1))

        /** Text without spaces / line breaks, so formatting differences don't matter. */
        fun squash(s: String): String = s.replace(Regex("\\s+"), "")
    }
}
