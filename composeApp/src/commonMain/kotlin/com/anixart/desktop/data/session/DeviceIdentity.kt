package com.anixart.desktop.data.session

import kotlin.random.Random

object DeviceIdentity {
    private const val MAX_LEN = 64

    private val POOL = listOf(
        "Pixel 8",
        "Pixel Tablet",
        "Redmi Pad SE",
        "Xiaomi Pad 6",
        "SM-X700",
        "Lenovo Tab P12",
        "Xiaomi 13 Pro",
        "SM-S918B",
        "Galaxy S23",
        "Redmi Note 12",
        "OnePlus 11",
        "vivo X90",
        "SM-A546E",
        "POCO X5 Pro"
    )

    fun name(): String {
        val saved = AppSettings.data.qrDeviceName.trim()
        if (saved.isNotEmpty()) return sanitize(saved)
        val picked = POOL.random(Random.Default)
        AppSettings.update { it.copy(qrDeviceName = picked) }
        return picked
    }

    private fun sanitize(s: String): String {
        val clean = s.filter { it.code in 32..126 }
        return clean.take(MAX_LEN).ifEmpty { POOL.first() }
    }
}
