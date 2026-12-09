package org.ivanivorontsov.stroka.build.gradle

import java.io.File

/** Зависимость из блока dependencies { }. */
sealed class GDep {
    abstract val conf: String
    data class Maven(val group: String, val name: String, val version: String?, override val conf: String,
                     val classifier: String? = null, val ext: String? = null,
                     val excludes: List<Pair<String?, String?>> = emptyList()) : GDep() {
        val ga: String get() = "$group:$name"
    }
    data class Platform(val group: String, val name: String, val version: String?, override val conf: String) : GDep()
    data class Project(val path: String, override val conf: String) : GDep()
    data class Files(val paths: List<String>, override val conf: String) : GDep()
    data class FileTree(val dir: String, val include: List<String>, override val conf: String) : GDep()
    data class Unknown(val text: String, override val conf: String) : GDep()
}

class GModule(
    val path: String,
    val dir: File,
    val buildFile: File?,
    val plugins: Set<String>,
    val namespace: String?,
    val applicationId: String?,
    val minSdk: Int?,
    val targetSdk: Int?,
    val compileSdk: Int?,
    val versionCode: Int?,
    val versionName: String?,
    val deps: List<GDep>,
    val viewBinding: Boolean,
    val dataBinding: Boolean,
    val compose: Boolean,
    val buildConfigFields: List<Triple<String, String, String>>,
    val resValues: List<Triple<String, String, String>>,
    val placeholders: Map<String, String>,
    val javaVersion: Int?,
    val nativeBuild: Boolean,
    val flavors: List<String>,
    val coreLibraryDesugaring: Boolean,
    val repositories: List<String>,
    val javaSrcDirs: List<File>,
    val resDirs: List<File>,
    val assetDirs: List<File>,
    val jniDirs: List<File>,
    val manifest: File,
    val globalExcludes: List<Pair<String?, String?>>
) {
    val isApp: Boolean get() = plugins.any { it == "com.android.application" || it == "android" }
    val isAndroidLib: Boolean get() = plugins.any { it == "com.android.library" || it == "android-library" }
    val isKotlin: Boolean get() = plugins.any { it.startsWith("org.jetbrains.kotlin") || it.startsWith("kotlin") }
}

class GProject(val root: File, val modules: Map<String, GModule>, val catalog: VersionCatalog, val repositories: List<String>, val warnings: List<String>) {
    fun app(): GModule? = modules.values.firstOrNull { it.isApp }
}

object GradleProject {
    const val GOOGLE = "https://dl.google.com/dl/android/maven2/"
    const val CENTRAL = "https://repo1.maven.org/maven2/"
    const val PLUGIN_PORTAL = "https://plugins.gradle.org/m2/"

    private val DEP_CONFS = setOf(
        "implementation", "api", "compile", "compileOnly", "provided", "runtimeOnly", "apk",
        "debugImplementation", "debugApi", "debugCompileOnly", "debugRuntimeOnly",
        "kapt", "ksp", "annotationProcessor", "coreLibraryDesugaring",
        "releaseImplementation", "testImplementation", "androidTestImplementation", "testRuntimeOnly",
        "testAnnotationProcessor", "kaptTest", "kaptAndroidTest", "lintChecks", "lintPublish", "wearApp"
    )

    fun findRoot(start: File): File? {
        var d: File? = if (start.isFile) start.parentFile else start
        var lastWithBuild: File? = null
        while (d != null) {
            if (settingsFile(d) != null) return d
            if (buildFile(d) != null) lastWithBuild = d
            d = d.parentFile
        }
        return lastWithBuild
    }

    fun settingsFile(d: File): File? = listOf("settings.gradle.kts", "settings.gradle").map { File(d, it) }.firstOrNull { it.isFile }
    fun buildFile(d: File): File? = listOf("build.gradle.kts", "build.gradle").map { File(d, it) }.firstOrNull { it.isFile }

    fun load(root: File): GProject {
        val warnings = ArrayList<String>()
        val catalog = File(root, "gradle/libs.versions.toml").takeIf { it.isFile }?.let { VersionCatalog.parse(it.readText()) } ?: VersionCatalog.EMPTY
        val props = LinkedHashMap<String, String>()
        File(root, "gradle.properties").takeIf { it.isFile }?.readLines()?.forEach { l ->
            val t = l.trim()
            if (t.isEmpty() || t.startsWith("#") || t.startsWith("!")) return@forEach
            val i = t.indexOfFirst { it == '=' || it == ':' }
            if (i > 0) props[t.substring(0, i).trim()] = t.substring(i + 1).trim()
        }
        val settings = settingsFile(root)?.let { GradleScript.parse(it.readText()) }
        val repos = LinkedHashSet<String>()
        settings?.let { s -> collectRepos(s.block("dependencyResolutionManagement", "repositories"), repos) }
        val rootBuildFile = buildFile(root)
        val rootScript = rootBuildFile?.let { GradleScript.parse(it.readText()) }
        val rootVars = LinkedHashMap<String, String>(props)
        rootScript?.let { collectVars(it, rootVars, catalog) }
        rootScript?.block("allprojects", "repositories")?.let { collectRepos(it, repos) }
        // Версии плагинов из корня: нужны для kotlin("stdlib") без версии
        val pluginVersions = LinkedHashMap<String, String>()
        rootScript?.block("plugins")?.statements()?.forEach { st -> parsePlugin(st, catalog)?.let { (id, v) -> if (v != null) pluginVersions[id] = v } }
        settings?.block("pluginManagement", "plugins")?.statements()?.forEach { st -> parsePlugin(st, catalog)?.let { (id, v) -> if (v != null) pluginVersions[id] = v } }

        val includes = ArrayList<String>()
        val projectDirs = HashMap<String, String>()
        settings?.walk()?.filter { !it.isBlock }?.forEach { n ->
            val h = n.head
            if (h.startsWith("include")) {
                Regex("""["']([^"']+)["']""").findAll(h).forEach { m -> includes.add(m.groupValues[1].let { if (it.startsWith(":")) it else ":$it" }) }
            }
            Regex("""project\(\s*["']([^"']+)["']\s*\)\.projectDir\s*=\s*(?:new\s+)?(?:File|file)\(\s*(?:settingsDir|rootDir)?\s*,?\s*["']([^"']+)["']""").find(h)?.let {
                projectDirs[it.groupValues[1]] = it.groupValues[2]
            }
        }
        if (includes.isEmpty()) {
            if (File(root, "app").let { buildFile(it) != null }) includes.add(":app")
        }
        val modules = LinkedHashMap<String, GModule>()
        for (p in includes.distinct()) {
            val rel = projectDirs[p] ?: p.trimStart(':').replace(':', '/')
            val dir = File(root, rel)
            if (!dir.isDirectory) { warnings.add("Модуль $p указан в settings, но папки «$rel» нет — пропускаю."); continue }
            modules[p] = loadModule(p, dir, catalog, rootVars, pluginVersions, warnings)
        }
        if (modules.values.none { it.isApp } && rootScript != null) {
            val m = loadModule(":", root, catalog, rootVars, pluginVersions, warnings)
            if (m.isApp) modules[":"] = m
        }
        if (repos.isEmpty()) { repos.add(GOOGLE); repos.add(CENTRAL) }
        val allRepos = LinkedHashSet(repos)
        modules.values.forEach { allRepos.addAll(it.repositories) }
        return GProject(root, modules, catalog, allRepos.toList(), warnings)
    }

    fun loadModule(path: String, dir: File, catalog: VersionCatalog, rootVars: Map<String, String>, pluginVersions: Map<String, String>, warnings: MutableList<String>): GModule {
        val bf = buildFile(dir)
        val script = bf?.let { GradleScript.parse(it.readText()) } ?: GNode("<root>", emptyList())
        val vars = LinkedHashMap(rootVars)
        collectVars(script, vars, catalog)
        val ev = Eval(vars, catalog)

        val plugins = LinkedHashSet<String>()
        script.block("plugins")?.statements()?.forEach { st -> parsePlugin(st, catalog)?.let { plugins.add(it.first) } }
        script.walk().filter { !it.isBlock }.forEach { n ->
            Regex("""^apply\s*\(?\s*plugin\s*[:=]\s*["']([^"']+)["']""").find(n.head)?.let { plugins.add(it.groupValues[1]) }
        }
        val android = script.block("android")
        val dc = android?.block("defaultConfig")
        fun prop(node: GNode?, vararg names: String): String? {
            node ?: return null
            for (st in node.statements()) for (n in names) {
                val m = Regex("""^${Regex.escape(n)}(\s*=\s*|\s*\(\s*|\s+)(.+)$""").find(st) ?: continue
                var v = m.groupValues[2].trim()
                if (m.groupValues[1].contains('(') && v.endsWith(")")) v = v.dropLast(1)
                ev.value(v)?.let { return it }
            }
            return null
        }
        fun bool(node: GNode?, vararg names: String): Boolean? = prop(node, *names)?.let { it.trim() == "true" }
        val debug = android?.block("buildTypes", "debug")
        val bcFields = ArrayList<Triple<String, String, String>>()
        val resValues = ArrayList<Triple<String, String, String>>()
        val placeholders = LinkedHashMap<String, String>()
        for (node in listOfNotNull(dc, debug)) {
            for (st in node.statements()) {
                Regex("""^buildConfigField\s*\(?\s*["']([^"']+)["']\s*,\s*["']([^"']+)["']\s*,\s*(.+?)\)?$""").find(st)?.let {
                    bcFields.add(Triple(it.groupValues[1], it.groupValues[2], ev.stringLiteralContent(it.groupValues[3])))
                }
                Regex("""^resValue\s*\(?\s*["']([^"']+)["']\s*,\s*["']([^"']+)["']\s*,\s*(.+?)\)?$""").find(st)?.let {
                    resValues.add(Triple(it.groupValues[1], it.groupValues[2], ev.value(it.groupValues[3]) ?: ""))
                }
                Regex("""manifestPlaceholders\s*(?:\+=|=|\.putAll\(|\[)\s*(.+)$""").find(st)?.let { m ->
                    Regex("""["']?([\w.]+)["']?\s*(?:to|:|\]\s*=)\s*["']([^"']*)["']""").findAll(m.groupValues[1] + (if (st.contains("[\"")) "" else "")).forEach {
                        placeholders[it.groupValues[1]] = it.groupValues[2]
                    }
                }
                Regex("""^manifestPlaceholders\[\s*["']([^"']+)["']\s*\]\s*=\s*(.+)$""").find(st)?.let {
                    placeholders[it.groupValues[1]] = ev.value(it.groupValues[2]) ?: ""
                }
            }
        }
        val idSuffix = prop(debug, "applicationIdSuffix") ?: ""
        val vnSuffix = prop(debug, "versionNameSuffix") ?: ""
        val features = android?.block("buildFeatures")
        val viewBinding = bool(features, "viewBinding") ?: bool(android?.block("viewBinding"), "enabled", "isEnabled", "enable") ?: false
        val dataBinding = bool(features, "dataBinding") ?: bool(android?.block("dataBinding"), "enabled", "isEnabled", "enable") ?: false
        val compose = (bool(features, "compose") ?: false) || plugins.contains("org.jetbrains.kotlin.plugin.compose")
        val co = android?.block("compileOptions")
        val javaVer = prop(co, "sourceCompatibility", "targetCompatibility")?.let { javaVersionOf(it) }
        val desugar = bool(co, "isCoreLibraryDesugaringEnabled", "coreLibraryDesugaringEnabled") ?: false
        val nativeBuild = android?.block("externalNativeBuild") != null
        val flavors = android?.block("productFlavors")?.children.orEmpty().filter { it.isBlock }.map { it.blockName }

        val deps = ArrayList<GDep>()
        val globalExcludes = ArrayList<Pair<String?, String?>>()
        script.blocks("dependencies").forEach { b -> b.children.orEmpty().forEach { n -> parseDep(n, ev, catalog, pluginVersions)?.let { deps.addAll(it) } } }
        script.walk().filter { it.isBlock && (it.blockName == "configurations" || it.head.startsWith("configurations.all") || it.head.startsWith("configurations.configureEach")) }
            .forEach { b -> b.walk().filter { !it.isBlock && it.head.startsWith("exclude") }.forEach { e -> parseExclude(e.head)?.let { globalExcludes.add(it) } } }

        val repos = LinkedHashSet<String>()
        collectRepos(script.block("repositories"), repos)

        // sourceSets { main { java.srcDirs(...) res.srcDirs(...) } } — только самые простые формы
        val ss = android?.block("sourceSets", "main")
        fun srcDirs(kind: String, def: List<String>): List<File> {
            val extra = ArrayList<String>()
            ss?.walk()?.filter { !it.isBlock }?.forEach { n ->
                if (Regex("""^$kind\.(srcDirs?|setSrcDirs)\b""").containsMatchIn(n.head) || Regex("""^${kind}\.srcDir\b""").containsMatchIn(n.head))
                    Regex("""["']([^"']+)["']""").findAll(n.head).forEach { extra.add(it.groupValues[1]) }
            }
            ss?.blocks(kind)?.forEach { b -> b.statements().filter { it.startsWith("srcDir") || it.startsWith("setSrcDirs") }.forEach { st ->
                Regex("""["']([^"']+)["']""").findAll(st).forEach { extra.add(it.groupValues[1]) }
            } }
            return (def + extra).distinct().map { File(dir, it) }.filter { it.isDirectory }
        }
        val manifestOverride = ss?.walk()?.filter { !it.isBlock }?.mapNotNull { n ->
            Regex("""manifest\.srcFile\s*\(?\s*=?\s*(?:file\()?\s*["']([^"']+)["']""").find(n.head)?.groupValues?.get(1)
        }?.firstOrNull()

        val namespace = prop(android, "namespace")
        val appIdBase = prop(dc, "applicationId")
        return GModule(
            path = path, dir = dir, buildFile = bf, plugins = plugins,
            namespace = namespace,
            applicationId = appIdBase?.let { it + idSuffix },
            minSdk = prop(dc, "minSdk", "minSdkVersion")?.toIntOrNull(),
            targetSdk = prop(dc, "targetSdk", "targetSdkVersion")?.toIntOrNull(),
            compileSdk = prop(android, "compileSdk", "compileSdkVersion")?.removePrefix("android-")?.toIntOrNull(),
            versionCode = prop(dc, "versionCode")?.toIntOrNull(),
            versionName = prop(dc, "versionName")?.let { it + vnSuffix },
            deps = deps,
            viewBinding = viewBinding, dataBinding = dataBinding, compose = compose,
            buildConfigFields = bcFields, resValues = resValues, placeholders = placeholders,
            javaVersion = javaVer, nativeBuild = nativeBuild, flavors = flavors,
            coreLibraryDesugaring = desugar, repositories = repos.toList(),
            javaSrcDirs = srcDirs("java", listOf("src/main/java", "src/main/kotlin", "src/debug/java", "src/debug/kotlin")),
            resDirs = srcDirs("res", listOf("src/main/res", "src/debug/res")),
            assetDirs = srcDirs("assets", listOf("src/main/assets", "src/debug/assets")),
            jniDirs = srcDirs("jniLibs", listOf("src/main/jniLibs")),
            manifest = manifestOverride?.let { File(dir, it) } ?: File(dir, "src/main/AndroidManifest.xml"),
            globalExcludes = globalExcludes
        )
    }

    fun javaVersionOf(v: String): Int? {
        val t = v.trim().removePrefix("JavaVersion.").removePrefix("VERSION_")
        return when {
            t.startsWith("1_") || t.startsWith("1.") -> t.substring(2).toIntOrNull()
            else -> t.replace('_', '.').substringBefore('.').toIntOrNull()
        }
    }

    fun parsePlugin(st: String, catalog: VersionCatalog): Pair<String, String?>? {
        val ver = Regex("""\bversion\s*\(?\s*["']([^"']+)["']""").find(st)?.groupValues?.get(1)
        Regex("""^id\s*\(?\s*["']([^"']+)["']""").find(st)?.let { return it.groupValues[1] to ver }
        Regex("""^kotlin\s*\(\s*["']([^"']+)["']\s*\)""").find(st)?.let { return "org.jetbrains.kotlin." + it.groupValues[1] to ver }
        Regex("""^alias\s*\(\s*libs\.plugins\.([\w.]+)""").find(st)?.let { m -> return catalog.plugin(m.groupValues[1]) }
        Regex("""^`([\w.-]+)`""").find(st)?.let { return it.groupValues[1] to null }
        Regex("""^([a-z][\w-]*)$""").find(st.trim())?.let { m -> if (m.groupValues[1] != "id") return m.groupValues[1] to null }
        return null
    }

    fun collectRepos(node: GNode?, out: MutableSet<String>) {
        node ?: return
        for (n in node.children.orEmpty()) {
            val h = n.head
            when {
                h.startsWith("google") -> out.add(GOOGLE)
                h.startsWith("mavenCentral") -> out.add(CENTRAL)
                h.startsWith("jcenter") -> out.add(CENTRAL)
                h.startsWith("gradlePluginPortal") -> out.add(PLUGIN_PORTAL)
                h.startsWith("maven") -> {
                    val txt = h + " " + n.walk().joinToString(" ") { it.head }
                    Regex("""(https?://[^"'\s)]+)""").find(txt)?.let { out.add(it.groupValues[1].trimEnd('/') + "/") }
                }
            }
        }
    }

    fun collectVars(script: GNode, vars: MutableMap<String, String>, catalog: VersionCatalog) {
        val ev = Eval(vars, catalog)
        for (n in script.walk()) {
            if (n.isBlock && (n.blockName == "ext" || n.head.startsWith("extra.apply"))) {
                for (st in n.statements()) Regex("""^(?:set\(\s*["'])?([\w]+)["']?\s*(?:=|,)\s*(.+?)\)?$""").find(st)?.let { m ->
                    ev.value(m.groupValues[2])?.let { vars[m.groupValues[1]] = it }
                }
                continue
            }
            if (n.isBlock) continue
            val h = n.head
            Regex("""^(?:val|var|def|final\s+def|String|int)\s+(\w+)\s*(?::\s*\w+\s*)?(?:=|by\s+extra\s*\()\s*(.+?)\)?$""").find(h)?.let { m ->
                ev.value(m.groupValues[2])?.let { vars[m.groupValues[1]] = it }
            }
            Regex("""^(?:project\.|rootProject\.)?ext(?:ra)?\.(?:set\(\s*["'])?(\w+)["']?\s*(?:=|,)\s*(.+?)\)?$""").find(h)?.let { m ->
                ev.value(m.groupValues[2])?.let { vars[m.groupValues[1]] = it }
            }
            Regex("""^extra\[\s*["'](\w+)["']\s*\]\s*=\s*(.+)$""").find(h)?.let { m -> ev.value(m.groupValues[2])?.let { vars[m.groupValues[1]] = it } }
        }
    }

    fun parseExclude(h: String): Pair<String?, String?>? {
        val g = Regex("""group\s*[:=]\s*["']([^"']+)["']""").find(h)?.groupValues?.get(1)
        val m = Regex("""module\s*[:=]\s*["']([^"']+)["']""").find(h)?.groupValues?.get(1)
        if (g == null && m == null) return null
        return g to m
    }

    fun parseDep(n: GNode, ev: Eval, catalog: VersionCatalog, pluginVersions: Map<String, String>): List<GDep>? {
        val h = n.head
        val m = Regex("""^["']?([A-Za-z][\w]*)["']?\s*(\(|\s)(.*)$""").find(h) ?: return null
        val conf = m.groupValues[1]
        if (conf !in DEP_CONFS) return null
        var arg = m.groupValues[3].trim()
        if (m.groupValues[2] == "(") arg = arg.removeSuffix(")").trim()
        val excludes = n.children.orEmpty().filter { !it.isBlock && it.head.startsWith("exclude") }.mapNotNull { parseExclude(it.head) }
        return parseDepArg(arg, conf, ev, catalog, pluginVersions, excludes)
    }

    fun parseDepArg(argIn: String, conf: String, ev: Eval, catalog: VersionCatalog, pluginVersions: Map<String, String>, excludes: List<Pair<String?, String?>> = emptyList()): List<GDep> {
        val arg = argIn.trim()
        fun fromCoord(c: String): GDep? {
            val at = c.substringAfter('@', "").ifEmpty { null }
            val parts = c.substringBefore('@').split(':')
            if (parts.size < 2) return null
            return GDep.Maven(parts[0], parts[1], parts.getOrNull(2)?.ifBlank { null }, conf, parts.getOrNull(3), at, excludes)
        }
        Regex("""^(platform|enforcedPlatform)\s*\(\s*(.+)\)$""").find(arg)?.let { pm ->
            return parseDepArg(pm.groupValues[2], conf, ev, catalog, pluginVersions).mapNotNull {
                (it as? GDep.Maven)?.let { d -> GDep.Platform(d.group, d.name, d.version, conf) }
            }
        }
        Regex("""^project\s*\(\s*(?:path\s*[:=]\s*)?["']([^"']+)["']""").find(arg)?.let { return listOf(GDep.Project(it.groupValues[1], conf)) }
        Regex("""^projects\.([\w.]+)$""").find(arg)?.let { pm ->
            val p = ":" + pm.groupValues[1].replace('.', ':').replace(Regex("([a-z])([A-Z])")) { r -> r.groupValues[1] + "-" + r.groupValues[2].lowercase() }
            return listOf(GDep.Project(p, conf))
        }
        if (arg.startsWith("fileTree")) {
            val dir = Regex("""dir\s*(?:[:=]|to)\s*["']([^"']+)["']""").find(arg)?.groupValues?.get(1)
                ?: Regex("""fileTree\s*\(\s*["']([^"']+)["']""").find(arg)?.groupValues?.get(1) ?: "libs"
            val inc = Regex("""include\s*(?:[:=]|to)\s*(?:listOf\(|\[)?([^\])]*)""").find(arg)?.groupValues?.get(1)
                ?.let { s -> Regex("""["']([^"']+)["']""").findAll(s).map { it.groupValues[1] }.toList() } ?: listOf("*.jar")
            return listOf(GDep.FileTree(dir, inc.ifEmpty { listOf("*.jar") }, conf))
        }
        if (arg.startsWith("files(")) {
            return listOf(GDep.Files(Regex("""["']([^"']+)["']""").findAll(arg).map { it.groupValues[1] }.toList(), conf))
        }
        Regex("""^kotlin\s*\(\s*["']([^"']+)["']\s*(?:,\s*["']([^"']+)["'])?\s*\)$""").find(arg)?.let { km ->
            val v = km.groupValues[2].ifBlank { null } ?: pluginVersions["org.jetbrains.kotlin.android"] ?: pluginVersions["org.jetbrains.kotlin.jvm"]
            return listOf(GDep.Maven("org.jetbrains.kotlin", "kotlin-" + km.groupValues[1], v, conf, excludes = excludes))
        }
        Regex("""^libs\.bundles\.([\w.]+)$""").find(arg)?.let { bm ->
            return catalog.bundle(bm.groupValues[1]).orEmpty().mapNotNull { fromCoord(it) }
        }
        Regex("""^libs\.([\w.]+?)(?:\.get\(\))?$""").find(arg)?.let { lm ->
            val c = catalog.library(lm.groupValues[1]) ?: return listOf(GDep.Unknown(arg, conf))
            return listOfNotNull(fromCoord(c))
        }
        if (Regex("""group\s*[:=]""").containsMatchIn(arg) && Regex("""name\s*[:=]""").containsMatchIn(arg)) {
            fun f(k: String) = Regex("""$k\s*[:=]\s*(["'][^"']*["']|\w+)""").find(arg)?.groupValues?.get(1)?.let { ev.value(it) }
            val g = f("group"); val nm = f("name")
            if (g != null && nm != null) return listOf(GDep.Maven(g, nm, f("version"), conf, f("classifier"), f("ext"), excludes))
        }
        // "g:a:v" со строковой интерполяцией или переменная
        val first = VersionCatalog.splitTop(arg, ',').firstOrNull()?.trim() ?: arg
        val v = ev.value(first)
        if (v != null && v.count { it == ':' } >= 1 && !v.contains(' ')) return listOfNotNull(fromCoord(v))
        return listOf(GDep.Unknown(arg, conf))
    }
}

/** Вычисление простых выражений Gradle: строки с $интерполяцией, числа, переменные, libs.versions.*. */
class Eval(private val vars: Map<String, String>, private val catalog: VersionCatalog) {
    fun value(raw: String): String? {
        var t = raw.trim().removeSuffix(",").trim()
        while (true) {
            val before = t
            for (suf in listOf(".toInt()", ".get()", ".toString()", ".orNull", ".toInteger()", " as String", " as Integer", ".toLong()")) t = t.removeSuffix(suf)
            if (t == before) break
        }
        if (t.startsWith("(") && t.endsWith(")")) t = t.substring(1, t.length - 1).trim()
        if (t.length >= 2 && (t.startsWith("\"") && t.endsWith("\"") || t.startsWith("'") && t.endsWith("'"))) {
            val body = t.substring(1, t.length - 1)
            return if (t.startsWith("'")) body else interpolate(body)
        }
        if (Regex("""^-?\d+$""").matches(t)) return t
        if (t == "true" || t == "false") return t
        if (t.startsWith("JavaVersion.")) return t
        Regex("""^libs\.versions\.([\w.]+)$""").find(t)?.let { return catalog.version(it.groupValues[1]) }
        Regex("""^(?:rootProject\.|project\.)?(?:ext\.|extra\.)?(?:get\(|extra\[|ext\[|property\(|findProperty\(|providers\.gradleProperty\()?\s*["']?([\w.]+)["']?\s*[)\]]?$""").find(t)?.let { m ->
            vars[m.groupValues[1]]?.let { return it }
        }
        val parts = VersionCatalog.splitTop(t, '+')
        if (parts.size > 1) {
            val vs = parts.map { value(it) ?: return null }
            return vs.joinToString("")
        }
        return null
    }

    fun interpolate(s: String): String =
        Regex("""\$\{([^}]+)\}|\$([A-Za-z_][\w]*)""").replace(s) { m ->
            val e = m.groupValues[1].ifEmpty { m.groupValues[2] }
            value(e) ?: vars[e] ?: m.value
        }

    /** Третий аргумент buildConfigField — Java-выражение в строке: "\"text\"" → "text" (с кавычками), "42" → 42. */
    fun stringLiteralContent(raw: String): String {
        val t = raw.trim()
        if (t.length >= 2 && (t.startsWith("\"") && t.endsWith("\""))) return interpolate(t.substring(1, t.length - 1)).replace("\\\"", "\"")
        if (t.length >= 2 && t.startsWith("'") && t.endsWith("'")) return t.substring(1, t.length - 1)
        return value(t) ?: t
    }
}
