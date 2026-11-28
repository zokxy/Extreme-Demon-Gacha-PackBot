package com.dgbot

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

data class Resp(val code: Int, val json: JSONObject?, val text: String)

object Net {
    const val BASE = "https://demongacha.com"
    private var cachedUa: String? = null

    fun ua(ctx: Context): String {
        cachedUa?.let { return it }
        //дс и CF режут "; wv" в User-Agent
        return WebSettings.getDefaultUserAgent(ctx).replace("; wv", "").also { cachedUa = it }
    }

    fun get(ctx: Context, path: String) = call(ctx, "GET", path, null)

    fun post(ctx: Context, path: String, body: JSONObject) = call(ctx, "POST", path, body.toString())

    private fun call(ctx: Context, method: String, path: String, body: String?): Resp {
        val cm = CookieManager.getInstance()
        val conn = (URL(BASE + path).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 15_000
            readTimeout = 20_000
            instanceFollowRedirects = false
            setRequestProperty("User-Agent", ua(ctx))
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Origin", BASE)
            setRequestProperty("Referer", "$BASE/")
            cm.getCookie(BASE)?.let { setRequestProperty("Cookie", it) }
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
        }

        return try {
            if (body != null) {
                conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val code = conn.responseCode
            conn.headerFields["Set-Cookie"]?.forEach { cm.setCookie(BASE, it) }
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            val json = runCatching { if (text.startsWith("{")) JSONObject(text) else null }.getOrNull()
            Resp(code, json, text)
        } finally {
            conn.disconnect()
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun refreshCloudflare(ctx: Context) {
        val latch = CountDownLatch(1)
        val main = Handler(Looper.getMainLooper())
        main.post {
            val wv = runCatching { WebView(ctx.applicationContext) }.getOrNull()
            if (wv == null) {
                latch.countDown()
                return@post
            }
            var done = false
            fun finish() {
                if (done) return
                done = true
                runCatching {
                    CookieManager.getInstance().flush()
                    wv.stopLoading()
                    wv.destroy()
                }
                latch.countDown()
            }

            wv.settings.javaScriptEnabled = true
            wv.settings.domStorageEnabled = true
            wv.settings.userAgentString = ua(ctx)
            wv.webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    main.postDelayed({ finish() }, 2_500)
                }
            }
            wv.loadUrl("$BASE/api/packs")
            main.postDelayed({ finish() }, 8_000)
        }
        latch.await(10, TimeUnit.SECONDS)
    }
}
