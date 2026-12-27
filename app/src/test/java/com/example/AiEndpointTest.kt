package com.example

import com.example.quizapp.data.ai.AiEndpoint
import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AiEndpointTest {

    private fun request(key: String) = Request.Builder()
        .url("https://api.openai.com/v1/chat/completions")
        .addHeader("Authorization", "Bearer $key")
        .build()

    @Test
    fun `custom address replaces the provider address`() {
        val result = AiEndpoint.rewrite(request("secret"), "http://192.168.1.5:11434/v1/")
        assertEquals("http://192.168.1.5:11434/v1/chat/completions", result.url.toString())
        assertEquals("Bearer secret", result.header("Authorization"))
    }

    @Test
    fun `placeholder key is not sent`() {
        val result = AiEndpoint.rewrite(request(AiEndpoint.NO_KEY), "http://localhost:1234/v1")
        assertNull(result.header("Authorization"))
    }
}
