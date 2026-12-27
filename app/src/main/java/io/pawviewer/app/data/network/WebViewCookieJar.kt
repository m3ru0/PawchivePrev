package io.pawviewer.app.data.network

import android.webkit.CookieManager
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl

class WebViewCookieJar : CookieJar {
    private val cookieManager: CookieManager?
        get() = runCatching { CookieManager.getInstance() }.getOrNull()

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        val manager = cookieManager ?: return
        val urlStr = url.toString()
        for (cookie in cookies) {
            manager.setCookie(urlStr, cookie.toString())
        }
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val manager = cookieManager ?: return emptyList()
        val rawHeader = manager.getCookie(url.toString()) ?: return emptyList()
        return rawHeader.split(";")
            .mapNotNull { part -> Cookie.parse(url, part.trim()) }
    }

    fun hasSessionCookies(baseUrl: String): Boolean {
        val manager = cookieManager ?: return false
        val cookies = manager.getCookie(baseUrl) ?: return false
        return cookies.isNotBlank() && cookies.contains("=")
    }

    fun clearCookiesForHost() {
        val manager = cookieManager ?: return
        manager.removeAllCookies(null)
        manager.flush()
    }
}
