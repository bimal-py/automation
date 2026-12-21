package com.yhh.autopost.debug

import androidx.activity.ComponentActivity
import android.os.Bundle
import android.util.Log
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
 *     --es options "who_can_watch=only_me,allow_comments=off"
 *
 * Always a DRY RUN (stops before the final Post button) unless --ez live true.
 * Invisible: it starts the run, then closes.
 */
@AndroidEntryPoint
class TestRunActivity : ComponentActivity() {
    @Inject lateinit var posts: PostRepository
    @Inject lateinit var bridge: AccessibilityBridge
    @Inject lateinit var config: PlatformConfigStore

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent.getBooleanExtra("probe", false)) {
            probe()
            finish()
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
                // Same settings for every app given: "id=value,id=value" (switch values: on / off).
                options = intent.getStringExtra("options").orEmpty().split(',')
                    .mapNotNull { pair -> pair.split('=').takeIf { it.size == 2 }?.let { (k, v) -> k.trim() to onOff(v.trim()) } }
                    .toMap()
                    .takeIf { it.isNotEmpty() }
                    ?.let { values -> apps.associateWith { values } }
                    .orEmpty(),
            )
            Log.i(TAG, "starting ${if (job.live) "LIVE" else "dry"} run: $job")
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
        Log.i(TAG, "probe: app=$pkg question=${question ?: "none"}")
        if (question != null && spec != null) {
            Log.i(TAG, "probe: platforms.json answer=${question.answerFrom(spec.confirm)?.label ?: "none: the run would ask you"}")
        }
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
