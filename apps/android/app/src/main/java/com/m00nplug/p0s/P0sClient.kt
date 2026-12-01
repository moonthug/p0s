package com.m00nplug.p0s

import java.io.IOException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody

/** The p0s HTTP API, as much of it as the app needs. [baseUrl] is read per call, so a settings change applies at once. */
class P0sClient(private val http: OkHttpClient, private val baseUrl: suspend () -> String) {
  private val json = Json { ignoreUnknownKeys = true }

  suspend fun status(): StatusResponse {
    return json.decodeFromString(send("status"))
  }

  /** The receipt as SVG, rendered by the server exactly as it would print. */
  suspend fun preview(doc: String): String {
    return send("preview", docBody(doc))
  }

  suspend fun print(doc: String): Job {
    return json.decodeFromString(send("print", docBody(doc)))
  }

  /** Text printed as typed, unless a server module recognises it (e.g. BeerXML becomes a recipe card). */
  suspend fun printText(text: String): Job {
    return json.decodeFromString(send("print/text", textBody(text)))
  }

  suspend fun previewText(text: String): String {
    return send("preview/text", textBody(text))
  }

  /** [force] prints images longer than the server's ~25 cm guard; the app shows their length in the preview first. */
  suspend fun printImage(image: ByteArray, mimeType: String, force: Boolean = true): Job {
    return json.decodeFromString(send("print/image", imageBody(image, mimeType, force)))
  }

  suspend fun previewImage(image: ByteArray, mimeType: String): ImagePreview {
    return json.decodeFromString(send("preview/image", imageBody(image, mimeType, force = false)))
  }

  suspend fun job(id: String): Job {
    return json.decodeFromString(send("jobs/$id"))
  }

  /** Polls until the job leaves the queue or [timeout] passes; returns its last known state either way. */
  suspend fun awaitJob(queued: Job, timeout: Duration = 20.seconds): Job {
    var current = queued

    withTimeoutOrNull(timeout) {
      while (current.isPending) {
        delay(1.seconds)
        current = job(current.id)
      }
    }

    return current
  }

  private fun docBody(doc: String): RequestBody {
    return buildJsonObject { put("doc", doc) }.toString().toRequestBody(JSON)
  }

  private fun textBody(text: String): RequestBody {
    return buildJsonObject { put("text", text) }.toString().toRequestBody(JSON)
  }

  private fun imageBody(image: ByteArray, mimeType: String, force: Boolean): RequestBody {
    return MultipartBody.Builder()
      .setType(MultipartBody.FORM)
      .addFormDataPart("image", "image", image.toRequestBody(mimeType.toMediaType()))
      .addFormDataPart("mode", "auto")
      .addFormDataPart("force", force.toString())
      .build()
  }

  private suspend fun send(path: String, body: RequestBody? = null): String {
    val base = baseUrl().trimEnd('/')
    val url = "$base/$path".toHttpUrlOrNull() ?: throw P0sException("\"$base\" isn't a valid server URL")
    val request = Request.Builder().url(url).apply { if (body != null) post(body) }.build()

    return withContext(Dispatchers.IO) {
      try {
        http.newCall(request).execute().use { response ->
          val text = response.body?.string().orEmpty()

          if (!response.isSuccessful) {
            throw P0sException(errorMessage(text) ?: "HTTP ${response.code} from $base")
          }

          text
        }
      } catch (e: IOException) {
        throw P0sException("Can't reach p0s at $base: ${e.message}", e)
      }
    }
  }

  private fun errorMessage(body: String): String? {
    return runCatching { json.decodeFromString<ApiError>(body).error }.getOrNull()
  }

  private companion object {
    val JSON = "application/json".toMediaType()
  }
}
