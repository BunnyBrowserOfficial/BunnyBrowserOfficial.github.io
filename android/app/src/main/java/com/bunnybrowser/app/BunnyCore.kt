
package com.bunnybrowser.app

import android.net.Uri
import java.util.Locale

object BunnyCore {

    val isLoaded: Boolean = runCatching {
        System.loadLibrary("bunny_core")
        true
    }.getOrDefault(false)

    fun normalizeUrl(input: String): String {
        val value = input.trim()

        if (value.isBlank()) return "https://www.google.com"

        if (value.matches(Regex("^[a-zA-Z][a-zA-Z0-9+.-]*://.*"))) {
            return value
        }

        if (value.startsWith("about:") ||
            value.startsWith("file:") ||
            value.startsWith("data:")) {
            return value
        }

        if (value.contains(" ") ||
            !value.contains(".") ||
            value.startsWith("localhost")) {
            return "https://www.google.com/search?q=" +
                Uri.encode(value)
        }

        return "https://$value"
    }

    fun isBlocked(host: String): Boolean {
        val domain = host.lowercase(Locale.ROOT)
            .removePrefix("www.")

        if (domain.isBlank()) return false

        return blockedDomains.any {
            domain == it || domain.endsWith(".$it")
        }
    }

    private val blockedDomains = setOf(
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "googletagmanager.com",
        "adnxs.com",
        "adform.net",
        "adsrvr.org",
        "advertising.com",
        "taboola.com",
        "outbrain.com",
        "popads.net",
        "popcash.net",
        "adsterra.com",
        "exoclick.com",
        "scorecardresearch.com",
        "quantserve.com"
    )
}
