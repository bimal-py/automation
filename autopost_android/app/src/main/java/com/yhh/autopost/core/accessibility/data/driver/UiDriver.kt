package com.yhh.autopost.core.accessibility.data.driver

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Path
import android.graphics.Rect
import android.net.Uri
import android.os.Build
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
import kotlinx.coroutines.withTimeoutOrNull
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

    /** False once accessibility was switched off (by you, a reinstall, or the phone). */
    val isConnected: Boolean get() = service.isConnected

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

    /** One line per window, for the debug remote: why a screen may read as empty. */
    fun describeWindows(): List<String> = runCatching { service.windows }.getOrNull().orEmpty().flatMap { w ->
        val root = w.root
        val lines = mutableListOf<String>()
        var count = 0
        var visible = 0
        root?.let {
            val stack = ArrayDeque<AccessibilityNodeInfo>().apply { addLast(it) }
            while (stack.isNotEmpty() && count < 4000) {
                val n = stack.removeLast()
                count++
                if (n.isVisibleToUser) visible++
                if (w.type == AccessibilityWindowInfo.TYPE_APPLICATION && count <= 12) {
                    val b = android.graphics.Rect().also(n::getBoundsInScreen)
                    lines += "    ${n.className?.toString()?.substringAfterLast('.')} " +
                        "${n.viewIdResourceName?.substringAfter(":id/") ?: "-"} kids=${n.childCount} $b"
                }
                for (i in n.childCount - 1 downTo 0) n.getChild(i)?.let(stack::addLast)
            }
        }
        listOf(
            "window '${w.title}' type=${w.type} layer=${w.layer} root=${root?.packageName ?: "NONE"} " +
                "children=${root?.childCount} nodes=$count visible=$visible",
        ) + lines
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

    /**
     * Like [find], but scrolls the screen (or the open sheet) down to look
     * further, at most [maxScrolls] times. Null if it never showed up.
     */
    suspend fun findScrolling(selectors: List<Selector>, maxScrolls: Int = 4): UiNode? {
        for (attempt in 0..maxScrolls) {
            val screen = nodes()
            find(selectors, screen)?.let { return it }
            if (attempt == maxScrolls || !scrollForward(screen)) return null
            pause(500, 900)
        }
        return null
    }

    /** Scrolls the biggest scrollable area (the sheet or the page) down. False if nothing could scroll. */
    fun scrollForward(onScreen: List<UiNode> = nodes()): Boolean {
        val area = onScreen
            .filter { it.isVisible && it.isScrollable }
            .maxByOrNull { it.bounds.let { b -> b.width().toLong() * b.height() } }
            ?: return false
        return area.info.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
    }

    /**
     * The on/off switch that belongs to [label] ("Allow comments"): the label
     * itself, or the switch on the same row. Looks in the label's parent, then
     * grandparent..., and takes the switch closest to the label's row.
     */
    fun switchFor(label: UiNode): UiNode? {
        if (label.checkedState != null) return label
        val row = label.bounds
        var parent = label.info.parent
        repeat(4) {
            val container = parent ?: return null
            val best = descendants(container)
                .map(::UiNode)
                .filter { it.isVisible && it.checkedState != null }
                .filter { val b = it.bounds; b.centerY() in (row.top - ROW_SLACK_PX)..(row.bottom + ROW_SLACK_PX) }
                .minByOrNull { kotlin.math.abs(it.bounds.centerY() - row.centerY()) }
            if (best != null) return best
            parent = container.parent
        }
        return null
    }

    private fun descendants(root: AccessibilityNodeInfo, limit: Int = 300): List<AccessibilityNodeInfo> {
        val out = ArrayList<AccessibilityNodeInfo>()
        val stack = ArrayDeque<AccessibilityNodeInfo>().apply { addLast(root) }
        while (stack.isNotEmpty() && out.size < limit) {
            val n = stack.removeLast()
            out += n
            for (i in 0 until n.childCount) n.getChild(i)?.let { stack.addLast(it) }
        }
        return out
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

    /**
     * A keyboard is really on screen. Gboard can keep an empty keyboard window
     * after hiding, so a window only counts if it has some height.
     */
    fun keyboardShown(): Boolean = runCatching { service.windows }.getOrNull().orEmpty()
        .any { w ->
            w.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD &&
                Rect().also(w::getBoundsInScreen).height() > MIN_KEYBOARD_HEIGHT_PX
        }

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
    suspend fun click(node: UiNode): Boolean {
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

    /**
     * A real finger-like tap at screen coordinates. Our full-screen loader
     * would catch it, so the loader lets touches through just for this tap.
     */
    suspend fun tap(x: Float, y: Float): Boolean {
        val path = Path().apply { moveTo(x, y) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 60))
            .build()
        service.overlay.setPassThrough(true)
        try {
            // The window change needs a frame or two to reach Android's touch system.
            delay(150)
            return withTimeoutOrNull(2000) {
                suspendCancellableCoroutine { cont ->
                    val callback = object : AccessibilityService.GestureResultCallback() {
                        override fun onCompleted(gestureDescription: GestureDescription?) {
                            if (cont.isActive) cont.resume(true)
                        }

                        override fun onCancelled(gestureDescription: GestureDescription?) {
                            if (cont.isActive) cont.resume(false)
                        }
                    }
                    if (!service.dispatchGesture(gesture, callback, null) && cont.isActive) cont.resume(false)
                }
            } ?: false
        } finally {
            service.overlay.setPassThrough(false)
        }
    }

    /** Opens [packageName] the way its launcher icon does. False if it has no launcher screen. */
    fun openApp(packageName: String): Boolean {
        val intent = service.packageManager.getLaunchIntentForPackage(packageName) ?: return false
        service.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return true
    }

    /*
     * There is deliberately no home(). OnePlus / OPPO / realme phones (Safe Center's
     * fraud guard) switch off an accessibility app that presses Home or Back while
     * the home screen shows, so AutoPost never brings the home screen up itself.
     */

    /** The launcher's package (OnePlus: com.android.launcher), looked up once. */
    private val launcherPackage: String? by lazy {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        service.packageManager.resolveActivity(intent, 0)?.activityInfo?.packageName
    }

    /** Presses Back, but never on the home screen (see above). False if skipped. */
    fun back(): Boolean {
        if (launcherPackage != null && currentPackage() == launcherPackage) return false
        return service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
    }

    /** AutoPost's own package: in front again means the other app closed. */
    val ownPackageName: String get() = ownPackage

    /** Brings AutoPost back to the front, like tapping its icon: a normal app launch. */
    fun backToAutoPost(): Boolean = openApp(ownPackage)

    /** Closes the keyboard (and hashtag suggestions) without leaving the screen. */
    suspend fun hideKeyboard() {
        if (!keyboardShown()) return
        back()
        // Wait until it is really gone: pressing Back again on a post screen
        // opens the app's "Discard / Save draft" menu (seen in TikTok).
        repeat(KEYBOARD_GONE_CHECKS) {
            delay(150)
            if (!keyboardShown()) {
                pause(300, 500)
                return
            }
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

    /**
     * Types like a keyboard into whatever box has the keyboard open, replacing
     * its text. For apps that hide their text boxes from accessibility (YouTube's
     * "Add details"), where [typeInto] has no box to act on. Android 13+.
     * True if the box now starts with [text].
     */
    suspend fun typeWithKeyboard(text: String): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
        var connection = service.inputMethod?.currentInputConnection
        // The keyboard connection arrives a moment after the box is tapped.
        repeat(KEYBOARD_GONE_CHECKS) {
            if (connection != null) return@repeat
            delay(150)
            connection = service.inputMethod?.currentInputConnection
        }
        val ic = connection ?: return false
        ic.performContextMenuAction(android.R.id.selectAll)
        ic.commitText(text, 1, null)
        pause()
        val now = ic.getSurroundingText(MAX_CAPTION_CHECK, MAX_CAPTION_CHECK, 0)?.text?.toString().orEmpty()
        return squash(text).take(15) in squash(now)
    }

    /** Debug: what holds the keyboard focus, editable or not. */
    fun describeFocus(): String = service.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.let {
        "${it.className} ${it.viewIdResourceName} editable=${it.isEditable} text='${it.text}'"
    } ?: "NONE"

    /** The text box that has the keyboard, even on screens that hide their other elements. */
    fun focusedTextBox(): UiNode? =
        service.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.let(::UiNode)?.takeIf { it.isEditable }

    /**
     * Opens [packageName] with the photos / videos attached, like Android's
     * share sheet would (one item: SEND, several: SEND_MULTIPLE).
     * [component] ("pkg/full.ActivityName") picks an exact screen, such as
     * Instagram Reels, so the app does not ask "Feed or Reels?".
     */
    suspend fun share(
        items: List<SharedItem>,
        packageName: String,
        component: String?,
        caption: String? = null,
        fresh: Boolean = false,
    ) =
        withContext(Dispatchers.Main) {
            val uris = items.map { Uri.parse(it.uri) }
            val single = uris.size == 1
            val intent = Intent(if (single) Intent.ACTION_SEND else Intent.ACTION_SEND_MULTIPLE).apply {
                if (single) {
                    putExtra(Intent.EXTRA_STREAM, uris.first())
                } else {
                    putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
                }
                type = shareType(items.map { it.mime })
                // For apps without a caption box (Pinterest), the share's own text.
                if (caption != null) putExtra(Intent.EXTRA_TEXT, caption)
                // ClipData carries the read permission for every item, not only the first.
                clipData = ClipData.newRawUri("media", uris.first()).also { clip ->
                    uris.drop(1).forEach { clip.addItem(ClipData.Item(it)) }
                }
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                // The app's open screens are closed, so its share screen opens (not the old one).
                if (fresh) addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK)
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

    /**
     * The full-screen loader on top of other apps. It blocks the user's taps;
     * [onStop] adds its Stop button, [progress] (0..1) a thin bar.
     */
    fun showStatus(title: String, detail: String? = null, progress: Float? = null, onStop: (() -> Unit)? = null) =
        service.overlay.show(title, detail, progress, onStop)
    fun hideStatus() = service.overlay.hide()

    /**
     * Asks the person in the loader: one button per option, [hint] on the small
     * line below. Read the answer with [loaderAnswer]; end with [clearLoaderQuestion].
     */
    fun askInLoader(options: List<String>, hint: String? = null) =
        if (hint == null) service.overlay.ask(options) else service.overlay.ask(options, hint)

    /** The option tapped in the loader (its index), or null. */
    fun loaderAnswer(): Int? = service.overlay.answer

    fun clearLoaderQuestion() = service.overlay.clearAsk()

    /** The whole screen as a picture, without our loader in it (Android 11+). Null if Android refused. */
    suspend fun capture(): Bitmap? {
        service.overlay.setHiddenForCapture(true)
        delay(200)
        try {
            return captureOnce() ?: run {
                delay(1000)
                captureOnce()
            }
        } finally {
            service.overlay.setHiddenForCapture(false)
        }
    }

    /** While on, the person can tap the app under our loader (to answer a question the app asks). */
    fun letPersonTap(on: Boolean) = service.overlay.setPassThrough(on)

    /** The label of the last button the person tapped after [sinceUptimeMs], or null. */
    fun lastTapSince(sinceUptimeMs: Long): String? =
        service.lastTap?.takeIf { it.second >= sinceUptimeMs }?.first

    companion object {
        /** How far above / below a label its switch may sit and still count as "the same row". */
        private const val ROW_SLACK_PX = 60

        /** A keyboard window shorter than this is a hidden leftover, not a keyboard. */
        private const val MIN_KEYBOARD_HEIGHT_PX = 100

        /** After Back, check this many times (150 ms apart) that the keyboard went away. */
        private const val KEYBOARD_GONE_CHECKS = 12
        /** Characters read back around the cursor to check a caption landed. */
        private const val MAX_CAPTION_CHECK = 2200

        val STATUS_WORDS = Regex("(checking|processing|preparing|uploading|copyright|loading|syncing|saving|exporting)", RegexOption.IGNORE_CASE)

        /** Random human-like pause (the Mac tool's `pause()`). */
        suspend fun pause(minMs: Long = 600, maxMs: Long = 1200) = delay(Random.nextLong(minMs, maxMs + 1))

        /** Text without spaces / line breaks, so formatting differences don't matter. */
        fun squash(s: String): String = s.replace(Regex("\\s+"), "")
    }
}

/** One file to hand to an app: its content:// uri and exact type ("video/mp4", "image/jpeg"). */
data class SharedItem(val uri: String, val mime: String)

/**
 * The share's type: the exact type when all items have the same one (Instagram
 * ignores the "any video" wildcard for a single video), else the "any image" or
 * "any video" wildcard, else "anything" for photos and videos together.
 */
fun shareType(mimes: List<String>): String = when {
    mimes.distinct().size == 1 -> mimes.first()
    mimes.all { it.startsWith("image/") } -> "image/*"
    mimes.all { it.startsWith("video/") } -> "video/*"
    else -> "*/*"
}
