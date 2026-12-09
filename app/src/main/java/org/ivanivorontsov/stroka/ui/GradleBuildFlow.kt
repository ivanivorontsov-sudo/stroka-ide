package org.ivanivorontsov.stroka.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.documentfile.provider.DocumentFile
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import org.ivanivorontsov.stroka.build.BuildCoordinator
import org.ivanivorontsov.stroka.build.BuildException
import org.ivanivorontsov.stroka.build.UserKey
import org.ivanivorontsov.stroka.build.gradle.GradleApkBuilder
import org.ivanivorontsov.stroka.build.gradle.GradleProject
import org.ivanivorontsov.stroka.build.gradle.ProjectImport
import org.ivanivorontsov.stroka.install.ApkInstaller
import java.io.File
import java.util.concurrent.Executors

/**
 * «Собрать APK из Gradle-проекта…»: выбор источника (текущий проект, папка, .zip, пример),
 * подписи (ключ устройства или свой .p12), сборка с журналом в консоли и установка.
 */
class GradleBuildFlow(
    private val act: ComponentActivity,
    private val log: (String, Boolean) -> Unit,
    private val status: (String) -> Unit,
    private val showConsole: () -> Unit,
    private val currentProject: () -> Pair<File?, Uri?>,
    private val outputTree: () -> Uri?,
    private val extraResources: (File) -> Map<String, ByteArray> = { emptyMap() },
    private val onSampleCreated: (File) -> Unit = {}
) {
    private val main = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()
    // Контекст Activity появляется только после attach(): в инициализаторе поля getSharedPreferences падает с NPE.
    private val sp by lazy { act.getSharedPreferences("stroka_gradle", Context.MODE_PRIVATE) }
    private var signingPending: ((Uri) -> Unit)? = null
    @Volatile private var busy = false
    private var lastApk: File? = null

    private val pickFolder = act.registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) chooseSigning { key -> run(key) { importTree(uri) } }
    }
    private val pickZip = act.registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) chooseSigning { key -> run(key) { importZip(uri) } }
    }
    private val pickKeystore = act.registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val cb = signingPending; signingPending = null
        if (uri != null && cb != null) cb(uri)
    }

    private val work get() = File(act.cacheDir, "gradle-build")

    fun start() {
        if (busy) { toast("Сборка Gradle уже идёт"); return }
        val (local, tree) = currentProject()
        val localRoot = local?.let { GradleProject.findRoot(it) }
        val items = ArrayList<Pair<String, () -> Unit>>()
        if (localRoot != null) items += "Текущий проект: ${localRoot.name}" to { chooseSigning { k -> run(k) { localRoot } } }
        else if (tree != null) items += "Текущая папка (SAF)" to { chooseSigning { k -> run(k) { importTree(tree) } } }
        items += "Выбрать папку проекта…" to { pickFolder.launch(null) }
        items += "Открыть архив .zip…" to { pickZip.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")) }
        items += "Создать пример проекта Gradle…" to { createSample() }
        if (lastApk?.isFile == true) items += "Установить последний APK (${lastApk!!.name})" to { install(lastApk!!) }
        MaterialAlertDialogBuilder(act)
            .setTitle("Собрать APK из Gradle-проекта")
            .setItems(items.map { it.first }.toTypedArray()) { _, i -> items[i].second() }
            .setNeutralButton("Что поддерживается") { _, _ -> showHelp() }
            .setNegativeButton("Отмена", null).show()
    }

    private fun showHelp() {
        MaterialAlertDialogBuilder(act).setTitle("Сборка из Gradle на телефоне")
            .setMessage(
                "Строка читает build.gradle / build.gradle.kts и libs.versions.toml без запуска Gradle, скачивает зависимости из Google Maven и Maven Central (с учётом POM и Gradle Module Metadata, кэш на телефоне) и собирает APK: aapt2 → kotlinc/ecj → d8 → zipalign → apksig.\n\n" +
                "Поддерживается: Java и Kotlin, AndroidX/AppCompat/Material, ViewBinding, BuildConfig и buildConfigField, resValue, manifestPlaceholders, несколько модулей (project(\":lib\")), libs/*.jar и .aar, jniLibs с готовыми .so.\n\n" +
                "Не поддерживается: Jetpack Compose, kapt/KSP и annotationProcessor (Room, Hilt, Dagger), Data Binding, NDK/CMake, flavors (берётся основной вариант), R8/минификация, свои плагины Gradle. Для таких проектов используйте GitHub Actions (шаблон gradle-multiplatform) или Android Studio.\n\n" +
                "Полный Gradle с JDK на телефоне не встроен: Android 10+ запрещает запускать скачанные программы из памяти приложения (W^X), а JDK+Gradle+AGP заняли бы больше 500 МБ."
            ).setPositiveButton("Понятно", null).show()
    }

    private fun createSample() {
        val names = try { act.assets.list("gradle-samples")?.sorted() ?: emptyList() } catch (_: Exception) { emptyList() }
        if (names.isEmpty()) { toast("Примеры не найдены"); return }
        MaterialAlertDialogBuilder(act).setTitle("Пример проекта Gradle")
            .setItems(names.toTypedArray()) { _, i ->
                val dest = uniqueDir(File(act.filesDir, "projects"), "gradle-" + names[i])
                copyAssetDir("gradle-samples/" + names[i], dest)
                toast("Проект создан: ${dest.name}")
                onSampleCreated(dest)
            }.setNegativeButton("Отмена", null).show()
    }

    private fun uniqueDir(parent: File, base: String): File {
        var f = File(parent, base); var n = 2
        while (f.exists()) f = File(parent, "$base-${n++}")
        return f
    }

    private fun copyAssetDir(path: String, dest: File) {
        val list = act.assets.list(path) ?: emptyArray()
        if (list.isEmpty()) {
            dest.parentFile?.mkdirs()
            act.assets.open(path).use { i -> dest.outputStream().use { i.copyTo(it) } }
            return
        }
        dest.mkdirs()
        for (n in list) copyAssetDir("$path/$n", File(dest, n))
    }

    /** Подпись: ключ устройства (по умолчанию) или свой .p12/.bks. */
    private fun chooseSigning(then: (UserKey?) -> Unit) {
        val group = RadioGroup(act).apply { orientation = RadioGroup.VERTICAL }
        val dev = RadioButton(act).apply { id = 1; text = "Ключ Строки на этом телефоне" }
        val own = RadioButton(act).apply { id = 2; text = "Свой ключ (.p12 / .pfx / .bks)" }
        group.addView(dev); group.addView(own)
        group.check(if (sp.getBoolean("own_key", false)) 2 else 1)
        val alias = EditText(act).apply { hint = "Псевдоним (alias), можно пусто"; setSingleLine(true); setText(sp.getString("alias", "")) }
        val pass = EditText(act).apply { hint = "Пароль хранилища"; setSingleLine(true); inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD }
        val note = TextView(act).apply { text = "Пароль не сохраняется. JKS на Android не читается — переведите его в PKCS12: keytool -importkeystore -srckeystore my.jks -destkeystore my.p12 -deststoretype PKCS12" ; textSize = 12f }
        val box = LinearLayout(act).apply {
            orientation = LinearLayout.VERTICAL
            val p = (24 * act.resources.displayMetrics.density).toInt()
            setPadding(p, p / 3, p, 0)
            addView(group); addView(alias); addView(pass); addView(note)
        }
        MaterialAlertDialogBuilder(act).setTitle("Подпись APK").setView(box)
            .setPositiveButton("Дальше") { _, _ ->
                val useOwn = group.checkedRadioButtonId == 2
                sp.edit().putBoolean("own_key", useOwn).putString("alias", alias.text.toString().trim()).apply()
                if (!useOwn) { then(null); return@setPositiveButton }
                val pw = pass.text.toString()
                val al = alias.text.toString().trim().ifBlank { null }
                signingPending = { uri ->
                    try {
                        val data = act.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: throw BuildException("Не удалось прочитать файл ключа.")
                        then(UserKey.fromPkcs12(data, pw.toCharArray(), al))
                    } catch (e: Exception) {
                        MaterialAlertDialogBuilder(act).setTitle("Ключ не подошёл").setMessage(e.message ?: e.toString()).setPositiveButton("ОК", null).show()
                    }
                }
                pickKeystore.launch(arrayOf("application/x-pkcs12", "application/octet-stream", "*/*"))
            }
            .setNegativeButton("Отмена", null).show()
    }

    private fun run(customKey: UserKey?, source: () -> File) {
        if (busy) { toast("Сборка Gradle уже идёт"); return }
        busy = true
        showConsole()
        status("Сборка Gradle…")
        log("▶ Сборка APK из Gradle-проекта\n", false)
        val t0 = System.nanoTime()
        io.execute {
            try {
                val dir = source()
                val assets = BuildCoordinator.prepare(act)
                val key = customKey ?: assets.userKey
                val w = work; File(w, "out").mkdirs()
                val tmp = File(w, "out/app.apk")
                val opts = GradleApkBuilder.Options(
                    key = key,
                    cacheDir = File(act.filesDir, "gradle-cache"),
                    kotlinStdlib = assets.kotlinStdlib,
                    extraResources = extraResources(dir)
                )
                val res = GradleApkBuilder.build(dir, File(w, "work"), assets.toolchain, opts, tmp) { line -> main.post { log(line + "\n", false) } }
                val name = res.applicationId + "-" + res.versionName + ".apk"
                val keep = File(act.cacheDir, "gradle-apk/$name").also { it.parentFile?.mkdirs(); it.delete() }
                res.apk.copyTo(keep, overwrite = true)
                lastApk = keep
                val tree = outputTree()
                var savedTo = "временную папку Строки"
                if (tree != null) try {
                    BuildCoordinator.writeToTree(act, tree, name, keep.readBytes()); savedTo = "выбранную папку сборки"
                } catch (e: Exception) { main.post { log("Не удалось записать в папку сборки: ${e.message}\n", true) } }
                val ms = (System.nanoTime() - t0) / 1_000_000
                main.post {
                    for (wn in res.warnings) log("⚠ $wn\n", true)
                    log("Готово за ${ms / 1000.0} с: $name, ${keep.length() / 1024} КБ, dex: ${res.dexCount}, библиотек: ${res.libraries.size}. Записан в $savedTo.\n", false)
                    status("Gradle: APK готов")
                    MaterialAlertDialogBuilder(act).setTitle("APK собран")
                        .setMessage("${res.applicationId} ${res.versionName} (${res.versionCode}), ${keep.length() / 1024} КБ.\nПодпись: SHA-256 ${key.sha256.take(16)}…")
                        .setPositiveButton("Установить") { _, _ -> install(keep) }
                        .setNegativeButton("Закрыть", null).show()
                }
            } catch (e: Throwable) {
                val msg = if (e is BuildException) e.message ?: "Ошибка сборки" else "Внутренняя ошибка: ${e.javaClass.simpleName}: ${e.message}"
                main.post { log("✖ $msg\n", true); status("Gradle: ошибка сборки") }
            } finally {
                busy = false
            }
        }
    }

    private fun install(apk: File) {
        if (!ApkInstaller.ensureAllowed(act)) return
        try { ApkInstaller.install(act, apk); toast("Устанавливаю ${apk.name}…") }
        catch (e: Exception) { log("Установка не началась: ${e.message}\n", true) }
    }

    private fun importZip(uri: Uri): File {
        main.post { log("Распаковка архива…\n", false) }
        val dest = File(work, "src")
        return act.contentResolver.openInputStream(uri)?.use { ProjectImport.unzip(it, dest) }
            ?: throw BuildException("Не удалось открыть архив.")
    }

    private fun importTree(uri: Uri): File {
        main.post { log("Копирую проект из выбранной папки…\n", false) }
        val root = DocumentFile.fromTreeUri(act, uri) ?: throw BuildException("Нет доступа к папке.")
        val dest = File(work, "src"); dest.deleteRecursively(); dest.mkdirs()
        var count = 0
        fun walk(d: DocumentFile, to: File) {
            for (c in d.listFiles()) {
                val n = c.name ?: continue
                if (c.isDirectory) { if (n !in ProjectImport.skipDirs) walk(c, File(to, n).also { it.mkdirs() }) }
                else if (c.isFile) {
                    if (++count > 50_000) throw BuildException("В папке слишком много файлов.")
                    act.contentResolver.openInputStream(c.uri)?.use { i -> File(to, n).outputStream().use { i.copyTo(it) } }
                }
            }
        }
        walk(root, dest)
        return ProjectImport.locateRoot(dest) ?: throw BuildException("В выбранной папке нет settings.gradle(.kts) или build.gradle(.kts).")
    }

    private fun toast(s: String) = Toast.makeText(act, s, Toast.LENGTH_SHORT).show()
}
