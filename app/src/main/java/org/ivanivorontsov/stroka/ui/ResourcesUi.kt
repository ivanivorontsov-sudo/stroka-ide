package org.ivanivorontsov.stroka.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.media.MediaPlayer
import android.net.Uri
import android.provider.OpenableColumns
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.color.MaterialColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import org.ivanivorontsov.stroka.build.gradle.GradleProject
import org.ivanivorontsov.stroka.files.DocRef
import org.ivanivorontsov.stroka.res.Model3D
import org.ivanivorontsov.stroka.res.ResBundle
import org.ivanivorontsov.stroka.res.ResKind
import org.ivanivorontsov.stroka.res.ResRef
import org.ivanivorontsov.stroka.res.ResStatus
import org.ivanivorontsov.stroka.res.ResourceDetector
import org.ivanivorontsov.stroka.res.ResourceResolver
import org.ivanivorontsov.stroka.res.ResourceStore
import java.io.File

/**
 * «Нужные ресурсы»: список картинок, моделей, звуков, шрифтов и значков, к которым обращается код,
 * с отметкой «есть / нет файла», выбором файла через системный выбор (SAF), заменой, удалением и превью.
 * Идеи интерфейса: Android Studio Resource Manager (вкладки по типам, миниатюры, «+ добавить»),
 * панель FileSystem в Godot и окно Project в Unity (фильтры по типу, превью модели),
 * Material 3 (фильтр-чипы, списки с ведущей миниатюрой, пустое состояние с действием).
 */
class ResourcesUi(
    private val act: ComponentActivity,
    private val prefsOf: () -> Prefs,
    private val currentDoc: () -> Doc?
) {
    private val prefs: Prefs get() = prefsOf()
    private val base: File get() = File(act.filesDir, "res-store")
    private var pendingKey: ResRef? = null
    private var dialog: AlertDialog? = null
    private var filter: String = "all"
    private var player: MediaPlayer? = null

    private val pickFile = act.registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val ref = pendingKey; pendingKey = null
        if (uri != null && ref != null) attach(ref, uri)
    }
    private val pickNew = act.registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) askManualPath(uri) }
    private val pickIcon = act.registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try {
                act.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                prefs.buildIconUri = uri.toString(); prefs.buildIconEmoji = ""
                toast("Значок приложения выбран: он попадёт в APK и установщик Windows")
                refresh()
            } catch (e: Exception) { toast("Не удалось сохранить доступ к файлу: ${e.message}") }
        }
    }

    // ---------- данные ----------

    private fun gradleRoot(d: Doc): File? {
        val r = d.ref as? DocRef.Local ?: return null
        val root = GradleProject.findRoot(File(r.path)) ?: return null
        return if (GradleProject.settingsFile(root) != null || GradleProject.buildFile(root) != null) root else null
    }

    fun storeFor(d: Doc) = ResourceStore.forKey(base, d.ref.key)

    private fun baseDir(d: Doc): File? = (d.ref as? DocRef.Local)?.let { File(it.path).parentFile }

    fun statuses(d: Doc): List<ResStatus> {
        val g = gradleRoot(d)
        if (g != null) {
            return ResourceDetector.scanGradle(g).map { (r, ok) -> ResStatus(r, null, if (ok) gradleTarget(g, r)?.takeIf { it.exists() } ?: g else null) }
        }
        return ResourceResolver.status(ResourceDetector.detect(d.text, d.name), storeFor(d), baseDir(d))
    }

    /** Ресурсы для сборки текущего файла. */
    fun bundleFor(d: Doc): ResBundle = try {
        if (gradleRoot(d) != null) ResBundle.EMPTY else ResourceResolver.bundle(statuses(d))
    } catch (_: Exception) { ResBundle.EMPTY }

    fun missing(d: Doc): List<ResRef> = try { statuses(d).filter { !it.found }.map { it.ref } } catch (_: Exception) { emptyList() }

    /** Куда положить файл в проекте Gradle: модуль приложения, src/main/res или src/main/assets. */
    private fun gradleTarget(root: File, r: ResRef, ext: String? = null): File? {
        val app = listOf("app", ".").map { File(root, it) }.firstOrNull { File(it, "src/main").isDirectory } ?: return null
        return if (r.androidType != null) {
            val dir = File(app, "src/main/res/${r.androidType}")
            dir.listFiles()?.firstOrNull { it.name.substringBefore('.') == r.androidName }
                ?: ext?.let { File(dir, "${r.androidName}.$it") }
        } else File(app, "src/main/assets/${r.path}")
    }

    // ---------- действия ----------

    private fun mimeFor(r: ResRef): Array<String> = when (r.kind) {
        ResKind.IMAGE, ResKind.ICON -> arrayOf("image/*")
        ResKind.SOUND -> arrayOf("audio/*", "application/ogg")
        ResKind.FONT -> arrayOf("font/*", "application/x-font-ttf", "application/octet-stream", "*/*")
        ResKind.VIDEO -> arrayOf("video/*")
        else -> arrayOf("*/*")
    }

    private fun choose(r: ResRef) { pendingKey = r; pickFile.launch(mimeFor(r)) }

    private fun displayName(uri: Uri): String =
        act.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
            ?: uri.lastPathSegment?.substringAfterLast('/') ?: "file"

    private fun attach(r: ResRef, uri: Uri) {
        val d = currentDoc() ?: return
        try {
            val data = act.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: throw IllegalStateException("файл не читается")
            if (data.size > 64 * 1024 * 1024) { toast("Файл больше 64 МБ — слишком большой для приложения"); return }
            val name = displayName(uri)
            val g = gradleRoot(d)
            if (g != null) {
                val target = gradleTarget(g, r, name.substringAfterLast('.', "png").lowercase()) ?: throw IllegalStateException("не найден модуль приложения (src/main)")
                if (r.androidType != null) target.parentFile?.listFiles()?.filter { it.name.substringBefore('.') == r.androidName }?.forEach { it.delete() }
                target.parentFile?.mkdirs(); target.writeBytes(data)
                toast("Скопировано в ${target.relativeTo(g).path}")
            } else {
                storeFor(d).put(r.key, data, name, r.manual)
                // Рядом с файлом программы — чтобы работал и запуск прямо в Строке. Чужие файлы не перезаписываем.
                baseDir(d)?.let { dir ->
                    if (r.androidType == null) {
                        val f = File(dir, r.path)
                        if (!f.exists() && f.canonicalPath.startsWith(dir.canonicalPath + File.separator)) { f.parentFile?.mkdirs(); f.writeBytes(data) }
                    }
                }
                toast("Файл «$name» привязан к ${r.display}")
            }
            refresh()
        } catch (e: Exception) { toast("Не удалось взять файл: ${e.message}") }
    }

    private fun askManualPath(uri: Uri) {
        val name = displayName(uri)
        val kind = ResKind.ofPath(name)
        val input = EditText(act).apply {
            setSingleLine(true); inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            setText(when (kind) { ResKind.IMAGE, ResKind.ICON -> "img/"; ResKind.SOUND -> "sounds/"; ResKind.MODEL -> "models/"; ResKind.FONT -> "fonts/"; else -> "" } + name)
        }
        val hint = TextView(act).apply {
            text = "Путь, по которому программа будет открывать файл. Для Android-ресурса напишите, например, drawable/cat — тогда в коде R.drawable.cat."
            textSize = 12f
        }
        MaterialAlertDialogBuilder(act).setTitle("Добавить ресурс")
            .setView(pad(LinearLayout(act).apply { orientation = LinearLayout.VERTICAL; addView(input); addView(hint) }))
            .setPositiveButton("Добавить") { _, _ ->
                val raw = input.text.toString().trim()
                val m = Regex("^(?:R\\.|@)?(drawable|mipmap|raw|font)[./]([a-z0-9_]+)$").find(raw)
                val ref = if (m != null) ResRef("${m.groupValues[1]}/${m.groupValues[2]}", ResKind.ofAndroidType(m.groupValues[1]), 0, m.groupValues[1], manual = true)
                else {
                    val p = ResourceDetector.normalize(raw) ?: run { toast("Неверный путь"); return@setPositiveButton }
                    ResRef(p, ResKind.ofPath(p) ?: ResKind.DATA, 0, manual = true)
                }
                attach(ref, uri)
                copy(snippet(ref))
            }
            .setNegativeButton("Отмена", null).show()
    }

    /** Пример обращения на языке текущего файла — копируется в буфер обмена. */
    fun snippet(r: ResRef): String {
        val d = currentDoc()
        val ext = d?.name?.substringAfterLast('.', "")?.lowercase() ?: ""
        if (r.androidType != null) return if (ext == "kt") "R.${r.androidType}.${r.androidName}" else "R.${r.androidType}.${r.androidName}"
        val p = r.path
        return when (ext) {
            "pon" -> if (r.kind == ResKind.IMAGE || r.kind == ResKind.ICON) "картинка(\"$p\", 0, 0)" else "\"$p\""
            "html", "htm" -> if (r.kind == ResKind.SOUND) "<audio src=\"$p\" controls></audio>" else "<img src=\"$p\" alt=\"\">"
            "js" -> if (r.kind == ResKind.SOUND) "new Audio(\"$p\").play()" else "const img = new Image(); img.src = \"$p\";"
            "py" -> "\"$p\"  # файл лежит рядом с программой"
            "java" -> "getAssets().open(\"$p\")"
            "kt" -> "assets.open(\"$p\")"
            "c", "cpp", "cc", "h", "hpp" -> "fopen(\"$p\", \"rb\")"
            else -> "\"$p\""
        }
    }

    private fun remove(s: ResStatus) {
        val d = currentDoc() ?: return
        val g = gradleRoot(d)
        if (g != null) {
            val f = s.projectFile?.takeIf { it.isFile } ?: return
            MaterialAlertDialogBuilder(act).setTitle("Удалить файл из проекта?").setMessage(f.relativeTo(g).path)
                .setPositiveButton("Удалить") { _, _ -> f.delete(); refresh() }.setNegativeButton("Отмена", null).show()
            return
        }
        if (s.stored == null) { toast("Этот файл лежит в папке проекта — Строка его не удаляет"); return }
        storeFor(d).remove(s.ref.key)
        toast("Файл отвязан. Копия в папке проекта (если была) не тронута")
        refresh()
    }

    private fun copy(text: String) {
        (act.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("ресурс", text))
        toast("Скопировано: $text")
    }

    // ---------- интерфейс ----------

    fun open() {
        val d = currentDoc() ?: run { toast("Откройте файл программы"); return }
        dialog?.dismiss()
        dialog = MaterialAlertDialogBuilder(act)
            .setTitle("Нужные ресурсы · ${d.name}")
            .setView(build(d))
            .setPositiveButton("Готово", null)
            .setOnDismissListener { player?.release(); player = null }
            .show()
    }

    private fun refresh() {
        val dl = dialog ?: return
        if (!dl.isShowing) return
        val d = currentDoc() ?: return
        val holder = dl.findViewById<FrameLayout>(HOLDER_ID) ?: return
        holder.removeAllViews(); holder.addView(content(d))
    }

    private fun build(d: Doc): View {
        val holder = FrameLayout(act).apply { id = HOLDER_ID }
        holder.addView(content(d))
        return holder
    }

    private fun content(d: Doc): View {
        val all = try { statuses(d) } catch (e: Exception) { emptyList() }
        val root = LinearLayout(act).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(4), dp(16), 0) }
        val missing = all.count { !it.found }
        root.addView(TextView(act).apply {
            text = if (all.isEmpty()) "Обращений к файлам не найдено" else "Найдено ${all.size - missing} из ${all.size}" + if (missing > 0) " · без файла: $missing" else " · всё на месте"
            textSize = 15f
            setTextColor(if (missing > 0) MaterialColors.getColor(this, com.google.android.material.R.attr.colorError) else MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurface))
        })
        gradleRoot(d)?.let { g -> root.addView(caption("Проект Gradle «${g.name}»: файлы копируются прямо в app/src/main/res и assets")) }
        // Фильтр-чипы, как вкладки по типам в Resource Manager.
        val chips = ChipGroup(act).apply { isSingleSelection = true; isSelectionRequired = true; isSingleLine = true }
        val filters = linkedMapOf("all" to "Все", "missing" to "Нет файла", "IMAGE" to "Картинки", "MODEL" to "3D", "SOUND" to "Звуки", "FONT" to "Шрифты", "ICON" to "Значки", "android" to "Android R")
        for ((k, t) in filters) {
            val n = all.count { matches(it, k) }
            if (k != "all" && k != "missing" && n == 0) continue
            chips.addView(Chip(act).apply {
                text = if (k == "all") t else "$t $n"; isCheckable = true; isChecked = k == filter
                setOnClickListener { filter = k; refresh() }
            })
        }
        root.addView(HorizontalScrollView(act).apply { isHorizontalScrollBarEnabled = false; addView(chips) })
        val list = LinearLayout(act).apply { orientation = LinearLayout.VERTICAL }
        val shown = all.filter { matches(it, filter) }.sortedWith(compareBy({ it.found }, { it.ref.kind.ordinal }, { it.ref.display }))
        if (all.isEmpty()) {
            list.addView(caption("В коде нет обращений к картинкам, 3D-моделям, звукам, шрифтам и значкам.\n" +
                "Напишите, например, картинка(\"кот.png\", 10, 10), <img src=\"img/logo.png\">, pygame.image.load(\"hero.png\") или R.drawable.cat — " +
                "и файл появится здесь. Или добавьте файл вручную.").apply { setPadding(0, dp(16), 0, dp(16)) })
        }
        for (s in shown) list.addView(row(s))
        root.addView(ScrollView(act).apply {
            addView(list)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, minOf(dp(420), (act.resources.displayMetrics.heightPixels * 0.55).toInt()))
        })
        val actions = LinearLayout(act).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.END; setPadding(0, dp(8), 0, 0) }
        actions.addView(MaterialButton(act, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = "Значок приложения…"; setOnClickListener { pickIcon.launch(arrayOf("image/png", "image/jpeg", "image/webp")) }
        })
        actions.addView(MaterialButton(act).apply {
            text = "+ Добавить файл"; setOnClickListener { pickNew.launch(arrayOf("*/*")) }
            (layoutParams as? LinearLayout.LayoutParams)?.marginStart = dp(8)
        })
        root.addView(actions)
        val icon = when { prefs.buildIconUri.isNotBlank() -> "своя картинка"; prefs.buildIconEmoji.isNotBlank() -> prefs.buildIconEmoji; else -> "стандартный" }
        root.addView(caption("Значок приложения: $icon. Ресурсы попадают во все сборки: APK, EXE, установщик Windows, Linux, веб и Gradle."))
        return root
    }

    private fun matches(s: ResStatus, k: String) = when (k) {
        "all" -> true
        "missing" -> !s.found
        "android" -> s.ref.androidType != null
        else -> s.ref.kind.name == k
    }

    private fun row(s: ResStatus): View {
        val r = s.ref
        val row = LinearLayout(act).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(6), 0, dp(6))
            val tv = android.util.TypedValue(); act.theme.resolveAttribute(android.R.attr.selectableItemBackground, tv, true); setBackgroundResource(tv.resourceId)
            isClickable = true
        }
        val thumb = ImageView(act).apply {
            layoutParams = LinearLayout.LayoutParams(dp(52), dp(52)); scaleType = ImageView.ScaleType.CENTER_CROP
            setBackgroundColor(Color.argb(30, 128, 128, 128))
            setImageBitmap(thumbnail(s, dp(52)))
            contentDescription = r.kind.title
        }
        row.addView(thumb)
        val texts = LinearLayout(act).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), 0, dp(8), 0) }
        texts.addView(TextView(act).apply { text = r.display; textSize = 15f; maxLines = 2 })
        val where = if (r.line > 0) " · строка ${r.line}" else if (r.manual) " · добавлен вручную" else ""
        texts.addView(TextView(act).apply { text = r.kind.title + where; textSize = 12f; alpha = 0.75f })
        texts.addView(Chip(act).apply {
            text = if (s.found) "✓ " + s.source else "Нет файла — выбрать"
            isClickable = !s.found
            setEnsureMinTouchTargetSize(false)
            chipMinHeight = dp(24).toFloat(); textSize = 12f
            if (!s.found) { setTextColor(MaterialColors.getColor(this, com.google.android.material.R.attr.colorError)); setOnClickListener { choose(r) } }
        })
        row.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val more = MaterialButton(act, null, com.google.android.material.R.attr.materialIconButtonStyle).apply { text = "⋮"; textSize = 20f; contentDescription = "Действия" }
        row.addView(more)
        val menu = {
            val pm = PopupMenu(act, more)
            pm.menu.add(0, 1, 0, if (s.found) "Заменить файл…" else "Выбрать файл…")
            if (s.found) pm.menu.add(0, 2, 1, "Просмотр")
            if (s.stored != null || (s.projectFile?.isFile == true && currentDoc()?.let { gradleRoot(it) } != null)) pm.menu.add(0, 3, 2, "Удалить")
            pm.menu.add(0, 4, 3, "Скопировать обращение")
            pm.setOnMenuItemClickListener { when (it.itemId) { 1 -> choose(r); 2 -> preview(s); 3 -> remove(s); 4 -> copy(snippet(r)) }; true }
            pm.show()
        }
        more.setOnClickListener { menu() }
        row.setOnClickListener { if (s.found) preview(s) else choose(r) }
        return row
    }

    private fun thumbnail(s: ResStatus, size: Int): Bitmap {
        val f = s.file?.takeIf { it.isFile }
        try {
            if (f != null) when (s.ref.kind) {
                ResKind.IMAGE, ResKind.ICON -> decodeSampled(f, size)?.let { return it }
                ResKind.MODEL -> if (f.length() < 32L * 1024 * 1024) Model3D.load(s.ref.path.ifBlank { f.name }, f.readBytes()) { sibling(f, it) }?.takeIf { it.vertexCount > 0 }?.let { return WireframeView.thumbnail(it, size) }
                ResKind.FONT -> return glyph("Аа", size, Typeface.createFromFile(f))
                else -> {}
            }
        } catch (_: Throwable) {}
        val label = when (s.ref.kind) {
            ResKind.SOUND -> "♪"; ResKind.MODEL -> "3D"; ResKind.FONT -> "Аа"; ResKind.VIDEO -> "▶"; ResKind.DATA -> "{ }"
            else -> if (s.ref.path.endsWith(".svg", true)) "SVG" else "🖼"
        }
        return glyph(label, size, Typeface.DEFAULT_BOLD, if (s.found) Color.rgb(90, 150, 220) else Color.rgb(200, 80, 80))
    }

    private fun sibling(f: File, name: String): ByteArray? {
        val local = File(f.parentFile, name).takeIf { it.isFile } ?: return null
        return if (local.length() < 32L * 1024 * 1024) local.readBytes() else null
    }

    private fun decodeSampled(f: File, size: Int): Bitmap? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, o)
        var sample = 1
        while (o.outWidth / (sample * 2) >= size && o.outHeight / (sample * 2) >= size) sample *= 2
        return BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    private fun glyph(t: String, size: Int, tf: Typeface, color: Int = Color.rgb(90, 150, 220)): Bitmap {
        val b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; typeface = tf; textSize = size * 0.42f; textAlign = Paint.Align.CENTER }
        c.drawText(t, size / 2f, size / 2f - (p.descent() + p.ascent()) / 2, p)
        return b
    }

    private fun preview(s: ResStatus) {
        val f = s.file?.takeIf { it.isFile } ?: return
        val title = s.ref.display
        when (s.ref.kind) {
            ResKind.IMAGE, ResKind.ICON -> {
                val bmp = decodeSampled(f, 1024)
                if (bmp == null) { info(title, "Превью для этого формата нет (${f.extension.uppercase()}), но файл будет упакован. ${f.length() / 1024} КБ"); return }
                MaterialAlertDialogBuilder(act).setTitle(title).setView(ImageView(act).apply { setImageBitmap(bmp); adjustViewBounds = true; setPadding(dp(16), dp(8), dp(16), 0) })
                    .setMessage("${bmp.width}×${bmp.height} (уменьшено для просмотра), ${f.length() / 1024} КБ").setPositiveButton("Закрыть", null).show()
            }
            ResKind.MODEL -> {
                val w = try { Model3D.load(s.ref.path.ifBlank { f.name }, f.readBytes()) { sibling(f, it) } } catch (e: Exception) { null }
                if (w == null || w.vertexCount == 0) { info(title, "Превью есть для OBJ, STL, glTF и GLB. Этот файл (${f.extension.uppercase()}, ${f.length() / 1024} КБ) будет упакован без превью."); return }
                val v = WireframeView(act, w).apply { layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(320)) }
                MaterialAlertDialogBuilder(act).setTitle(title).setView(v)
                    .setMessage("Вершин: ${w.vertexCount}, треугольников: ${w.triangles}. Поворачивайте пальцем.").setPositiveButton("Закрыть", null).show()
            }
            ResKind.SOUND -> {
                player?.release()
                player = try { MediaPlayer().apply { setDataSource(f.path); prepare(); start() } } catch (e: Exception) { null }
                MaterialAlertDialogBuilder(act).setTitle(title).setMessage(if (player != null) "Играет… ${f.length() / 1024} КБ" else "Этот звук не воспроизводится на телефоне, но будет упакован.")
                    .setPositiveButton("Стоп") { _, _ -> player?.release(); player = null }.setOnDismissListener { player?.release(); player = null }.show()
            }
            ResKind.FONT -> {
                val tf = try { Typeface.createFromFile(f) } catch (_: Exception) { null }
                MaterialAlertDialogBuilder(act).setTitle(title).setView(TextView(act).apply {
                    text = "Съешь же ещё этих мягких французских булок.\nThe quick brown fox 0123456789"; textSize = 22f; tf?.let { typeface = it }; setPadding(dp(20), dp(12), dp(20), 0)
                }).setPositiveButton("Закрыть", null).show()
            }
            else -> info(title, "${s.ref.kind.title}, ${f.length() / 1024} КБ")
        }
    }

    private fun info(t: String, m: String) { MaterialAlertDialogBuilder(act).setTitle(t).setMessage(m).setPositiveButton("ОК", null).show() }
    private fun caption(t: String) = TextView(act).apply { text = t; textSize = 12f; alpha = 0.8f; setPadding(0, dp(4), 0, dp(4)) }
    private fun pad(v: View) = FrameLayout(act).apply { setPadding(dp(24), dp(8), dp(24), 0); addView(v) }
    private fun dp(v: Int) = (v * act.resources.displayMetrics.density).toInt()
    private fun toast(s: String) = Toast.makeText(act, s, Toast.LENGTH_SHORT).show()

    companion object { private const val HOLDER_ID = 0x5e50_0001 }
}
