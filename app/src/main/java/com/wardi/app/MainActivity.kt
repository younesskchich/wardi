package com.wardi.app

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.AssetManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import org.json.JSONObject
import java.io.ByteArrayInputStream

/**
 * وردي — نشاط واحد يستضيف تطبيق الويب المحلي.
 *
 * الصفحة تُقدَّم من https://appassets.androidplatform.net/ (نفس أصل ثابت) بدل file://
 * لأن localStorage لا يعمل على أصل file. لا يوجد اتصال بالشبكة: التطبيق لا يطلب
 * إذن الإنترنت إطلاقاً، وكل طلب خارج هذا الأصل يُرفض هنا.
 *
 * الجسر مع الصفحة (WardiNative) يخدم شيئاً واحداً: كتابة تواريخ الدورة في
 * SharedPreferences حتى تستطيع وظيفة التذكيرات قراءتها والتطبيق مغلق.
 */
class MainActivity : Activity() {

    private lateinit var web: WebView
    private lateinit var assets: AssetManager
    private var pendingRoute: String? = null

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        assets = applicationContext.assets
        Notifier.ensureChannels(this)

        val root = FrameLayout(this)
        web = WebView(this)
        root.addView(
            web,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )
        setContentView(root)

        window.statusBarColor = CREAM
        window.navigationBarColor = CREAM
        web.setBackgroundColor(CREAM)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        }

        with(web.settings) {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            allowFileAccessFromFileURLs = false
            allowUniversalAccessFromFileURLs = false
            setSupportZoom(false)
            builtInZoomControls = false
            displayZoomControls = false
            textZoom = 100
            useWideViewPort = true
            loadWithOverviewMode = true
            mediaPlaybackRequiresUserGesture = true
            cacheMode = WebSettings.LOAD_NO_CACHE
            blockNetworkLoads = true // لا إذن إنترنت في هذا التطبيق
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) setForceDark(WebSettings.FORCE_DARK_OFF)
        }

        web.addJavascriptInterface(Bridge(), "WardiNative")

        web.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
                serve(request.url)

            @Deprecated("Deprecated in Java")
            override fun shouldInterceptRequest(view: WebView, url: String): WebResourceResponse? =
                serve(Uri.parse(url))

            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean = true

            override fun onPageFinished(view: WebView, url: String) {
                super.onPageFinished(view, url)
                pendingRoute?.let { route ->
                    pendingRoute = null
                    view.evaluateJavascript("window.Wardi && Wardi.openRoute('$route')", null)
                }
            }
        }

        pendingRoute = intent?.getStringExtra(EXTRA_ROUTE)
        if (savedInstanceState == null || web.restoreState(savedInstanceState) == null) {
            web.loadUrl(ENTRY)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val route = intent.getStringExtra(EXTRA_ROUTE) ?: return
        if (::web.isInitialized) {
            web.evaluateJavascript("window.Wardi && Wardi.openRoute('$route')", null)
        } else {
            pendingRoute = route
        }
    }

    /** يقدّم ملفات assets/www فقط، ويرفض كل ما هو خارج أصل التطبيق. */
    private fun serve(url: Uri): WebResourceResponse? {
        if (url.scheme != "https" || url.host != APP_HOST) return blocked()
        val path = (url.path ?: return blocked()).removePrefix("/assets/")
        if (!path.startsWith("www/")) return blocked()
        val name = path.removePrefix("www/")
        if (name.isEmpty() || name.contains("..")) return blocked()
        return try {
            val stream = assets.open("www/$name")
            val headers = HashMap<String, String>()
            if (name.endsWith(".html")) headers["Cache-Control"] = "no-store"
            WebResourceResponse(mimeOf(name), "utf-8", 200, "OK", headers, stream)
        } catch (e: Exception) {
            blocked()
        }
    }

    private fun mimeOf(name: String): String = when {
        name.endsWith(".html") -> "text/html"
        name.endsWith(".js") -> "application/javascript"
        name.endsWith(".css") -> "text/css"
        name.endsWith(".svg") -> "image/svg+xml"
        name.endsWith(".png") -> "image/png"
        name.endsWith(".woff2") -> "font/woff2"
        name.endsWith(".json") -> "application/json"
        else -> "application/octet-stream"
    }

    private fun blocked(): WebResourceResponse =
        WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))

    /** الجسر الذي تستدعيه الصفحة. كل الطرق تُستدعى من خيط الخلفية. */
    private inner class Bridge {

        /** يستقبل تواريخ الدورة وحالة المفاتيح ويحفظها لوظيفة التذكيرات. */
        @JavascriptInterface
        fun sync(json: String): String {
            return try {
                val o = JSONObject(json)
                val prefs = getSharedPreferences(ReminderStore.PREFS, MODE_PRIVATE)
                val e = prefs.edit()
                if (o.has("lastStart")) {
                    val v = o.optString("lastStart", "")
                    if (v.isEmpty()) e.remove(ReminderStore.KEY_LAST_START) else e.putString(ReminderStore.KEY_LAST_START, v)
                }
                if (o.has("cycleLength")) e.putInt(ReminderStore.KEY_CYCLE_LEN, o.optInt("cycleLength", 28))
                if (o.has("periodDuration")) e.putInt(ReminderStore.KEY_PERIOD_DUR, o.optInt("periodDuration", 5))
                if (o.has("periodOn")) e.putBoolean(ReminderStore.KEY_PERIOD_ON, o.optBoolean("periodOn", false))
                if (o.has("ovOn")) e.putBoolean(ReminderStore.KEY_OV_ON, o.optBoolean("ovOn", false))
                if (o.has("dailyOn")) e.putBoolean(ReminderStore.KEY_DAILY_ON, o.optBoolean("dailyOn", false))
                if (o.has("lastLoggedISO")) e.putString(ReminderStore.KEY_LAST_LOGGED, o.optString("lastLoggedISO", ""))
                if (o.has("pillOn")) e.putBoolean(ReminderStore.KEY_PILL_ON, o.optBoolean("pillOn", false))
                if (o.has("pillPack")) e.putString(ReminderStore.KEY_PILL_PACK, o.optString("pillPack", "21/7"))
                if (o.has("pillStart")) e.putString(ReminderStore.KEY_PILL_START, o.optString("pillStart", ""))
                if (o.has("pillTime")) e.putString(ReminderStore.KEY_PILL_TIME, o.optString("pillTime", "21:00"))
                if (o.has("pillMarkedISO")) e.putString(ReminderStore.KEY_PILL_MARKED, o.optString("pillMarkedISO", ""))
                e.apply()
                ReminderScheduler.sync(applicationContext)
                "ok"
            } catch (t: Throwable) {
                "error"
            }
        }

        /** "granted" أو "denied" — أدناه أندرويد ١٣ لا يوجد إذن وقت التشغيل. */
        @JavascriptInterface
        fun permissionState(): String {
            return if (notificationsAllowed()) "granted" else "denied"
        }

        /** يطلب الإذن من المستخدم. النتيجة تعود للصفحة عبر Wardi.onPermission. */
        @JavascriptInterface
        fun requestPermission(): String {
            if (Build.VERSION.SDK_INT < 33) {
                replyPermission(notificationsAllowed())
                return "granted"
            }
            if (notificationsAllowed()) {
                replyPermission(true)
                return "granted"
            }
            runOnUiThread {
                requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQ_NOTIFICATIONS)
            }
            return "asked"
        }
    }

    private fun notificationsAllowed(): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }
        val nm = getSystemService(NOTIFICATION_SERVICE) as android.app.NotificationManager
        return nm.areNotificationsEnabled()
    }

    private fun replyPermission(granted: Boolean) {
        runOnUiThread {
            if (::web.isInitialized) {
                web.evaluateJavascript(
                    "window.Wardi && Wardi.onPermission(" + (if (granted) "true" else "false") + ")",
                    null
                )
            }
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_NOTIFICATIONS) {
            val granted = grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED
            replyPermission(granted)
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        web.evaluateJavascript("(window.WardiBack ? WardiBack() : 'exit')") { result ->
            if (result == null || result.contains("exit")) {
                @Suppress("DEPRECATION")
                super.onBackPressed()
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        web.saveState(outState)
    }

    override fun onDestroy() {
        if (::web.isInitialized) web.destroy()
        super.onDestroy()
    }

    companion object {
        private const val ENTRY = "https://appassets.androidplatform.net/assets/www/index.html"
        private const val APP_HOST = "appassets.androidplatform.net"
        private const val CREAM = 0xFFFFF9F6.toInt()
        private const val REQ_NOTIFICATIONS = 1001
        const val EXTRA_ROUTE = "wardi_route"
    }
}
