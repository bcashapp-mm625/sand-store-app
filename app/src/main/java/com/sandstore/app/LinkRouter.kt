package com.sandstore.app

import java.net.URI

/* Decides where a link opens: store pages stay in the WebView, everything
   else (wa.me, tel:, mailto:, intent:, other sites) opens in an outside app. */
object LinkRouter {
    val STORE_HOSTS = setOf("sand-store.vercel.app")
    private val EXTERNAL_SCHEMES = listOf("tel:", "mailto:", "sms:", "intent:", "market:", "whatsapp:", "viber:")

    fun isStoreUrl(url: String): Boolean {
        val host = try { URI(url).host?.lowercase() } catch (e: Exception) { null } ?: return false
        return STORE_HOSTS.contains(host)
    }

    fun shouldOpenExternally(url: String): Boolean {
        val u = url.lowercase()
        if (EXTERNAL_SCHEMES.any { u.startsWith(it) }) return true
        if (u.startsWith("http://") || u.startsWith("https://")) return !isStoreUrl(url)
        return false
    }
}
