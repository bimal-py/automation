package com.yhh.autopost.feature.post.data.service

import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.yhh.autopost.feature.post.data.mapper.PostJobMapper
import com.yhh.autopost.feature.post.data.model.PostJobModel
import com.yhh.autopost.feature.post.data.repository.local.PostRunTracker
import com.yhh.autopost.feature.post.data.repository.local.PostRunner
import com.yhh.autopost.feature.post.domain.entity.PostRunStateEntity
import com.yhh.autopost.feature.post.domain.entity.PostStatus
import com.yhh.autopost.feature.post.domain.entity.RunPhase
import com.yhh.autopost.feature.post.domain.entity.TaskStatus
import com.yhh.autopost.core.notification.domain.entity.NotificationActionEntity
import com.yhh.autopost.core.notification.domain.entity.NotificationChannelsEntity
import com.yhh.autopost.core.notification.domain.entity.NotificationPayloadEntity
import com.yhh.autopost.core.notification.domain.entity.NotificationPriority
import com.yhh.autopost.core.notification.domain.entity.NotificationProgressEntity
import com.yhh.autopost.core.notification.util.NotificationService
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import javax.inject.Inject

/**
 * Keeps AutoPost alive while TikTok / Instagram / Facebook is in front, and
 * shows the "AutoPost · TikTok · typing caption" notification with a Stop
 * button. The real work is [PostRunner]; this only starts / stops it.
 */
@AndroidEntryPoint
class PostForegroundService : LifecycleService() {

    @Inject lateinit var runner: PostRunner
    @Inject lateinit var tracker: PostRunTracker
    @Inject lateinit var notificationService: NotificationService
    @Inject lateinit var mapper: PostJobMapper
    @Inject lateinit var json: Json

    private var work: Job? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        if (intent?.action == ACTION_START) start(intent) else if (work?.isActive != true) stopSelf()
        return START_NOT_STICKY
    }

    private fun start(intent: Intent) {
        notificationService.initialize()
        // Android requires startForeground soon after startForegroundService, even if we bail out.
        goForeground(progressPayload(tracker.state.value))

        if (work?.isActive == true || runner.isRunning) return // one run at a time
        val job = intent.getStringExtra(EXTRA_JOB)
            ?.let { runCatching { json.decodeFromString(PostJobModel.serializer(), it) }.getOrNull() }
            ?.let(mapper::toEntity)
        if (job == null) {
            finishService()
            return
        }

        val updates = lifecycleScope.launch {
            // Refresh the notification at most every 0.7 s.
            tracker.state.collect {
                if (it.isRunning) notificationService.show(progressPayload(it))
                delay(700)
            }
        }
        val stopTaps = lifecycleScope.launch {
            notificationService.onTap.filter { it.actionId == ACTION_ID_STOP }.collect { runner.cancel() }
        }
        work = lifecycleScope.launch {
            try {
                runner.run(job)
            } finally {
                updates.cancel()
                stopTaps.cancel()
                withContext(NonCancellable) {
                    notificationService.show(donePayload(tracker.state.value))
                    bringAppToFront()
                    finishService()
                }
            }
        }
    }

    private fun goForeground(payload: NotificationPayloadEntity) {
        val notification = notificationService.build(payload)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(PROGRESS_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(PROGRESS_ID, notification)
        }
    }

    private fun finishService() {
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    /** Show the results screen when done (allowed: we have a running accessibility service). */
    private fun bringAppToFront() {
        val launch = packageManager.getLaunchIntentForPackage(packageName) ?: return
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
        runCatching { startActivity(launch) }
    }

    private fun progressPayload(s: PostRunStateEntity): NotificationPayloadEntity {
        val mode = if (s.live) "Posting" else "Dry run"
        val done = s.platforms.count { it.status != TaskStatus.WAITING && it.status != TaskStatus.RUNNING }
        return NotificationPayloadEntity(
            id = PROGRESS_ID,
            title = "$mode · ${s.headline.ifBlank { "starting" }}",
            body = s.detail.ifBlank { "$done of ${s.platforms.size} apps done" },
            channel = NotificationChannelsEntity.POST_PROGRESS_ID,
            priority = NotificationPriority.LOW,
            sound = false,
            ongoing = true,
            onlyAlertOnce = true,
            progress = s.progress?.let { NotificationProgressEntity(100, (it * 100).toInt()) }
                ?: NotificationProgressEntity(0, 0, indeterminate = true),
            actions = listOf(NotificationActionEntity(ACTION_ID_STOP, "Stop")),
        )
    }

    private fun donePayload(s: PostRunStateEntity): NotificationPayloadEntity {
        val summary = s.results.joinToString(" · ") {
            val mark = when (it.status) {
                PostStatus.POSTED, PostStatus.DRY_RUN -> "✓"
                PostStatus.FAILED -> "✗"
                PostStatus.SKIPPED -> "–"
            }
            "${it.platform.label} $mark"
        }
        val title = when {
            s.phase == RunPhase.CANCELLED -> "AutoPost stopped"
            s.error != null -> "AutoPost run failed"
            s.results.any { it.status == PostStatus.FAILED } -> "AutoPost finished with problems"
            s.live -> "AutoPost: posted"
            else -> "AutoPost: dry run finished"
        }
        return NotificationPayloadEntity(
            id = DONE_ID,
            title = title,
            body = s.error ?: summary.ifBlank { "Nothing was run." },
            channel = NotificationChannelsEntity.HIGH_PRIORITY_ID,
            priority = NotificationPriority.HIGH,
        )
    }

    companion object {
        const val ACTION_START = "com.yhh.autopost.post.START"
        const val EXTRA_JOB = "com.yhh.autopost.post.JOB"
        const val ACTION_ID_STOP = "stop_post"
        private const val PROGRESS_ID = 1001
        private const val DONE_ID = 1002
    }
}
