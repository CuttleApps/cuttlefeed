package io.github.shoalapps.blobfish.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** The episodes to play after this one, by their articles' keys. Kept on the phone, so they're still there tomorrow. */
class UpNext(saved: String?, private val keep: (String) -> Unit) {
    private val _keys = MutableStateFlow(saved?.let { runCatching { Json.decodeFromString<List<String>>(it) }.getOrNull() }.orEmpty())
    val keys: StateFlow<List<String>> = _keys

    fun set(to: List<String>) {
        val each = to.distinct()
        if (each == _keys.value) return
        _keys.value = each
        keep(Json.encodeToString(each))
    }

    fun add(key: String) = set(_keys.value + key)
    fun remove(key: String) = set(_keys.value - key)

    /** One place sooner. */
    fun up(key: String) {
        val at = _keys.value.indexOf(key)
        if (at > 0) set(_keys.value.toMutableList().apply { add(at - 1, removeAt(at)) })
    }
}
