package com.yhh.autopost.feature.post.data.repository.local

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Screens are 1080 x 2400, like the test phone. */
class ScreenAdvisorTest {
    private val w = 1080
    private val h = 2400

    private val topRight = Box(940, 110, 1070, 240)
    private val topLeft = Box(10, 110, 140, 240)
    private val middle = Box(100, 300, 1000, 900)
    private val bottomWide = Box(44, 2280, 1036, 2400)
    private val rightToolbar = Box(940, 900, 1070, 1030)

    private var nextId = 0
    private fun c(name: String, box: Box, read: String = "", viewId: String = "", enabled: Boolean = true) =
        Candidate(nextId++, name, read, viewId, box, enabled)

    @Test
    fun `instagram caption sheet - Finished top-right is sure`() {
        val v = ScreenAdvisor.forward(listOf(c("Photo thumbnail", middle), c("Back", topLeft), c("Finished", topRight)), w, h)
        assertEquals("Finished", v.sure?.candidate?.name)
    }

    @Test
    fun `facebook add text - Done is sure`() {
        val v = ScreenAdvisor.forward(listOf(c("Done", topRight), c("Mention", Box(10, 1500, 300, 1600))), w, h)
        assertEquals("Done", v.sure?.candidate?.name)
    }

    @Test
    fun `a word only read from the picture is suggested but not tapped alone`() {
        val v = ScreenAdvisor.forward(listOf(c("", topRight, read = "Next")), w, h)
        assertNull(v.sure)
        assertEquals("Next", v.ranked.first().candidate.shownName)
    }

    @Test
    fun `read word plus a meaningful id is sure`() {
        val v = ScreenAdvisor.forward(listOf(c("", topRight, read = "Next", viewId = "com.app:id/btn_next")), w, h)
        assertNotNull(v.sure)
    }

    @Test
    fun `two good buttons close together - asks instead of tapping`() {
        val v = ScreenAdvisor.forward(listOf(c("Next", bottomWide), c("Continue", topRight)), w, h)
        assertNull(v.sure)
        assertEquals(2, v.ranked.size)
    }

    @Test
    fun `never suggests throwing away, leaving or skipping`() {
        val v = ScreenAdvisor.forward(
            listOf(c("Discard", bottomWide), c("Delete", topRight), c("Cancel", topLeft), c("Not now", middle), c("Close", topRight)),
            w, h,
        )
        assertTrue(v.ranked.isEmpty())
        assertNull(v.sure)
    }

    @Test
    fun `publish words are never a forward step`() {
        val v = ScreenAdvisor.forward(listOf(c("Share", bottomWide), c("Post", topRight)), w, h)
        assertTrue(v.ranked.isEmpty())
    }

    @Test
    fun `greyed out buttons are skipped`() {
        val v = ScreenAdvisor.forward(listOf(c("Next", topRight, enabled = false)), w, h)
        assertTrue(v.ranked.isEmpty())
    }

    @Test
    fun `a button already tried on this screen drops out`() {
        val v = ScreenAdvisor.forward(listOf(c("Next", topRight)), w, h, triedHere = setOf("next"))
        assertNull(v.sure)
    }

    @Test
    fun `Save is never a go-on button (it can mean save as draft)`() {
        val v = ScreenAdvisor.forward(listOf(c("Save", topRight), c("Save draft", bottomWide), c("Drafts", topLeft)), w, h)
        assertNull(v.sure)
        assertTrue(v.ranked.isEmpty())
    }

    @Test
    fun `thumbnails and feed buttons are unlikely, Share is a publish word`() {
        assertTrue(ScreenAdvisor.isUnlikely(c("Photo thumbnail", middle)))
        assertTrue(ScreenAdvisor.isUnlikely(c("Add audio", middle)))
        assertTrue(ScreenAdvisor.isPublishWord("Share"))
        assertTrue(!ScreenAdvisor.isPublishWord("Share video 5,685 shares"))
    }

    @Test
    fun `other languages count`() {
        assertNotNull(ScreenAdvisor.forward(listOf(c("Weiter", topRight)), w, h).sure)
        assertNotNull(ScreenAdvisor.forward(listOf(c("अर्को", topRight)), w, h).sure)
    }

    @Test
    fun `an unnamed icon with no clue is not guessed`() {
        val v = ScreenAdvisor.forward(listOf(c("", topRight), c("", topLeft)), w, h)
        assertTrue(v.ranked.isEmpty())
    }

    @Test
    fun `renamed post button - one Share at the bottom is sure`() {
        val v = ScreenAdvisor.forPost(listOf(c("Share", bottomWide), c("Back", topLeft), c("Tag people", middle)), w, h)
        assertEquals("Share", v.sure?.candidate?.name)
    }

    @Test
    fun `tiktok editor Share in the side toolbar is not the post button`() {
        val v = ScreenAdvisor.forPost(listOf(c("Share", rightToolbar), c("Edit", rightToolbar)), w, h)
        assertNull(v.sure)
    }

    @Test
    fun `two publish buttons - asks`() {
        val v = ScreenAdvisor.forPost(listOf(c("Share", bottomWide), c("Post", topRight)), w, h)
        assertNull(v.sure)
        assertEquals(2, v.ranked.size)
    }

    @Test
    fun `post word only read from the picture - asks`() {
        val v = ScreenAdvisor.forPost(listOf(c("", bottomWide, read = "Post")), w, h)
        assertNull(v.sure)
        assertEquals(1, v.ranked.size)
    }

    @Test
    fun `greyed out post button is not sure`() {
        val v = ScreenAdvisor.forPost(listOf(c("Post", bottomWide, enabled = false)), w, h)
        assertNull(v.sure)
    }
}
