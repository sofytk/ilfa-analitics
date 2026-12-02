package com.sonchasapps.ilfa_analitics

import com.ilfa.llm.OllamaModelSetup
import com.ilfa.llm.OllamaTextGenerationClient
import com.sonchasapps.ilfa_analitics.llm.api.TextGenerationRequest
import com.sonchasapps.ilfa_analitics.llm.api.TextGenerationResult
import com.sonchasapps.ilfa_analitics.llm.api.LocalModelProgress
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.toList
import java.net.InetSocketAddress
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicReference
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class OllamaModelSetupTest {
    @Test
    fun detectsAndPullsOnlyTheConfiguredLocalModel() = runBlocking {
        val pullRequest = AtomicReference("")
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/api/tags") { exchange ->
                respond(
                    exchange,
                    """{"models":[{"name":"${OllamaModelSetup.MODEL_ID}"}]}""",
                )
            }
            createContext("/api/pull") { exchange ->
                pullRequest.set(exchange.requestBody.readBytes().toString(StandardCharsets.UTF_8))
                respond(
                    exchange,
                    """{"status":"downloading","completed":50,"total":100}""" + "\n" +
                        """{"status":"success"}""" + "\n",
                )
            }
            start()
        }
        try {
            val setup = OllamaModelSetup("http://127.0.0.1:${server.address.port}")
            val status = setup.status()
            assertTrue(status.ollamaAvailable)
            assertTrue(status.modelInstalled)

            val progress: List<LocalModelProgress> = setup.download().toList()
            assertEquals(2, progress.size)
            assertEquals(50L, progress.first().completedBytes)
            assertEquals(100L, progress.first().totalBytes)
            assertTrue(pullRequest.get().contains(OllamaModelSetup.MODEL_ID))
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun generationUsesLoopbackAndRedactsContactData() = runBlocking {
        val requestBody = AtomicReference("")
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/api/chat") { exchange ->
                requestBody.set(exchange.requestBody.readBytes().toString(StandardCharsets.UTF_8))
                respond(exchange, """{"message":{"content":"Добрый день! Будем рады вас видеть."}}""")
            }
            start()
        }
        try {
            val client = OllamaTextGenerationClient("http://127.0.0.1:${server.address.port}")
            val result: TextGenerationResult = client.generate(
                TextGenerationRequest(prompt = "Свяжитесь с Иван Иванов, телефон +7 999 123-45-67."),
            )
            assertFalse(result.isFallback)
            assertTrue(result.text.contains("рады"))
            assertFalse(requestBody.get().contains("Иван Иванов"))
            assertFalse(requestBody.get().contains("+7 999 123-45-67"))
        } finally {
            server.stop(0)
        }
    }

    private fun respond(exchange: com.sun.net.httpserver.HttpExchange, body: String) {
        val bytes = body.toByteArray(StandardCharsets.UTF_8)
        exchange.responseHeaders.add("Content-Type", "application/json")
        exchange.sendResponseHeaders(200, bytes.size.toLong())
        exchange.responseBody.use { it.write(bytes) }
    }
}
