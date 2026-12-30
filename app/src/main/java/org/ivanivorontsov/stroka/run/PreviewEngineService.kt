package org.ivanivorontsov.stroka.run

import android.annotation.SuppressLint
import android.app.Presentation
import android.app.Service
import android.content.Context
import android.content.Intent
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.os.Process
import android.os.RemoteException
import android.view.ContextThemeWrapper
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.Surface
import android.view.View
import android.webkit.ConsoleMessage
import android.webkit.JsPromptResult
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout

/**
 * Предпросмотр (вкладка «Просмотр») в отдельном процессе (:preview).
 *
 * WebView выполняет JavaScript в главном потоке своего процесса. Раньше предпросмотр жил в процессе
 * интерфейса, поэтому бесконечный цикл в живом предпросмотре «Понятного», JS или HTML мог заморозить
 * весь экран, и «Стоп»/сброс не работали. Теперь страница рисуется на виртуальном экране, картинка
 * которого выводится в SurfaceView интерфейса, а касания и клавиши пересылаются сюда. Зависший
 * предпросмотр не мешает интерфейсу: «Стоп», сброс и новый запуск просто завершают этот процесс.
 */
class PreviewEngineService : Service() {
    private var client: Messenger? = null
    private val main = Handler(Looper.getMainLooper())
    private var display: VirtualDisplay? = null
    private var presentation: Presentation? = null
    private var web: WebView? = null
    private var surface: Surface? = null
    private var promptSeq = 0
    private val prompts = HashMap<Int, JsPromptResult>()
    private var langJs: String? = null

    private val incoming = Messenger(Handler(Looper.getMainLooper()) { msg ->
        if (msg.replyTo != null) client = msg.replyTo
        val d = msg.data
        d.classLoader = Surface::class.java.classLoader
        try {
            when (msg.what) {
                MSG_SURFACE -> {
                    @Suppress("DEPRECATION")
                    val s = d.getParcelable<Surface>("surface")
                    attach(s, d.getInt("w"), d.getInt("h"), d.getInt("dpi"))
                }
                MSG_RESIZE -> resize(d.getInt("w"), d.getInt("h"))
                MSG_SURFACE_GONE -> detachSurface()
                MSG_LOAD_URL -> { ensureWeb(); web?.stopLoading(); web?.loadUrl(d.getString("url").orEmpty()) }
                MSG_LOAD_DATA -> {
                    ensureWeb()
                    web?.stopLoading()
                    web?.loadDataWithBaseURL(d.getString("base"), d.getString("html").orEmpty(), "text/html", "utf-8", null)
                }
                MSG_EVAL -> web?.evaluateJavascript(d.getString("js").orEmpty(), null)
                MSG_LANG -> { langJs = d.getString("js"); langJs?.let { js -> web?.evaluateJavascript(js, null) } }
                MSG_STOP_LOADING -> web?.stopLoading()
                MSG_TOUCH -> {
                    @Suppress("DEPRECATION")
                    val e = d.getParcelable<MotionEvent>("event")
                    if (e != null) { try { web?.dispatchTouchEvent(e) } finally { e.recycle() } }
                }
                MSG_KEY -> {
                    @Suppress("DEPRECATION")
                    val e = d.getParcelable<KeyEvent>("event")
                    if (e != null) web?.dispatchKeyEvent(e)
                }
                MSG_PROMPT_REPLY -> {
                    val r = prompts.remove(d.getInt("id"))
                    if (r != null) { if (d.getBoolean("cancelled")) r.cancel() else r.confirm(d.getString("value").orEmpty()) }
                }
                MSG_DESTROY -> { releaseViews(); stopSelf() }
            }
        } catch (e: Throwable) {
            send(MSG_CONSOLE, Bundle().apply { putString("text", "Предпросмотр: " + (e.message ?: e.toString())); putBoolean("error", true); putInt("line", 0) })
        }
        true
    })

    private fun send(what: Int, data: Bundle) {
        val c = client ?: return
        try { c.send(Message.obtain(null, what).apply { this.data = data }) } catch (_: RemoteException) {}
    }

    private fun attach(s: Surface?, w: Int, h: Int, dpi: Int) {
        if (s == null || w <= 0 || h <= 0) return
        val dm = getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
        val old = display
        if (old != null) {
            old.surface = s
            old.resize(w, h, if (dpi > 0) dpi else resources.displayMetrics.densityDpi)
        } else {
            display = dm.createVirtualDisplay(
                "stroka-preview", w, h, if (dpi > 0) dpi else resources.displayMetrics.densityDpi, s,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY or DisplayManager.VIRTUAL_DISPLAY_FLAG_PRESENTATION
            )
        }
        surface?.let { if (it !== s) it.release() }
        surface = s
        val vd = display ?: return
        if (presentation == null) {
            val themed = ContextThemeWrapper(this, android.R.style.Theme_DeviceDefault_Light_NoActionBar)
            val p = Presentation(themed, vd.display)
            val box = FrameLayout(p.context)
            p.setContentView(box)
            p.setCancelable(false)
            p.show()
            presentation = p
            container = box
        }
        ensureWeb()
    }

    private var container: FrameLayout? = null

    private fun resize(w: Int, h: Int) {
        if (w <= 0 || h <= 0) return
        display?.resize(w, h, resources.displayMetrics.densityDpi)
    }

    private fun detachSurface() {
        display?.surface = null
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun ensureWeb(): WebView? {
        web?.let { return it }
        val box = container ?: return null
        val w = WebView(box.context)
        w.settings.javaScriptEnabled = true
        w.settings.domStorageEnabled = true
        w.settings.allowFileAccess = true
        w.settings.allowContentAccess = true
        w.settings.builtInZoomControls = true
        w.settings.displayZoomControls = false
        w.settings.cacheMode = android.webkit.WebSettings.LOAD_NO_CACHE
        w.settings.mediaPlaybackRequiresUserGesture = false
        w.isFocusable = true
        w.isFocusableInTouchMode = true
        w.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView, url: String?) {
                langJs?.let { view.evaluateJavascript(it, null) }
                send(MSG_PAGE_FINISHED, Bundle().apply { putString("url", url) })
            }
        }
        w.addJavascriptInterface(Bridge(), "Stroka")
        w.webChromeClient = object : WebChromeClient() {
            override fun onJsPrompt(view: WebView?, url: String?, message: String?, defaultValue: String?, result: JsPromptResult): Boolean {
                val id = ++promptSeq
                prompts[id] = result
                send(MSG_PROMPT, Bundle().apply { putInt("id", id); putString("message", message.orEmpty()); putString("default", defaultValue.orEmpty()) })
                return true
            }
            override fun onConsoleMessage(m: ConsoleMessage): Boolean {
                val err = m.messageLevel() == ConsoleMessage.MessageLevel.ERROR || m.messageLevel() == ConsoleMessage.MessageLevel.WARNING
                send(MSG_CONSOLE, Bundle().apply { putString("text", m.message()); putBoolean("error", err); putInt("line", m.lineNumber()) })
                return true
            }
        }
        box.addView(w, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        web = w
        send(MSG_READY, Bundle())
        return w
    }

    inner class Bridge {
        @android.webkit.JavascriptInterface
        fun onUiEvent(event: String) {
            send(MSG_UI_EVENT, Bundle().apply { putString("event", event) })
        }
    }

    private fun releaseViews() {
        try { web?.let { (it.parent as? android.view.ViewGroup)?.removeView(it); it.destroy() } } catch (_: Exception) {}
        web = null
        try { presentation?.dismiss() } catch (_: Exception) {}
        presentation = null
        container = null
        try { display?.release() } catch (_: Exception) {}
        display = null
    }

    override fun onCreate() {
        super.onCreate()
        if (Build.VERSION.SDK_INT >= 28) {
            try { WebView.setDataDirectorySuffix("preview") } catch (_: Exception) {}
        }
    }

    override fun onBind(intent: Intent?): IBinder = incoming.binder

    override fun onDestroy() {
        releaseViews()
        super.onDestroy()
        main.post { Process.killProcess(Process.myPid()) }
    }

    companion object {
        const val MSG_SURFACE = 1
        const val MSG_RESIZE = 2
        const val MSG_SURFACE_GONE = 3
        const val MSG_LOAD_URL = 4
        const val MSG_LOAD_DATA = 5
        const val MSG_EVAL = 6
        const val MSG_LANG = 7
        const val MSG_STOP_LOADING = 8
        const val MSG_TOUCH = 9
        const val MSG_KEY = 10
        const val MSG_PROMPT_REPLY = 11
        const val MSG_DESTROY = 12

        const val MSG_READY = 20
        const val MSG_CONSOLE = 21
        const val MSG_PROMPT = 22
        const val MSG_PAGE_FINISHED = 23
        const val MSG_UI_EVENT = 24
    }
}
