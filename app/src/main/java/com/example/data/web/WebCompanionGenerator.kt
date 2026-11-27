package com.example.data.web

import android.content.Context

object WebCompanionGenerator {

    fun buildHtml(context: Context, defaultClientId: String): String {
        val safeClientId = defaultClientId
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("<", "")
            .replace(">", "")
        val template = context.assets.open("nivia_pc_web.html").bufferedReader().use { it.readText() }
        return template.replace("__DEFAULT_CLIENT_ID__", safeClientId)
    }
}
