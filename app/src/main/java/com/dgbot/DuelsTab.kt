package com.dgbot

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView

class DuelsTab(private val ctx: Context) {
    private val density = ctx.resources.displayMetrics.density
    private var loaded = false
    private val progressBar: ProgressBar
    private val webView: WebView
    val view: LinearLayout

    init {
        view = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0F1117"))
        }

        val topBar = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.parseColor("#141821"))
            setPadding(dp(12), dp(8), dp(12), dp(8))
        }

        topBar.addView(barBtn("←") { if (webView.canGoBack()) webView.goBack() })
        topBar.addView(TextView(ctx).apply {
            text = "Дуэли"
            textSize = 16f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            setPadding(dp(10), 0, dp(10), 0)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        topBar.addView(barBtn("В лобби") { webView.loadUrl(DUELS_URL) })
        topBar.addView(barBtn("↻") { webView.reload() })

        progressBar = ProgressBar(ctx, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(3))
        }

        webView = WebView(ctx).apply {
            setBackgroundColor(Color.parseColor("#0F1117"))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.databaseEnabled = true
            settings.userAgentString = Net.ua(ctx)
            val cm = CookieManager.getInstance()
            cm.setAcceptCookie(true)
            cm.setAcceptThirdPartyCookies(this, true)
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(v: WebView, req: WebResourceRequest): Boolean = false
                override fun onPageFinished(v: WebView, url: String?) {
                    cm.flush()
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(v: WebView, newProgress: Int) {
                    progressBar.progress = newProgress
                    progressBar.visibility = if (newProgress in 1..99) View.VISIBLE else View.GONE
                }
            }
        }

        view.addView(topBar)
        view.addView(progressBar)
        view.addView(webView)
    }

    fun ensureLoaded() {
        if (loaded) return
        loaded = true
        webView.loadUrl(DUELS_URL)
    }

    fun handleBack(): Boolean {
        if (webView.canGoBack()) {
            webView.goBack()
            return true
        }
        return false
    }

    fun destroy() {
        webView.stopLoading()
        webView.destroy()
    }

    private fun barBtn(label: String, onClick: () -> Unit) = TextView(ctx).apply {
        text = label
        textSize = 14f
        setTextColor(Color.parseColor("#60A5FA"))
        setPadding(dp(10), dp(6), dp(10), dp(6))
        setOnClickListener { onClick() }
    }

    private fun dp(v: Int) = (v * density).toInt()

    companion object {
        private const val DUELS_URL = "https://demongacha.com/duels"
    }
}
