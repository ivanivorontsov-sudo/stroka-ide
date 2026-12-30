package org.ivanivorontsov.stroka.run

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings
import android.widget.Toast
import android.webkit.JavascriptInterface
import android.webkit.JsPromptResult
import android.webkit.WebChromeClient
import android.webkit.WebView
import org.json.JSONObject
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

class JsRunner(private val ctx: Context) {

    interface Sink {
        fun onOutput(text: String, error: Boolean)
        fun onPrompt(message: String, default: String, result: (String?) -> Unit)
        fun onFinished(code: Int, millis: Long)
    }

    private val main = Handler(Looper.getMainLooper())
    private var web: WebView? = null
    private var sink: Sink? = null
    private var started = 0L
    private val gate = LaunchGate()
    private var readyTimer: Runnable? = null
    private var systemApiEnabled = false
    /** Номер текущего запуска: колбэки прошлого запуска (вывод, завершение) игнорируются. */
    private var generation = 0
    private var waitingInput = false
    private var timeoutMs = DEFAULT_TIMEOUT_MS
    var isRunning = false
        private set

    /** Вызывается на главном потоке, если программа не завершилась за отведённое время и была остановлена. */
    var onTimeout: ((limitMs: Long) -> Unit)? = null

    inner class Bridge(private val gen: Int) {
        /** Страница-движок загрузилась и window.__strokaRun определён. */
        @JavascriptInterface
        fun ready() {
            main.post { deliver(gate.onReady(gen)) }
        }

        @JavascriptInterface
        fun log(level: String, msg: String) {
            main.post { if (gen == generation) sink?.onOutput(msg + "\n", level == "error" || level == "warn") }
        }

        @JavascriptInterface
        fun done(ok: Boolean) {
            main.post { if (gen == generation) finish(if (ok) 0 else 1) }
        }
    }

    private val programStore by lazy { ProgramStore(File(ctx.filesDir, "ponyatny-store")) }

    inner class SystemBridge {
        @JavascriptInterface
        fun toast(message: String) {
            main.post { Toast.makeText(ctx, message.take(3000), Toast.LENGTH_SHORT).show() }
        }

        @JavascriptInterface
        fun vibrate(durationMs: Long): Boolean {
            val duration = durationMs.coerceIn(1L, 1000L)
            main.post {
                try {
                    val vibrator = ctx.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                    if (vibrator.hasVibrator()) vibrator.vibrate(VibrationEffect.createOneShot(duration, VibrationEffect.DEFAULT_AMPLITUDE))
                } catch (_: Exception) { }
            }
            return true
        }

        @JavascriptInterface
        fun openUrl(value: String): Boolean {
            val uri = runCatching { Uri.parse(value.trim()) }.getOrNull() ?: return false
            if (uri.scheme !in setOf("http", "https")) return false
            main.post {
                runCatching {
                    ctx.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }.onFailure { toast("Не удалось открыть ссылку: " + (it.message ?: "ошибка")) }
            }
            return true
        }

        @JavascriptInterface
        fun copyText(value: String): Boolean {
            main.post {
                runCatching {
                    val clipboard = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("Строка", value))
                }
            }
            return true
        }

        @JavascriptInterface
        fun clipboardText(): String = onMain("") {
            val clipboard = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(ctx)?.toString().orEmpty()
        }

        @JavascriptInterface
        fun deviceInfo(): String = JSONObject()
            .put("manufacturer", Build.MANUFACTURER)
            .put("model", Build.MODEL)
            .put("android", Build.VERSION.RELEASE)
            .put("sdk", Build.VERSION.SDK_INT)
            .toString()

        @JavascriptInterface
        fun batteryPercent(): Int = try {
            ctx.getSystemService(BatteryManager::class.java)
                .getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).coerceIn(0, 100)
        } catch (_: Exception) { -1 }

        @JavascriptInterface
        fun networkAvailable(): Boolean {
            return try {
                val manager = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
                val network = manager.activeNetwork ?: return false
                val caps = manager.getNetworkCapabilities(network) ?: return false
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            } catch (_: Exception) { false }
        }

        @JavascriptInterface
        fun openSettings(): Boolean {
            main.post {
                runCatching { ctx.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
            return true
        }

        @JavascriptInterface fun memoryPut(key: String, json: String): Boolean { programStore.memoryPut(key, json); return true }
        @JavascriptInterface fun memoryGet(key: String): String = programStore.memoryGet(key)
        @JavascriptInterface fun memoryRemove(key: String): Boolean = programStore.memoryRemove(key)
        @JavascriptInterface fun memoryKeys(): String = programStore.memoryKeys()
        @JavascriptInterface fun cachePut(key: String, json: String, ttlSec: Double): Boolean { programStore.cachePut(key, json, ttlSec); return true }
        @JavascriptInterface fun cacheGet(key: String): String = programStore.cacheGet(key)
        @JavascriptInterface fun cacheClear(): Boolean = programStore.cacheClear()
    }

    private fun <T> onMain(fallback: T, action: () -> T): T {
        if (Looper.myLooper() == Looper.getMainLooper()) return runCatching(action).getOrDefault(fallback)
        val value = AtomicReference(fallback)
        val latch = CountDownLatch(1)
        main.post {
            try { value.set(action()) } catch (_: Exception) { } finally { latch.countDown() }
        }
        return try { if (latch.await(2, TimeUnit.SECONDS)) value.get() else fallback } catch (_: InterruptedException) { fallback }
    }

    private val timeoutTask = Runnable { onWatchdog() }

    private fun armWatchdog() {
        main.removeCallbacks(timeoutTask)
        if (timeoutMs > 0) main.postDelayed(timeoutTask, timeoutMs)
    }

    private fun onWatchdog() {
        if (!isRunning) return
        if (waitingInput) { armWatchdog(); return } // программа ждёт ответа пользователя — не считаем зависанием
        val limit = timeoutMs
        web?.destroy()
        web = null
        sink?.onOutput("Программа остановлена: она не завершилась за " + (limit / 1000) + " с. Возможно, бесконечный цикл или слишком долгий расчёт.\n", true)
        finish(124)
        onTimeout?.invoke(limit)
    }

    private fun finish(code: Int) {
        if (!isRunning) return
        isRunning = false
        waitingInput = false
        main.removeCallbacks(timeoutTask)
        readyTimer?.let { main.removeCallbacks(it) }
        readyTimer = null
        sink?.onFinished(code, System.currentTimeMillis() - started)
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun ensure(): WebView {
        web?.let { return it }
        val w = WebView(ctx)
        val gen = generation
        w.settings.javaScriptEnabled = true
        w.settings.allowFileAccess = false
        w.settings.allowContentAccess = false
        w.addJavascriptInterface(Bridge(gen), "StrokaHost")
        if (systemApiEnabled) w.addJavascriptInterface(SystemBridge(), "StrokaSystem")
        w.webChromeClient = object : WebChromeClient() {
            override fun onJsPrompt(view: WebView?, url: String?, message: String?, defaultValue: String?, result: JsPromptResult): Boolean {
                val s = sink
                if (s == null || gen != generation) { result.cancel(); return true }
                waitingInput = true
                s.onPrompt(message ?: "", defaultValue ?: "") { v ->
                    if (gen == generation) { waitingInput = false; armWatchdog() }
                    if (v == null) result.cancel() else result.confirm(v)
                }
                return true
            }
        }
        w.webViewClient = object : android.webkit.WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                // Запасной путь, если мост ready не сработал. Промежуточная пустая страница не считается готовностью.
                if (url == null || !url.startsWith("https://stroka.local")) return
                view?.evaluateJavascript("(window.__strokaRun ? 'yes' : 'no')") { r ->
                    if (r != null && r.contains("yes")) deliver(gate.onReady(gen))
                }
            }
        }
        w.loadDataWithBaseURL("https://stroka.local/", HARNESS, "text/html", "utf-8", null)
        web = w
        return w
    }

    /**
     * Запускает программу. Прошлый запуск, если он ещё идёт, останавливается (новый запуск отменяет предыдущий).
     * [limitMs] — сторожевой таймер: если программа не завершилась за это время и не ждёт ввода, она останавливается.
     */
    private fun deliver(script: String?) {
        if (script == null) return
        readyTimer?.let { main.removeCallbacks(it) }
        readyTimer = null
        val w = web ?: return
        if (!isRunning) return
        w.evaluateJavascript(script, null)
    }

    private fun armReadyTimer(gen: Int) {
        readyTimer?.let { main.removeCallbacks(it) }
        val t = Runnable {
            if (gen == generation && isRunning && !gate.delivered) {
                web?.destroy()
                web = null
                sink?.onOutput("Движок JavaScript не загрузился за " + (READY_TIMEOUT_MS / 1000) + " с — запуск отменён. Нажмите ▶ ещё раз или кнопку сброса консоли.\n", true)
                finish(125)
            }
        }
        readyTimer = t
        main.postDelayed(t, READY_TIMEOUT_MS)
    }

    fun run(code: String, fileName: String, sink: Sink, enableSystemApi: Boolean = false, limitMs: Long = DEFAULT_TIMEOUT_MS) {
        if (isRunning) {
            isRunning = false
            main.removeCallbacks(timeoutTask)
            this.sink?.onOutput("■ предыдущий запуск остановлен новым запуском\n", false)
        }
        generation = gate.generation + 1
        this.sink = sink
        isRunning = true
        waitingInput = false
        timeoutMs = limitMs
        started = System.currentTimeMillis()
        release()
        systemApiEnabled = enableSystemApi
        armWatchdog()
        val payload = JSONObject.quote(code)
        val name = JSONObject.quote(fileName)
        val gen = gate.start("window.__strokaRun($payload, $name);")
        ensure()
        armReadyTimer(gate.generation)
    }

    fun stop() {
        if (!isRunning) return
        gate.cancel()
        generation = gate.generation
        readyTimer?.let { main.removeCallbacks(it) }
        web?.destroy()
        web = null
        sink?.onOutput("Остановлено\n", true)
        finish(130)
    }

    fun release() {
        web?.destroy()
        web = null
        systemApiEnabled = false
    }

    companion object {
        /** Сторожевой таймер консольного запуска JS / «Понятного». */
        const val DEFAULT_TIMEOUT_MS = 60_000L
        /** Сколько ждать загрузки страницы-движка до понятной ошибки. */
        const val READY_TIMEOUT_MS = 15_000L
        private const val HARNESS = """<!DOCTYPE html><html><head><meta charset="utf-8"></head><body><script>
(function(){
  function fmt(v){
    if (typeof v === 'string') return v;
    if (v instanceof Error) return v.stack || String(v);
    try { var s = JSON.stringify(v, null, 2); return s === undefined ? String(v) : s; } catch (e) { return String(v); }
  }
  function join(args){ return Array.prototype.map.call(args, fmt).join(' '); }
  ['log','info','debug','warn','error'].forEach(function(l){
    console[l] = function(){ StrokaHost.log(l, join(arguments)); };
  });
  console.table = function(v){ StrokaHost.log('log', fmt(v)); };
  window.alert = function(m){ StrokaHost.log('info', String(m)); };
  window.__strokaRun = function(code, name){
    var pending = 0;
    try {
      var r = (0, eval)(code + "\n//# sourceURL=" + name);
      if (r && typeof r.then === 'function') {
        r.then(function(){ StrokaHost.done(true); }, function(e){ StrokaHost.log('error', fmt(e)); StrokaHost.done(false); });
        return;
      }
      setTimeout(function(){ StrokaHost.done(true); }, 0);
    } catch (e) {
      StrokaHost.log('error', (e && e.name ? e.name + ': ' : '') + (e && e.message ? e.message : String(e)));
      StrokaHost.done(false);
    }
  };
  try { StrokaHost.ready(); } catch (e) { }
  window.addEventListener('error', function(e){ StrokaHost.log('error', e.message + (e.lineno ? ' (строка ' + e.lineno + ')' : '')); });
  window.addEventListener('unhandledrejection', function(e){ StrokaHost.log('error', 'Promise: ' + fmt(e.reason)); });
})();
</script></body></html>"""
    }
}
