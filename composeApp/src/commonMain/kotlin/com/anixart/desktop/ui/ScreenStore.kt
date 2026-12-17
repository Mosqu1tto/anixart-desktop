package com.anixart.desktop.ui

import androidx.compose.runtime.*
import kotlinx.coroutines.CoroutineScope

class ScreenStore {
    private class Entry(val keys: List<Any?>, val value: Any?)
    private val entries = HashMap<String, Entry>()

    var version by mutableStateOf(0)
        private set

    @Suppress("UNCHECKED_CAST")
    fun <T> getOrPut(name: String, keys: List<Any?>, init: () -> T): T {
        entries[name]?.let { if (it.keys == keys) return it.value as T }
        return init().also { entries[name] = Entry(keys, it) }
    }

    fun reset(vararg keep: String) {
        entries.keys.retainAll(keep.toSet())
        version++
    }
}

class ScreenStores {
    private val stores = HashMap<Pair<Int, Any>, ScreenStore>()

    fun of(depth: Int, key: Any): ScreenStore = stores.getOrPut(depth to key) { ScreenStore() }

    fun resetRoots() = stores.filterKeys { it.first == 0 }.values.forEach { it.reset() }

    fun resetPages(key: Any, vararg keep: String) = stores.filterKeys { it.second == key }.values.forEach { it.reset(*keep) }

    fun prune(depth: Int, key: Any) {
        stores.keys.retainAll { (d, k) -> d == 0 || d < depth || (d == depth && k == key) }
    }
}

val LocalScreenStore = staticCompositionLocalOf { ScreenStore() }

@Composable
fun <T> rememberInScreen(name: String, vararg keys: Any?, init: () -> T): T {
    val store = LocalScreenStore.current
    return remember(store, store.version, name, *keys) { store.getOrPut(name, keys.toList(), init) }
}

@Composable
fun LaunchedInScreen(
    name: String,
    vararg keys: Any?,
    api: com.anixart.desktop.data.api.AnixartApiClient? = null,
    block: suspend CoroutineScope.() -> Unit
) {
    val store = LocalScreenStore.current
    val done = rememberInScreen("effect:$name") { arrayOfNulls<List<Any?>>(1) }
    LaunchedEffect(store, store.version, *keys) {
        val now = keys.toList()
        if (done[0] == now) return@LaunchedEffect
        api?.clearError()
        block()
        done[0] = if (api?.lastError == null) now else null
    }
}
