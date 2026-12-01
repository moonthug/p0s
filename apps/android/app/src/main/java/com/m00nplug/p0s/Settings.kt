package com.m00nplug.p0s

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

class Settings(private val store: DataStore<Preferences>) {
  val serverUrl: Flow<String> = store.data.map { it[SERVER_URL] ?: DEFAULT_SERVER_URL }

  suspend fun currentServerUrl(): String {
    return serverUrl.first()
  }

  suspend fun setServerUrl(url: String) {
    store.edit { it[SERVER_URL] = url.trim().trimEnd('/') }
  }

  companion object {
    /** The nginx container's plain-HTTP port, which proxies /api to the API (see docker-compose.yml). */
    const val DEFAULT_SERVER_URL = "http://berry.local:8080/api"

    private val SERVER_URL = stringPreferencesKey("server_url")
  }
}
