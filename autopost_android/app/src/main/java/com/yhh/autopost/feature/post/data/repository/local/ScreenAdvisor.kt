package com.yhh.autopost.feature.post.data.repository.local

/** Where something is on screen, in pixels (plain numbers, so the advisor runs in unit tests). */
data class Box(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width: Int get() = right - left
    val height: Int get() = bottom - top
}

/** One tappable thing on screen, as the advisor sees it. */
data class Candidate(
    /** Its place in the list the engine built (to find the node again). */
    val id: Int,
    /** Its name for accessibility (text or description); "" for an icon without one. */
    val name: String,
    /** Words read from the screenshot inside it; "" if none. */
    val readName: String = "",
    val viewId: String = "",
    val box: Box,
    val enabled: Boolean = true,
) {
    /** The name to show the person: its own, else the words read from the picture. */
    val shownName: String get() = name.ifBlank { readName }
}

/** One suggestion: how strongly the clues point at [candidate], and which clues. */
data class Advice(val candidate: Candidate, val score: Int, val reasons: List<String>) {
    override fun toString() = "'${candidate.shownName.ifBlank { "unnamed button" }}' ($score: ${reasons.joinToString(", ")})"
}

/**
 * [ranked]: the best suggestions first (maybe empty).
 * [sure]: set only when the clues agree strongly enough to tap without asking.
 */
class Verdict(val ranked: List<Advice>, val sure: Advice?)

/**
 * Picks the button that moves a post forward on a screen the rules don't know,
 * from several separate clues: what the button says (its name, or the words on
 * the screenshot), its id, where it sits, and what worked before.
 *
 * It only suggests. The engine taps by itself only when [Verdict.sure] is set;
 * otherwise it asks the person in the loader. It never suggests anything that
 * throws away, closes, pays, reports or logs out; the final Post is a separate,
 * stricter question ([forPost]).
 */
object ScreenAdvisor {

    /** The button that goes on to the next step (Next, Done, ✓ ...). */
    fun forward(
        candidates: List<Candidate>,
        screenWidth: Int,
        screenHeight: Int,
        workedBefore: Set<String> = emptySet(),
        triedHere: Set<String> = emptySet(),
    ): Verdict {
        val scored = candidates
            .filter { it.enabled && !isDanger(it) && !isPublish(it) }
            .mapNotNull { c ->
                val reasons = ArrayList<String>()
                var score = 0
                var meaning = false
                when {
                    FORWARD_WORDS.matches(norm(c.name)) -> { score += 60; meaning = true; reasons += "says '${c.name}'" }
                    FORWARD_WORDS.matches(norm(c.readName)) -> { score += 50; meaning = true; reasons += "shows the word '${c.readName}'" }
                    FORWARD_HINT.containsMatchIn(c.name) -> { score += 40; meaning = true; reasons += "described as '${c.name}'" }
                }
                if (FORWARD_ID.containsMatchIn(idWords(c.viewId))) { score += 25; reasons += "its id means go on" }
                if (c.shownName.isNotBlank() && norm(c.shownName) in workedBefore) {
                    score += 30
                    reasons += "worked before"
                }
                when {
                    topRight(c.box, screenWidth, screenHeight) -> { score += 15; reasons += "top-right, where apps put Next" }
                    bottomWide(c.box, screenWidth, screenHeight) -> { score += 15; reasons += "the wide button at the bottom" }
                }
                if (norm(c.shownName) in triedHere && c.shownName.isNotBlank()) { score -= 80; reasons += "already tried here" }
                if (!meaning && score < 30) null else Advice(c, score, reasons).takeIf { it.score > 0 }
            }
            .sortedByDescending { it.score }
        val best = scored.firstOrNull()
        val second = scored.getOrNull(1)
        val sure = best?.takeIf {
            it.score >= SURE && (second == null || it.score - second.score >= MARGIN) &&
                (FORWARD_WORDS.matches(norm(it.candidate.name)) || FORWARD_WORDS.matches(norm(it.candidate.readName)))
        }
        return Verdict(scored.take(3), sure)
    }

    /**
     * The final Post / Share button, when the app's usual word is missing (the
     * app renamed it). Very strict: tapped without asking only if exactly one
     * button says a publish word in its own name, is enabled, and sits where
     * apps put the final button (bottom, or top-right).
     */
    fun forPost(candidates: List<Candidate>, screenWidth: Int, screenHeight: Int): Verdict {
        val publish = candidates.filter { isPublish(it) && !isDanger(it) }
        val scored = publish.map { c ->
            val reasons = ArrayList<String>()
            var score = if (PUBLISH_WORDS.matches(norm(c.name))) {
                reasons += "says '${c.name}'"
                60
            } else {
                reasons += "shows the word '${c.readName}'"
                45
            }
            val placed = bottom(c.box, screenHeight) || topRight(c.box, screenWidth, screenHeight)
            if (placed) { score += 20; reasons += "where apps put the final button" }
            if (PUBLISH_ID.containsMatchIn(idWords(c.viewId))) { score += 10; reasons += "its id means post" }
            if (!c.enabled) { score -= 40; reasons += "greyed out" }
            Advice(c, score, reasons)
        }.sortedByDescending { it.score }
        val only = scored.singleOrNull()
        val sure = only?.takeIf {
            it.candidate.enabled && PUBLISH_WORDS.matches(norm(it.candidate.name)) &&
                (bottom(it.candidate.box, screenHeight) || topRight(it.candidate.box, screenWidth, screenHeight))
        }
        return Verdict(scored.take(3), sure)
    }

    fun isDanger(c: Candidate) = DANGER.containsMatchIn(c.name) || DANGER.containsMatchIn(c.readName)

    fun isPublish(c: Candidate) = isPublishWord(c.name) || isPublishWord(c.readName)

    /** "Post", "Share", "Publish" ... : a button that really posts. */
    fun isPublishWord(label: String) = PUBLISH_WORDS.matches(norm(label))

    /** Buttons that never move a post on (previews, stories, music, people ...): listed last when asking. */
    fun isUnlikely(c: Candidate) = UNLIKELY.containsMatchIn(c.shownName)

    private val UNLIKELY = Regex(
        "\\b(thumbnail|preview|selected (photo|video)|story|stories|profile|follow|like|comment|notification|message|" +
            "poll|prompt|audio|music|sound|location|tag people|mention|hashtags?|stickers?|filters?|templates?|effects?|" +
            "learn more|create|search|home|reels?|inbox)\\b",
        RegexOption.IGNORE_CASE,
    )

    /** Lower case, single spaces, no trailing dots or arrows' padding. */
    fun norm(s: String) = s.lowercase().replace(Regex("\\s+"), " ").trim().trimEnd('.', '!', ':')

    /** "com.app:id/btn_next" → "btn next". Obfuscated ids ("a1b", "htd") say nothing. */
    private fun idWords(viewId: String): String {
        val id = viewId.substringAfter(":id/", "")
        return if (id.length <= 4) "" else id.replace('_', ' ')
    }

    private fun topRight(b: Box, w: Int, h: Int) = b.bottom <= h * 0.16 && b.left >= w * 0.6 && b.width <= w * 0.4

    private fun bottomWide(b: Box, w: Int, h: Int) = b.top >= h * 0.78 && b.width >= w * 0.5

    private fun bottom(b: Box, h: Int) = b.top >= h * 0.72

    /** Tap without asking at or above this score, if also [MARGIN] ahead of the next one. */
    private const val SURE = 70
    private const val MARGIN = 25

    /** "Next", "Continue", "Done", ✓ ... in a few languages. Whole name only. */
    private val FORWARD_WORDS = Regex(
        "^(next|next step|continue|done|finished|finish|ok|okay|confirm|proceed|apply|got it|" +
            "→|›|>|✓|✔|weiter|fertig|suivant|continuer|terminé|siguiente|continuar|listo|próximo|seguinte|" +
            "concluir|avanti|fatto|далее|готово|التالي|تم|下一步|完成|次へ|完了|다음|완료|" +
            "अर्को|अगाडि|आगे|जारी रखें|हो गया|सम्पन्न)$",
    )

    /** An icon described as forward / done ("Next arrow", "Finished", "Checkmark"). */
    private val FORWARD_HINT = Regex(
        "\\b(next|forward|continue|done|finished|confirm|check ?mark|tick|proceed)\\b",
        RegexOption.IGNORE_CASE,
    )

    private val FORWARD_ID = Regex("\\b(next|done|confirm|continue|proceed|forward|finish|check|submit)\\b")

    /** The final button, in a few languages. Whole name only. */
    private val PUBLISH_WORDS = Regex(
        "^(post|post now|share|share now|share post|publish|upload|publicar|partager|publier|teilen|posten|" +
            "veröffentlichen|pubblica|condividi|compartir|опубликовать|поделиться|نشر|发布|分享|投稿|게시|공유|" +
            "पोस्ट|पोस्ट गर्नुहोस्|शेयर|सेयर)$",
    )

    private val PUBLISH_ID = Regex("\\b(post|share|publish|upload)\\b")

    /** Never suggested: throws something away, leaves, pays, reports, or logs out. */
    private val DANGER = Regex(
        "\\b(discard|delete|remove|cancel|close|back|exit|leave|report|block|unfollow|mute|log ?out|sign ?out|" +
            "pay|buy|purchase|subscribe|upgrade|premium|not now|skip|edit|draft|drafts|undo)\\b",
        RegexOption.IGNORE_CASE,
    )
}
