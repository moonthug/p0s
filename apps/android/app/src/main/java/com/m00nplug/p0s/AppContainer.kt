package com.m00nplug.p0s

import android.content.Context
import androidx.datastore.preferences.preferencesDataStore
import okhttp3.OkHttpClient

private val Context.dataStore by preferencesDataStore(name = "settings")

/** The composition root: the only place that knows how the app's services are built. */
class AppContainer(context: Context) {
  val settings = Settings(context.dataStore)

  val client = P0sClient(OkHttpClient(), settings::currentServerUrl)
}
