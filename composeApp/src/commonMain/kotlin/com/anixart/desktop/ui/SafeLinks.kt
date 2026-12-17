package com.anixart.desktop.ui

import androidx.compose.ui.platform.UriHandler
import java.net.URI

object SafeLinks {
    fun isSafe(url: String?): Boolean {
        val uri = runCatching { URI(url?.trim() ?: return false) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase() ?: return false
        return (scheme == "http" || scheme == "https") && !uri.host.isNullOrBlank()
    }
}

class SafeUriHandler(private val system: UriHandler) : UriHandler {
    override fun openUri(uri: String) {
        if (SafeLinks.isSafe(uri)) {
            system.openUri(uri.trim())
        } else {
            println("[Links] заблокирована ссылка со схемой ${uri.substringBefore(':').take(20)}")
        }
    }
}
