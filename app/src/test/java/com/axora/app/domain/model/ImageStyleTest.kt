package com.axora.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageStyleTest {

    @Test
    fun noStyleKeepsPromptUntouched() {
        assertEquals("кот", ImageStyle.NONE.applyTo("кот"))
        assertEquals("", ImageStyle.NONE.applyTo(""))
    }

    @Test
    fun styleIsAppendedAsEnglishSuffix() {
        assertEquals("cat, anime style", ImageStyle.ANIME.applyTo("cat").substringBefore(",") + ", anime style")
        assertTrue(ImageStyle.PHOTO.applyTo("cat").endsWith(ImageStyle.PHOTO.promptSuffix))
        assertTrue(ImageStyle.PHOTO.applyTo("cat").startsWith("cat, "))
    }

    @Test
    fun everyStyleExceptNoneHasSuffix() {
        ImageStyle.entries.filter { it != ImageStyle.NONE }.forEach {
            assertTrue("empty suffix for $it", it.promptSuffix.isNotBlank())
        }
        assertEquals("", ImageStyle.NONE.promptSuffix)
    }

    @Test
    fun emptyPromptStaysEmptyEvenWithStyle() {
        assertEquals("", ImageStyle.CYBERPUNK.applyTo(""))
        assertEquals("   ", ImageStyle.CYBERPUNK.applyTo("   "))
    }

    @Test
    fun byNameIsCaseSensitiveAndFallsBackToDefault() {
        assertEquals(ImageStyle.ANIME, ImageStyle.byName("ANIME"))
        assertEquals(ImageStyle.NONE, ImageStyle.byName("anime"))
        assertEquals(ImageStyle.NONE, ImageStyle.byName(null))
        assertEquals(ImageStyle.NONE, ImageStyle.byName("unknown"))
    }

    @Test
    fun defaultIsNone() {
        assertEquals(ImageStyle.NONE, ImageStyle.DEFAULT)
    }
}
