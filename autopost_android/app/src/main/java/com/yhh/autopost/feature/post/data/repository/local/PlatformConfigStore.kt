package com.yhh.autopost.feature.post.data.repository.local

import android.content.Context
import com.yhh.autopost.core.accessibility.data.driver.Selector
import com.yhh.autopost.core.accessibility.data.driver.Selector.Companion.rx
import com.yhh.autopost.core.error.CacheException
import com.yhh.autopost.feature.post.data.model.MediaRulesModel
import com.yhh.autopost.feature.post.data.model.OptionModel
import com.yhh.autopost.feature.post.data.model.PlatformConfigModel
import com.yhh.autopost.feature.post.data.model.SelectorModel
import com.yhh.autopost.feature.post.domain.entity.ConfigSource
import com.yhh.autopost.feature.post.domain.entity.OptionChoiceEntity
import com.yhh.autopost.feature.post.domain.entity.OptionType
import com.yhh.autopost.feature.post.domain.entity.PlatformConfigEntity
import com.yhh.autopost.feature.post.domain.entity.PlatformId
import com.yhh.autopost.feature.post.domain.entity.MediaRulesEntity
import com.yhh.autopost.feature.post.domain.entity.PlatformInfoEntity
import com.yhh.autopost.feature.post.domain.entity.PlatformOptionEntity
import com.yhh.autopost.feature.post.domain.repository.PlatformConfigRepository
import com.yhh.autopost.feature.post.util.ChoiceSpec
import com.yhh.autopost.feature.post.util.OptionSpec
import com.yhh.autopost.feature.post.util.BoardPickSpec
import com.yhh.autopost.feature.post.util.CaptionRules
import com.yhh.autopost.feature.post.util.CommunityPickSpec
import com.yhh.autopost.feature.post.util.FlairPickSpec
import com.yhh.autopost.feature.post.util.CaptionAfterSpec
import com.yhh.autopost.feature.post.util.PlatformSpec
import com.yhh.autopost.feature.post.util.PlatformSpecs
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Reads platforms.json: the editable copy on the phone if there is one, else
 * the file built into the app. A broken copy never stops the app: the error is
 * shown in Setup and the built-in file is used.
 *
 * Editable copy: /sdcard/Android/data/com.yhh.autopost/files/platforms.json
 * (the app's own folder, so no storage permission is needed; reachable with adb).
 */
@Singleton
class PlatformConfigStore @Inject constructor(
    @ApplicationContext private val context: Context,
    private val json: Json,
) : PlatformConfigRepository {

    private val editableFile: File
        get() = File(context.getExternalFilesDir(null) ?: context.filesDir, PlatformSpecs.FILE_NAME)

    private var specs: Map<PlatformId, PlatformSpec> = emptyMap()
    private val _config = MutableStateFlow(PlatformConfigEntity())

    init {
        load()
    }

    override fun watch(): StateFlow<PlatformConfigEntity> = _config.asStateFlow()

    /** The engine's view of one app. */
    fun spec(id: PlatformId): PlatformSpec =
        specs[id] ?: error("${id.label} is missing from ${PlatformSpecs.FILE_NAME}")

    override suspend fun reload(): PlatformConfigEntity = withContext(Dispatchers.IO) {
        load()
        _config.value
    }

    override suspend fun makeEditableCopy(): String = withContext(Dispatchers.IO) {
        val file = editableFile
        if (!file.exists()) {
            try {
                file.parentFile?.mkdirs()
                file.writeText(builtInText())
            } catch (e: Exception) {
                throw CacheException("Could not write ${file.absolutePath}: ${e.message}", e)
            }
        }
        load()
        file.absolutePath
    }

    override suspend fun removeEditableCopy() = withContext(Dispatchers.IO) {
        editableFile.delete()
        load()
    }

    private fun load() {
        val file = editableFile
        val builtIn = parse(builtInText())
        val (model, source, error) = if (file.exists()) {
            try {
                Triple(parse(file.readText()), ConfigSource.EDITED_COPY, null)
            } catch (e: Exception) {
                Triple(builtIn, ConfigSource.BUILT_IN, "Your edited file has a problem, so the built-in one is used: ${e.message}")
            }
        } else {
            Triple(builtIn, ConfigSource.BUILT_IN, null)
        }
        // An app left out of the edited file keeps its built-in settings.
        val built = model.toSpecs()
        specs = builtIn.toSpecs() + built
        _config.value = PlatformConfigEntity(
            platforms = PlatformId.entries.mapNotNull { id ->
                val m = (model.platforms + builtIn.platforms).firstOrNull { it.id == id.key } ?: return@mapNotNull null
                PlatformInfoEntity(id, m.options.map { it.toEntity() }, m.media.toEntity())
            },
            source = source,
            editablePath = file.absolutePath,
            error = error,
        )
    }

    private fun builtInText(): String =
        context.assets.open(PlatformSpecs.FILE_NAME).bufferedReader().use { it.readText() }

    private fun parse(text: String): PlatformConfigModel {
        val model = json.decodeFromString(PlatformConfigModel.serializer(), text)
        val dismiss = model.common.dismiss + model.platforms.flatMap { it.dismiss.orEmpty() + it.confirm }
        dismiss.forEach { s ->
            val pattern = listOfNotNull(s.button, s.text, s.desc).joinToString(" ").lowercase()
            PlatformSpecs.UNSAFE_DISMISS_WORDS.firstOrNull { it in pattern }?.let {
                throw IllegalArgumentException("'$it' is not allowed in a dismiss pattern: it could throw the post away")
            }
        }
        // Compile every pattern now, so a typo shows up in Setup, not halfway through a run.
        model.toSpecs()
        return model
    }

    private fun PlatformConfigModel.toSpecs(): Map<PlatformId, PlatformSpec> {
        val textBox = listOf(Selector(className = rx(common.textBox)))
        val defaultCaption = listOf(
            Selector(className = rx(common.textBox), text = rx(common.captionHints)),
            Selector(className = rx(common.textBox), desc = rx(common.captionHints)),
        )
        return platforms.mapNotNull { p ->
            val id = PlatformId.entries.firstOrNull { it.key == p.id } ?: return@mapNotNull null
            id to PlatformSpec(
                id = id,
                packages = p.packages,
                shareComponents = p.shareComponents,
                photoShareComponents = p.photoShareComponents ?: p.shareComponents,
                multiShareComponents = p.multiShareComponents ?: p.photoShareComponents ?: p.shareComponents,
                openFirst = p.openFirst,
                choose = p.choose.toSelectors(),
                nextButton = (p.next ?: common.next).toSelectors(),
                captionField = p.caption?.toSelectors() ?: defaultCaption,
                postButton = p.post.toSelectors(),
                confirm = p.confirm.toSelectors(),
                dismiss = (p.dismiss ?: common.dismiss).toSelectors(),
                dryRunCleanup = p.dryRunCleanup.toSelectors(),
                dryRunBack = p.dryRunBack.coerceIn(0, 3),
                captionInShare = p.captionInShare,
                loginWords = rx(common.loginWords),
                shareFresh = p.shareFresh,
                posted = p.posted.toSelectors(),
                board = p.board?.let { b ->
                    require(p.options.any { it.id == b.option && it.type.equals("text", ignoreCase = true) }) {
                        "${p.id}: board.option '${b.option}' must be a text option of this app"
                    }
                    BoardPickSpec(
                        option = b.option,
                        row = b.row.toSelectors(),
                        create = b.create.toSelectors(),
                        nameBox = b.nameBox.toSelectors(),
                        privateSwitch = b.privateSwitch.toSelectors(),
                        createButton = b.createButton.toSelectors(),
                    )
                },
                community = p.community?.let { c ->
                    require(p.options.any { it.id == c.option && it.type.equals("text", ignoreCase = true) }) {
                        "${p.id}: community.option '${c.option}' must be a text option of this app"
                    }
                    CommunityPickSpec(
                        option = c.option,
                        sheet = c.sheet.toSelectors(),
                        search = c.search.toSelectors(),
                        retry = c.retry.toSelectors(),
                    )
                },
                flair = p.flair?.let { f ->
                    require(p.options.any { it.id == f.option && it.type.equals("text", ignoreCase = true) }) {
                        "${p.id}: flair.option '${f.option}' must be a text option of this app"
                    }
                    require("{name}" in f.row) { "${p.id}: flair.row must contain {name}" }
                    FlairPickSpec(f.option, f.sheet.toSelectors(), f.row, f.none, f.apply.toSelectors())
                },
                captionRules = CaptionRules(
                    hashtags = p.captionRules.hashtags,
                    maxLength = p.captionRules.maxLength.coerceAtLeast(0),
                    oneLine = p.captionRules.oneLine,
                ),
                captionAfter = p.captionAfter?.let { c ->
                    CaptionAfterSpec(
                        home = c.home.toSelectors(),
                        reach = c.reach.map { it.toSelectors() },
                        open = c.open.map { it.toSelectors() },
                        boardCheck = c.boardCheck.toSelectors(),
                        box = c.box.toSelectors(),
                        save = c.save.toSelectors(),
                        maxLength = c.maxLength.coerceAtLeast(0),
                    )
                },
                textBox = textBox,
                options = p.options.map { it.toSpec() },
                media = p.media.toEntity(),
            )
        }.toMap()
    }

    private fun MediaRulesModel.toEntity() = MediaRulesEntity(
        photos = photos,
        videos = videos,
        mixed = mixed,
        maxItems = maxItems.coerceAtLeast(1),
        maxVideos = maxVideos.coerceAtLeast(0),
    )

    private fun OptionModel.type(): OptionType = when (type.lowercase()) {
        "switch" -> OptionType.SWITCH
        "choice" -> OptionType.CHOICE
        "text" -> OptionType.TEXT
        else -> throw IllegalArgumentException("option '$id': type must be 'switch', 'choice' or 'text', not '$type'")
    }

    private fun OptionModel.toSpec(): OptionSpec {
        val type = type()
        if (type == OptionType.SWITCH && target.isEmpty()) {
            throw IllegalArgumentException("option '$id': a switch needs a 'target'")
        }
        if (type == OptionType.CHOICE && choices.isEmpty()) {
            throw IllegalArgumentException("option '$id': a choice needs 'choices'")
        }
        return OptionSpec(
            id = id,
            label = label,
            type = type,
            open = open.toSelectors(),
            target = target.toSelectors(),
            choices = choices.map { ChoiceSpec(it.value, it.label, it.select.toSelectors(), it.word?.let(::rx)) },
            close = close.toSelectors(),
            readWord = readWord?.let(::rx),
        )
    }

    private fun OptionModel.toEntity() = PlatformOptionEntity(
        id = id,
        label = label,
        description = description,
        type = type(),
        choices = choices.map { OptionChoiceEntity(it.value, it.label) },
    )

    private fun List<SelectorModel>.toSelectors(): List<Selector> = flatMap { it.toSelectors() }

    /** "button" becomes two selectors (text, or description), like Selector.btn(). */
    private fun SelectorModel.toSelectors(): List<Selector> {
        val base = Selector(
            text = text?.let(::rx),
            desc = desc?.let(::rx),
            className = className?.let(::rx),
            viewId = viewId,
        )
        if (button == null) {
            require(text != null || desc != null || className != null || viewId != null) {
                "an empty selector {} would match everything"
            }
            return listOf(base)
        }
        val b = rx(button)
        return listOf(base.copy(text = b), base.copy(desc = b))
    }
}
