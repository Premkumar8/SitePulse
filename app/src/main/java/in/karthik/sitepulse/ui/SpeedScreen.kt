package `in`.karthik.sitepulse.ui

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import `in`.karthik.sitepulse.data.Rating
import `in`.karthik.sitepulse.data.Site
import `in`.karthik.sitepulse.data.SpeedResult
import `in`.karthik.sitepulse.data.SpeedStore
import kotlinx.coroutines.delay

private const val TIME_LIMIT_MS = 60_000L

/** The only thing the tested page can call. It passes numbers to the app and can do nothing else. */
private class SpeedBridge(private val onDone: (String) -> Unit) {
    private val main = Handler(Looper.getMainLooper())
    @JavascriptInterface
    fun done(json: String) { main.post { onDone(json.take(20_000)) } }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun SpeedScreen(site: Site, speeds: SpeedStore, onClose: () -> Unit) {
    var history by remember { mutableStateOf(speeds.history(site.url)) }
    var run by remember { mutableIntStateOf(0) }
    var active by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun finish(result: SpeedResult?, problem: String?) {
        if (!active) return
        active = false
        error = problem
        if (result != null) {
            speeds.add(site.url, result)
            history = speeds.history(site.url)
        }
    }

    LaunchedEffect(run) {
        if (run > 0) {
            delay(TIME_LIMIT_MS)
            finish(null, "The page did not finish loading within a minute.")
        }
    }

    FormPage("Page speed", onClose) {
        Caption(site.name)
        Button(enabled = !active, onClick = { error = null; active = true; run++ }) { Text(tr(if (active) "Measuring…" else "Measure now")) }
        Caption("Loads the page once without cache in this phone's browser, on the connection you have now. Results from Wi-Fi and mobile data differ.")
        error?.let { BodyText(it, Palette.Coral) }
        if (active) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            // The page has to be visible, because Android does not draw or time hidden pages.
            AndroidView(
                modifier = Modifier.fillMaxWidth().height(480.dp),
                factory = { context ->
                    WebView(context).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        clearCache(true)
                        addJavascriptInterface(SpeedBridge { json ->
                            val result = SpeedResult.parse(json, System.currentTimeMillis())
                            finish(result, if (result == null) "The page could not be measured." else null)
                        }, "SitePulse")
                        webViewClient = object : WebViewClient() {
                            private var started = false
                            override fun onPageFinished(view: WebView, url: String) {
                                if (!started) { started = true; view.evaluateJavascript(SpeedResult.SCRIPT, null) }
                            }
                            override fun onReceivedError(view: WebView, request: WebResourceRequest, e: WebResourceError) {
                                if (request.isForMainFrame) { started = true; finish(null, "The page could not be loaded.") }
                            }
                        }
                        loadUrl(site.url)
                    }
                },
                onRelease = { it.stopLoading(); it.removeJavascriptInterface("SitePulse"); it.destroy() },
            )
        }
        history.lastOrNull()?.let { result ->
            Panel {
                PanelTitle("Measured ${formatTime(result.at)}")
                result.ratings().forEach { (name, value, rating) ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Dot(when (rating) { Rating.GOOD -> Palette.Emerald; Rating.MEDIUM -> Palette.Amber; Rating.POOR -> Palette.Coral })
                        BodyText("$name: $value, ${rating.label}")
                    }
                }
                if (result.lcpMs == null) Caption("This phone's browser did not report when the main content was visible.")
                BodyText("Completely loaded after ${SpeedResult.seconds(result.loadMs)}, ${result.requests} files")
                Caption("At least ${SpeedResult.kilobytes(result.bytes)}. Files from other domains often hide their size.")
                speeds.comparison(site.url)?.let { BodyText(it) }
            }
            if (result.advice().isNotEmpty()) Panel {
                PanelTitle("What would help")
                result.advice().forEach { BodyText("• $it") }
            }
        }
        if (history.size > 1) Panel {
            PanelTitle("Earlier tests")
            history.dropLast(1).reversed().forEach { BodyText("${formatTime(it.at)}  loaded after ${SpeedResult.seconds(it.loadMs)}") }
        }
    }
}
