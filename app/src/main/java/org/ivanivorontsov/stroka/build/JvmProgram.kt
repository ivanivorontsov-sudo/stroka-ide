package org.ivanivorontsov.stroka.build

import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Один файл Kotlin или Java с функцией main или Activity → классы (kotlinc с -no-jdk / ECJ) → DEX (D8).
 * Запускается в Строке без проекта и без APK (см. run/JvmRunner и ui/LiveJvmActivity).
 */
object JvmProgram {
    enum class Kind { CONSOLE, ANDROID_ACTIVITY, NONE }

    class Compiled(val classesDir: File, val mainClass: String, val dexJar: File?)

    private val ktMain = Regex("""(?m)^\s*fun\s+main\s*\(""")
    private val javaMain = Regex("""static\s+(public\s+)?void\s+main\s*\(""")
    private val activity = Regex(""":\s*(?:android\.app\.|androidx\.appcompat\.app\.|androidx\.activity\.)?(Activity|AppCompatActivity|ComponentActivity)\s*\(|extends\s+(?:android\.app\.|androidx\.appcompat\.app\.|androidx\.activity\.)?(Activity|AppCompatActivity|ComponentActivity)\b""")
    private val resourceR = Regex("""\bR\.(layout|id|drawable|string|color|mipmap|menu|xml|raw|dimen|style)\.""")

    fun kind(fileName: String, source: String): Kind {
        val lower = fileName.lowercase()
        val kt = lower.endsWith(".kt")
        val java = lower.endsWith(".java")
        if (!kt && !java) return Kind.NONE
        if (activity.containsMatchIn(source)) return Kind.ANDROID_ACTIVITY
        if (kt && ktMain.containsMatchIn(source)) return Kind.CONSOLE
        if (java && javaMain.containsMatchIn(source)) return Kind.CONSOLE
        return Kind.NONE
    }

    fun usesResourceR(source: String): Boolean = resourceR.containsMatchIn(source)

    private fun pkg(source: String): String =
        Regex("""(?m)^\s*package\s+([\p{L}_][\p{L}\p{N}_.]*)""").find(source)?.groupValues?.get(1).orEmpty()

    fun compile(source: String, fileName: String, work: File, assets: BuildAssets, log: (String) -> Unit = {}): Compiled {
        work.deleteRecursively()
        val src = File(work, "src").apply { mkdirs() }
        val classes = File(work, "classes").apply { mkdirs() }
        val p = pkg(source)
        val dir = if (p.isEmpty()) src else File(src, p.replace('.', '/')).apply { mkdirs() }
        val pkgLine = if (p.isEmpty()) "" else "package $p\n"
        val main: String
        if (fileName.lowercase().endsWith(".kt")) {
            val body = source.replace(Regex("""\bexitProcess\s*\("""), "__strokaExit(").replace(Regex("""\bSystem\.exit\s*\("""), "__strokaExit(")
            File(dir, "StrokaMain.kt").writeText(body)
            // Своё исключение в пакете программы, чтобы она не зависела от классов Строки
            File(dir, "StrokaExit.kt").writeText(pkgLine + "\nclass StrokaExitException(@JvmField val code: Int) : RuntimeException(\"exit \" + code)\nfun __strokaExit(code: Int): Nothing = throw StrokaExitException(code)\n")
            val stdlib = assets.kotlinStdlib ?: throw BuildException("Для Kotlin не найден kotlin-stdlib.")
            log("Компилирую Kotlin (kotlinc, один файл)")
            KotlinCompile.compile(listOf(File(dir, "StrokaMain.kt"), File(dir, "StrokaExit.kt")), assets.toolchain.androidJar, stdlib, classes)
            main = (if (p.isEmpty()) "" else "$p.") + "StrokaMainKt"
        } else {
            val cls = Regex("""(?:public\s+)?(?:final\s+)?class\s+([\p{L}_$][\p{L}\p{N}_$]*)[^{]*\{""").findAll(source)
                .map { it.groupValues[1] }.firstOrNull { name ->
                    val i = source.indexOf("class $name"); val j = source.indexOf("class ", i + 6).let { if (it < 0) source.length else it }
                    javaMain.containsMatchIn(source.substring(i, j))
                } ?: throw BuildException("Не найден класс с методом public static void main(String[] args).")
            val body = source.replace(Regex("""\bSystem\.exit\s*\("""), "StrokaExit.exit(")
            File(dir, "$cls.java").writeText(body)
            File(dir, "StrokaExit.java").writeText((if (p.isEmpty()) "" else "package $p;\n") +
                "public final class StrokaExit extends RuntimeException {\n  public final int code;\n  private StrokaExit(int c) { super(\"exit \" + c); code = c; }\n  public static void exit(int c) { throw new StrokaExit(c); }\n}\n")
            log("Компилирую Java (ECJ, один файл)")
            JavaCompile.compile(listOf(File(dir, "$cls.java"), File(dir, "StrokaExit.java")), assets.toolchain.androidJar, classes, emptyList(), assets.toolchain.coreLambdaStubs)
            main = (if (p.isEmpty()) "" else "$p.") + cls
        }
        return Compiled(classes, main, null)
    }

    /**
     * Компилирует Activity на Kotlin или Java для живого предпросмотра внутри Строки (LiveJvmActivity)
     * без сборки APK: подменяет базовый класс на сгенерированный StrokaPreviewHost (ContextWrapper).
     */
    fun compileLiveActivity(source: String, fileName: String, work: File, assets: BuildAssets, log: (String) -> Unit = {}): Compiled {
        if (usesResourceR(source)) {
            throw BuildException(
                "Файл использует XML-ресурсы R.* (например R.layout.* или R.id.*). " +
                    "Живой предпросмотр без сборки APK поддерживает программный интерфейс Android (LinearLayout, TextView, Button, EditText, Toast и др.). " +
                    "Для XML-разметки соберите APK через меню."
            )
        }
        work.deleteRecursively()
        val src = File(work, "src").apply { mkdirs() }
        val classes = File(work, "classes").apply { mkdirs() }
        val hostDir = File(src, "org/ivanivorontsov/stroka/live").apply { mkdirs() }
        val p = pkg(source)
        val dir = if (p.isEmpty()) src else File(src, p.replace('.', '/')).apply { mkdirs() }
        val isKt = fileName.lowercase().endsWith(".kt")

        if (isKt) {
            val ktClsRe = Regex("""class\s+([\p{L}_][\p{L}\p{N}_]*)\s*:\s*(?:android\.app\.|androidx\.appcompat\.app\.|androidx\.activity\.)?(?:Activity|AppCompatActivity|ComponentActivity)\s*\(\s*\)""")
            val m = ktClsRe.find(source)
                ?: throw BuildException("Не найден класс Activity с конструктором без параметров для живого предпросмотра.")
            val clsName = m.groupValues[1]
            val rewritten = source
                .replace(Regex("""(?m)^\s*import\s+androidx\.(?:appcompat\.app\.AppCompatActivity|activity\.ComponentActivity)\s*$"""), "")
                .replace(ktClsRe, "class $clsName : org.ivanivorontsov.stroka.live.StrokaPreviewHost()")
            val userFile = File(dir, "$clsName.kt").apply { writeText(rewritten) }
            val hostFile = File(hostDir, "StrokaPreviewHost.kt").apply { writeText(PREVIEW_HOST_KT) }
            val stdlib = assets.kotlinStdlib ?: throw BuildException("Для Kotlin не найден kotlin-stdlib.")
            log("Компилирую Kotlin Activity для живого предпросмотра…")
            KotlinCompile.compile(listOf(hostFile, userFile), assets.toolchain.androidJar, stdlib, classes)
            val fqcn = (if (p.isEmpty()) "" else "$p.") + clsName
            return Compiled(classes, fqcn, null)
        } else {
            val javaClsRe = Regex("""((?:public\s+)?(?:final\s+)?class\s+([\p{L}_$][\p{L}\p{N}_$]*)\s+extends\s+)(?:android\.app\.|androidx\.appcompat\.app\.|androidx\.activity\.)?(?:Activity|AppCompatActivity|ComponentActivity)\b""")
            val m = javaClsRe.find(source)
                ?: throw BuildException("Не найден класс Activity для живого предпросмотра.")
            val clsName = m.groupValues[2]
            val rewritten = source
                .replace(Regex("""(?m)^\s*import\s+androidx\.(?:appcompat\.app\.AppCompatActivity|activity\.ComponentActivity)\s*;\s*$"""), "")
                .replace(javaClsRe, "$1org.ivanivorontsov.stroka.live.StrokaPreviewHost")
            val userFile = File(dir, "$clsName.java").apply { writeText(rewritten) }
            val hostFile = File(hostDir, "StrokaPreviewHost.java").apply { writeText(PREVIEW_HOST_JAVA) }
            log("Компилирую Java Activity для живого предпросмотра…")
            JavaCompile.compile(listOf(hostFile, userFile), assets.toolchain.androidJar, classes, emptyList(), assets.toolchain.coreLambdaStubs)
            val fqcn = (if (p.isEmpty()) "" else "$p.") + clsName
            return Compiled(classes, fqcn, null)
        }
    }

    /** DEX для запуска на Android: program.jar с classes.dex. kotlin-stdlib дексуется один раз и кэшируется. */
    fun dex(c: Compiled, assets: BuildAssets, work: File, log: (String) -> Unit = {}): Compiled {
        log("d8: DEX")
        val classFiles = c.classesDir.walkTopDown().filter { it.isFile && it.name.endsWith(".class") }.toList()
        val out = File(work, "dex").apply { deleteRecursively(); mkdirs() }
        val dex = Dexer.toDex(classFiles, assets.toolchain.androidJar, out)
        val jar = File(work, "program.jar")
        ZipOutputStream(jar.outputStream()).use { z -> z.putNextEntry(ZipEntry("classes.dex")); dex.inputStream().use { it.copyTo(z) }; z.closeEntry() }
        return Compiled(c.classesDir, c.mainClass, jar)
    }

    fun stdlibDex(assets: BuildAssets, cache: File): File? {
        val std = assets.kotlinStdlib ?: return null
        val jar = File(cache, "kotlin-stdlib-" + std.length() + ".dex.jar")
        if (jar.isFile) return jar
        val out = File(cache, "stdlib-dex").apply { deleteRecursively(); mkdirs() }
        val cmd = com.android.tools.r8.D8Command.builder()
            .addProgramFiles(std.toPath())
            .addLibraryFiles(assets.toolchain.androidJar.toPath())
            .setMinApiLevel(26)
            .setOutput(out.toPath(), com.android.tools.r8.OutputMode.DexIndexed).build()
        com.android.tools.r8.D8.run(cmd)
        val tmp = File(cache, jar.name + ".tmp")
        ZipOutputStream(tmp.outputStream()).use { z ->
            out.listFiles { f -> f.name.endsWith(".dex") }!!.sortedBy { it.name }.forEach { f -> z.putNextEntry(ZipEntry(f.name)); f.inputStream().use { it.copyTo(z) }; z.closeEntry() }
        }
        tmp.renameTo(jar)
        return jar
    }

    const val PREVIEW_HOST_CLASS = "org.ivanivorontsov.stroka.live.StrokaPreviewHost"

    private const val PREVIEW_HOST_KT = """package org.ivanivorontsov.stroka.live

import android.app.ActionBar
import android.app.Activity
import android.content.ContextWrapper
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.TextView

open class StrokaPreviewHost() : ContextWrapper(requireHost()) {
    companion object {
        @Volatile @JvmStatic var hostActivity: Activity? = null
        @Volatile @JvmStatic var hostContainer: ViewGroup? = null

        @JvmStatic fun attach(activity: Activity, container: ViewGroup) {
            hostActivity = activity
            hostContainer = container
        }

        @JvmStatic fun detach() {
            hostActivity = null
            hostContainer = null
        }

        @JvmStatic fun requireHost(): Activity =
            hostActivity ?: throw IllegalStateException("StrokaPreviewHost не подключён к экрану предпросмотра")
    }

    protected open fun onCreate(savedInstanceState: Bundle?) {}
    protected open fun onStart() {}
    protected open fun onResume() {}
    protected open fun onPause() {}
    protected open fun onStop() {}
    protected open fun onDestroy() {}

    fun __strokaLaunch() {
        onCreate(null)
        onStart()
        onResume()
    }

    fun __strokaShutdown() {
        onPause()
        onStop()
        onDestroy()
    }

    open fun setContentView(view: View) {
        val c = hostContainer ?: return
        c.removeAllViews()
        c.addView(view, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }

    open fun setContentView(view: View, params: ViewGroup.LayoutParams) {
        val c = hostContainer ?: return
        c.removeAllViews()
        c.addView(view, params)
    }

    open fun setContentView(layoutResID: Int) {
        val tv = TextView(this)
        tv.text = "XML-разметка (R.layout.*) требует сборки APK. Программный UI работает в живом предпросмотре."
        tv.setPadding(40, 40, 40, 40)
        setContentView(tv)
    }

    open fun <T : View> findViewById(id: Int): T? = hostContainer?.findViewById(id)

    open fun setTitle(title: CharSequence?) { hostActivity?.title = title }
    open fun setTitle(titleId: Int) { hostActivity?.setTitle(titleId) }
    open fun getTitle(): CharSequence? = hostActivity?.title
    open fun getWindow(): Window = requireHost().window
    open fun getIntent(): Intent = requireHost().intent
    open fun getLayoutInflater(): LayoutInflater = requireHost().layoutInflater
    open fun runOnUiThread(action: Runnable) { requireHost().runOnUiThread(action) }
    open fun finish() { hostActivity?.finish() }
    open fun getActionBar(): ActionBar? = null
    open fun getSupportActionBar(): Any? = null
    open fun onBackPressed() { finish() }
}
"""

    private const val PREVIEW_HOST_JAVA = """package org.ivanivorontsov.stroka.live;

import android.app.ActionBar;
import android.app.Activity;
import android.content.ContextWrapper;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.TextView;

public class StrokaPreviewHost extends ContextWrapper {
    public static volatile Activity hostActivity;
    public static volatile ViewGroup hostContainer;

    public static void attach(Activity activity, ViewGroup container) {
        hostActivity = activity;
        hostContainer = container;
    }

    public static void detach() {
        hostActivity = null;
        hostContainer = null;
    }

    public static Activity requireHost() {
        Activity a = hostActivity;
        if (a == null) throw new IllegalStateException("StrokaPreviewHost не подключён к экрану предпросмотра");
        return a;
    }

    public StrokaPreviewHost() {
        super(requireHost());
    }

    protected void onCreate(Bundle savedInstanceState) {}
    protected void onStart() {}
    protected void onResume() {}
    protected void onPause() {}
    protected void onStop() {}
    protected void onDestroy() {}

    public void __strokaLaunch() {
        onCreate(null);
        onStart();
        onResume();
    }

    public void __strokaShutdown() {
        onPause();
        onStop();
        onDestroy();
    }

    public void setContentView(View view) {
        ViewGroup c = hostContainer;
        if (c == null) return;
        c.removeAllViews();
        c.addView(view, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    public void setContentView(View view, ViewGroup.LayoutParams params) {
        ViewGroup c = hostContainer;
        if (c == null) return;
        c.removeAllViews();
        c.addView(view, params);
    }

    public void setContentView(int layoutResID) {
        TextView tv = new TextView(this);
        tv.setText("XML-разметка (R.layout.*) требует сборки APK. Программный UI работает в живом предпросмотре.");
        tv.setPadding(40, 40, 40, 40);
        setContentView(tv);
    }

    public <T extends View> T findViewById(int id) {
        ViewGroup c = hostContainer;
        return c == null ? null : c.findViewById(id);
    }

    public void setTitle(CharSequence title) { if (hostActivity != null) hostActivity.setTitle(title); }
    public void setTitle(int titleId) { if (hostActivity != null) hostActivity.setTitle(titleId); }
    public CharSequence getTitle() { return hostActivity != null ? hostActivity.getTitle() : ""; }
    public Window getWindow() { return requireHost().getWindow(); }
    public Intent getIntent() { return requireHost().getIntent(); }
    public LayoutInflater getLayoutInflater() { return requireHost().getLayoutInflater(); }
    public void runOnUiThread(Runnable action) { requireHost().runOnUiThread(action); }
    public void finish() { if (hostActivity != null) hostActivity.finish(); }
    public ActionBar getActionBar() { return null; }
    public Object getSupportActionBar() { return null; }
    public void onBackPressed() { finish(); }
}
"""
}
