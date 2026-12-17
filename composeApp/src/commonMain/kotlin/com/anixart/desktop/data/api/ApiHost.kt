package com.anixart.desktop.data.api

import com.anixart.desktop.data.session.AppSettings
import io.ktor.client.*
import io.ktor.client.plugins.*
import io.ktor.client.request.*
import io.ktor.client.statement.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

object ApiHost {
    const val MAIN = "https://api.anixart.tv"

    private val ALTERNATIVES = listOf(
        "https://api-s2.anixsekai.com",
        "https://api-s.anixsekai.com",
        "https://api.anixsekai.com"
    )

    val isAlternative: Boolean get() = AppSettings.data.altApiUrl in ALTERNATIVES

    val current: String get() = AppSettings.data.altApiUrl?.takeIf { it in ALTERNATIVES } ?: MAIN

    suspend fun enableAlternative(): Boolean {
        val found = firstAlive() ?: return false
        AppSettings.update { it.copy(altApiUrl = found) }
        return true
    }

    fun disableAlternative() = AppSettings.update { it.copy(altApiUrl = null) }

    private suspend fun firstAlive(): String? = HttpClient {
        expectSuccess = false
        install(HttpTimeout) {
            requestTimeoutMillis = 8_000
            connectTimeoutMillis = 8_000
        }
    }.use { client ->
        coroutineScope {
            val checks = ALTERNATIVES.map { url -> url to async { isAlive(client, url) } }
            val found = checks.firstOrNull { it.second.await() }?.first
            checks.forEach { it.second.cancel() }
            found
        }
    }

    private suspend fun isAlive(client: HttpClient, url: String): Boolean = try {
        val r = client.get("$url/release/1")
        r.status.value == 200 && r.bodyAsText().trimStart().startsWith("{\"code\"")
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        println("[API] $url недоступен: ${e::class.simpleName}")
        false
    }
}
