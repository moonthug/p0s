package com.m00nplug.p0s

import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class P0sClientTest {
  private lateinit var server: MockWebServer
  private lateinit var client: P0sClient

  @Before
  fun setUp() {
    server = MockWebServer()
    server.start()

    val base = server.url("/api/").toString()
    client = P0sClient(OkHttpClient()) { base }
  }

  @After
  fun tearDown() {
    server.shutdown()
  }

  @Test
  fun `posts the document as JSON and reads the queued job`() = runTest {
    server.enqueue(json(202, """{"id":"j1","kind":"receiptline","status":"queued","source":"x","error":null}"""))

    val job = client.print("{align:left}\nhi")
    val request = server.takeRequest()

    assertEquals("j1", job.id)
    assertEquals("/api/print", request.path)
    assertEquals("""{"doc":"{align:left}\nhi"}""", request.body.readUtf8())
  }

  @Test
  fun `surfaces the server's error message`() {
    server.enqueue(json(400, """{"error":"doc: Too small"}"""))

    val e = assertThrows(P0sException::class.java) { runTest { client.print("") } }

    assertEquals("doc: Too small", e.message)
  }

  // Real time: runTest's virtual clock would race the timeout past the real HTTP calls.
  @Test
  fun `polls until the job has printed`() = runBlocking {
    server.enqueue(json(200, """{"id":"j1","status":"printing"}"""))
    server.enqueue(json(200, """{"id":"j1","status":"printed"}"""))

    val job = client.awaitJob(Job("j1", "queued"), timeout = 30.seconds)

    assertEquals("printed", job.status)
    assertEquals("/api/jobs/j1", server.takeRequest().path)
  }

  @Test
  fun `uploads images as multipart`() = runTest {
    server.enqueue(json(202, """{"id":"j2","status":"queued"}"""))

    client.printImage(byteArrayOf(1, 2, 3), "image/png")
    val request = server.takeRequest()

    assertEquals("/api/print/image", request.path)
    assertTrue(request.getHeader("Content-Type")!!.startsWith("multipart/form-data"))
  }

  @Test
  fun `sends files' text to the text endpoint, where modules can convert it`() = runTest {
    server.enqueue(json(202, """{"id":"j3","status":"queued"}"""))

    client.printText("<RECIPES/>")
    val request = server.takeRequest()

    assertEquals("/api/print/text", request.path)
    assertEquals("""{"text":"<RECIPES/>"}""", request.body.readUtf8())
  }

  @Test
  fun `previews images without forcing, and prints them forced`() = runTest {
    server.enqueue(json(200, """{"svg":"<svg/>","mode":"line","lengthCm":2.4,"tooLong":false}"""))
    server.enqueue(json(202, """{"id":"j4","status":"queued"}"""))

    val preview = client.previewImage(byteArrayOf(1), "image/svg+xml")
    val previewBody = server.takeRequest().body.readUtf8()
    client.printImage(byteArrayOf(1), "image/svg+xml")
    val printBody = server.takeRequest().body.readUtf8()

    assertEquals(2.4, preview.lengthCm, 0.0)
    assertTrue(previewBody.contains("name=\"force\"\r\nContent-Length: 5\r\n\r\nfalse"))
    assertTrue(printBody.contains("name=\"force\"\r\nContent-Length: 4\r\n\r\ntrue"))
  }

  @Test
  fun `explains an unreachable server`() {
    server.shutdown()

    val e = assertThrows(P0sException::class.java) { runTest { client.status() } }

    assertTrue(e.message!!.startsWith("Can't reach p0s"))
  }

  private fun json(code: Int, body: String): MockResponse {
    return MockResponse().setResponseCode(code).setHeader("Content-Type", "application/json").setBody(body)
  }
}
