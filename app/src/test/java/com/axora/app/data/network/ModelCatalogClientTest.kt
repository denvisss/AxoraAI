package com.axora.app.data.network

import com.google.gson.Gson
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelCatalogClientTest {

    private val client = ModelCatalogClient(OkHttpClient(), Gson())

    @Test
    fun parsesPublicCloudflareModels() {
        val raw = """
            {"result":[
              {"name":"@cf/black-forest-labs/flux-2-klein-4b","availability":["public"]},
              {"name":"@cf/leonardo/phoenix-1.0","availability":["public"]},
              {"name":"@cf/internal/secret-model","availability":["private"]}
            ],"success":true}
        """.trimIndent()

        assertEquals(
            listOf("@cf/black-forest-labs/flux-2-klein-4b", "@cf/leonardo/phoenix-1.0"),
            client.parseCloudflareImageModels(raw)
        )
    }

    @Test
    fun keepsModelsWhenAvailabilityFieldIsMissing() {
        // Форма ответа менялась: без availability фильтр не должен обнулять каталог.
        val raw = """{"result":[{"name":"@cf/black-forest-labs/flux-2-dev"}],"success":true}"""

        assertEquals(listOf("@cf/black-forest-labs/flux-2-dev"), client.parseCloudflareImageModels(raw))
    }

    @Test
    fun fallsBackToIdField() {
        val raw = """{"result":[{"id":"@cf/qwen/qwen3.8-27b","availability":["public"]}],"success":true}"""

        assertEquals(listOf("@cf/qwen/qwen3.8-27b"), client.parseCloudflareImageModels(raw))
    }

    @Test
    fun dropsNonCloudflareAndDuplicates() {
        val raw = """
            {"result":[
              {"name":"openai/gpt-oss-120b"},
              {"name":"@cf/black-forest-labs/flux-2-klein-4b"},
              {"name":"@cf/black-forest-labs/flux-2-klein-4b"},
              {"name":"  @cf/black-forest-labs/flux-2-dev  "}
            ]}
        """.trimIndent()

        assertEquals(
            listOf("@cf/black-forest-labs/flux-2-klein-4b", "@cf/black-forest-labs/flux-2-dev"),
            client.parseCloudflareImageModels(raw)
        )
    }

    @Test
    fun handlesBrokenJsonAndEmptyResult() {
        assertTrue(client.parseCloudflareImageModels("not json").isEmpty())
        assertTrue(client.parseCloudflareImageModels("""{"result":null}""").isEmpty())
        assertTrue(client.parseCloudflareImageModels("""{"success":false}""").isEmpty())
    }
}
