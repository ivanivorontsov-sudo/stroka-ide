package org.ivanivorontsov.stroka.build.gradle

import org.ivanivorontsov.stroka.build.BuildException
import org.ivanivorontsov.stroka.build.LibFetch
import org.json.JSONObject
import org.w3c.dom.Element
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.Future
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Разрешение зависимостей Maven без Gradle: POM (parent, dependencyManagement, BOM import, свойства)
 * и Gradle Module Metadata (.module: варианты android/jvm, available-at, dependencyConstraints).
 * Конфликты версий — как в Gradle: побеждает старшая версия. Подход по мотивам Cosmic IDE
 * DependencyResolver (GPL-3.0, код не копировался) и правил Maven/Gradle; реализация своя, MIT.
 */
class MavenResolver(
    repos: List<String>,
    private val cacheDir: File,
    private val allowDownload: Boolean = true,
    private val log: (String) -> Unit = {},
    private val fetch: (String) -> ByteArray? = { url -> defaultFetch(url) }
) {
    private val repos = repos.map { it.trimEnd('/') + "/" }.distinct()

    data class Req(val group: String, val name: String, val version: String?, val excludes: Set<String> = emptySet(), val runtime: Boolean = true) {
        val ga get() = "$group:$name"
    }
    class Dep(val group: String, val name: String, val version: String?, val scope: String, val optional: Boolean,
              val excludes: Set<String>, val type: String? = null, val classifier: String? = null) {
        val ga get() = "$group:$name"
    }
    /** Описание одной версии артефакта. */
    class Meta(val group: String, val name: String, val version: String, val deps: List<Dep>, val constraints: Map<String, String>,
               val artifactUrl: String?, val ext: String?, val redirect: Triple<String, String, String>?, val managed: Map<String, String>)
    data class Resolved(val group: String, val name: String, val version: String, val file: File?, val ext: String, val runtime: Boolean) {
        val ga get() = "$group:$name"
        override fun toString() = "$group:$name:$version"
    }

    private val metaCache = ConcurrentHashMap<String, Meta>()
    private val pomCache = ConcurrentHashMap<String, Pom?>()
    private val pool = Executors.newFixedThreadPool(6)

    fun close() = pool.shutdownNow()

    /**
     * @param roots прямые зависимости; @param platforms BOM-ы (platform()), их версии — ограничения.
     */
    fun resolve(roots: List<Req>, platforms: List<Req> = emptyList(), globalExcludes: Set<String> = emptySet()): List<Resolved> {
        val managed = HashMap<String, String>()
        for (p in platforms) {
            val v = p.version ?: continue
            val pom = pom(p.group, p.name, v) ?: throw BuildException("Не найден BOM ${p.group}:${p.name}:$v ни в одном репозитории.")
            managed.putAll(pom.managed)
        }
        val selected = HashMap<String, String>()
        var runtimeSet: Set<String> = emptySet()
        var order: List<String> = emptyList()
        var iter = 0
        while (true) {
            iter++
            if (iter > 30) throw BuildException("Разрешение зависимостей не сошлось (слишком много конфликтов версий).")
            val requested = HashMap<String, MutableSet<String>>()
            val constraints = HashMap<String, MutableSet<String>>()
            val visited = LinkedHashSet<String>()
            val runtime = HashSet<String>()
            val redirectOf = HashMap<String, String>()
            data class Item(val ga: String, val group: String, val name: String, val excludes: Set<String>, val runtime: Boolean)
            var level = ArrayList<Item>()
            for (r in roots) {
                val v = r.version ?: managed[r.ga] ?: selected[r.ga]
                    ?: throw BuildException("У зависимости ${r.ga} нет версии (и её нет в BOM/platform).")
                requested.getOrPut(r.ga) { linkedSetOf() }.add(v)
                level.add(Item(r.ga, r.group, r.name, r.excludes + globalExcludes, r.runtime))
            }
            while (level.isNotEmpty()) {
                // параллельно подтягиваем метаданные текущего уровня
                val futures = level.filter { it.ga !in visited }.distinctBy { it.ga }.associate { it.ga to pick(it.ga, requested, constraints, selected, managed) }
                    .mapValues { (ga, v) -> pool.submit<Meta> { meta(ga.substringBefore(':'), ga.substringAfter(':'), v) } }
                val next = ArrayList<Item>()
                for (it in level) {
                    if (it.runtime) runtime.add(it.ga)
                    if (!visited.add(it.ga)) continue
                    val meta = try { futures.getValue(it.ga).get() } catch (e: java.util.concurrent.ExecutionException) { throw e.cause ?: e }
                    if (meta.redirect != null) {
                        val (g, n, v) = meta.redirect
                        val rga = "$g:$n"
                        redirectOf[it.ga] = rga
                        requested.getOrPut(rga) { linkedSetOf() }.add(v)
                        next.add(Item(rga, g, n, it.excludes, it.runtime))
                    }
                    for ((cga, cv) in meta.constraints) constraints.getOrPut(cga) { linkedSetOf() }.add(cv)
                    for (d in meta.deps) {
                        if (d.optional) continue
                        if (d.scope == "test" || d.scope == "provided" || d.scope == "system" || d.scope == "import") continue
                        if (excluded(d.ga, it.excludes)) continue
                        if (d.type == "pom") continue
                        val v = d.version ?: managed[d.ga] ?: meta.managed[d.ga] ?: continue
                        requested.getOrPut(d.ga) { linkedSetOf() }.add(cleanVersion(v))
                        next.add(Item(d.ga, d.group, d.name, it.excludes + d.excludes, it.runtime && d.scope != "compile-only"))
                    }
                }
                level = next
            }
            // выбираем старшие версии, учитывая ограничения только для присутствующих модулей
            val newSel = HashMap<String, String>()
            for (ga in visited) newSel[ga] = pick(ga, requested, constraints, selected, managed)
            alignKotlin(newSel)
            if (newSel == selected.filterKeys { it in newSel }) {
                selected.clear(); selected.putAll(newSel)
                runtimeSet = runtime
                order = visited.filter { it !in redirectOf.keys }
                break
            }
            selected.clear(); selected.putAll(newSel)
        }
        // качаем сами артефакты
        val jobs = order.map { ga -> ga to pool.submit<Resolved?> { download(ga, selected.getValue(ga), ga in runtimeSet) } }
        val out = ArrayList<Resolved>()
        for ((_, f) in jobs) {
            val r = try { f.get() } catch (e: java.util.concurrent.ExecutionException) { throw e.cause ?: e }
            if (r != null) out.add(r)
        }
        return out
    }

    private fun excluded(ga: String, ex: Set<String>): Boolean {
        val g = ga.substringBefore(':')
        return ex.any { e -> e == ga || e == "$g:*" || e == "*:${ga.substringAfter(':')}" || e == "*:*" }
    }

    private fun pick(ga: String, req: Map<String, Set<String>>, cons: Map<String, Set<String>>, prev: Map<String, String>, managed: Map<String, String>): String {
        val all = ArrayList<String>()
        req[ga]?.let { all.addAll(it) }
        cons[ga]?.let { all.addAll(it) }
        prev[ga]?.let { all.add(it) }
        if (all.isEmpty()) managed[ga]?.let { all.add(it) }
        val concrete = all.map { resolveDynamic(ga, it) }
        return concrete.maxWithOrNull(VersionCmp) ?: throw BuildException("Нет версии для $ga")
    }

    /** kotlin-stdlib-jdk7/jdk8 начиная с 1.8 пустые: выравниваем на версию kotlin-stdlib, иначе d8 видит дубликаты классов. */
    private fun alignKotlin(sel: MutableMap<String, String>) {
        val std = sel["org.jetbrains.kotlin:kotlin-stdlib"] ?: return
        if (VersionCmp.compare(std, "1.8.0") < 0) return
        for (n in listOf("kotlin-stdlib-jdk7", "kotlin-stdlib-jdk8")) {
            val ga = "org.jetbrains.kotlin:$n"
            val cur = sel[ga] ?: continue
            if (VersionCmp.compare(cur, std) < 0) sel[ga] = std
        }
    }

    private fun resolveDynamic(ga: String, v: String): String {
        val t = cleanVersion(v)
        if (!t.contains('+') && !t.startsWith("latest.") && !t.startsWith("[") && !t.startsWith("(")) return t
        val (g, n) = ga.split(':')
        val versions = repos.firstNotNullOfOrNull { repo ->
            fetchText(repo + g.replace('.', '/') + "/$n/maven-metadata.xml")?.let { xml ->
                Regex("<version>([^<]+)</version>").findAll(xml).map { it.groupValues[1] }.toList()
            }
        }.orEmpty().filter { !it.contains("SNAPSHOT") }
        val ok = when {
            t.startsWith("latest.") -> versions.filter { !Regex("(?i)alpha|beta|rc|dev|-m\\d").containsMatchIn(it) }.ifEmpty { versions }
            t.endsWith("+") -> versions.filter { it.startsWith(t.removeSuffix("+")) }
            else -> {
                val m = Regex("""^([\[(])([^,]*),([^\])]*)([\])])$""").find(t)
                if (m == null) versions else versions.filter { x ->
                    val lo = m.groupValues[2].trim(); val hi = m.groupValues[3].trim()
                    (lo.isEmpty() || VersionCmp.compare(x, lo).let { if (m.groupValues[1] == "[") it >= 0 else it > 0 }) &&
                        (hi.isEmpty() || VersionCmp.compare(x, hi).let { if (m.groupValues[4] == "]") it <= 0 else it < 0 })
                }
            }
        }
        return ok.maxWithOrNull(VersionCmp) ?: throw BuildException("Не удалось подобрать версию для $ga:$v")
    }

    fun meta(g: String, n: String, v: String): Meta {
        val key = "$g:$n:$v"
        metaCache[key]?.let { return it }
        val m = moduleMeta(g, n, v) ?: pomMeta(g, n, v)
            ?: throw BuildException("Зависимость $g:$n:$v не найдена ни в одном репозитории:\n" + repos.joinToString("\n") { "  • $it" } +
                (if (!allowDownload) "\nСеть выключена, а в кэше её нет." else ""))
        metaCache[key] = m
        return m
    }

    private fun base(repo: String, g: String, n: String, v: String) = repo + g.replace('.', '/') + "/$n/$v/$n-$v"

    private fun moduleMeta(g: String, n: String, v: String): Meta? {
        for (repo in orderedRepos(g)) {
            val text = fetchText(base(repo, g, n, v) + ".module") ?: continue
            val json = try { JSONObject(text) } catch (_: Exception) { return null }
            val variants = json.optJSONArray("variants") ?: return null
            var best: JSONObject? = null
            var bestScore = Int.MIN_VALUE
            for (i in 0 until variants.length()) {
                val va = variants.getJSONObject(i)
                val a = va.optJSONObject("attributes") ?: JSONObject()
                val usage = a.optString("org.gradle.usage")
                val cat = a.optString("org.gradle.category", "library")
                val plat = a.optString("org.jetbrains.kotlin.platform.type")
                val env = a.optString("org.gradle.jvm.environment")
                if (cat != "library") continue
                if (a.has("org.gradle.docstype")) continue
                if (usage.isNotEmpty() && !usage.startsWith("java-") && usage != "kotlin-runtime" && usage != "kotlin-api") continue
                if (plat.isNotEmpty() && plat != "androidJvm" && plat != "jvm" && plat != "common") continue
                var score = 0
                if (usage == "java-runtime" || usage == "kotlin-runtime") score += 10
                if (plat == "androidJvm") score += 20 else if (plat == "jvm") score += 10 else if (plat == "common") score -= 30
                if (env == "android") score += 5 else if (env == "standard-jvm") score += 2
                if (va.optString("name").contains("release", true)) score += 1
                if (score > bestScore) { bestScore = score; best = va }
            }
            val va = best ?: return null
            va.optJSONObject("available-at")?.let { at ->
                return Meta(g, n, v, emptyList(), emptyMap(), null, null, Triple(at.getString("group"), at.getString("module"), at.getString("version")), emptyMap())
            }
            val deps = ArrayList<Dep>()
            va.optJSONArray("dependencies")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val d = arr.getJSONObject(i)
                    val ver = d.optJSONObject("version")?.let { it.optString("strictly").ifEmpty { it.optString("requires").ifEmpty { it.optString("prefers") } } }?.ifEmpty { null }
                    val ex = HashSet<String>()
                    d.optJSONArray("excludes")?.let { e -> for (j in 0 until e.length()) e.getJSONObject(j).let { x -> ex.add(x.optString("group", "*") + ":" + x.optString("module", "*")) } }
                    // platform-зависимости (category=platform) задают только версии
                    val cat = d.optJSONObject("attributes")?.optString("org.gradle.category")
                    if (cat == "platform" || cat == "enforced-platform") continue
                    deps.add(Dep(d.getString("group"), d.getString("module"), ver, "runtime", false, ex))
                }
            }
            val cons = HashMap<String, String>()
            va.optJSONArray("dependencyConstraints")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val d = arr.getJSONObject(i)
                    val ver = d.optJSONObject("version")?.let { it.optString("strictly").ifEmpty { it.optString("requires") } }?.ifEmpty { null } ?: continue
                    cons[d.getString("group") + ":" + d.getString("module")] = ver
                }
            }
            val files = va.optJSONArray("files")
            var url: String? = null
            var ext: String? = null
            if (files != null) for (i in 0 until files.length()) {
                val f = files.getJSONObject(i)
                val u = f.optString("url")
                if (u.endsWith(".aar") || u.endsWith(".jar")) { url = repo + g.replace('.', '/') + "/$n/$v/" + u; ext = u.substringAfterLast('.'); break }
            }
            return Meta(g, n, v, deps, cons, url, ext, null, emptyMap())
        }
        return null
    }

    private fun orderedRepos(g: String): List<String> {
        val googleFirst = g.startsWith("androidx.") || g.startsWith("com.google.android") || g.startsWith("com.android") || g == "android.arch" || g.startsWith("android.arch.")
        return if (googleFirst) repos.sortedBy { if (it == GradleProject.GOOGLE) 0 else 1 } else repos.sortedBy { if (it == GradleProject.GOOGLE) 1 else 0 }
    }

    class Pom(val group: String, val name: String, val version: String, val packaging: String, val deps: List<Dep>, val managed: Map<String, String>, val repo: String)

    private fun pomMeta(g: String, n: String, v: String): Meta? {
        val p = pom(g, n, v) ?: return null
        val ext = when (p.packaging) { "aar" -> "aar"; "pom" -> null; else -> "jar" }
        return Meta(g, n, v, p.deps, emptyMap(), ext?.let { base(p.repo, g, n, v) + ".$it" }, ext, null, p.managed)
    }

    fun pom(g: String, n: String, v: String): Pom? {
        val key = "$g:$n:$v"
        if (pomCache.containsKey(key)) return pomCache[key]
        var result: Pom? = null
        for (repo in orderedRepos(g)) {
            val text = fetchText(base(repo, g, n, v) + ".pom") ?: continue
            result = parsePom(text, repo)
            break
        }
        pomCache[key] = result
        return result
    }

    private fun parsePom(text: String, repo: String): Pom {
        val f = DocumentBuilderFactory.newInstance()
        f.isNamespaceAware = false
        val doc = f.newDocumentBuilder().parse(text.byteInputStream())
        val root = doc.documentElement
        fun child(e: Element?, name: String): Element? {
            e ?: return null
            val nl = e.childNodes
            for (i in 0 until nl.length) { val x = nl.item(i); if (x is Element && x.tagName == name) return x }
            return null
        }
        fun children(e: Element?, name: String): List<Element> {
            e ?: return emptyList()
            val out = ArrayList<Element>(); val nl = e.childNodes
            for (i in 0 until nl.length) { val x = nl.item(i); if (x is Element && x.tagName == name) out.add(x) }
            return out
        }
        fun txt(e: Element?, name: String): String? = child(e, name)?.textContent?.trim()?.ifEmpty { null }

        val parentEl = child(root, "parent")
        val parent = parentEl?.let { pe -> pom(txt(pe, "groupId")!!, txt(pe, "artifactId")!!, txt(pe, "version")!!) }
        val group = txt(root, "groupId") ?: txt(parentEl, "groupId") ?: ""
        val version = txt(root, "version") ?: txt(parentEl, "version") ?: ""
        val name = txt(root, "artifactId") ?: ""
        val props = HashMap<String, String>()
        parent?.let { props.putAll(parentProps[it.group + ":" + it.name + ":" + it.version].orEmpty()) }
        child(root, "properties")?.let { pe -> val nl = pe.childNodes; for (i in 0 until nl.length) { val x = nl.item(i); if (x is Element) props[x.tagName] = x.textContent.trim() } }
        props["project.version"] = version; props["pom.version"] = version; props["version"] = version
        props["project.groupId"] = group; props["pom.groupId"] = group; props["groupId"] = group
        props["project.artifactId"] = name
        parentEl?.let { props["project.parent.version"] = txt(it, "version") ?: ""; props["parent.version"] = txt(it, "version") ?: "" }
        fun interp(s: String?): String? {
            var t = s ?: return null
            repeat(5) { t = Regex("""\$\{([^}]+)\}""").replace(t) { m -> props[m.groupValues[1]] ?: m.value } }
            return t
        }
        parentProps["$group:$name:$version"] = props
        val managed = HashMap<String, String>()
        parent?.let { managed.putAll(it.managed) }
        for (d in children(child(child(root, "dependencyManagement"), "dependencies"), "dependency")) {
            val dg = interp(txt(d, "groupId")) ?: continue
            val dn = interp(txt(d, "artifactId")) ?: continue
            val dv = interp(txt(d, "version")) ?: continue
            if (txt(d, "scope") == "import" && txt(d, "type") == "pom") {
                pom(dg, dn, cleanVersion(dv))?.let { managed.putAll(it.managed) }
            } else managed["$dg:$dn"] = cleanVersion(dv)
        }
        val deps = ArrayList<Dep>()
        parent?.let { deps.addAll(it.deps) }
        for (d in children(child(root, "dependencies"), "dependency")) {
            val dg = interp(txt(d, "groupId")) ?: continue
            val dn = interp(txt(d, "artifactId")) ?: continue
            val dv = interp(txt(d, "version"))?.let { cleanVersion(it) } ?: managed["$dg:$dn"]
            val ex = children(child(d, "exclusions"), "exclusion").map { (txt(it, "groupId") ?: "*") + ":" + (txt(it, "artifactId") ?: "*") }.toSet()
            deps.add(Dep(dg, dn, dv, txt(d, "scope") ?: "compile", txt(d, "optional") == "true", ex, txt(d, "type"), txt(d, "classifier")))
        }
        return Pom(group, name, version, txt(root, "packaging") ?: "jar", deps, managed, repo)
    }
    private val parentProps = ConcurrentHashMap<String, Map<String, String>>()

    private fun download(ga: String, v: String, runtime: Boolean): Resolved? {
        val (g, n) = ga.split(':')
        val m = meta(g, n, v)
        if (m.redirect != null) return null
        val candidates = ArrayList<Pair<String, String>>()
        if (m.artifactUrl != null && m.ext != null) candidates.add(m.artifactUrl to m.ext)
        else if (m.ext == null && m.artifactUrl == null && m.deps.isNotEmpty() && pom(g, n, v)?.packaging == "pom") return null
        else {
            for (repo in orderedRepos(g)) { candidates.add(base(repo, g, n, v) + ".aar" to "aar"); candidates.add(base(repo, g, n, v) + ".jar" to "jar") }
        }
        for ((url, ext) in candidates) {
            val local = File(cacheDir, "${g.replace('.', '/')}/$n/$v/$n-$v.$ext")
            if (local.isFile && local.length() > 0) return Resolved(g, n, v, local, ext, runtime)
            if (!allowDownload) continue
            val data = fetch(url) ?: continue
            val sha1 = fetch("$url.sha1")?.toString(Charsets.US_ASCII)?.trim()?.take(40)
            if (sha1 != null && sha1.length == 40 && sha1.lowercase() != LibFetch.sha1(data)) {
                throw BuildException("Контрольная сумма SHA-1 не совпала для $url — файл повреждён или подменён.")
            }
            local.parentFile?.mkdirs()
            val tmp = File(local.path + ".part")
            tmp.writeBytes(data)
            tmp.renameTo(local)
            log("  ↓ $g:$n:$v ($ext, ${data.size / 1024} КБ)")
            return Resolved(g, n, v, local, ext, runtime)
        }
        // Модуль без артефакта (например, только метаданные) — не ошибка.
        if (m.deps.isNotEmpty() || m.constraints.isNotEmpty()) return null
        throw BuildException("Не удалось скачать $g:$n:$v (aar/jar).")
    }

    private fun fetchText(url: String): String? {
        val local = File(cacheDir, "meta/" + url.substringAfter("://").replace(Regex("[^A-Za-z0-9._/-]"), "_"))
        if (local.isFile) return local.readText().ifEmpty { null }
        if (!allowDownload) return null
        val data = fetch(url)
        local.parentFile?.mkdirs()
        local.writeBytes(data ?: ByteArray(0))  // пустой файл = «нет в этом репозитории»
        return data?.toString(Charsets.UTF_8)
    }

    companion object {
        fun cleanVersion(v: String): String {
            val t = v.trim()
            Regex("""^\[([^,\]]+)\]$""").find(t)?.let { return it.groupValues[1] }
            return t
        }

        fun defaultFetch(url: String): ByteArray? {
            val conn = java.net.URL(url).openConnection() as java.net.HttpURLConnection
            conn.instanceFollowRedirects = true
            conn.connectTimeout = 15000
            conn.readTimeout = 60000
            conn.setRequestProperty("User-Agent", "Stroka-Gradle-Lite/1.13")
            return try {
                val code = conn.responseCode
                if (code == 404 || code == 410 || code == 403) null
                else if (code !in 200..299) throw BuildException("Репозиторий ответил кодом $code на $url")
                else conn.inputStream.use { it.readBytes() }
            } catch (e: BuildException) { throw e } catch (e: java.io.IOException) {
                throw BuildException("Нет сети или репозиторий недоступен: $url (${e.message})")
            } finally { conn.disconnect() }
        }
    }
}

/** Сравнение версий в духе Gradle: числа по значению, dev < alpha < beta < milestone < rc < snapshot < final/release. */
object VersionCmp : Comparator<String> {
    private fun parts(v: String): List<String> =
        Regex("""\d+|[A-Za-z]+""").findAll(v).map { it.value }.toList()
    private val special = mapOf("dev" to -6, "alpha" to -5, "a" to -5, "beta" to -4, "b" to -4, "m" to -3, "milestone" to -3, "rc" to -2, "cr" to -2, "snapshot" to -1, "final" to 0, "ga" to 0, "release" to 0, "sp" to 1)
    override fun compare(a: String, b: String): Int {
        val pa = parts(a); val pb = parts(b)
        for (i in 0 until maxOf(pa.size, pb.size)) {
            val x = pa.getOrNull(i); val y = pb.getOrNull(i)
            if (x == null) return if (y!!.first().isDigit()) -1 else -rank(y).compareTo(0).let { if (it == 0) 0 else it }
            if (y == null) return if (x.first().isDigit()) 1 else rank(x).compareTo(0)
            val xd = x.first().isDigit(); val yd = y.first().isDigit()
            val c = when {
                xd && yd -> x.toBigInteger().compareTo(y.toBigInteger())
                xd -> 1
                yd -> -1
                else -> rank(x).compareTo(rank(y)).let { if (it == 0) x.lowercase().compareTo(y.lowercase()) else it }
            }
            if (c != 0) return c
        }
        return 0
    }
    private fun rank(s: String): Int = special[s.lowercase()] ?: -4
}
