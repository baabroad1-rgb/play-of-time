package online.playoftime.ui_lib

import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebView
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject
import online.playoftime.core.data.LocalStorageService
import online.playoftime.database.TimeDatabase
import online.playoftime.features.main.ui.FaceIcon
import online.playoftime.features.main.ui.FaceKind

/** Мост страницы -> приложение: страница сообщает, сколько попыток нашла в диапазоне. */
private class SessionFacePotBridge(private val onReady: (Int) -> Unit) {
    @JavascriptInterface
    fun ready(count: Int) {
        Handler(Looper.getMainLooper()).post { onReady(count) }
    }
}

/**
 * Мордочка (Chernoff-face) диапазона [fromMs, toMs] — тот же report.html
 * ?mode=face движок, что и ReportFaceCard на Analytics (Alex 2026-09-21),
 * вынесенный сюда как маленький неинтерактивный анкер для других экранов
 * (FailCard — Alex 2026-09-22). Пока локальный отчёт загружается или диапазон пуст — показывается нейтральный
 * смайлик-заглушка, никакого тапа/диалога здесь нет.
 */
@Composable
fun SessionFaceView(
    fromMs: Long,
    toMs: Long,
    size: Dp,
    modifier: Modifier = Modifier
) {
    val storage = koinInject<LocalStorageService>()
    val database = koinInject<TimeDatabase>()
    val payload by produceState<String?>(null, fromMs, toMs) {
        value = if (fromMs <= 0 || toMs < fromMs) null else withContext(Dispatchers.IO) {
            val attempts = database.tryDao().getAttemptsInRange(fromMs, toMs + 1)
            faceReportJson(attempts, storage.getAimTime(), null)
        }
    }
    var ready by remember(fromMs, toMs, payload) { mutableStateOf(false) }

    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        if (!ready) FaceIcon(kind = FaceKind.NICE, size = size * 0.7f)
        payload?.let { json ->
            key(fromMs, toMs, json) {
                AndroidView(
                    modifier = Modifier.size(size).alpha(if (ready) 1f else 0f),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            configureLocalFaceReport({ json })
                            isVerticalScrollBarEnabled = false
                            isHorizontalScrollBarEnabled = false
                            overScrollMode = android.view.View.OVER_SCROLL_NEVER
                            setOnTouchListener { _, _ -> true }
                            addJavascriptInterface(SessionFacePotBridge { ready = it > 0 }, "PotFace")
                            loadLocalFaceReport(fromMs, toMs, minAttempts = 1)
                        }
                    },
                    onRelease = { it.destroy() }
                )
            }
        }
    }
}
