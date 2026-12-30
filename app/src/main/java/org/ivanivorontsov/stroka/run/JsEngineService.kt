package org.ivanivorontsov.stroka.run

import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.os.Process
import android.os.RemoteException
import android.webkit.WebView
import java.io.File

/**
 * Движок JavaScript / «Понятного» в отдельном процессе (:jsengine).
 *
 * WebView выполняет JavaScript в потоке, связанном с главным потоком своего процесса.
 * Раньше движок жил в процессе интерфейса, поэтому бесконечный цикл или долгая компиляция
 * блокировали весь интерфейс (иногда около двух минут), и кнопки «Стоп»/«Очистить» не работали.
 * Теперь зависший движок не мешает интерфейсу, а «Стоп» завершает процесс движка целиком.
 */
class JsEngineService : Service() {
    private lateinit var runner: JsRunner
    private var client: Messenger? = null
    private var promptSeq = 0
    private val prompts = HashMap<Int, (String?) -> Unit>()
    private val main = Handler(Looper.getMainLooper())

    private val incoming = Messenger(Handler(Looper.getMainLooper()) { msg ->
        when (msg.what) {
            MSG_RUN -> {
                client = msg.replyTo
                send(MSG_STARTED, Bundle())
                val d = msg.data
                val path = d.getString("path").orEmpty()
                val code = try { File(path).readText() } catch (e: Exception) { "" }
                val name = d.getString("name").orEmpty()
                val system = d.getBoolean("system")
                runner.run(code, name, object : JsRunner.Sink {
                    override fun onOutput(text: String, error: Boolean) {
                        send(MSG_OUTPUT, Bundle().apply { putString("text", text.take(200_000)); putBoolean("error", error) })
                    }
                    override fun onPrompt(message: String, default: String, result: (String?) -> Unit) {
                        val id = ++promptSeq
                        prompts[id] = result
                        send(MSG_PROMPT, Bundle().apply { putInt("id", id); putString("message", message); putString("default", default) })
                    }
                    override fun onFinished(code: Int, millis: Long) {
                        send(MSG_FINISHED, Bundle().apply { putInt("code", code); putLong("millis", millis) })
                    }
                }, system)
            }
            MSG_PROMPT_REPLY -> {
                val id = msg.data.getInt("id")
                val cancelled = msg.data.getBoolean("cancelled")
                val value = msg.data.getString("value")
                prompts.remove(id)?.invoke(if (cancelled) null else value.orEmpty())
            }
            MSG_STOP -> {
                runner.stop()
                // Процесс всё равно будет завершён клиентом; на всякий случай.
            }
        }
        true
    })

    private fun send(what: Int, data: Bundle) {
        val c = client ?: return
        try {
            c.send(Message.obtain(null, what).apply { this.data = data })
        } catch (_: RemoteException) {
        }
    }

    override fun onCreate() {
        super.onCreate()
        if (Build.VERSION.SDK_INT >= 28) {
            try { WebView.setDataDirectorySuffix("jsengine") } catch (_: Exception) {}
        }
        runner = JsRunner(this)
    }

    override fun onBind(intent: Intent?): IBinder = incoming.binder

    override fun onDestroy() {
        runner.release()
        super.onDestroy()
        // Процесс движка одноразовый: после отключения не оставляем его висеть в памяти.
        main.post { Process.killProcess(Process.myPid()) }
    }

    companion object {
        const val MSG_RUN = 1
        const val MSG_STOP = 2
        const val MSG_PROMPT_REPLY = 3
        const val MSG_OUTPUT = 10
        const val MSG_PROMPT = 11
        const val MSG_FINISHED = 12
        const val MSG_STARTED = 13
    }
}
