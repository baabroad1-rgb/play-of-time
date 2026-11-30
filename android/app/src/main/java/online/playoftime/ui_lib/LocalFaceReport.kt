package online.playoftime.ui_lib

import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import online.playoftime.database.TryDatabaseModel
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant

private const val LOCAL_REPORT_URL = "https://appassets.androidplatform.net/report.html?local=1"

internal fun faceReportJson(
    attempts: List<TryDatabaseModel>,
    aimMs: Int,
    name: String?
): String {
    val sorted = attempts.sortedWith(compareBy({ it.startTime }, { it.id }))
    val accuracy = sorted.lastOrNull()?.accuracy
    val counters = mutableMapOf<Int, Int>()
    val rows = JSONArray()
    for (attempt in sorted) {
        if (attempt.accuracy != accuracy) continue
        val number = (counters[attempt.sessionId] ?: 0) + 1
        counters[attempt.sessionId] = number
        rows.put(JSONObject()
            .put("t", Instant.ofEpochMilli(attempt.startTime).toString())
            .put("s", attempt.sessionId)
            .put("n", number)
            .put("e", attempt.endTime - attempt.startTime - aimMs))
    }
    return JSONObject()
        .put("ok", true)
        .put("displayName", name)
        .put("acc", when (accuracy) { 1 -> "ds"; 2 -> "cs"; 3 -> "ms"; else -> null })
        .put("attempts", rows)
        .toString()
}

internal fun WebView.configureLocalFaceReport(
    json: () -> String,
    onPageReady: () -> Unit = {}
) {
    settings.javaScriptEnabled = true
    settings.domStorageEnabled = true
    settings.blockNetworkLoads = true
    settings.allowFileAccess = false
    settings.allowContentAccess = false
    setBackgroundColor(android.graphics.Color.TRANSPARENT)
    addJavascriptInterface(LocalReportBridge(json), "PotLocal")
    webViewClient = object : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean = true

        override fun onPageFinished(view: WebView, url: String) = onPageReady()
    }
}

internal fun WebView.loadLocalFaceReport(fromMs: Long? = null, toMs: Long? = null, minAttempts: Int = 30) {
    val url = if (fromMs != null && toMs != null) {
        "$LOCAL_REPORT_URL&mode=face&fromMs=$fromMs&toMs=$toMs&min=$minAttempts"
    } else {
        LOCAL_REPORT_URL
    }
    val html = context.assets.open("report.html").bufferedReader().use { it.readText() }
    loadDataWithBaseURL(url, html, "text/html", "UTF-8", null)
}

internal class LocalReportBridge(private val json: () -> String) {
    @JavascriptInterface
    fun reportData(): String = json()
}
