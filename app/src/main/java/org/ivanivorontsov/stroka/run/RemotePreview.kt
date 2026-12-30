package org.ivanivorontsov.stroka.run

import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout

/**
 * Предпросмотр в отдельном процессе [PreviewEngineService].
 * В интерфейсе остаётся только SurfaceView: страница рисуется процессом предпросмотра на виртуальном экране.
 * destroy() отключает и завершает процесс предпросмотра, поэтому останавливается даже бесконечный цикл,
 * а интерфейс Строки остаётся отзывчивым.
 */
@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class RemotePreview(private val ctx: Context) : FrameLayout(ctx) {
    interface Listener {
        fun onConsole(text: String, error: Boolean, line: Int) {}
        fun onPrompt(message: String, default: String, reply: (String?) -> Unit) { reply(null) }
        fun onPageFinished(url: String?) {}
        fun onUiEvent(event: String) {}
        fun onEngineLost() {}
    }

    var listener: Listener? = null
    private val main = Handler(Looper.getMainLooper())
    private val surfaceView = SurfaceView(ctx)
    private var engine: Messenger? = null
    private var bound = false
    private var destroyed = false
    private var pid = -1
    private val queue = ArrayList<Pair<Int, Bundle>>()
    private var langJs: String? = null
    private var surface: Surface? = null
    private var sw = 0
    private var sh = 0

    private val client = Messenger(Handler(Looper.getMainLooper()) { msg ->
        val l = listener
        when (msg.what) {
            PreviewEngineService.MSG_CONSOLE -> l?.onConsole(msg.data.getString("text").orEmpty(), msg.data.getBoolean("error"), msg.data.getInt("line"))
            PreviewEngineService.MSG_PROMPT -> {
                val id = msg.data.getInt("id")
                val m = msg.data.getString("message").orEmpty()
                val def = msg.data.getString("default").orEmpty()
                if (l == null) reply(id, null) else l.onPrompt(m, def) { v -> reply(id, v) }
            }
            PreviewEngineService.MSG_PAGE_FINISHED -> l?.onPageFinished(msg.data.getString("url"))
            PreviewEngineService.MSG_UI_EVENT -> l?.onUiEvent(msg.data.getString("event").orEmpty())
        }
        true
    })

    private fun reply(id: Int, v: String?) {
        send(PreviewEngineService.MSG_PROMPT_REPLY, Bundle().apply { putInt("id", id); putBoolean("cancelled", v == null); putString("value", v) })
    }

    private val conn = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            if (destroyed) return
            engine = Messenger(service)
            langJs?.let { send(PreviewEngineService.MSG_LANG, Bundle().apply { putString("js", it) }) }
            surface?.let { sendSurface(it) }
            val q = ArrayList(queue); queue.clear()
            for ((w, b) in q) send(w, b)
        }
        override fun onServiceDisconnected(name: ComponentName?) {
            engine = null
            if (!destroyed) listener?.onEngineLost()
        }
    }

    init {
        addView(surfaceView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        surfaceView.isFocusable = true
        surfaceView.isFocusableInTouchMode = true
        surfaceView.holder.addCallback(object : SurfaceHolder.Callback {
            override fun surfaceCreated(holder: SurfaceHolder) {
                surface = holder.surface
                sw = surfaceView.width; sh = surfaceView.height
                surface?.let { sendSurface(it) }
            }
            override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
                surface = holder.surface
                if (sw != width || sh != height) {
                    sw = width; sh = height
                    send(PreviewEngineService.MSG_RESIZE, Bundle().apply { putInt("w", width); putInt("h", height) })
                    surface?.let { sendSurface(it) }
                }
            }
            override fun surfaceDestroyed(holder: SurfaceHolder) {
                surface = null
                send(PreviewEngineService.MSG_SURFACE_GONE, Bundle())
            }
        })
        surfaceView.setOnTouchListener { v, e ->
            send(PreviewEngineService.MSG_TOUCH, Bundle().apply { putParcelable("event", e) })
            if (e.actionMasked == MotionEvent.ACTION_DOWN) v.requestFocus()
            true
        }
        surfaceView.setOnKeyListener { _, _, e ->
            if (e.keyCode == KeyEvent.KEYCODE_BACK) return@setOnKeyListener false
            send(PreviewEngineService.MSG_KEY, Bundle().apply { putParcelable("event", e) })
            true
        }
        bound = ctx.bindService(Intent(ctx, PreviewEngineService::class.java), conn, Context.BIND_AUTO_CREATE)
    }

    private fun sendSurface(s: Surface) {
        val w = if (surfaceView.width > 0) surfaceView.width else width
        val h = if (surfaceView.height > 0) surfaceView.height else height
        if (w <= 0 || h <= 0) { post { if (surface === s && !destroyed) sendSurface(s) }; return }
        send(PreviewEngineService.MSG_SURFACE, Bundle().apply {
            putParcelable("surface", s); putInt("w", w); putInt("h", h); putInt("dpi", resources.displayMetrics.densityDpi)
        })
    }

    private fun send(what: Int, data: Bundle) {
        if (destroyed) return
        val e = engine
        if (e == null) {
            // До подключения храним только последнюю загрузку и язык, касания не копим.
            if (what == PreviewEngineService.MSG_LOAD_URL || what == PreviewEngineService.MSG_LOAD_DATA) {
                queue.removeAll { it.first == PreviewEngineService.MSG_LOAD_URL || it.first == PreviewEngineService.MSG_LOAD_DATA }
                queue.add(what to data)
            }
            return
        }
        try { e.send(Message.obtain(null, what).apply { this.data = data; replyTo = client }) } catch (_: Exception) {}
    }

    fun loadUrl(url: String) = send(PreviewEngineService.MSG_LOAD_URL, Bundle().apply { putString("url", url) })

    fun loadDataWithBaseURL(base: String?, html: String, mime: String?, enc: String?, history: String?) =
        send(PreviewEngineService.MSG_LOAD_DATA, Bundle().apply { putString("base", base); putString("html", html) })

    fun evaluateJavascript(js: String, cb: Any?) = send(PreviewEngineService.MSG_EVAL, Bundle().apply { putString("js", js) })

    fun setLangJs(js: String) {
        langJs = js
        send(PreviewEngineService.MSG_LANG, Bundle().apply { putString("js", js) })
    }

    fun stopLoading() = send(PreviewEngineService.MSG_STOP_LOADING, Bundle())

    /** Убирает предпросмотр и завершает его процесс (даже если он завис в бесконечном цикле). */
    fun destroy() {
        if (destroyed) return
        destroyed = true
        try { (parent as? ViewGroup)?.removeView(this) } catch (_: Exception) {}
        if (bound) {
            bound = false
            try { ctx.unbindService(conn) } catch (_: Exception) {}
        }
        engine = null
        try { ctx.stopService(Intent(ctx, PreviewEngineService::class.java)) } catch (_: Exception) {}
        // Если предпросмотр застрял в бесконечном цикле, его процесс не обработает отключение — завершаем его.
        killPreviewProcesses(ctx)
    }

    companion object {
        fun killPreviewProcesses(ctx: Context) {
            try {
                val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager
                val mine = android.os.Process.myPid()
                am.runningAppProcesses?.forEach { p ->
                    if (p.pid != mine && p.processName == ctx.packageName + ":preview") android.os.Process.killProcess(p.pid)
                }
            } catch (_: Exception) {}
        }
    }

    val isDestroyed: Boolean get() = destroyed
}
