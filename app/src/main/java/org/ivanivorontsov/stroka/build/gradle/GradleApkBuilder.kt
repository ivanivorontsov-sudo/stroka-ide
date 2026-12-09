package org.ivanivorontsov.stroka.build.gradle

import com.android.tools.r8.CompilationMode
import com.android.tools.r8.D8
import com.android.tools.r8.D8Command
import com.android.tools.r8.OutputMode
import org.ivanivorontsov.stroka.build.BuildException
import org.ivanivorontsov.stroka.build.JavaCompile
import org.ivanivorontsov.stroka.build.KotlinCompile
import org.ivanivorontsov.stroka.build.LibFetch
import org.ivanivorontsov.stroka.build.Proc
import org.ivanivorontsov.stroka.build.Toolchain
import org.ivanivorontsov.stroka.build.UserKey
import org.ivanivorontsov.stroka.build.ZipArchive
import org.ivanivorontsov.stroka.build.ZipEntryData
import org.w3c.dom.Document
import org.w3c.dom.Element
import java.io.File
import java.io.StringWriter
import java.util.zip.ZipFile
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.transform.OutputKeys
import javax.xml.transform.TransformerFactory
import javax.xml.transform.dom.DOMSource
import javax.xml.transform.stream.StreamResult

/**
 * Сборщик APK из «сырого» Android-проекта Gradle (режим «лёгкий»): Gradle не запускается, вместо него —
 * встроенная цепочка Строки: aapt2 → ecj/kotlinc → d8 → zip → zipalign → apksig.
 * Схема та же, что у APKBuilder/Sketchware/Cosmic IDE; код написан для Строки (MIT).
 */
object GradleApkBuilder {
    class Options(
        val key: UserKey,
        val cacheDir: File,
        val allowDownload: Boolean = true,
        val kotlinStdlib: File? = null,
        val viewBindingVersion: String = "8.7.3",
        val extraResources: Map<String, ByteArray> = emptyMap()
    )

    class Result(val apk: File, val applicationId: String, val versionName: String, val versionCode: Int, val minSdk: Int,
                 val dexCount: Int, val libraries: List<String>, val warnings: List<String>)

    /** Что точно не соберётся без настоящего Gradle. Пусто — можно собирать. */
    fun unsupported(p: GProject, app: GModule): List<String> {
        val out = ArrayList<String>()
        val mods = listOf(app) + localModules(p, app)
        for (m in mods) {
            val pl = m.plugins
            fun has(vararg ids: String) = ids.any { it in pl }
            if (m.compose) out.add("Jetpack Compose (${m.path}): нужен плагин компилятора Compose — во встроенном kotlinc его нет.")
            if (has("kotlin-kapt", "org.jetbrains.kotlin.kapt") || m.deps.any { it.conf.startsWith("kapt") })
                out.add("kapt (${m.path}): обработка аннотаций Kotlin не поддерживается (Room, Dagger/Hilt, Glide-compiler…).")
            if (has("com.google.devtools.ksp") || m.deps.any { it.conf == "ksp" }) out.add("KSP (${m.path}): обработчики KSP не поддерживаются.")
            if (m.deps.any { it.conf == "annotationProcessor" }) out.add("annotationProcessor (${m.path}): обработчики аннотаций Java на телефоне не запускаются.")
            if (has("dagger.hilt.android.plugin", "com.google.dagger.hilt.android")) out.add("Hilt (${m.path}): нужен плагин Gradle и kapt/ksp.")
            if (has("kotlin-parcelize", "org.jetbrains.kotlin.plugin.parcelize")) out.add("kotlin-parcelize (${m.path}): плагин компилятора Kotlin не поддерживается — напишите Parcelable вручную.")
            if (has("org.jetbrains.kotlin.plugin.serialization", "kotlinx-serialization")) out.add("kotlinx.serialization (${m.path}): плагин компилятора не поддерживается.")
            if (m.dataBinding) out.add("Data Binding (${m.path}): не поддерживается (ViewBinding — поддерживается).")
            if (m.nativeBuild) out.add("NDK/CMake (${m.path}): externalNativeBuild не поддерживается. Готовые .so из src/main/jniLibs — можно.")
            if (has("androidx.navigation.safeargs", "androidx.navigation.safeargs.kotlin")) out.add("Navigation Safe Args (${m.path}): генератор плагина не поддерживается.")
            if (has("com.google.gms.google-services")) out.add("google-services (${m.path}): обработка google-services.json не поддерживается.")
            if (has("com.google.firebase.crashlytics", "androidx.room", "io.realm.kotlin", "com.squareup.wire", "com.google.protobuf", "com.apollographql.apollo3"))
                out.add("Плагин кодогенерации (${m.path}: ${pl.joinToString()}) не поддерживается.")
        }
        return out.distinct()
    }

    fun localModules(p: GProject, from: GModule): List<GModule> {
        val out = LinkedHashMap<String, GModule>()
        fun walk(m: GModule) {
            for (d in m.deps) if (d is GDep.Project && d.conf.isPackaged()) {
                val sub = p.modules[d.path] ?: throw BuildException("Модуль ${d.path} из зависимостей ${m.path} не найден в settings.gradle.")
                if (out.put(sub.path, sub) == null) walk(sub)
            }
        }
        walk(from)
        return out.values.toList()
    }

    private fun String.isPackaged() = this in setOf("implementation", "api", "compile", "runtimeOnly", "apk", "debugImplementation", "debugApi", "debugRuntimeOnly")
    private fun String.isCompile() = isPackaged() || this in setOf("compileOnly", "provided", "debugCompileOnly")

    fun build(projectDir: File, work: File, toolchain: Toolchain, opts: Options, outApk: File, log: (String) -> Unit = {}): Result {
        toolchain.check()?.let { throw BuildException(it) }
        val root = GradleProject.findRoot(projectDir) ?: throw BuildException("В папке «${projectDir.name}» нет settings.gradle(.kts) или build.gradle(.kts) — это не проект Gradle.")
        log("Проект Gradle: ${root.name}")
        val p = GradleProject.load(root)
        p.warnings.forEach { log("⚠ $it") }
        val app = p.app() ?: throw BuildException("Не найден модуль приложения (plugins { id(\"com.android.application\") }).\nМодули: " +
            p.modules.keys.joinToString().ifEmpty { "нет" } + ". Библиотеки и модули на чистом Java/Kotlin как отдельный APK не собираются.")
        val problems = unsupported(p, app)
        if (problems.isNotEmpty()) {
            throw BuildException("Этот проект использует то, что лёгкий сборщик Строки не умеет:\n" + problems.joinToString("\n") { "• $it" } +
                "\n\nЧто можно сделать: собрать проект в GitHub Actions (Git → Actions, шаблон templates/github-actions/gradle-multiplatform.yml) или на компьютере в Android Studio.")
        }
        val warnings = ArrayList<String>()
        if (app.flavors.isNotEmpty()) warnings.add("productFlavors (${app.flavors.joinToString()}) игнорируются: собирается основной вариант debug без флейворов.")
        if (app.coreLibraryDesugaring) warnings.add("coreLibraryDesugaring не поддерживается: java.time и др. работают только на Android 8+ (minSdk 26).")
        val modules = localModules(p, app)
        val namespace = app.namespace ?: manifestPackage(app.manifest) ?: throw BuildException("Не задан namespace в android { } и нет package в AndroidManifest.xml.")
        val appId = app.applicationId ?: namespace
        val minSdk = app.minSdk ?: 21
        val targetSdk = app.targetSdk ?: app.compileSdk ?: 35
        val versionCode = app.versionCode ?: 1
        val versionName = app.versionName ?: "1.0"
        log("applicationId=$appId, namespace=$namespace, minSdk=$minSdk, targetSdk=$targetSdk, версия $versionName ($versionCode)")
        if (!app.manifest.isFile) throw BuildException("Нет файла ${app.manifest.relativeTo(root)}")
        val unknown = (listOf(app) + modules).flatMap { m -> m.deps.filterIsInstance<GDep.Unknown>().filter { it.conf.isCompile() }.map { "${m.path}: ${it.conf}(${it.text})" } }
        unknown.forEach { warnings.add("Не понял зависимость $it — пропускаю.") }
        warnings.forEach { log("⚠ $it") }

        work.deleteRecursively(); work.mkdirs()
        val gen = File(work, "gen").apply { mkdirs() }
        val classes = File(work, "classes").apply { mkdirs() }
        val compiled = File(work, "compiled").apply { mkdirs() }
        val out = File(work, "out").apply { mkdirs() }

        // ---------- зависимости ----------
        val allMods = listOf(app) + modules
        val roots = ArrayList<MavenResolver.Req>()
        val platforms = ArrayList<MavenResolver.Req>()
        val localJars = ArrayList<Pair<File, Boolean>>()
        val anyKotlin = allMods.any { m -> m.javaSrcDirs.any { d -> d.walkTopDown().any { it.name.endsWith(".kt") } } }
        for (m in allMods) for (d in m.deps) {
            if (!d.conf.isCompile()) continue
            val runtime = d.conf.isPackaged()
            when (d) {
                is GDep.Maven -> roots.add(MavenResolver.Req(d.group, d.name, d.version,
                    d.excludes.map { (g, n) -> (g ?: "*") + ":" + (n ?: "*") }.toSet(), runtime))
                is GDep.Platform -> platforms.add(MavenResolver.Req(d.group, d.name, d.version))
                is GDep.Files -> d.paths.forEach { localJars.add(File(m.dir, it) to runtime) }
                is GDep.FileTree -> File(m.dir, d.dir).takeIf { it.isDirectory }?.walkTopDown()?.filter { f ->
                    f.isFile && d.include.any { pat -> globMatch(pat, f.relativeTo(File(m.dir, d.dir)).path) }
                }?.forEach { localJars.add(it to runtime) }
                else -> {}
            }
        }
        if (allMods.any { it.viewBinding }) roots.add(MavenResolver.Req("androidx.databinding", "viewbinding", opts.viewBindingVersion))
        val globalEx = allMods.flatMap { it.globalExcludes }.map { (g, n) -> (g ?: "*") + ":" + (n ?: "*") }.toSet()
        val resolved = if (roots.isEmpty()) emptyList() else {
            log("Зависимости Maven: ${roots.size} прямых, разрешаю транзитивные…")
            val r = MavenResolver(p.repositories, File(opts.cacheDir, "maven"), opts.allowDownload, log)
            try { r.resolve(roots, platforms, globalEx) } finally { r.close() }
        }
        log("Библиотек всего: ${resolved.size}")
        val aars = resolved.filter { it.ext == "aar" && it.file != null }.map { it to extractAar(it.file!!, File(opts.cacheDir, "aar")) }
        val compileJars = ArrayList<File>()
        val runtimeJars = ArrayList<File>()
        for (r in resolved) if (r.ext == "jar" && r.file != null) { compileJars.add(r.file); if (r.runtime) runtimeJars.add(r.file) }
        for ((r, a) in aars) { a.jars.forEach { compileJars.add(it); if (r.runtime) runtimeJars.add(it) } }
        for ((f, rt) in localJars) {
            if (!f.isFile) { log("⚠ Нет файла ${f.path}"); continue }
            if (f.name.endsWith(".aar")) {
                val a = extractAar(f, File(opts.cacheDir, "aar"))
                a.jars.forEach { compileJars.add(it); if (rt) runtimeJars.add(it) }
            } else { compileJars.add(f); if (rt) runtimeJars.add(f) }
        }
        val localAars = localJars.filter { it.first.name.endsWith(".aar") && it.first.isFile }.map { extractAar(it.first, File(opts.cacheDir, "aar")) }
        val allAars = aars.map { it.second } + localAars
        var stdlib: File? = runtimeJars.firstOrNull { it.name.startsWith("kotlin-stdlib-") && !it.name.contains("jdk") && !it.name.contains("common") }
        if (anyKotlin && stdlib == null) {
            stdlib = opts.kotlinStdlib ?: throw BuildException("В проекте есть Kotlin, но нет kotlin-stdlib.")
            compileJars.add(stdlib); runtimeJars.add(stdlib)
            log("Kotlin: добавляю встроенный kotlin-stdlib (${stdlib.name})")
        }

        // ---------- манифест ----------
        val libManifests = modules.map { it.manifest to (it.namespace ?: manifestPackage(it.manifest)) } + allAars.map { it.manifest to it.pkg }
        val placeholders = HashMap<String, String>()
        allMods.reversed().forEach { placeholders.putAll(it.placeholders) }
        placeholders["applicationId"] = appId
        val merged = File(work, "AndroidManifest.xml")
        merged.writeText(ManifestMerge.merge(app.manifest, namespace, libManifests.filter { it.first.isFile }, placeholders))

        // ---------- ресурсы ----------
        val resZips = ArrayList<File>()
        for ((i, a) in allAars.withIndex()) {
            if (a.res == null) continue
            resZips.add(compileResCached(toolchain, a.res, File(opts.cacheDir, "aapt2"), a.key, work))
            if (i % 10 == 9) log("aapt2: ресурсы библиотек ${i + 1}/${allAars.size}")
        }
        for (m in modules.reversed() + app) {
            for ((j, rd) in m.resDirs.withIndex()) {
                val z = File(compiled, "${m.path.replace(':', '_')}-$j.zip")
                Proc.require(listOf(toolchain.aapt2.absolutePath, "compile", "--dir", rd.absolutePath, "-o", z.absolutePath), work, err = "aapt2 не смог скомпилировать ресурсы ${rd.relativeTo(root)}")
                resZips.add(z)
            }
        }
        val genRes = File(work, "genres/values").apply { mkdirs() }
        val rv = allMods.flatMap { it.resValues }
        if (rv.isNotEmpty() || opts.extraResources.isNotEmpty()) {
            val resRoot = genRes.parentFile
            if (rv.isNotEmpty()) File(genRes, "gradleResValues.xml").writeText("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<resources>\n" +
                rv.joinToString("") { (t, n, v) -> "  <item type=\"$t\" name=\"$n\">${xmlEsc(v)}</item>\n" } + "</resources>\n")
            for ((path, data) in opts.extraResources) if (path.startsWith("res/")) File(resRoot, path.removePrefix("res/")).apply { parentFile.mkdirs(); writeBytes(data) }
            val z = File(compiled, "genres.zip")
            Proc.require(listOf(toolchain.aapt2.absolutePath, "compile", "--dir", resRoot.absolutePath, "-o", z.absolutePath), work, err = "aapt2: resValue")
            resZips.add(z)
        }
        val assetsDir = File(work, "assets").apply { mkdirs() }
        for (a in allAars) a.assets?.copyRecursively(assetsDir, overwrite = true)
        for (m in modules.reversed() + app) m.assetDirs.forEach { it.copyRecursively(assetsDir, overwrite = true) }
        for ((path, data) in opts.extraResources) if (path.startsWith("assets/")) File(assetsDir, path.removePrefix("assets/")).apply { parentFile.mkdirs(); writeBytes(data) }

        val extraPkgs = (modules.mapNotNull { it.namespace ?: manifestPackage(it.manifest) } + allAars.mapNotNull { it.pkg }).filter { it != namespace }.distinct()
        val resApk = File(out, "res.apk")
        val link = arrayListOf(toolchain.aapt2.absolutePath, "link", "-o", resApk.absolutePath,
            "-I", toolchain.androidJar.absolutePath, "--manifest", merged.absolutePath,
            "--java", gen.absolutePath, "--custom-package", namespace, "--auto-add-overlay",
            "--min-sdk-version", minSdk.toString(), "--target-sdk-version", targetSdk.toString(),
            "--version-code", versionCode.toString(), "--version-name", versionName, "--no-version-vectors")
        if (appId != namespace) { link += "--rename-manifest-package"; link += appId }
        if (extraPkgs.isNotEmpty()) { link += "--extra-packages"; link += extraPkgs.joinToString(":") }
        if (assetsDir.list()?.isNotEmpty() == true) { link += "-A"; link += assetsDir.absolutePath }
        for (z in resZips) { link += "-R"; link += z.absolutePath }
        log("aapt2 link: ${resZips.size} наборов ресурсов, R для ${extraPkgs.size + 1} пакетов")
        Proc.require(link, work, timeoutSec = 600, err = "aapt2 link не смог собрать ресурсы и манифест.")

        // ---------- генерация кода ----------
        writeBuildConfig(gen, namespace, appId, versionCode, versionName, app.buildConfigFields)
        for (m in modules) (m.namespace ?: manifestPackage(m.manifest))?.let { writeBuildConfig(gen, it, appId, versionCode, versionName, m.buildConfigFields, library = true) }
        for (m in allMods) if (m.viewBinding) {
            val ns = m.namespace ?: manifestPackage(m.manifest) ?: continue
            val n = ViewBindingGen.generate(ns, m.resDirs, gen).size
            log("ViewBinding ${m.path}: $n классов")
        }

        // ---------- компиляция ----------
        // Порядок: сгенерированный Java (R, BuildConfig, ViewBinding) → Java пользователя → Kotlin → отложенный Java.
        // kotlinc на телефоне работает с -no-jdk и не умеет разбирать исходники Java, поэтому Java компилирует ecj,
        // а Kotlin получает готовые .class в classpath. Взаимные ссылки Java↔Kotlin в обе стороны не поддерживаются.
        val genSrc = gen.walkTopDown().filter { it.isFile && it.name.endsWith(".java") }.toList()
        val userJava = allMods.flatMap { it.javaSrcDirs }.flatMap { d -> d.walkTopDown().filter { it.isFile && it.name.endsWith(".java") }.toList() }.distinct()
        val ktSrc = allMods.flatMap { it.javaSrcDirs }.flatMap { d -> d.walkTopDown().filter { it.isFile && it.name.endsWith(".kt") }.toList() }.distinct()
        val cp = compileJars.distinct()
        if (genSrc.isNotEmpty()) {
            log("ecj: R, BuildConfig, ViewBinding (${genSrc.size} файлов)")
            JavaCompile.compile(genSrc, toolchain.androidJar, classes, cp, toolchain.coreLambdaStubs)
        }
        var deferredJava = emptyList<File>()
        if (userJava.isNotEmpty()) {
            try {
                log("ecj: ${userJava.size} файлов Java")
                JavaCompile.compile(userJava, toolchain.androidJar, classes, cp + listOf(classes), toolchain.coreLambdaStubs)
            } catch (e: BuildException) {
                if (ktSrc.isEmpty()) throw e
                log("Java ссылается на Kotlin — соберу Java после Kotlin")
                deferredJava = userJava
            }
        }
        if (ktSrc.isNotEmpty()) {
            log("kotlinc: ${ktSrc.size} файлов Kotlin")
            KotlinCompile.compile(ktSrc, toolchain.androidJar, stdlib!!, classes, cp + listOf(classes))
        }
        if (deferredJava.isNotEmpty()) {
            JavaCompile.compile(deferredJava, toolchain.androidJar, classes, cp + listOf(classes), toolchain.coreLambdaStubs)
        }
        if (classes.walkTopDown().none { it.name.endsWith(".class") }) throw BuildException("Нет исходников Java/Kotlin в src/main/java или src/main/kotlin.")

        // ---------- d8 ----------
        log("d8: DEX (minSdk $minSdk), библиотек ${runtimeJars.distinct().size}")
        val dexCache = File(opts.cacheDir, "dex").apply { mkdirs() }
        val libDex = runtimeJars.distinct().map { dexJarCached(it, toolchain, cp, minSdk, dexCache) }
        val appDexDir = File(work, "appdex").apply { mkdirs() }
        val appJar = File(work, "app-classes.jar")
        jarDir(classes, appJar)
        runD8(listOf(appJar), toolchain, cp, minSdk, appDexDir, intermediate = true)
        val finalDex = File(out, "dex").apply { mkdirs() }
        val inputs = libDex + appDexDir.listFiles()!!.filter { it.name.endsWith(".dex") || it.name.endsWith(".zip") }
        val cmd = D8Command.builder().addProgramFiles(inputs.map { it.toPath() }).addLibraryFiles(toolchain.androidJar.toPath())
            .setMinApiLevel(minSdk).setMode(CompilationMode.DEBUG).setOutput(finalDex.toPath(), OutputMode.DexIndexed)
        try { D8.run(cmd.build()) } catch (e: Exception) { throw BuildException("d8 не смог объединить DEX: ${e.message}") }
        val dexFiles = finalDex.listFiles()!!.filter { it.name.matches(Regex("classes\\d*\\.dex")) }.sortedBy { it.name.length * 100 + it.name.hashCode() % 100 }
        if (dexFiles.isEmpty()) throw BuildException("d8 не создал classes.dex")
        if (dexFiles.size > 1 && minSdk < 21) throw BuildException("Программа не помещается в один DEX, а minSdk=$minSdk < 21 (legacy multidex не поддерживается). Поднимите minSdk до 21.")

        // ---------- упаковка ----------
        val entries = LinkedHashMap<String, ZipEntryData>()
        for (e in ZipArchive.read(resApk.readBytes()).entries) entries[e.name] = e
        for (d in dexFiles) entries[d.name] = ZipEntryData.of(d.name, d.readBytes(), false)
        // java-ресурсы из jar (META-INF/services для ServiceLoader, *.kotlin_module, *.properties)
        for (j in runtimeJars.distinct()) javaResources(j).forEach { (n, data) -> if (n !in entries) entries[n] = ZipEntryData.of(n, data, false) }
        // .so из jniLibs и AAR
        val jni = allAars.mapNotNull { it.jni } + allMods.flatMap { it.jniDirs }
        for (jd in jni) jd.listFiles()?.filter { it.isDirectory }?.forEach { abi -> abi.listFiles()?.filter { it.name.endsWith(".so") }?.forEach { so ->
            entries["lib/${abi.name}/${so.name}"] = ZipEntryData.of("lib/${abi.name}/${so.name}", so.readBytes(), true)
        } }
        val unsigned = File(out, "unsigned.apk")
        unsigned.writeBytes(ZipArchive(entries.values.toList()).write())
        val aligned = File(out, "aligned.apk")
        Proc.require(listOf(toolchain.zipalign.absolutePath, "-f", "-p", "4", unsigned.absolutePath, aligned.absolutePath), work, err = "zipalign не смог выровнять APK.")
        log("apksig: подпись (v1${if (minSdk >= 24) " выкл" else ""}, v2, v3)")
        outApk.parentFile?.mkdirs()
        val cfg = com.android.apksig.ApkSigner.SignerConfig.Builder("stroka", opts.key.key, listOf(opts.key.cert)).build()
        com.android.apksig.ApkSigner.Builder(listOf(cfg)).setInputApk(aligned).setOutputApk(outApk).setMinSdkVersion(minSdk)
            .setV1SigningEnabled(minSdk < 24).setV2SigningEnabled(true).setV3SigningEnabled(true).build().sign()
        log("Готово: ${outApk.name}, ${outApk.length() / 1024} КБ, DEX-файлов ${dexFiles.size}")
        return Result(outApk, appId, versionName, versionCode, minSdk, dexFiles.size, resolved.map { it.toString() }, warnings + p.warnings)
    }

    // ---------------- вспомогательное ----------------

    class Aar(val key: String, val dir: File, val manifest: File, val pkg: String?, val res: File?, val assets: File?, val jni: File?, val jars: List<File>)

    fun extractAar(aar: File, cache: File): Aar {
        val key = LibFetch.sha1(aar.readBytes()).take(16) + "-" + aar.nameWithoutExtension.take(60)
        val dir = File(cache, key)
        val done = File(dir, ".done")
        if (!done.isFile) {
            dir.deleteRecursively(); dir.mkdirs()
            ZipFile(aar).use { z ->
                for (e in z.entries()) {
                    if (e.isDirectory) continue
                    val f = File(dir, e.name)
                    if (!f.canonicalPath.startsWith(dir.canonicalPath + File.separator)) continue
                    f.parentFile?.mkdirs()
                    z.getInputStream(e).use { inp -> f.outputStream().use { inp.copyTo(it) } }
                }
            }
            done.writeText("ok")
        }
        val jars = listOfNotNull(File(dir, "classes.jar").takeIf { it.isFile }) + (File(dir, "libs").listFiles()?.filter { it.name.endsWith(".jar") } ?: emptyList())
        val res = File(dir, "res").takeIf { it.isDirectory && (it.list()?.isNotEmpty() == true) }
        val manifest = File(dir, "AndroidManifest.xml")
        return Aar(key, dir, manifest, manifestPackage(manifest), res, File(dir, "assets").takeIf { it.isDirectory }, File(dir, "jni").takeIf { it.isDirectory }, jars)
    }

    private fun compileResCached(tc: Toolchain, res: File, cache: File, key: String, work: File): File {
        cache.mkdirs()
        val z = File(cache, "$key.zip")
        if (z.isFile && z.length() > 0) return z
        val tmp = File(cache, "$key.zip.part")
        Proc.require(listOf(tc.aapt2.absolutePath, "compile", "--dir", res.absolutePath, "-o", tmp.absolutePath), work, timeoutSec = 600, err = "aapt2 не смог скомпилировать ресурсы библиотеки $key")
        tmp.renameTo(z)
        return z
    }

    private fun dexJarCached(jar: File, tc: Toolchain, cp: List<File>, minSdk: Int, cache: File): File {
        val key = LibFetch.sha1((jar.absolutePath + jar.length() + jar.lastModified()).toByteArray()).take(20) + "-$minSdk"
        val dir = File(cache, key)
        val done = File(dir, ".done")
        if (!done.isFile) {
            dir.deleteRecursively(); dir.mkdirs()
            runD8(listOf(jar), tc, cp.filter { it != jar }, minSdk, dir, intermediate = true)
            done.writeText(jar.name)
        }
        val z = File(dir, "out.zip")
        if (!z.isFile) {
            // упаковываем все dex этого jar в один zip — его d8 принимает как вход при слиянии
            val dexes = dir.listFiles()!!.filter { it.name.endsWith(".dex") }
            z.writeBytes(ZipArchive(dexes.map { ZipEntryData.of(it.name, it.readBytes(), false) }).write())
        }
        return z
    }

    private fun runD8(inputs: List<File>, tc: Toolchain, cp: List<File>, minSdk: Int, outDir: File, intermediate: Boolean) {
        val b = D8Command.builder().addProgramFiles(inputs.map { it.toPath() }).addLibraryFiles(tc.androidJar.toPath())
            .addClasspathFiles(cp.filter { it.isFile }.map { it.toPath() })
            .setMinApiLevel(minSdk).setMode(CompilationMode.DEBUG).setIntermediate(intermediate)
            .setOutput(outDir.toPath(), OutputMode.DexIndexed)
        try { D8.run(b.build()) } catch (e: Exception) {
            throw BuildException("d8 не смог перевести в DEX ${inputs.joinToString { it.name }}: ${e.message}")
        }
    }

    private fun jarDir(dir: File, out: File) {
        val es = dir.walkTopDown().filter { it.isFile && it.name.endsWith(".class") }.map { ZipEntryData.of(it.relativeTo(dir).path.replace('\\', '/'), it.readBytes(), false) }.toList()
        out.writeBytes(ZipArchive(es).write())
    }

    private fun javaResources(jar: File): List<Pair<String, ByteArray>> {
        val out = ArrayList<Pair<String, ByteArray>>()
        try {
            ZipFile(jar).use { z ->
                for (e in z.entries()) {
                    val n = e.name
                    if (e.isDirectory || n.endsWith(".class") || n.startsWith("META-INF/versions/") || n == "META-INF/MANIFEST.MF") continue
                    if (n.startsWith("META-INF/") && (n.endsWith(".SF") || n.endsWith(".RSA") || n.endsWith(".DSA") || n.endsWith(".EC"))) continue
                    if (n == "module-info.class" || n.startsWith("META-INF/proguard/") || n.startsWith("META-INF/com.android.tools/")) continue
                    if (n.endsWith(".kotlin_builtins") || n.startsWith("META-INF/maven/")) continue
                    out.add(n to z.getInputStream(e).use { it.readBytes() })
                }
            }
        } catch (_: Exception) {}
        return out
    }

    fun manifestPackage(f: File?): String? {
        if (f == null || !f.isFile) return null
        return Regex("""<manifest[^>]*\spackage\s*=\s*"([^"]+)"""").find(f.readText())?.groupValues?.get(1)
    }

    private fun writeBuildConfig(gen: File, pkg: String, appId: String, vc: Int, vn: String, fields: List<Triple<String, String, String>>, library: Boolean = false) {
        val dir = File(gen, pkg.replace('.', '/')).apply { mkdirs() }
        val f = File(dir, "BuildConfig.java")
        if (f.exists()) return
        val sb = StringBuilder("// Сгенерировано Строкой\npackage $pkg;\n\npublic final class BuildConfig {\n")
        sb.append("  public static final boolean DEBUG = Boolean.parseBoolean(\"true\");\n")
        if (library) sb.append("  public static final String LIBRARY_PACKAGE_NAME = \"$pkg\";\n")
        else sb.append("  public static final String APPLICATION_ID = \"$appId\";\n")
        sb.append("  public static final String BUILD_TYPE = \"debug\";\n")
        if (!library) sb.append("  public static final int VERSION_CODE = $vc;\n  public static final String VERSION_NAME = \"${vn.replace("\"", "\\\"")}\";\n")
        for ((t, n, v) in fields) sb.append("  public static final $t $n = $v;\n")
        sb.append("}\n")
        f.writeText(sb.toString())
    }

    private fun xmlEsc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

    fun globMatch(pat: String, path: String): Boolean {
        val p = path.replace('\\', '/')
        val rx = Regex("^" + pat.replace(".", "\\.").replace("**/", "(?:.*/)?").replace("**", ".*").replace("*", "[^/]*") + "$")
        return rx.matches(p) || rx.matches(p.substringAfterLast('/'))
    }
}

/** Упрощённое слияние манифестов: разрешения, features, queries и компоненты библиотек добавляются к манифесту приложения. */
object ManifestMerge {
    private const val ANDROID = "http://schemas.android.com/apk/res/android"
    private const val TOOLS = "http://schemas.android.com/tools"

    fun merge(appManifest: File, namespace: String, libs: List<Pair<File, String?>>, placeholders: Map<String, String>): String {
        val app = parse(appManifest.readText(), placeholders, namespace)
        val root = app.documentElement
        if (root.getAttribute("package").isEmpty()) root.setAttribute("package", namespace)
        val appEl = child(root, "application") ?: app.createElement("application").also { root.appendChild(it) }
        val removed = HashSet<String>()
        fun keyOf(e: Element) = e.tagName + "|" + e.getAttributeNS(ANDROID, "name")
        for (e in elements(root) + elements(appEl)) if (e.getAttributeNS(TOOLS, "node") == "remove") removed.add(keyOf(e))
        val have = HashSet<String>()
        for (e in elements(root) + elements(appEl)) have.add(keyOf(e))
        for ((f, pkg) in libs) {
            val lib = try { parse(f.readText(), placeholders, pkg ?: namespace) } catch (_: Exception) { continue }
            val lroot = lib.documentElement
            val lpkg = pkg ?: lroot.getAttribute("package")
            for (e in elements(lroot)) {
                if (e.tagName == "application" || e.tagName == "uses-sdk") continue
                val k = keyOf(e)
                if (k in have || k in removed) continue
                if (e.tagName !in setOf("uses-permission", "uses-permission-sdk-23", "permission", "uses-feature", "queries", "permission-group")) continue
                root.insertBefore(app.importNode(e, true), appEl); have.add(k)
            }
            child(lroot, "application")?.let { la ->
                for (e in elements(la)) {
                    val name = e.getAttributeNS(ANDROID, "name")
                    if (name.startsWith(".")) e.setAttributeNS(ANDROID, "android:name", lpkg + name)
                    val k = keyOf(e)
                    if (k in removed) continue
                    if (k in have) {
                        // provider InitializationProvider: сливаем meta-data
                        if (e.tagName == "provider") {
                            val target = elements(appEl).firstOrNull { keyOf(it) == k } ?: continue
                            if (target.getAttributeNS(TOOLS, "node") == "replace") continue
                            for (md in elements(e)) {
                                val mk = keyOf(md)
                                if (elements(target).none { keyOf(it) == mk }) target.appendChild(app.importNode(md, true))
                            }
                        }
                        continue
                    }
                    appEl.appendChild(app.importNode(e, true)); have.add(k)
                }
            }
        }
        // убираем uses-sdk (задаётся флагами aapt2), tools:* и узлы tools:node="remove"
        elements(root).filter { it.tagName == "uses-sdk" }.forEach { root.removeChild(it) }
        stripTools(root)
        val w = StringWriter()
        val t = TransformerFactory.newInstance().newTransformer()
        t.setOutputProperty(OutputKeys.INDENT, "yes")
        t.transform(DOMSource(app), StreamResult(w))
        return w.toString()
    }

    private fun stripTools(e: Element) {
        if (e.getAttributeNS(TOOLS, "node") == "remove" || e.getAttributeNS(TOOLS, "node") == "removeAll") { e.parentNode.removeChild(e); return }
        val attrs = e.attributes
        val toRemove = ArrayList<org.w3c.dom.Attr>()
        for (i in 0 until attrs.length) { val a = attrs.item(i) as org.w3c.dom.Attr; if (a.namespaceURI == TOOLS || a.name.startsWith("tools:")) toRemove.add(a) }
        toRemove.forEach { e.removeAttributeNode(it) }
        elements(e).forEach { stripTools(it) }
    }

    private fun parse(text: String, ph: Map<String, String>, pkg: String): Document {
        var t = text
        for ((k, v) in ph) t = t.replace("\${$k}", v)
        t = t.replace("\${packageName}", pkg)
        val f = DocumentBuilderFactory.newInstance()
        f.isNamespaceAware = true
        return f.newDocumentBuilder().parse(t.byteInputStream())
    }

    private fun child(e: Element, tag: String): Element? = elements(e).firstOrNull { it.tagName == tag }
    private fun elements(e: Element): List<Element> {
        val out = ArrayList<Element>(); val nl = e.childNodes
        for (i in 0 until nl.length) { val n = nl.item(i); if (n is Element) out.add(n) }
        return out
    }
}
