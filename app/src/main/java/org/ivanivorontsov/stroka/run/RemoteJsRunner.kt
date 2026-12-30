package org.ivanivorontsov.stroka.run

import android.app.ActivityManager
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
import android.os.Process
import java.io.File

/**
 * Запуск JS / «Понятного» в отдельном процессе [JsEngineService].
 * Интерфейс тот же, что у [JsRunner], но зависший движок не блокирует UI,
 * а stop() завершает процесс движка, поэтому останавливается даже бесконечный цикл.
 */
class RemoteJsRunner(private val ctx: Context) {
    private val main = Handler(Looper.getMainLooper())
    private var engine: Messenger? = null
    private var bound = false
    private var sink: JsRunner.Sink? = null
    private var started = 0L
    private var runSeq = 0
    private var pendingStart: (() -> Unit)? = null
    private var waitingInput = false
    private var delivered = false
    /** Процесс движка завершаем сами — отключение не считается сбоем. */
    @Volatile private var intentionalKill = false
    var isRunning = false
        private set

    private val client = Messenger(Handler(Looper.getMainLooper()) { msg ->
        val s = sink
        when (msg.what) {
            JsEngineService.MSG_STARTED -> if (isRunning) {
                delivered = true
                readyTimer?.let { main.removeCallbacks(it) }
            }
            JsEngineService.MSG_OUTPUT -> if (isRunning && s != null) {
                delivered = true
                s.onOutput(msg.data.getString("text").orEmpty(), msg.data.getBoolean("error"))
            }
            JsEngineService.MSG_PROMPT -> if (isRunning && s != null) {
                delivered = true
                val id = msg.data.getInt("id")
                waitingInput = true
                s.onPrompt(msg.data.getString("message").orEmpty(), msg.data.getString("default").orEmpty()) { v ->
                    waitingInput = false
                    armWatchdog(runSeq)
                    val e = engine
                    if (e != null) try {
                        e.send(Message.obtain(null, JsEngineService.MSG_PROMPT_REPLY).apply {
                            data = Bundle().apply { putInt("id", id); putBoolean("cancelled", v == null); putString("value", v) }
                        })
                    } catch (_: Exception) {}
                }
            }
            JsEngineService.MSG_FINISHED -> if (isRunning && s != null) {
                isRunning = false
                cancelTimers()
                s.onFinished(msg.data.getInt("code"), msg.data.getLong("millis"))
                unbindLater()
            }
        }
        true
    })

    private var conn: ServiceConnection? = null

    /** Для каждого подключения своё соединение: запоздалое отключение прошлого процесса движка не трогает новый запуск. */
    private fun newConnection(seq: Int) = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            if (seq != runSeq) return
            engine = Messenger(service)
            pendingStart?.let { pendingStart = null; it() }
        }
        override fun onServiceDisconnected(name: ComponentName?) {
            if (seq != runSeq) return
            engine = null
            if (isRunning && !intentionalKill) {
                isRunning = false
                cancelTimers()
                sink?.onOutput("Движок выполнения был остановлен системой.\n", true)
                sink?.onFinished(137, System.currentTimeMillis() - started)
            }
        }
    }

    private var watchdog: Runnable? = null
    private var readyTimer: Runnable? = null
    private var unbindTask: Runnable? = null

    private fun cancelTimers() {
        watchdog?.let { main.removeCallbacks(it) }
        readyTimer?.let { main.removeCallbacks(it) }
    }

    private fun armWatchdog(seq: Int) {
        watchdog?.let { main.removeCallbacks(it) }
        val w = Runnable {
            if (seq != runSeq || !isRunning) return@Runnable
            if (waitingInput) { armWatchdog(seq); return@Runnable }
            sink?.onOutput("Программа остановлена: она не завершилась за " + (JsRunner.DEFAULT_TIMEOUT_MS / 1000) + " с. Возможно, бесконечный цикл или слишком долгий расчёт.\n", true)
            killEngine()
            isRunning = false
            sink?.onFinished(124, System.currentTimeMillis() - started)
        }
        watchdog = w
        main.postDelayed(w, JsRunner.DEFAULT_TIMEOUT_MS)
    }

    private fun armReadyTimer(seq: Int) {
        readyTimer?.let { main.removeCallbacks(it) }
        val t = Runnable {
            if (seq != runSeq || !isRunning || delivered) return@Runnable
            sink?.onOutput("Движок выполнения не ответил за " + (READY_TIMEOUT_MS / 1000) + " с — запуск отменён. Нажмите ▶ ещё раз.\n", true)
            killEngine()
            isRunning = false
            sink?.onFinished(125, System.currentTimeMillis() - started)
        }
        readyTimer = t
        main.postDelayed(t, READY_TIMEOUT_MS)
    }

    private fun unbindLater() {
        unbindTask?.let { main.removeCallbacks(it) }
        val t = Runnable { if (!isRunning) killEngine() }
        unbindTask = t
        main.postDelayed(t, 1500)
    }

    private fun killEngine() {
        intentionalKill = true
        pendingStart = null
        val e = engine
        if (e != null) try { e.send(Message.obtain(null, JsEngineService.MSG_STOP)) } catch (_: Exception) {}
        val c = conn
        if (bound && c != null) {
            try { ctx.unbindService(c) } catch (_: Exception) {}
            bound = false
        }
        conn = null
        engine = null
        try { ctx.stopService(Intent(ctx, JsEngineService::class.java)) } catch (_: Exception) {}
        // Если движок застрял в бесконечном цикле, он не обработает MSG_STOP — завершаем его процесс.
        try {
            val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val mine = Process.myPid()
            am.runningAppProcesses?.forEach { p ->
                if (p.pid != mine && p.processName == ctx.packageName + ":jsengine") Process.killProcess(p.pid)
            }
        } catch (_: Exception) {}
    }

    fun run(code: String, fileName: String, sink: JsRunner.Sink, enableSystemApi: Boolean = false) {
        if (isRunning) {
            sink.onOutput("■ предыдущий запуск ещё шёл\n", false)
        }
        killEngine()
        cancelTimers()
        unbindTask?.let { main.removeCallbacks(it) }
        val seq = ++runSeq
        this.sink = sink
        isRunning = true
        delivered = false
        waitingInput = false
        started = System.currentTimeMillis()
        val file = File(ctx.cacheDir, "jsengine-run.js")
        try {
            file.writeText(code)
        } catch (e: Exception) {
            isRunning = false
            sink.onOutput("Не удалось подготовить запуск: " + (e.message ?: "") + "\n", true)
            sink.onFinished(1, 0)
            return
        }
        pendingStart = {
            val e = engine
            if (e != null && seq == runSeq) try {
                e.send(Message.obtain(null, JsEngineService.MSG_RUN).apply {
                    replyTo = client
                    data = Bundle().apply { putString("path", file.absolutePath); putString("name", fileName); putBoolean("system", enableSystemApi) }
                })
            } catch (ex: Exception) {
                sink.onOutput("Не удалось запустить движок: " + (ex.message ?: "") + "\n", true)
            }
        }
        intentionalKill = false
        val c = newConnection(seq)
        conn = c
        bound = try {
            ctx.bindService(Intent(ctx, JsEngineService::class.java), c, Context.BIND_AUTO_CREATE)
        } catch (_: Exception) { false }
        if (!bound) {
            isRunning = false
            sink.onOutput("Не удалось запустить отдельный процесс движка.\n", true)
            sink.onFinished(1, 0)
            return
        }
        armWatchdog(seq)
        armReadyTimer(seq)
    }

    fun stop() {
        if (!isRunning) return
        runSeq++
        isRunning = false
        cancelTimers()
        killEngine()
        sink?.onOutput("Остановлено\n", true)
        sink?.onFinished(130, System.currentTimeMillis() - started)
    }

    fun release() {
        runSeq++
        isRunning = false
        cancelTimers()
        killEngine()
    }

    companion object {
        const val READY_TIMEOUT_MS = 20_000L
    }
}
