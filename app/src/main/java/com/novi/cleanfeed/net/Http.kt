package com.novi.cleanfeed.net

import android.webkit.CookieManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

const val DESKTOP_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

/** 和 WebView 共用 Cookie：在网页里登录一次，接口请求就带上登录态。 */
object WebCookieJar : CookieJar {
    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        val cm = CookieManager.getInstance()
        cookies.forEach { cm.setCookie(url.toString(), it.toString()) }
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val raw = CookieManager.getInstance().getCookie(url.toString()) ?: return emptyList()
        return raw.split(";").mapNotNull { part ->
            val kv = part.trim()
            val i = kv.indexOf('=')
            if (i <= 0) null else Cookie.Builder().name(kv.substring(0, i)).value(kv.substring(i + 1)).domain(url.host).path("/").build()
        }
    }
}

object Http {
    val client: OkHttpClient = OkHttpClient.Builder()
        .cookieJar(WebCookieJar)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    fun cookie(url: String, name: String): String? {
        val raw = CookieManager.getInstance().getCookie(url) ?: return null
        return raw.split(";").map { it.trim() }.firstOrNull { it.startsWith("$name=") }?.substringAfter("=")
    }

    /** 发 POST/PUT（表单或 JSON 正文），返回 JSON。 */
    suspend fun send(method: String, url: String, body: String, contentType: String, headers: Map<String, String> = emptyMap()): JSONObject = withContext(Dispatchers.IO) {
        val b = Request.Builder().url(url).method(method, body.toRequestBody(contentType.toMediaType()))
        headers.forEach { (k, v) -> b.header(k, v) }
        client.newCall(b.build()).execute().use { resp ->
            val text = resp.body?.string() ?: ""
            try { JSONObject(text.ifBlank { "{}" }) } catch (e: Exception) { throw RuntimeException("HTTP ${resp.code}: ${text.take(120)}") }
        }
    }

    suspend fun getBytes(url: String, headers: Map<String, String> = emptyMap()): ByteArray = withContext(Dispatchers.IO) {
        val b = Request.Builder().url(url)
        headers.forEach { (k, v) -> b.header(k, v) }
        client.newCall(b.build()).execute().use { it.body?.bytes() ?: ByteArray(0) }
    }

    suspend fun getJson(url: String, headers: Map<String, String> = emptyMap()): JSONObject = withContext(Dispatchers.IO) {
        val b = Request.Builder().url(url)
        headers.forEach { (k, v) -> b.header(k, v) }
        client.newCall(b.build()).execute().use { resp ->
            val body = resp.body?.string() ?: ""
            try { JSONObject(body) } catch (e: Exception) { throw RuntimeException("HTTP ${resp.code}: ${body.take(120)}") }
        }
    }
}
