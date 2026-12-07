package com.axora.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageModelTest {

    @Test
    fun catalogHasFourModelsWithUniqueIds() {
        assertEquals(4, ImageModel.catalog.size)
        assertEquals(ImageModel.catalog.size, ImageModel.catalog.map { it.id }.distinct().size)
    }

    @Test
    fun defaultIsFirstChoiceAndSupportsEditing() {
        assertEquals("@cf/black-forest-labs/flux-2-klein-4b", ImageModel.DEFAULT.id)
        assertTrue(ImageModel.DEFAULT.supportsEditing)
    }

    @Test
    fun schnellDoesNotAcceptSizeSeedOrEditing() {
        val schnell = ImageModel.byId("@cf/black-forest-labs/flux-1-schnell")!!
        assertFalse(schnell.acceptsSize)
        assertFalse(schnell.acceptsSeed)
        assertFalse(schnell.supportsEditing)
    }

    @Test
    fun flux2ModelsAcceptSizeSeedAndEditing() {
        listOf(
            "@cf/black-forest-labs/flux-2-klein-9b",
            "@cf/black-forest-labs/flux-2-klein-4b",
            "@cf/black-forest-labs/flux-2-dev"
        ).forEach { id ->
            val model = ImageModel.byId(id)!!
            assertTrue(model.acceptsSize)
            assertTrue(model.acceptsSeed)
            assertTrue(model.supportsEditing)
        }
    }

    @Test
    fun excludedIdsAreNotInCatalog() {
        assertTrue(ImageModel.catalog.none { it.id in ImageModel.excludedIds })
        assertTrue(ImageModel.excludedIds.any { it.contains("leonardo") })
    }

    @Test
    fun capabilitiesFallBackForUnknownModel() {
        val caps = ImageModel.capabilities("@cf/black-forest-labs/flux-3-image-klein")
        assertTrue(caps.acceptsSize)
        assertTrue(caps.acceptsSeed)
        // Правку по референсу неизвестной модели не обещаем: иначе запрос упадёт.
        assertFalse(caps.supportsEditing)
    }

    @Test
    fun capabilitiesHandleNullId() {
        val caps = ImageModel.capabilities(null)
        assertTrue(caps.acceptsSize)
        assertFalse(caps.supportsEditing)
        assertNull(ImageModel.byId(""))
    }

    @Test
    fun supportsEditingMatchesModelFlag() {
        assertTrue(ImageModel.supportsEditing(ImageModel.EDIT_DEFAULT.id))
        assertFalse(ImageModel.supportsEditing("@cf/black-forest-labs/flux-1-schnell"))
        assertFalse(ImageModel.supportsEditing(""))
    }
}
