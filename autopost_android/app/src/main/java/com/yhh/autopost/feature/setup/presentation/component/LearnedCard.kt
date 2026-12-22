package com.yhh.autopost.feature.setup.presentation.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.yhh.autopost.core.designsystem.component.card.AppSectionCard
import com.yhh.autopost.core.designsystem.theme.AppTheme
import com.yhh.autopost.core.designsystem.theme.token.AppSpacing
import com.yhh.autopost.feature.post.domain.entity.LearnedMemoryEntity
import com.yhh.autopost.feature.post.domain.entity.LearnedStepEntity
import com.yhh.autopost.feature.post.domain.entity.LearnedWorkflowEntity
import com.yhh.autopost.feature.post.domain.entity.PlatformId
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * What AutoPost learned on this phone, per app: the path that worked for each
 * kind of post, what changed, answers to questions and buttons you showed it.
 * "Forget" clears an app; it is learned again on its next run that works.
 */
@Composable
fun LearnedCard(learned: LearnedMemoryEntity, onForget: (PlatformId) -> Unit) {
    AppSectionCard(
        title = "Learned",
        subtitle = "What worked on this phone. Used when an app changes a screen.",
    ) {
        if (learned.isEmpty) {
            Text(
                "Nothing yet. Every run that reaches the Post button is remembered here.",
                style = AppTheme.typography.bodySmall,
                color = AppTheme.colors.onSurfaceVariant,
            )
            return@AppSectionCard
        }
        learned.platforms.forEachIndexed { index, platform ->
            if (index > 0) HorizontalDivider(color = AppTheme.colors.outlineVariant)
            PlatformLearned(learned, platform, onForget)
        }
    }
}

@Composable
private fun PlatformLearned(learned: LearnedMemoryEntity, platform: PlatformId, onForget: (PlatformId) -> Unit) {
    val workflows = learned.workflows.filter { it.platform == platform }.sortedBy { KIND_ORDER.indexOf(it.kind) }
    val answers = learned.answers.filter { it.platform == platform }
    val taught = learned.taught.filter { it.platform == platform }
    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(platform.label, style = AppTheme.typography.titleSmall)
                workflows.maxByOrNull { it.updatedAt }?.appVersion?.takeIf { it.isNotBlank() }?.let {
                    Text("Version $it", style = AppTheme.typography.bodySmall, color = AppTheme.colors.onSurfaceVariant)
                }
            }
            TextButton(onClick = { onForget(platform) }) { Text("Forget") }
        }
        workflows.forEach { WorkflowRow(it) }
        answers.forEach {
            Note("Asked “${it.question}” → taps '${it.button}'")
        }
        taught.forEach {
            val who = if (it.byAutoPost) "AutoPost worked out" else "You showed"
            val what = if (it.isPost) "'${it.label}' is the Post button" else "tap '${it.label}'"
            Note("$who: on ${it.screen} $what (${day(it.learnedAt)})")
        }
    }
}

@Composable
private fun WorkflowRow(workflow: LearnedWorkflowEntity) {
    Column(Modifier.padding(vertical = AppSpacing.xxs)) {
        Text(
            "${kindLabel(workflow.kind)} · worked ${workflow.successes}× · last ${day(workflow.updatedAt)}",
            style = AppTheme.typography.bodyMedium,
        )
        Surface(color = AppTheme.colors.surfaceVariant, shape = AppTheme.shapes.small, modifier = Modifier.fillMaxWidth()) {
            Text(
                path(workflow.steps),
                style = AppTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xs),
            )
        }
        if (workflow.previousSteps.isNotEmpty()) {
            Text(
                "Changed ${workflow.changedAt?.let(::day).orEmpty()}. Before: ${path(workflow.previousSteps)}",
                style = AppTheme.typography.bodySmall,
                color = AppTheme.extendedColors.warning,
            )
        }
    }
}

@Composable
private fun Note(text: String) {
    Text(text, style = AppTheme.typography.bodySmall, color = AppTheme.colors.onSurfaceVariant)
}

private val KIND_ORDER = listOf("photo", "photos", "video", "videos", "mixed")

private fun kindLabel(kind: String) = when (kind) {
    "photo" -> "1 photo"
    "photos" -> "Photos"
    "video" -> "Video"
    "videos" -> "Videos"
    "mixed" -> "Photos + videos"
    else -> kind
}

private fun path(steps: List<LearnedStepEntity>) = steps.joinToString(" → ") { it.short }

private fun day(millis: Long) = SimpleDateFormat("d MMM HH:mm", Locale.getDefault()).format(Date(millis))
