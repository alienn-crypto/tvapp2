package com.streamtv.app

import android.content.Context
import android.net.Uri
import android.webkit.WebResourceResponse
import java.io.ByteArrayInputStream
import java.util.concurrent.atomic.AtomicInteger

/**
 * Blocks requests to known ad, tracker and pop-up domains.
 *
 * The list lives in assets/adblock_hosts.txt. It accepts plain domains
 * ("doubleclick.net") and hosts-file lines ("0.0.0.0 doubleclick.net"),
 * so you can drop in a big public hosts list to block more.
 * A domain also blocks all of its subdomains.
 */
object AdBlocker {

    @Volatile private var hosts: Set<String> = emptySet()
    val blockedOnPage = AtomicInteger(0)

    fun init(context: Context) {
        if (hosts.isNotEmpty()) return
        val app = context.applicationContext
        Thread {
            val set = HashSet<String>()
            try {
                app.assets.open("adblock_hosts.txt").bufferedReader().useLines { lines ->
                    lines.forEach { raw ->
                        val line = raw.substringBefore('#').trim()
                        if (line.isEmpty()) return@forEach
                        val parts = line.split(Regex("\\s+"))
                        val host = if (parts.size >= 2 &&
                            (parts[0] == "0.0.0.0" || parts[0] == "127.0.0.1")) parts[1] else parts[0]
                        if (host.contains('.') && host != "localhost") set.add(host.lowercase())
                    }
                }
            } catch (_: Exception) { }
            hosts = set
        }.start()
    }

    fun isBlocked(uri: Uri?): Boolean {
        var host = uri?.host?.lowercase() ?: return false
        val list = hosts
        while (true) {
            if (list.contains(host)) return true
            val dot = host.indexOf('.')
            if (dot < 0) return false
            host = host.substring(dot + 1)
            if (!host.contains('.')) return false
        }
    }

    fun emptyResponse(): WebResourceResponse =
        WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
}
