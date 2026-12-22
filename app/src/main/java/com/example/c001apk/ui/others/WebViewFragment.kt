package com.example.c001apk.ui.others

import android.annotation.SuppressLint
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.net.http.SslError
import android.os.Build.VERSION.SDK_INT
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.SslErrorHandler
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import androidx.fragment.app.Fragment
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import com.example.c001apk.util.PrefManager
import com.example.c001apk.util.SslErrorPrompter
import java.net.URISyntaxException

/**
 * 内嵌 WebView 的 Fragment，用于渲染话题页 / 产品页里 url 为 H5 的 tab
 * （如「活动详情」tab 的 url = https://m.coolapk.com/activity/<name>）。
 * 与 WebViewActivity（:webview 进程）不同，本 Fragment 运行在主进程，
 * 复用默认 WebView 数据目录，不影响 :webview 进程。
 */
class WebViewFragment : Fragment() {

    private val url: String? by lazy { arguments?.getString(ARG_URL) }
    private var webView: WebView? = null

    companion object {
        private const val ARG_URL = "url"

        fun newInstance(url: String): WebViewFragment = WebViewFragment().apply {
            arguments = Bundle().apply { putString(ARG_URL, url) }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val wv = WebView(requireContext()).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        webView = wv
        setupWebView(wv)
        url?.let { loadUrlInWebView(wv, it) }
        return wv
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupWebView(webView: WebView) {
        webView.settings.apply {
            javaScriptEnabled = true
            blockNetworkImage = false
            // API19 移植：WebSettings.setMixedContentMode 需 API21，4.4 上跳过
            if (SDK_INT >= 21) mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
            domStorageEnabled = true
            setSupportZoom(true)
            builtInZoomControls = true
            displayZoomControls = false
            cacheMode = WebSettings.LOAD_NO_CACHE
            defaultTextEncodingName = "UTF-8"
            allowContentAccess = true
            useWideViewPort = true
            loadWithOverviewMode = true
            javaScriptCanOpenWindowsAutomatically = true
            loadsImagesAutomatically = true
            allowFileAccess = false
            userAgentString = PrefManager.USER_AGENT
            if (SDK_INT >= 32) {
                if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
                    WebSettingsCompat.setAlgorithmicDarkeningAllowed(this, true)
                }
            } else {
                if (WebViewFeature.isFeatureSupported(WebViewFeature.FORCE_DARK)) {
                    val nightModeFlags =
                        resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
                    if (nightModeFlags == Configuration.UI_MODE_NIGHT_YES) {
                        WebSettingsCompat.setForceDark(this, WebSettingsCompat.FORCE_DARK_ON)
                    }
                }
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun loadUrlInWebView(webView: WebView, url: String) {
        CookieManager.getInstance().apply {
            setAcceptCookie(true)
            // API19 移植：CookieManager.setAcceptThirdPartyCookies（API21）在 4.4 上不存在，跳过
            if (SDK_INT >= 21) setAcceptThirdPartyCookies(webView, true)
            applyCoolapkCookies(url)
        }
        webView.webViewClient = object : android.webkit.WebViewClient() {
            override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                super.onPageStarted(view, url, favicon)
                if (url != null) applyCoolapkCookies(url)
            }

            override fun onReceivedSslError(
                view: WebView?, handler: SslErrorHandler?, error: SslError?
            ) {
                // 网络传输调试模式：直接放行（不校验证书链/域名），方便抓包调试
                if (PrefManager.isSslDebug) {
                    handler?.proceed()
                    return
                }
                SslErrorPrompter.onSslFailure(error?.let {
                    java.security.cert.CertificateException(it.toString())
                })
                handler?.cancel()
            }

            // API19 移植：API24 前 WebView 只回调旧签名 String 版；API24+ 回调 WebResourceRequest 版。
            // 两个版本各自走一个重载，互不重复。
            @Suppress("DEPRECATION", "OverridingDeprecatedMember")
            override fun shouldOverrideUrlLoading(webView: WebView?, url: String?): Boolean {
                // 仅 API<24 使用旧签名（API24+ 走新重载，避免两处拦截）
                return if (SDK_INT < 24) url != null && handleUrl(webView, url)
                else super.shouldOverrideUrlLoading(webView, url)
            }

            override fun shouldOverrideUrlLoading(
                webView: WebView?, request: WebResourceRequest?
            ): Boolean {
                // 仅 API24+ 使用新重载
                return if (SDK_INT >= 24 && request != null) handleUrl(webView, request.url.toString())
                else super.shouldOverrideUrlLoading(webView, request)
            }
        }
        // 注意：不能带 X-Requested-With: com.coolapk.market，否则 H5 返回 JSON 片段
        webView.loadUrl(url)
    }

    /**
     * 处理 WebView 拦截到的 URL：intent:// 协议交给系统处理，非 http(s) 自定义协议交系统 Activity 打开。
     * 返回 true 表示已消费该跳转（WebView 不再加载）。
     * API19 移植：从原 shouldOverrideUrlLoading 抽出，供 API24 前旧签名与 API24+ 新重载共用。
     */
    private fun handleUrl(webView: WebView?, url: String): Boolean {
        try {
            // intent 协议（如打开 app）
            if (url.startsWith("intent://")) {
                try {
                    val intent = Intent.parseUri(
                        url, Intent.URI_INTENT_SCHEME
                    )
                    intent.addCategory("android.intent.category.BROWSABLE")
                    intent.component = null
                    intent.selector = null
                    if (context?.packageManager
                            ?.queryIntentActivities(intent, 0)?.isNotEmpty() == true
                    ) {
                        startActivity(intent)
                    }
                } catch (e: URISyntaxException) {
                    e.printStackTrace()
                }
                return true
            }
            // 非 http 自定义协议交给系统
            if (!url.startsWith("http")) {
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                } catch (e: Exception) {
                    e.printStackTrace()
                }
                return true
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return false
    }

    private fun isCoolapkHost(url: String): Boolean {
        val host = runCatching { Uri.parse(url).host?.lowercase() }.getOrNull() ?: return false
        return host == "coolapk.com" || host.endsWith(".coolapk.com")
    }

    private fun applyCoolapkCookies(url: String) {
        if (!isCoolapkHost(url)) return
        val cookieManager = CookieManager.getInstance()
        val host = Uri.parse(url).host?.lowercase() ?: return
        val cookies = listOf(
            "DID=${PrefManager.SZLMID}",
            "forward=https://www.coolapk.com",
            "displayVersion=v14",
            "uid=${PrefManager.uid}",
            "username=${PrefManager.username}",
            "token=${PrefManager.token}",
        )
        cookies.forEach { value ->
            cookieManager.setCookie(url, "$value; path=/")
            if (host != "m.coolapk.com") {
                cookieManager.setCookie(
                    "https://m.coolapk.com/",
                    "$value; domain=.coolapk.com; path=/"
                )
            }
        }
    }

    override fun onDestroyView() {
        try {
            webView?.apply {
                loadUrl("about:blank")
                parent?.let { (it as ViewGroup).removeView(this) }
                stopLoading()
                settings.javaScriptEnabled = false
                clearHistory()
                removeAllViews()
                webChromeClient = null
                onPause()
                destroy()
            }
        } catch (e: Throwable) {
            e.printStackTrace()
        }
        webView = null
        super.onDestroyView()
    }
}
