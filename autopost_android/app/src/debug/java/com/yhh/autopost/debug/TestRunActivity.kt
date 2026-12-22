package com.yhh.autopost.debug

import androidx.activity.ComponentActivity
import android.os.Bundle
import android.util.Log
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import com.yhh.autopost.feature.post.domain.entity.PlatformId
import com.yhh.autopost.feature.post.domain.entity.PostJobEntity
import com.yhh.autopost.feature.post.domain.entity.PostMediaEntity
import com.yhh.autopost.feature.post.domain.repository.PostRepository
import com.yhh.autopost.core.accessibility.data.service.AccessibilityBridge
import com.yhh.autopost.feature.post.data.repository.local.PlatformConfigStore
import com.yhh.autopost.feature.post.data.repository.local.findQuestion
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * DEBUG BUILDS ONLY. Starts a run from the Mac, without tapping through the
 * app (no dialogs), for testing the automation:
 *
 *   adb shell am start -n com.yhh.autopost/.debug.TestRunActivity \
 *     --es media "content://media/external/video/media/123,content://media/external/images/media/456" \
 *     --es apps tiktok --es caption "test" --es tags "test,autopost" \
 *     --ez ignore_rules true \
 *     --es options "who_can_watch=only_me,allow_comments=off" \
 *     --ez reload true          (read platforms.json again first)
 *     --ez ignore_memory true   (act as if nothing was learned; save nothing)
 *     --ez always_ask true      (no guessing: unknown screens go straight to the numbered question)
 *     --ez keep_open true       (a dry run leaves the post screen open)
 *
 * Remote control of the app in front, for exploring screens (logs every element after it):
 *   --es remote list | "tap:<regex on text or description>" | scroll | scrollback | back
 *
 * Always a DRY RUN (stops before the final Post button) unless --ez live true.
 * Invisible: it starts the run, then closes.
 */
@AndroidEntryPoint
class TestRunActivity : ComponentActivity() {
    @Inject lateinit var posts: PostRepository
    @Inject lateinit var bridge: AccessibilityBridge
    @Inject lateinit var config: PlatformConfigStore
    @Inject lateinit var reader: com.yhh.autopost.core.vision.ScreenTextReader

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent.getBooleanExtra("probe", false)) {
            probe()
            finish()
            return
        }
        intent.getStringExtra("remote")?.let { command ->
            finish()
            remote(command)
            return
        }
        val media = intent.getStringExtra("media").orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }
            .map { uri -> PostMediaEntity(uri, uri.substringAfterLast('/'), isVideo = "/video/" in uri) }
        val apps = intent.getStringExtra("apps").orEmpty().ifBlank { "tiktok" }.split(',')
            .mapNotNull { key -> PlatformId.entries.firstOrNull { it.key == key.trim() } }
        if (media.isEmpty() || apps.isEmpty()) {
            Log.w(TAG, "nothing to do: give --es media <uris> and --es apps <keys>")
        } else {
            val job = PostJobEntity(
                media = media,
                caption = intent.getStringExtra("caption") ?: "AutoPost test",
                hashtags = intent.getStringExtra("tags").orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() },
                platforms = apps,
                live = intent.getBooleanExtra("live", false),
                gapSeconds = intent.getIntExtra("gap", 5),
                ignoreMediaRules = intent.getBooleanExtra("ignore_rules", false),
                ignoreMemory = intent.getBooleanExtra("ignore_memory", false),
                alwaysAsk = intent.getBooleanExtra("always_ask", false),
                keepOpen = intent.getBooleanExtra("keep_open", false),
                // Same settings for every app given: "id=value,id=value" (switch values: on / off).
                options = intent.getStringExtra("options").orEmpty().split(',')
                    .mapNotNull { pair -> pair.split('=').takeIf { it.size == 2 }?.let { (k, v) -> k.trim() to onOff(v.trim()) } }
                    .toMap()
                    .takeIf { it.isNotEmpty() }
                    ?.let { values -> apps.associateWith { values } }
                    .orEmpty(),
            )
            Log.i(TAG, "starting ${if (job.live) "LIVE" else "dry"} run: $job")
            if (intent.getBooleanExtra("reload", false)) {
                // --ez reload true: read platforms.json again first (the phone's edited copy, if any).
                lifecycleScope.launch {
                    config.reload()
                    posts.start(job)
                    finish()
                }
                return
            }
            posts.start(job)
        }
        finish()
    }

    /**
     * --ez probe true: looks for a question on the app in front and logs what
     * a run would do with it. Reads only; taps nothing. (adb logcat -s AutoPostTest)
     */
    private fun probe() {
        val driver = bridge.driverOrNull()
        if (driver == null) {
            Log.i(TAG, "probe: accessibility is off")
            return
        }
        val pkg = driver.currentPackage()
        val question = findQuestion(driver.nodes(), pkg)
        val spec = PlatformId.entries.map(config::spec).firstOrNull { pkg in it.packages }
        Log.i(TAG, "probe: app=$pkg screen=${driver.screenName()} buttons=${driver.screenButtons(limit = 30)}")
        Log.i(TAG, "probe: app=$pkg question=${question ?: "none"}")
        if (question != null && spec != null) {
            Log.i(TAG, "probe: platforms.json answer=${question.answerFrom(spec.confirm)?.label ?: "none: the run would ask you"}")
        }
    }

    /**
     * --es remote <command>: acts on the app in front, then logs its elements
     * (adb logcat -s AutoPostTest). Never use it on Post / Share in a test.
     */
    private fun remote(command: String) {
        val driver = bridge.driverOrNull() ?: return Log.i(TAG, "remote: accessibility is off").let { }
        Thread {
            Thread.sleep(700) // this invisible screen closes first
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

    /** "true"/"false" mean on/off, so both spellings work. */
    private fun onOff(value: String) = when (value.lowercase()) {
        "true" -> "on"
        "false" -> "off"
        else -> value
    }
}
