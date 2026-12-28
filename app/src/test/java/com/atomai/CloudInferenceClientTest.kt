package com.atomai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudInferenceClientTest {
    @Test
    fun appendsVersionPathWhenMissing() {
        assertEquals(
            "https://gateway.example/v1",
            CloudInferenceClient.normalizeBaseUrl("https://gateway.example/")
        )
    }

    @Test
    fun preservesCustomVersionPath() {
        assertEquals(
            "https://gateway.example/proxy/v1",
            CloudInferenceClient.normalizeBaseUrl("https://gateway.example/proxy/v1/")
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsCleartextHttp() {
        CloudInferenceClient.normalizeBaseUrl("http://gateway.example:3001/v1")
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsCredentialsEmbeddedInUrl() {
        CloudInferenceClient.normalizeBaseUrl("https://user:password@gateway.example/v1")
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsUnexpectedApiPath() {
        CloudInferenceClient.normalizeBaseUrl("https://gateway.example/api")
    }

    @Test
    fun acceptsCloudResponseWithinConfiguredLimit() {
        val output = StringBuilder()
        CloudInferenceClient.appendResponseDelta(output, "hello")
        assertEquals("hello", output.toString())
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsCloudResponseThatExceedsConfiguredLimit() {
        val output = StringBuilder("x".repeat(CloudInferenceClient.MAX_RESPONSE_CHARS))
        CloudInferenceClient.appendResponseDelta(output, "overflow")
    }

    @Test
    fun parsesUniqueModelIdsFromOpenAiCatalog() {
        val ids = CloudInferenceClient.parseModelIds(
            """{"data":[{"id":"auto"},{"id":"model-a"},{"id":"model-a"},{"object":"model"}]}"""
        )
        assertEquals(listOf("auto", "model-a"), ids)
        assertTrue(ids.size <= 200)
    }
}
