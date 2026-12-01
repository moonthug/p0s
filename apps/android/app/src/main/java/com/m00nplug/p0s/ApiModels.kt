package com.m00nplug.p0s

import kotlinx.serialization.Serializable

// The subset of @p0s/shared's response shapes the app reads; unknown fields are ignored.

@Serializable
data class Job(val id: String, val status: String, val error: String? = null) {
  val isPending: Boolean
    get() = status == "queued" || status == "printing"
}

@Serializable
data class PrinterStatus(
  val connected: Boolean,
  val online: Boolean,
  val coverOpen: Boolean,
  val paperNearEnd: Boolean,
  val paperOut: Boolean,
  val error: Boolean,
) {
  /** Same order as `notReadyReason` in @p0s/shared, in words. */
  fun notReadyReason(): String? {
    return when {
      !connected -> "printer disconnected"
      paperOut -> "out of paper"
      coverOpen -> "cover open"
      error -> "printer error"
      !online -> "printer offline"
      else -> null
    }
  }
}

@Serializable
data class StatusResponse(val printer: PrinterStatus, val waiting: String? = null)

@Serializable
data class ImagePreview(val svg: String, val lengthCm: Double, val tooLong: Boolean)

@Serializable
data class ApiError(val error: String)
