package org.ivanivorontsov.stroka.build.gradle

import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Генератор классов ViewBinding (как в AGP: res/layout/activity_main.xml → databinding.ActivityMainBinding).
 * Поддерживает поля для View с android:id, <include> с id (вложенный binding), корневой <merge>.
 * Свой код (MIT) по описанию формата из документации Android.
 */
object ViewBindingGen {
    private val viewPkg = setOf("View", "ViewGroup", "ViewStub", "SurfaceView", "TextureView")

    fun generate(namespace: String, resDirs: List<File>, outSrc: File): List<File> {
        val layouts = LinkedHashMap<String, MutableList<File>>()
        for (rd in resDirs) rd.listFiles()?.filter { it.isDirectory && (it.name == "layout" || it.name.startsWith("layout-")) }?.forEach { d ->
            d.listFiles()?.filter { it.name.endsWith(".xml") }?.forEach { layouts.getOrPut(it.name.removeSuffix(".xml")) { ArrayList() }.add(it) }
        }
        val out = ArrayList<File>()
        val pkg = "$namespace.databinding"
        val dir = File(outSrc, pkg.replace('.', '/')).apply { mkdirs() }
        for ((name, files) in layouts) {
            val main = files.firstOrNull { it.parentFile.name == "layout" } ?: files.first()
            val doc = parse(main) ?: continue
            val root = doc
            if (root.getAttribute("tools:viewBindingIgnore") == "true") continue
            val fields = LinkedHashMap<String, Pair<String, String>>() // field → (type, idName)
            val includes = LinkedHashMap<String, String>()               // field → binding class
            for (f in files) parse(f)?.let { collect(it, fields, includes, isRoot = true) }
            val cls = className(name)
            val isMerge = root.tagName == "merge"
            val rootType = if (isMerge) "android.view.View" else typeOf(root)
            val sb = StringBuilder()
            sb.append("// Сгенерировано Строкой (ViewBinding) из res/layout/$name.xml\n")
            sb.append("package $pkg;\n\n")
            sb.append("import android.view.LayoutInflater;\nimport android.view.View;\nimport android.view.ViewGroup;\n\n")
            sb.append("public final class $cls implements androidx.viewbinding.ViewBinding {\n")
            sb.append("  private final $rootType rootView;\n")
            for ((fn, t) in fields) sb.append("  public final ${t.first} $fn;\n")
            for ((fn, b) in includes) sb.append("  public final $b $fn;\n")
            val ctorParams = (listOf("$rootType rootView") + fields.map { "${it.value.first} ${it.key}" } + includes.map { "${it.value} ${it.key}" }).joinToString(", ")
            sb.append("  private $cls($ctorParams) {\n    this.rootView = rootView;\n")
            for (fn in fields.keys + includes.keys) sb.append("    this.$fn = $fn;\n")
            sb.append("  }\n")
            sb.append("  @Override public $rootType getRoot() { return rootView; }\n")
            if (isMerge) {
                sb.append("  public static $cls inflate(LayoutInflater inflater, ViewGroup parent) {\n")
                sb.append("    if (parent == null) throw new NullPointerException(\"parent\");\n")
                sb.append("    inflater.inflate($namespace.R.layout.$name, parent);\n    return bind(parent);\n  }\n")
            } else {
                sb.append("  public static $cls inflate(LayoutInflater inflater) { return inflate(inflater, null, false); }\n")
                sb.append("  public static $cls inflate(LayoutInflater inflater, ViewGroup parent, boolean attachToParent) {\n")
                sb.append("    View root = inflater.inflate($namespace.R.layout.$name, parent, false);\n")
                sb.append("    if (attachToParent) parent.addView(root);\n    return bind(root);\n  }\n")
            }
            sb.append("  public static $cls bind(View rootView) {\n")
            for ((fn, t) in fields) {
                sb.append("    ${t.first} $fn = (${t.first}) rootView.findViewById($namespace.R.id.${t.second});\n")
            }
            for ((fn, b) in includes) {
                val idName = fn
                sb.append("    View ${fn}_v = rootView.findViewById($namespace.R.id.${idOfField[fn] ?: idName});\n")
                sb.append("    $b $fn = ${fn}_v == null ? null : $b.bind(${fn}_v);\n")
            }
            val args = (listOf(if (isMerge) "rootView" else "($rootType) rootView") + fields.keys + includes.keys).joinToString(", ")
            sb.append("    return new $cls($args);\n  }\n}\n")
            val f = File(dir, "$cls.java")
            f.writeText(sb.toString())
            out.add(f)
            idOfField.clear()
        }
        return out
    }

    private val idOfField = HashMap<String, String>()

    private fun collect(e: Element, fields: MutableMap<String, Pair<String, String>>, includes: MutableMap<String, String>, isRoot: Boolean) {
        val id = e.getAttribute("android:id").let { it.substringAfter("@+id/", "").ifEmpty { it.substringAfter("@id/", "") } }
        if (id.isNotEmpty() && e.tagName != "merge") {
            val fn = fieldName(id)
            if (e.tagName == "include") {
                val layout = e.getAttribute("layout").substringAfter("@layout/")
                if (layout.isNotEmpty()) { includes[fn] = className(layout); idOfField[fn] = id }
            } else if (fn !in fields) fields[fn] = typeOf(e) to id
        }
        val nl = e.childNodes
        for (i in 0 until nl.length) { val c = nl.item(i); if (c is Element) collect(c, fields, includes, false) }
    }

    private fun typeOf(e: Element): String {
        val tag = if (e.tagName == "view") e.getAttribute("class").ifEmpty { "View" } else e.tagName
        return when {
            tag.contains('.') -> tag
            tag in viewPkg -> "android.view.$tag"
            tag == "WebView" -> "android.webkit.WebView"
            tag == "include" || tag == "fragment" || tag == "requestFocus" -> "android.view.View"
            else -> "android.widget.$tag"
        }
    }

    fun className(layout: String): String = layout.split('_').filter { it.isNotEmpty() }.joinToString("") { it.replaceFirstChar { c -> c.uppercaseChar() } } + "Binding"
    fun fieldName(id: String): String {
        val p = id.split('_').filter { it.isNotEmpty() }
        if (p.isEmpty()) return id
        return p.first() + p.drop(1).joinToString("") { it.replaceFirstChar { c -> c.uppercaseChar() } }
    }

    private fun parse(f: File): Element? = try {
        val fac = DocumentBuilderFactory.newInstance()
        fac.isNamespaceAware = false
        fac.newDocumentBuilder().parse(f).documentElement
    } catch (_: Exception) { null }
}
