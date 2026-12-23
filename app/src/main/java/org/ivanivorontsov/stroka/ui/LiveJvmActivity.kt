package org.ivanivorontsov.stroka.ui

import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import com.google.android.material.appbar.MaterialToolbar
import dalvik.system.DexClassLoader
import org.ivanivorontsov.stroka.R
import org.ivanivorontsov.stroka.build.BuildCoordinator
import org.ivanivorontsov.stroka.build.JvmProgram
import java.io.File
import java.io.OutputStream
import java.io.PrintStream
import java.lang.reflect.InvocationTargetException
import java.util.concurrent.Executors

/**
 * Живой предпросмотр Android-экрана (Activity) на Kotlin или Java прямо внутри Строки без сборки APK:
 * kotlinc-android / ECJ → D8 → DexClassLoader → StrokaPreviewHost.
 */
class LiveJvmActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_NAME = "name"
        @Volatile var pendingCode: String? = null
        @Volatile var sink: ((String, Boolean) -> Unit)? = null
    }

    private val io = Executors.newSingleThreadExecutor()
    private lateinit var toolbar: MaterialToolbar
    private lateinit var container: FrameLayout
    private var liveInstance: Any? = null
    private var hostClass: Class<*>? = null
    private var code = ""
    private var fileName = "MainActivity.kt"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        fileName = intent.getStringExtra(EXTRA_NAME) ?: "MainActivity.kt"
        code = pendingCode.orEmpty()
        pendingCode = null

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        toolbar = MaterialToolbar(this).apply {
            title = "Предпросмотр · $fileName"
            setNavigationIcon(R.drawable.ic_close)
            setNavigationOnClickListener { finish() }
            menu.add(0, 1, 0, "Перезапустить").setShowAsAction(android.view.MenuItem.SHOW_AS_ACTION_ALWAYS)
            setOnMenuItemClickListener { item ->
                if (item.itemId == 1) { launchLive(); true } else false
            }
        }
        container = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        root.addView(toolbar)
        root.addView(container)
        setContentView(root)

        val baseTop = toolbar.paddingTop
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            toolbar.updatePadding(top = baseTop + bars.top, left = bars.left, right = bars.right)
            v.updatePadding(bottom = maxOf(bars.bottom, ime.bottom))
            insets
        }
        ViewCompat.requestApplyInsets(root)

        launchLive()
    }

    private fun launchLive() {
        shutdownLive()
        showLoading("Компилирую $fileName для живого предпросмотра…")
        io.execute {
            val oldOut = System.out
            val oldErr = System.err
            try {
                val assets = BuildCoordinator.prepare(this)
                val work = File(cacheDir, "jvm-live-" + System.nanoTime())
                cacheDir.listFiles { f -> f.isDirectory && f.name.startsWith("jvm-live-") && f != work }?.forEach { it.deleteRecursively() }
                val compiled = JvmProgram.compileLiveActivity(code, fileName, work, assets) { msg ->
                    emit("$msg\n", false)
                    runOnUiThread { showLoading(msg) }
                }
                val dexed = JvmProgram.dex(compiled, assets, work) { msg ->
                    emit("$msg\n", false)
                    runOnUiThread { showLoading(msg) }
                }
                val paths = listOfNotNull(
                    dexed.dexJar,
                    if (fileName.endsWith(".kt", true)) JvmProgram.stdlibDex(assets, cacheDir) else null
                )
                paths.forEach { it.setReadOnly() }
                val optDir = File(codeCacheDir, "jvm-live").apply { mkdirs() }
                val loader = DexClassLoader(
                    paths.joinToString(File.pathSeparator) { it.absolutePath },
                    optDir.absolutePath,
                    null,
                    ClassLoader.getSystemClassLoader().parent
                )
                val hCls = loader.loadClass(JvmProgram.PREVIEW_HOST_CLASS)
                val userCls = loader.loadClass(dexed.mainClass)
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    try {
                        System.setOut(PrintStream(Forward { emit(it, false) }, true, "UTF-8"))
                        System.setErr(PrintStream(Forward { emit(it, true) }, true, "UTF-8"))
                        container.removeAllViews()
                        hCls.getMethod("attach", android.app.Activity::class.java, ViewGroup::class.java)
                            .invoke(null, this, container)
                        val instance = userCls.getDeclaredConstructor().newInstance()
                        hostClass = hCls
                        liveInstance = instance
                        hCls.getMethod("__strokaLaunch").invoke(instance)
                        emit("▶ живой предпросмотр $fileName запущен\n", false)
                    } catch (e: InvocationTargetException) {
                        val cause = e.targetException ?: e
                        val msg = "Ошибка запуска экрана: ${cause.message ?: cause}\n" +
                            cause.stackTrace.take(8).joinToString("\n") { "  at $it" }
                        emit("$msg\n", true)
                        showError(msg)
                    } catch (e: Throwable) {
                        val msg = "Ошибка запуска экрана: ${e.message ?: e}"
                        emit("$msg\n", true)
                        showError(msg)
                    } finally {
                        System.setOut(oldOut)
                        System.setErr(oldErr)
                    }
                }
            } catch (e: Throwable) {
                val msg = e.message ?: e.toString()
                emit("$msg\n", true)
                runOnUiThread { showError(msg) }
            }
        }
    }

    private fun shutdownLive() {
        try {
            val inst = liveInstance
            val hCls = hostClass
            if (inst != null && hCls != null) {
                hCls.getMethod("__strokaShutdown").invoke(inst)
            }
            hCls?.getMethod("detach")?.invoke(null)
        } catch (_: Throwable) {}
        liveInstance = null
        hostClass = null
    }

    private fun showLoading(message: String) {
        container.removeAllViews()
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(48, 48, 48, 48)
            addView(ProgressBar(this@LiveJvmActivity))
            addView(TextView(this@LiveJvmActivity).apply {
                text = message
                textSize = 15f
                gravity = Gravity.CENTER
                setPadding(0, 24, 0, 0)
            })
        }
        container.addView(box, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }

    private fun showError(text: String) {
        container.removeAllViews()
        val tv = TextView(this).apply {
            this.text = "Не удалось открыть живой предпросмотр\n\n$text"
            setTextColor(Color.rgb(200, 40, 40))
            textSize = 14f
            setTextIsSelectable(true)
            setPadding(40, 40, 40, 40)
        }
        container.addView(ScrollView(this).apply { addView(tv) })
    }

    private fun emit(text: String, err: Boolean) {
        val s = sink ?: return
        runOnUiThread { s(text, err) }
    }

    override fun onDestroy() {
        shutdownLive()
        io.shutdownNow()
        super.onDestroy()
    }

    private class Forward(private val on: (String) -> Unit) : OutputStream() {
        private val buf = java.io.ByteArrayOutputStream()
        override fun write(b: Int) { buf.write(b); if (b == '\n'.code) flush() }
        override fun write(b: ByteArray, off: Int, len: Int) { buf.write(b, off, len); flush() }
        override fun flush() { if (buf.size() > 0) { on(buf.toString("UTF-8")); buf.reset() } }
    }
}
