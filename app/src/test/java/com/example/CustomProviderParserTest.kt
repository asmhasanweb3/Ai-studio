package com.example

import com.example.data.CustomProviderProtocolParser
import com.example.model.ProviderProtocol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomProviderParserTest {

    @Test
    fun validateHttpsBaseUrl_acceptsHttpsAndTrimsTrailingSlash() {
        val result = CustomProviderProtocolParser.validateHttpsBaseUrl("  https://api.openai.com/v1/  ")
        assertTrue(result.isSuccess)
        assertEquals("https://api.openai.com/v1", result.getOrNull())
    }

    @Test
    fun validateHttpsBaseUrl_rejectsBlankHttpAndMalformedUrls() {
        assertTrue(CustomProviderProtocolParser.validateHttpsBaseUrl("").isFailure)
        assertTrue(CustomProviderProtocolParser.validateHttpsBaseUrl("   ").isFailure)
        assertTrue(CustomProviderProtocolParser.validateHttpsBaseUrl("http://api.openai.com/v1").isFailure)
        assertTrue(CustomProviderProtocolParser.validateHttpsBaseUrl("https://").isFailure)
        assertTrue(CustomProviderProtocolParser.validateHttpsBaseUrl("not a url").isFailure)
    }

    @Test
    fun resolveEndpointUrl_normalizesOpenAiCompatibleUrls() {
        assertEquals(
            "https://api.openai.com/v1/chat/completions",
            CustomProviderProtocolParser.resolveEndpointUrl(
                "https://api.openai.com/v1",
                ProviderProtocol.OPENAI_COMPATIBLE
            )
        )
        assertEquals(
            "https://openrouter.ai/api/v1/chat/completions",
            CustomProviderProtocolParser.resolveEndpointUrl(
                "https://openrouter.ai/api/v1/",
                ProviderProtocol.OPENAI_COMPATIBLE
            )
        )
        assertEquals(
            "https://api.groq.com/openai/v1/chat/completions",
            CustomProviderProtocolParser.resolveEndpointUrl(
                "https://api.groq.com/openai/v1",
                ProviderProtocol.OPENAI_COMPATIBLE
            )
        )
        assertEquals(
            "https://generativelanguage.googleapis.com/v1beta/openai/chat/completions",
            CustomProviderProtocolParser.resolveEndpointUrl(
                "https://generativelanguage.googleapis.com/v1beta/openai",
                ProviderProtocol.OPENAI_COMPATIBLE
            )
        )
        assertEquals(
            "https://custom.example.com/v1/chat/completions",
            CustomProviderProtocolParser.resolveEndpointUrl(
                "https://custom.example.com",
                ProviderProtocol.OPENAI_COMPATIBLE
            )
        )
        assertEquals(
            "https://custom.example.com/proxy/v1/chat/completions",
            CustomProviderProtocolParser.resolveEndpointUrl(
                "https://custom.example.com/proxy/v1/chat/completions",
                ProviderProtocol.OPENAI_COMPATIBLE
            )
        )
    }

    @Test
    fun resolveEndpointUrl_normalizesAnthropicUrls() {
        assertEquals(
            "https://api.anthropic.com/v1/messages",
            CustomProviderProtocolParser.resolveEndpointUrl(
                "https://api.anthropic.com",
                ProviderProtocol.ANTHROPIC
            )
        )
        assertEquals(
            "https://api.anthropic.com/v1/messages",
            CustomProviderProtocolParser.resolveEndpointUrl(
                "https://api.anthropic.com/v1/",
                ProviderProtocol.ANTHROPIC
            )
        )
        assertEquals(
            "https://proxy.example.com/v1/messages",
            CustomProviderProtocolParser.resolveEndpointUrl(
                "https://proxy.example.com/v1/messages",
                ProviderProtocol.ANTHROPIC
            )
        )
    }
}
