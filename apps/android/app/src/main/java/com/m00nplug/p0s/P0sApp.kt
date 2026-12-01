package com.m00nplug.p0s

import android.app.Application
import android.content.Context

class P0sApp : Application() {
  lateinit var container: AppContainer
    private set

  override fun onCreate() {
    super.onCreate()
    container = AppContainer(this)
  }
}

val Context.container: AppContainer
  get() = (applicationContext as P0sApp).container
