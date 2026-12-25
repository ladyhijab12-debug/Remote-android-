package com.remote.cheques

import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ChequeReaderTest {

    private val server = MockWebServer().apply { start() }
    private val reader = ChequeReader(server.url("/v1/messages"))

    @After fun stop() = server.shutdown()

    private fun message(stop: String, text: String) = JSONObject()
        .put("stop_reason", stop)
        .put("content", org.json.JSONArray()
            .put(JSONObject().put("type", "thinking").put("thinking", ""))
            .put(JSONObject().put("type", "text").put("text", text)))
        .toString()

    private fun failure(response: MockResponse): String {
        server.enqueue(response)
        return assertThrows(ChequeReader.Failure::class.java) { reader.read("AAAA", "sk-ant-x") }.code
    }

    @Test fun `returns the cheques and sends photo and key`() {
        server.enqueue(MockResponse().setBody(message("end_turn", """{"cheques":[{"name":"MME TEST","amount_figures":10000}]}""")))
        val cheques = reader.read("AAAA", "sk-ant-x")
        assertEquals(1, cheques.length())
        assertEquals("MME TEST", cheques.getJSONObject(0).getString("name"))

        val sent = server.takeRequest()
        assertEquals("sk-ant-x", sent.getHeader("x-api-key"))
        assertEquals("2023-06-01", sent.getHeader("anthropic-version"))
        val body = JSONObject(sent.body.readUtf8())
        val content = body.getJSONArray("messages").getJSONObject(0).getJSONArray("content")
        assertEquals("AAAA", content.getJSONObject(0).getJSONObject("source").getString("data"))
        assertEquals("json_schema", body.getJSONObject("output_config").getJSONObject("format").getString("type"))
    }

    @Test fun `an answer that may be cut short is never accepted`() {
        for (stop in listOf("max_tokens", "refusal", "schema_enforcement_failed"))
            assertEquals("unreadable", failure(MockResponse().setBody(message(stop, """{"cheques":[]}"""))))
        assertEquals("unreadable", failure(MockResponse().setBody("not json")))
    }

    @Test fun `each error has its own code`() {
        val codes = mapOf(400 to "rejected", 401 to "bad_key", 402 to "no_credit", 429 to "rate_limited", 529 to "busy", 500 to "busy")
        for ((status, code) in codes) assertEquals(code, failure(MockResponse().setResponseCode(status)))
    }

    @Test fun `a lost connection is reported as offline`() {
        assertEquals("offline", failure(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START)))
    }

    @Test fun `the key does not follow a redirect`() {
        failure(MockResponse().setResponseCode(302).setHeader("Location", server.url("/elsewhere")))
        assertEquals(1, server.requestCount)
    }
}
