package com.local.carchivexp.data.locations

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class LocationType { SAF, WEBDAV }

/**
 * Local adicionado pelo usuário.
 * - SAF: [uri] é a tree URI concedida pelo seletor de pastas do Android.
 * - WEBDAV: [uri] é a URL base do servidor; [secret] é a senha cifrada ([CredentialCipher]).
 */
data class StorageLocation(
    val id: String,
    val type: LocationType,
    val name: String,
    val uri: String,
    val username: String = "",
    val secret: String = "",
)

object LocationsRepository {
    private lateinit var prefs: SharedPreferences
    lateinit var appContext: Context
        private set

    private val _locations = MutableStateFlow<List<StorageLocation>>(emptyList())
    val locations: StateFlow<List<StorageLocation>> = _locations.asStateFlow()

    fun init(context: Context) {
        if (::prefs.isInitialized) return
        appContext = context.applicationContext
        prefs = appContext.getSharedPreferences("locations", Context.MODE_PRIVATE)
        _locations.value = load()
    }

    fun find(id: String): StorageLocation? = _locations.value.firstOrNull { it.id == id }

    fun newId(): String = UUID.randomUUID().toString().replace("-", "").take(10)

    fun add(location: StorageLocation) {
        _locations.value = _locations.value.filterNot { it.id == location.id } + location
        save()
    }

    fun remove(id: String) {
        _locations.value = _locations.value.filterNot { it.id == id }
        save()
    }

    fun password(location: StorageLocation): String = CredentialCipher.decrypt(location.secret)

    private fun load(): List<StorageLocation> = runCatching {
        val arr = JSONArray(prefs.getString("items", "[]"))
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            StorageLocation(
                id = o.getString("id"),
                type = LocationType.valueOf(o.getString("type")),
                name = o.getString("name"),
                uri = o.getString("uri"),
                username = o.optString("username"),
                secret = o.optString("secret"),
            )
        }
    }.getOrDefault(emptyList())

    private fun save() {
        val arr = JSONArray()
        _locations.value.forEach { l ->
            arr.put(
                JSONObject()
                    .put("id", l.id).put("type", l.type.name).put("name", l.name)
                    .put("uri", l.uri).put("username", l.username).put("secret", l.secret)
            )
        }
        prefs.edit().putString("items", arr.toString()).apply()
    }
}
