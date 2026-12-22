package com.example.c001apk.logic.network

// API19 移植：okhttp 3.14.9 无 Kotlin 扩展 toHttpUrlOrNull，改用 HttpUrl.parse
import okhttp3.HttpUrl

internal object AccountCallback {
    fun codeFrom(url: String): String? {
        val uri = HttpUrl.parse(url) ?: return null
        // API19 移植：okhttp 3.14.9 的 HttpUrl 是 Java getter 方法，不能按 4.x Kotlin 属性访问
        if (!uri.isHttps || uri.host() != "account.coolapk.com" || uri.port() != 443 ||
            uri.username().isNotEmpty() || uri.password().isNotEmpty() || uri.encodedPath() != "/auth/callback") return null
        if (uri.queryParameterValues("ac").singleOrNull() != "access_token") return null
        return uri.queryParameterValues("code").singleOrNull()?.takeIf {
            it.isNotBlank() && it.length <= 4096 && it.none(Char::isISOControl)
        }
    }
}
