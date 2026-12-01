package com.m00nplug.p0s

/** A failure worth showing the user as-is: the server's `{ error }`, or why the server couldn't be reached. */
class P0sException(message: String, cause: Throwable? = null) : Exception(message, cause)
