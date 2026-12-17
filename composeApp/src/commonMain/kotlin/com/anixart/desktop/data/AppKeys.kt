package com.anixart.desktop.data

import java.util.Properties

object AppKeys {
    private val values: Properties by lazy {
        Properties().apply {
            AppKeys::class.java.getResourceAsStream("/secrets.properties")?.use { load(it) }
        }
    }

    val kodik: String? get() = key("kodik.token")
    val studioMir: String? get() = key("studiomir.apikey")
    val vkClientId: String? get() = key("vk.client_id")
    val vkClientSecret: String? get() = key("vk.client_secret")
    val telegramClientId: String? get() = key("telegram.client_id")
    val telegramRedirectUri: String? get() = key("telegram.redirect_uri")

    private fun key(name: String): String? =
        values.getProperty(name)?.trim()?.takeIf { it.isNotEmpty() }
            .also { if (it == null) println("[Keys] нет ключа $name в secrets.properties") }
}
