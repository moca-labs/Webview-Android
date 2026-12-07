package com.bdgen.mcwebview.core
import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.os.Build
import android.util.AttributeSet
import android.util.Log
import android.webkit.WebSettings
import android.webkit.WebView
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.bdgen.mcwebview.BuildConfig


class McWebView : WebView {
    constructor(context: Context): super(context)
    constructor(context: Context, attrs: AttributeSet?): super(context, attrs)
    constructor(context: Context, attrs: AttributeSet?, defStyleAttr: Int): super(context, attrs, defStyleAttr)
    constructor(context: Context, attrs: AttributeSet?, defStyleAttr: Int, defStyleRes: Int): super(context, attrs, defStyleAttr, defStyleRes)

//    @Deprecated("Deprecated")
//    constructor(context: Context, attrs: AttributeSet?, defStyleAttr: Int, privateBrowsing: Boolean): super(context, attrs, defStyleAttr, privateBrowsing)

//    private val agent = ";McWebView;Mcl(os:Android, versionCode:" + BuildConfig.VERSION_CODE + ", versionName:" + BuildConfig.VERSION_NAME + ", osVersion:" + Build.VERSION.RELEASE + ");"


    private val allows: LinkedHashSet<String> = LinkedHashSet()

    /** WEB_MESSAGE_LISTENER 를 지원하지 않는 구형 WebView 일 때 호출 (브리지 등록 불가). 앱에서 WebView 업데이트 안내 등을 처리 */
    var onUnsupported: (() -> Unit)? = null
    private var plugins: HashMap<String, McWebPlugin> = HashMap<String, McWebPlugin>()
    private var schemes: HashMap<String, McScheme> = HashMap<String, McScheme>()

    lateinit var mcWebViewClient: McWebViewClient
    lateinit var mcWebChromeClient: McWebChromeClient


    fun initialize() {
        mcWebViewClient = McWebViewClient()
        mcWebChromeClient = McWebChromeClient()

        webViewClient = this.mcWebViewClient
        webChromeClient = this.mcWebChromeClient
    }

    fun setUserAgent(appVersion:String, versionCode:String) {
        val settings = getSettings()
        val agent = ";McWebView;Mcl(os:Android, versionCode:" + versionCode + ", versionName:" + appVersion + ", osVersion:" + Build.VERSION.RELEASE + ");"
        val newAgent = settings.userAgentString + agent
        settings.setUserAgentString(newAgent)
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun loadConfig() {

        val settings = getSettings()
//        val newAgent = settings.userAgentString + agent
//        settings.setUserAgentString(newAgent)
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.javaScriptCanOpenWindowsAutomatically = true

        settings.setSupportMultipleWindows(true)
        settings.domStorageEnabled = true
        settings.loadWithOverviewMode = true
        settings.defaultTextEncodingName = "UTF-8"

        settings.cacheMode = WebSettings.LOAD_NO_CACHE
        settings.loadsImagesAutomatically = true
        settings.useWideViewPort = true
        settings.setSupportZoom(false)

        settings.allowFileAccess = true
        settings.allowContentAccess = true
//        settings.allowFileAccessFromFileURLs = true
//        settings.allowUniversalAccessFromFileURLs = true

        settings.minimumFontSize = 1
        settings.minimumLogicalFontSize = 1
        settings.textZoom = 100

        settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
    }

    fun loadDefaultConfig() {

        Log.d("sumer", "loadDefaultConfig")
        this.loadConfig()
        this.clearCache(true)
        // 쿠키 지울 경우 로직 만들것!!
        if (BuildConfig.DEBUG) {
            setWebContentsDebuggingEnabled(true)
        }
    }

    /**
     * 플러그인 등록. 반드시 addAllow() 이후, loadUrl() 이전에 호출할 것.
     * addAllow() 로 허용한 origin 에서만 JS 객체(plugin.name)가 주입된다.
     */
    @SuppressLint("RequiresFeature")
    fun addPlugin(plugin: McWebPlugin) {
        Log.d("sumer", "addPlugin : ${plugin.name} addr: $plugin")
        plugin.webView = this
        this.plugins[plugin.name] = plugin

        if (!WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
            Log.e("sumer", "WEB_MESSAGE_LISTENER 미지원 WebView: ${plugin.name} 등록 불가")
            onUnsupported?.invoke()
            return
        }

        if (allows.isEmpty()) {
            Log.e("sumer", "addAllow() 로 허용 origin 을 먼저 지정해야 합니다: ${plugin.name} 등록 안 함")
            return
        }

        try {
            // 같은 이름으로 재등록 시 예외가 날 수 있어 먼저 제거 (onLaunched 재호출 대비)
            runCatching { WebViewCompat.removeWebMessageListener(this, plugin.name) }
            WebViewCompat.addWebMessageListener(this, plugin.name, allows.toSet())
            { _, message, sourceOrigin, isMainFrame, _ -> plugin.onWebMessage(message.data, sourceOrigin, isMainFrame) }
        } catch (e: IllegalArgumentException) {
            Log.e("sumer", "addWebMessageListener 규칙 오류: $allows", e)
        }
    }

    fun addScheme(scheme: McScheme) {
        Log.d("sumer", "addScheme : ${scheme.name} addr: $scheme")
//        plugin.webView = this
        this.schemes[scheme.name] = scheme
    }

    fun getScheme(scheme: String?): McScheme? {
        return this.schemes[scheme]
    }


    /** 브리지를 허용할 origin 규칙 추가. addPlugin() 전에 호출할 것.
     *  - "*"                      : 모든 origin
     *  - "https://a.com"          : 해당 호스트 (경로 불가)
     *  - "https://a.com:8443"     : 포트 지정
     *  - "https://\*.a.com"        : 하위 도메인 (a.com 자체는 제외, 호스트 앞 "*." 만 가능)
     *  - "*.a.com" / "a.com"      : 스킴 생략 시 https 로 간주
     */

    fun addAllow(rule: String) {
        val normalized = when {
            rule == "*" || rule.contains("://") -> rule
            else -> "https://$rule"
        }.trimEnd('/')
        Log.d("sumer", "addAllow : $normalized")
        this.allows.add(normalized)
    }
}