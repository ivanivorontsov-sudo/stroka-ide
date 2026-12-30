package org.ivanivorontsov.stroka.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import android.text.Editable
import android.text.InputType
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextWatcher
import android.text.style.ForegroundColorSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.GravityCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.documentfile.provider.DocumentFile
import androidx.drawerlayout.widget.DrawerLayout
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.tabs.TabLayout
import org.ivanivorontsov.stroka.BuildConfig
import org.ivanivorontsov.stroka.R
import org.ivanivorontsov.stroka.core.Completer
import org.ivanivorontsov.stroka.core.KeyAction
import org.ivanivorontsov.stroka.core.Lang
import org.ivanivorontsov.stroka.core.Templates
import org.ivanivorontsov.stroka.core.TextSearch
import org.ivanivorontsov.stroka.core.VoiceAction
import org.ivanivorontsov.stroka.core.VoiceMapper
import org.ivanivorontsov.stroka.files.DocRef
import org.ivanivorontsov.stroka.files.FNode
import org.ivanivorontsov.stroka.files.FileIO
import org.ivanivorontsov.stroka.files.LocalNode
import org.ivanivorontsov.stroka.files.SafNode
import org.ivanivorontsov.stroka.git.GitHubApi
import org.ivanivorontsov.stroka.git.GitOps
import org.ivanivorontsov.stroka.run.JsRunner
import org.ivanivorontsov.stroka.run.PythonRunner
import org.ivanivorontsov.stroka.voice.VoiceInput
import org.ivanivorontsov.stroka.ai.ProjectContext
import org.ivanivorontsov.stroka.build.IconComposer
import org.ivanivorontsov.stroka.build.SetupOptions
import org.ivanivorontsov.stroka.build.BuildCoordinator
import org.ivanivorontsov.stroka.build.CompileEnv
import org.ivanivorontsov.stroka.build.BuildException
import org.ivanivorontsov.stroka.build.OneFileBuild
import org.ivanivorontsov.stroka.build.Toolchain
import org.ivanivorontsov.stroka.build.ToPonyatny
import java.io.File
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity(), CodeEditor.Listener, ExtraKeysView.Listener, VoiceInput.Listener {

    private lateinit var prefs: Prefs
    private lateinit var drawer: DrawerLayout
    private lateinit var toolbar: MaterialToolbar
    private lateinit var tabs: TabLayout
    private lateinit var editor: CodeEditor
    private lateinit var empty: TextView
    private lateinit var extraKeys: ExtraKeysView
    private lateinit var completions: LinearLayout
    private lateinit var completionScroll: HorizontalScrollView
    private lateinit var treeAdapter: FileTreeAdapter
    private lateinit var findBar: View
    private lateinit var findText: EditText
    private lateinit var replaceText: EditText
    private lateinit var findCount: TextView
    private lateinit var optRegex: CheckBox
    private lateinit var optCase: CheckBox
    private lateinit var optWord: CheckBox
    private lateinit var panel: View
    private lateinit var consoleText: TextView
    private lateinit var consoleScroll: ScrollView
    private lateinit var inputRow: View
    private lateinit var consoleInput: EditText
    private lateinit var panelStatus: TextView
    private lateinit var panelTabs: MaterialButtonToggleGroup
    private lateinit var consoleBox: View
    private lateinit var panelContent: View
    private lateinit var previewBox: FrameLayout
    private var panelCollapsed = false
    private var panelExpandedHeight = 0
    private var panelFullscreen = false
    private var consoleLang = "ru"
    private var codePreviewLang: org.ivanivorontsov.stroka.build.CodePreviewTranslator.TargetLang? = null
    private val codePreviewTask = Runnable { if (codePreviewLang != null && panel.visibility == View.VISIBLE && consoleBox.visibility == View.VISIBLE) renderConsole() }
    private val fullscreenHidden = ArrayList<Pair<View, Int>>()
    private lateinit var voicePanel: View
    private lateinit var voiceStatus: TextView
    private lateinit var voicePartial: TextView
    private lateinit var voiceLast: TextView
    private lateinit var voiceLangBtn: Button
    private lateinit var voiceModeBtn: Button
    private var voiceLiteralMode: String? = null

    private val docs = ArrayList<Doc>()
    private var current = -1
    private val main = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()
    private val previewIo = Executors.newSingleThreadExecutor()
    private val gitIo = Executors.newSingleThreadExecutor()
    private var suppressTabEvents = false
    private val consoleBuf = SpannableStringBuilder()
    private var preview: org.ivanivorontsov.stroka.run.RemotePreview? = null
    private var previewDoc: Doc? = null
    private var previewOwnerKey: String? = null
    private var suppressPanelTabEvents = false
    private val liveRunSeq = java.util.concurrent.atomic.AtomicInteger(0)
    private lateinit var python: PythonRunner
    private lateinit var js: org.ivanivorontsov.stroka.run.RemoteJsRunner
    private lateinit var jvm: org.ivanivorontsov.stroka.run.JvmRunner
    private lateinit var voice: VoiceInput
    private val git = GitOps { line -> main.post { appendConsole(line + "\n", Kind.INFO) } }

    private enum class Kind { OUT, ERR, INFO, INPUT }

    private val autosaveTask = Runnable { if (prefs.autosave) saveCurrent(silent = true) }
    private val completionTask = Runnable { updateCompletions() }
    private val previewTask = Runnable { refreshPreview() }
    private val findTask = Runnable { updateFindMatches() }

    private val openTree = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri -> if (uri != null) addSafRoot(uri) }
    private var pendingBuild: String? = null
    private var iconOptionsKind: String? = null
    private val openBuildIcon = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                prefs.buildIconUri = uri.toString()
                prefs.buildIconEmoji = ""
                iconOptionsKind?.let { startBuild(it) }
            } catch (e: Exception) {
                toast("Не удалось сохранить доступ к фото: ${e.message}")
            }
        }
        iconOptionsKind = null
    }
    private val openDecompile = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@registerForActivityResult
        io.execute {
            try {
                val name = contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) c.getString(0) else null
                } ?: "программа"
                val bytes = contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@execute
                val pon = ToPonyatny.convert(name, bytes)
                main.post { openGeneratedPon(name, pon) }
            } catch (e: Exception) {
                main.post { toast(e.message ?: "Не удалось разобрать файл") }
            }
        }
    }
    private val openBuildFolder = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            prefs.buildOutput = uri.toString()
            toast("Папка для сборки сохранена")
            val kind = pendingBuild
            pendingBuild = null
            if (kind != null) startBuild(kind)
        } else pendingBuild = null
    }
    private val micPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) startVoice() else toast(getString(R.string.mic_permission))
    }

    private val resourcesUi = ResourcesUi(this, { prefs }) { docs.getOrNull(current) }
    private var skipResourceCheck = false
    private val gradleFlow = GradleBuildFlow(this,
        log = { text, err -> appendConsole(text, if (err) Kind.ERR else Kind.INFO) },
        status = { panelStatus.text = it },
        showConsole = { showPanel(false) },
        currentProject = {
            when (val ref = docs.getOrNull(current)?.ref) {
                is DocRef.Local -> File(ref.path) to null
                is DocRef.Saf -> null to ref.treeUri?.let { Uri.parse(it) }
                else -> null to null
            }
        },
        outputTree = { prefs.buildOutput.takeIf { it.isNotBlank() }?.let { try { Uri.parse(it) } catch (_: Exception) { null } } },
        onSampleCreated = { dir ->
            treeAdapter.setRoots(roots(), expandFirst = false)
            listOf("app/src/main/java", "app/src/main/kotlin").map { File(dir, it) }.firstOrNull { it.isDirectory }
                ?.walkTopDown()?.firstOrNull { it.isFile && (it.name.endsWith(".kt") || it.name.endsWith(".java")) }
                ?.let { openRef(DocRef.Local(it.absolutePath)) }
        }
    )

    private val projectsDir: File by lazy { File(filesDir, "projects").also { it.mkdirs() } }
    private val sessionDir: File by lazy { File(filesDir, "session").also { it.mkdirs() } }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        setContentView(R.layout.activity_main)
        python = PythonRunner(this)
        js = org.ivanivorontsov.stroka.run.RemoteJsRunner(this)
        jvm = org.ivanivorontsov.stroka.run.JvmRunner(this)
        voice = VoiceInput(this, this)
        bindViews()
        setupInsets()
        setupToolbar()
        setupDrawer()
        setupFindBar()
        setupPanel()
        setupVoicePanel()
        applyPrefs()
        restoreSession()
        handleIntent(intent)
        setupBack()
        // Диалог показываем после того, как окно прикреплено: показ прямо в onCreate при быстром
        // закрытии экрана оставлял окно диалога без активности (WindowLeaked).
        window.decorView.post { showLegacyKeyNotice() }
    }

    /** Один раз после обновления до 1.13: общий ключ подписи заменён личным ключом телефона. */
    private var legacyKeyDialog: androidx.appcompat.app.AlertDialog? = null

    private fun showLegacyKeyNotice() {
        if (isFinishing || isDestroyed) return
        try {
            if (!org.ivanivorontsov.stroka.build.DeviceSigningKey.migrateLegacy(this)) return
            legacyKeyDialog = MaterialAlertDialogBuilder(this)
            .setTitle("Новый ключ подписи приложений")
            .setMessage("Раньше Строка подписывала собранные APK общим ключом, который был опубликован вместе с исходниками. " +
                "Теперь у каждого телефона свой ключ — его создаёт сама Строка, и никто другой не сможет выпустить «обновление» вашего приложения.\n\n" +
                "Приложения, которые вы уже собрали и установили раньше, нужно один раз пересобрать и переустановить: удалите старую версию " +
                "(данные приложения при этом пропадут) и установите новую. Дальше обновления будут ставиться поверх.\n\n" +
                "Сохраните ключ: Настройки → «Экспортировать ключ подписи APK». Без него после переустановки Строки или на другом телефоне обновления не встанут поверх.")
            .setPositiveButton("Понятно") { _, _ -> org.ivanivorontsov.stroka.build.DeviceSigningKey.legacyNoticeShown(this) }
            .setNeutralButton("Экспорт ключа…") { _, _ ->
                org.ivanivorontsov.stroka.build.DeviceSigningKey.legacyNoticeShown(this)
                startActivity(Intent(this, SettingsActivity::class.java))
            }
            .setCancelable(false)
            .create()
        legacyKeyDialog?.show()
        } catch (e: Throwable) {
            android.util.Log.w("Stroka", "legacy key notice", e)
        }
    }

    private fun bindViews() {
        drawer = findViewById(R.id.drawer)
        toolbar = findViewById(R.id.toolbar)
        tabs = findViewById(R.id.tabs)
        editor = findViewById(R.id.editor)
        empty = findViewById(R.id.empty)
        extraKeys = findViewById(R.id.extraKeys)
        completions = findViewById(R.id.completions)
        completionScroll = findViewById(R.id.completionScroll)
        findBar = findViewById(R.id.findBar)
        findText = findViewById(R.id.findText)
        replaceText = findViewById(R.id.replaceText)
        findCount = findViewById(R.id.findCount)
        optRegex = findViewById(R.id.optRegex)
        optCase = findViewById(R.id.optCase)
        optWord = findViewById(R.id.optWord)
        panel = findViewById(R.id.panel)
        consoleText = findViewById(R.id.consoleText)
        consoleScroll = findViewById(R.id.consoleScroll)
        inputRow = findViewById(R.id.inputRow)
        consoleInput = findViewById(R.id.consoleInput)
        panelStatus = findViewById(R.id.panelStatus)
        panelTabs = findViewById(R.id.panelTabs)
        consoleBox = findViewById(R.id.consoleBox)
        panelContent = findViewById(R.id.panelContent)
        previewBox = findViewById(R.id.previewBox)
        voicePanel = findViewById(R.id.voicePanel)
        voiceStatus = findViewById(R.id.voiceStatus)
        voicePartial = findViewById(R.id.voicePartial)
        voiceLast = findViewById(R.id.voiceLast)
        voiceLangBtn = findViewById(R.id.voiceLang)
        voiceModeBtn = findViewById(R.id.voiceMode)
        editor.listener = this
        extraKeys.listener = this
    }

    private fun setupInsets() {
        val mainView = findViewById<View>(R.id.main)
        val drawerPanel = findViewById<View>(R.id.drawerPanel)
        val toolbarTop = toolbar.paddingTop
        ViewCompat.setOnApplyWindowInsetsListener(mainView) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            toolbar.updatePadding(top = toolbarTop + bars.top)
            v.updatePadding(left = bars.left, right = bars.right, bottom = maxOf(bars.bottom, ime.bottom))
            WindowInsetsCompat.CONSUMED
        }
        ViewCompat.setOnApplyWindowInsetsListener(drawerPanel) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            v.updatePadding(top = bars.top, bottom = bars.bottom, left = bars.left)
            insets
        }
    }

    private fun setupToolbar() {
        toolbar.inflateMenu(R.menu.main)
        toolbar.setNavigationOnClickListener { drawer.openDrawer(GravityCompat.START) }
        toolbar.setOnMenuItemClickListener { onMenu(it.itemId) }
        tabs.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) { if (!suppressTabEvents) switchTo(tab.position) }
            override fun onTabUnselected(tab: TabLayout.Tab) {}
            override fun onTabReselected(tab: TabLayout.Tab) {}
        })
    }

    private fun onMenu(id: Int): Boolean {
        when (id) {
            R.id.action_undo -> editor.undo()
            R.id.action_redo -> editor.redo()
            R.id.action_run -> runCurrent()
            R.id.action_save -> saveCurrent(silent = false)
            R.id.action_find -> showFind(null)
            R.id.action_find_project -> findInProject()
            R.id.action_goto -> askGoToLine()
            R.id.action_new_file -> askNewFile(null)
            R.id.action_template -> askTemplate()
            R.id.action_git -> showGitMenu()
            R.id.action_console -> showPanel(preview = false)
            R.id.action_console_lang -> pickConsoleLang()
            R.id.action_preview -> openPreview()
            R.id.action_comment -> editor.toggleComment()
            R.id.action_wrap -> { prefs.wrap = !prefs.wrap; editor.setWrap(prefs.wrap); updateMenuChecks() }
            R.id.action_theme -> toggleTheme()
            R.id.action_voice_help -> showVoiceHelp()
            R.id.action_close -> if (current >= 0) closeDoc(current)
            R.id.action_settings -> startActivity(Intent(this, SettingsActivity::class.java))
            R.id.action_about -> showAbout()
            R.id.action_tutor -> startActivity(Intent(this, SelfTutorActivity::class.java))
            R.id.action_build_apk -> requestBuild("apk")
            R.id.action_build_exe -> requestBuild("exe")
            R.id.action_build_setup -> requestBuild("setup")
            R.id.action_build_deb -> requestBuild("deb")
            R.id.action_decompile -> askDecompile()
            R.id.action_build_native -> MaterialAlertDialogBuilder(this).setTitle("Нативная сборка «Понятного»")
                .setItems(arrayOf("Windows (.exe, x86-64)", "Linux (x86-64)")) { _, w -> requestBuild(if (w == 0) "native-windows" else "native-linux") }
                .setNegativeButton("Отмена", null).show()
            R.id.action_build_folder -> pickBuildFolder()
            R.id.action_build_gradle -> gradleFlow.start()
            R.id.action_resources -> resourcesUi.open()
            R.id.action_ai -> openAiChat()
            R.id.action_ponyatny_help -> showPonyatnyHelp()
            else -> return false
        }
        return true
    }

    private fun isNight(): Boolean = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

    private fun toggleTheme() {
        saveSession()
        prefs.sp.edit().putString("theme", if (isNight()) "light" else "dark").apply()
        prefs.applyTheme()
    }

    private fun updateMenuChecks() {
        toolbar.menu.findItem(R.id.action_wrap)?.isChecked = prefs.wrap
        toolbar.menu.findItem(R.id.action_theme)?.isChecked = isNight()
    }

    private fun applyPrefs() {
        editor.setTextSize(TypedValue.COMPLEX_UNIT_SP, prefs.fontSize)
        editor.showLineNumbers = prefs.lineNumbers
        editor.setWrap(prefs.wrap)
        editor.indentUnit = prefs.indentUnit
        editor.autoPair = prefs.autoPair
        editor.autoIndent = prefs.autoIndent
        extraKeys.setKeys(prefs.extraKeys)
        extraKeys.haptics = prefs.haptics
        completionScroll.visibility = if (prefs.autocomplete) View.VISIBLE else View.GONE
        Insets.preferHighRefresh(this, prefs.highRefresh)
        updateMenuChecks()
    }

    override fun onResume() {
        val pending = AiBridge.pendingCode
        if (pending != null && current in docs.indices) {
            AiBridge.pendingCode = null
            docs[current].text = pending
            docs[current].dirty = true
            editor.setText(pending)
            toast("Код из чата ИИ вставлен в файл")
        }
        val changed = AiBridge.pendingFiles
        if (changed != null) {
            AiBridge.pendingFiles = null
            var activeChanged = false
            for (index in docs.indices) {
                val ref = docs[index].ref
                val key = when (ref) {
                    is DocRef.Local -> try { File(ref.path).canonicalPath } catch (_: Exception) { null }
                    is DocRef.Saf -> "saf:${ref.uri}"
                }
                if (key != null && changed.containsKey(key)) {
                    val value = changed[key]
                    docs[index].text = value.orEmpty()
                    docs[index].dirty = false
                    if (index == current) activeChanged = true
                }
            }
            if (activeChanged && current in docs.indices) editor.setText(docs[current].text)
            toast("Проект обновлён ИИ: ${changed.size} файлов")
        }

        super.onResume()
        applyPrefs()
    }

    override fun onPause() {
        super.onPause()
        if (prefs.autosave) saveAllDirty()
        saveSession()
        if (voice.isActive) stopVoice()
    }

    override fun onDestroy() {
        try { legacyKeyDialog?.dismiss() } catch (_: Throwable) {}
        legacyKeyDialog = null
        super.onDestroy()
        voice.release()
        js.release()
        preview?.destroy()
        preview = null
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(i: Intent?) {
        val uri = i?.data ?: return
        if (i.action != Intent.ACTION_VIEW && i.action != Intent.ACTION_EDIT) return
        try {
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        } catch (e: Exception) {
        }
        var name = "файл.txt"
        try {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) name = c.getString(0) ?: name
            }
        } catch (e: Exception) {
        }
        openRef(DocRef.Saf(uri.toString(), name))
    }

    private fun setupBack() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    drawer.isDrawerOpen(GravityCompat.START) -> drawer.closeDrawer(GravityCompat.START)
                    voice.isActive || voicePanel.visibility == View.VISIBLE -> stopVoice()
                    findBar.visibility == View.VISIBLE -> hideFind()
                    panelFullscreen -> setPanelFullscreen(false)
                    panel.visibility == View.VISIBLE -> hidePanel()
                    else -> {
                        isEnabled = false
                        onBackPressedDispatcher.onBackPressed()
                        isEnabled = true
                    }
                }
            }
        })
    }

    private fun roots(): List<FNode> {
        val list = ArrayList<FNode>()
        list.add(LocalNode(projectsDir, "Проекты (память приложения)"))
        for (s in prefs.safRoots) {
            val uri = Uri.parse(s)
            val df = DocumentFile.fromTreeUri(this, uri) ?: continue
            list.add(SafNode(this, df, "📂 " + SafNode.displayName(this, uri), uri))
        }
        return list
    }

    private fun setupDrawer() {
        val rv = findViewById<RecyclerView>(R.id.tree)
        rv.layoutManager = LinearLayoutManager(this)
        treeAdapter = FileTreeAdapter({ node ->
            node.ref()?.let { openRef(it) }
            drawer.closeDrawer(GravityCompat.START)
        }) { node, anchor, isRoot -> showNodeMenu(node, anchor, isRoot) }
        rv.adapter = treeAdapter
        treeAdapter.restoreExpanded(prefs.expanded)
        treeAdapter.setRoots(roots(), expandFirst = prefs.expanded.isEmpty())
        findViewById<Button>(R.id.btnNewProject).setOnClickListener { askTemplate() }
        findViewById<Button>(R.id.btnOpenFolder).setOnClickListener {
            try { openTree.launch(null) } catch (e: Exception) { toast("Не удалось открыть выбор папки") }
        }
        drawer.addDrawerListener(object : DrawerLayout.SimpleDrawerListener() {
            override fun onDrawerOpened(drawerView: View) {
                hideKeyboard()
                treeAdapter.refresh()
            }
        })
    }

    private fun addSafRoot(uri: Uri) {
        try {
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        } catch (e: Exception) {
            toast("Нет постоянного доступа к папке: ${e.message}")
        }
        val list = prefs.safRoots.toMutableList()
        if (uri.toString() !in list) list.add(uri.toString())
        prefs.safRoots = list
        treeAdapter.setRoots(roots(), expandFirst = false)
        drawer.openDrawer(GravityCompat.START)
    }

    private fun showNodeMenu(node: FNode, anchor: View, isRoot: Boolean) {
        val pm = PopupMenu(this, anchor)
        if (node.isDir) {
            pm.menu.add(0, 1, 0, "Новый файл")
            pm.menu.add(0, 2, 0, "Новая папка")
        }
        if (!isRoot) {
            pm.menu.add(0, 3, 0, "Переименовать")
            pm.menu.add(0, 4, 0, "Удалить")
        }
        if (isRoot && node is SafNode) pm.menu.add(0, 5, 0, "Убрать из списка")
        if (node.isDir && node.localDir != null) pm.menu.add(0, 6, 0, "Git: клонировать сюда")
        pm.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                1 -> askNewFile(node)
                2 -> askName("Новая папка", "") { n -> runIo({ node.createDir(n) }) { treeAdapter.refresh() } }
                3 -> askName("Переименовать", node.name) { n ->
                    runIo({ node.rename(n) }) { ok -> if (ok != true) toast("Не удалось переименовать"); treeAdapter.refresh() }
                }
                4 -> MaterialAlertDialogBuilder(this).setTitle("Удалить «${node.name}»?")
                    .setMessage(if (node.isDir) "Папка будет удалена вместе со всем содержимым." else "Файл будет удалён без возможности восстановления.")
                    .setPositiveButton("Удалить") { _, _ ->
                        val key = node.key
                        runIo({ node.delete() }) { ok ->
                            if (ok != true) toast("Не удалось удалить")
                            docs.indices.reversed().filter { docs[it].ref.key == key || docs[it].ref.key.startsWith("$key/") }.forEach { closeDoc(it, force = true) }
                            treeAdapter.refresh()
                        }
                    }.setNegativeButton("Отмена", null).show()
                5 -> {
                    val sn = node as SafNode
                    prefs.safRoots = prefs.safRoots.filter { it != sn.treeUri.toString() }
                    try { sn.treeUri?.let { contentResolver.releasePersistableUriPermission(it, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) } } catch (e: Exception) {}
                    treeAdapter.setRoots(roots(), expandFirst = false)
                }
                6 -> askClone(node.localDir!!)
            }
            true
        }
        pm.show()
    }

    private fun <T> runIo(work: () -> T, done: (T?) -> Unit) {
        io.execute {
            val r = try { work() } catch (e: Exception) { main.post { toast(e.message ?: e.toString()) }; null }
            main.post { done(r) }
        }
    }

    private fun askName(title: String, initial: String, hint: String = "", onOk: (String) -> Unit) {
        val input = EditText(this).apply {
            setText(initial)
            setSelection(initial.substringBeforeLast('.', initial).length)
            this.hint = hint
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            setSingleLine(true)
        }
        val box = FrameLayout(this).apply {
            setPadding(dp(20), dp(8), dp(20), 0)
            addView(input)
        }
        val dlg = MaterialAlertDialogBuilder(this).setTitle(title).setView(box)
            .setPositiveButton("ОК") { _, _ ->
                val n = input.text.toString().trim()
                if (n.isEmpty() || n == "." || n == "..") toast("Недопустимое имя") else onOk(n)
            }
            .setNegativeButton("Отмена", null).create()
        dlg.setOnShowListener {
            input.requestFocus()
            input.postDelayed({ (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).showSoftInput(input, 0) }, 150)
        }
        dlg.show()
    }

    private fun currentDir(): FNode {
        val d = docs.getOrNull(current)
        val r = d?.ref
        if (r is DocRef.Local) File(r.path).parentFile?.let { return LocalNode(it) }
        return LocalNode(File(projectsDir, "Песочница").also { it.mkdirs() })
    }

    private fun askNewFile(parent: FNode?) {
        val dir = parent ?: currentDir()
        askName("Новый файл в «${dir.name}»", "", "например main.py") { n ->
            if (n.contains('/') && dir !is LocalNode) { toast("Недопустимое имя"); return@askName }
            runIo({ dir.createFile(n) }) { node ->
                treeAdapter.refresh()
                node?.ref()?.let { openRef(it) } ?: toast("Не удалось создать файл")
            }
        }
    }

    private fun askTemplate() {
        val names = Templates.all.map { it.title }.toTypedArray()
        MaterialAlertDialogBuilder(this).setTitle(R.string.from_template).setItems(names) { _, which ->
            val t = Templates.all[which]
            var base = t.id
            var n = 1
            while (File(projectsDir, base).exists()) { n++; base = "${t.id}$n" }
            askName("Имя проекта", base) { name ->
                val dir = File(projectsDir, name)
                if (dir.exists()) { toast("Такая папка уже есть"); return@askName }
                runIo({
                    dir.mkdirs()
                    for ((f, content) in t.files) File(dir, f).also { it.parentFile?.mkdirs() }.writeText(content)
                    true
                }) {
                    treeAdapter.restoreExpanded(listOf("file:" + dir.absolutePath))
                    treeAdapter.refresh()
                    openRef(DocRef.Local(File(dir, t.main).absolutePath))
                    drawer.closeDrawer(GravityCompat.START)
                }
            }
        }.show()
    }

    private fun restoreSession() {
        val refs = prefs.openDocs.mapNotNull { DocRef.decode(it) }
        for ((i, r) in refs.withIndex()) {
            try {
                val draft = File(sessionDir, "$i.txt")
                val text = if (draft.exists()) draft.readText() else FileIO.read(this, r)
                val d = Doc(r, text)
                if (draft.exists()) d.dirty = true
                docs.add(d)
            } catch (e: Exception) {
            }
        }
        sessionDir.listFiles()?.forEach { it.delete() }
        if (docs.isEmpty()) {
            val sandbox = File(projectsDir, "Песочница").also { it.mkdirs() }
            val f = File(sandbox, "main.py")
            if (!f.exists()) f.writeText(WELCOME)
            docs.add(Doc(DocRef.Local(f.absolutePath), f.readText()))
        }
        rebuildTabs()
        switchTo(prefs.activeDoc.coerceIn(0, docs.size - 1), saveOld = false)
    }

    private fun saveSession() {
        if (current in docs.indices) captureEditor(docs[current])
        prefs.openDocs = docs.map { it.ref.encode() }
        prefs.activeDoc = current.coerceAtLeast(0)
        prefs.expanded = treeAdapter.expandedKeys()
        sessionDir.listFiles()?.forEach { it.delete() }
        docs.forEachIndexed { i, d -> if (d.dirty) try { File(sessionDir, "$i.txt").writeText(d.text) } catch (e: Exception) {} }
    }

    private fun captureEditor(d: Doc) {
        d.text = editor.text?.toString() ?: ""
        d.selStart = editor.selectionStart
        d.selEnd = editor.selectionEnd
        d.scrollY = editor.scrollY
    }

    fun openRef(ref: DocRef) {
        val idx = docs.indexOfFirst { it.ref.key == ref.key }
        if (idx >= 0) { selectTab(idx); return }
        runIo({ FileIO.read(this, ref) }) { text ->
            if (text == null) return@runIo
            docs.add(Doc(ref, text))
            rebuildTabs()
            selectTab(docs.size - 1)
        }
    }

    private fun selectTab(i: Int) {
        if (i != current) switchTo(i)
        tabs.post { tabs.getTabAt(i)?.let { suppressTabEvents = true; it.select(); suppressTabEvents = false } }
    }

    private fun switchTo(i: Int, saveOld: Boolean = true) {
        if (i !in docs.indices) { showEmpty(); return }
        if (saveOld && current in docs.indices && current != i) captureEditor(docs[current])
        current = i
        val d = docs[i]
        empty.visibility = View.GONE
        editor.visibility = View.VISIBLE
        editor.setDocument(d.text, d.undo, d.lang, d.selStart, d.selEnd, d.scrollY)
        suppressTabEvents = true
        tabs.getTabAt(i)?.select()
        suppressTabEvents = false
        treeAdapter.activeKey = d.ref.key
        updateTitle()
        if (findBar.visibility == View.VISIBLE) scheduleFind()
        updateCompletions()
        main.removeCallbacks(previewTask)
        previewDoc = null
        livePon = false
        if (panel.visibility == View.VISIBLE && previewBox.visibility == View.VISIBLE) openPreview()
        if (codePreviewLang != null && panel.visibility == View.VISIBLE && consoleBox.visibility == View.VISIBLE) renderConsole()
    }

    private fun showEmpty() {
        current = -1
        editor.visibility = View.GONE
        empty.visibility = View.VISIBLE
        toolbar.title = getString(R.string.app_name)
        toolbar.subtitle = null
        completions.removeAllViews()
    }

    private fun rebuildTabs() {
        suppressTabEvents = true
        tabs.removeAllTabs()
        for ((i, d) in docs.withIndex()) {
            val tab = tabs.newTab()
            val v = LayoutInflater.from(this).inflate(R.layout.tab_item, tabs, false)
            v.findViewById<TextView>(R.id.tabTitle).text = tabLabel(d)
            v.findViewById<ImageView>(R.id.tabClose).setOnClickListener { closeDoc(docs.indexOf(d)) }
            tab.customView = v
            tabs.addTab(tab, i == current)
        }
        suppressTabEvents = false
    }

    private fun tabLabel(d: Doc) = (if (d.dirty) "● " else "") + d.name

    private fun refreshTabLabel(i: Int) {
        val v = tabs.getTabAt(i)?.customView ?: return
        v.findViewById<TextView>(R.id.tabTitle).text = tabLabel(docs[i])
    }

    private fun closeDoc(i: Int, force: Boolean = false) {
        if (i !in docs.indices) return
        if (i == current) captureEditor(docs[i])
        val d = docs[i]
        if (d.dirty && !force) {
            MaterialAlertDialogBuilder(this).setTitle("Сохранить «${d.name}»?")
                .setPositiveButton("Сохранить") { _, _ -> saveDoc(d, silent = false) { ok -> if (ok) closeDoc(docs.indexOf(d), true) } }
                .setNeutralButton("Не сохранять") { _, _ -> closeDoc(docs.indexOf(d), true) }
                .setNegativeButton("Отмена", null).show()
            return
        }
        docs.removeAt(i)
        if (previewDoc === d) previewDoc = null
        if (previewOwnerKey == d.ref.key) { previewOwnerKey = null; livePon = false }
        val next = when {
            docs.isEmpty() -> -1
            i == current -> minOf(i, docs.size - 1)
            i < current -> current - 1
            else -> current
        }
        current = -1
        rebuildTabs()
        if (next >= 0) switchTo(next, saveOld = false) else showEmpty()
    }

    private fun updateTitle() {
        val d = docs.getOrNull(current) ?: return
        toolbar.title = (if (d.dirty) "● " else "") + d.name
        val (l, c) = editor.currentLineCol()
        toolbar.subtitle = (if (d.lang == Lang.PONYATNY) "Понятный " + ponyatnyVersion() else d.lang.title) + " · $l:$c"
    }

    private fun saveCurrent(silent: Boolean) {
        val d = docs.getOrNull(current) ?: return
        captureEditor(d)
        if (!d.dirty && silent) return
        saveDoc(d, silent) {}
    }

    private fun saveAllDirty() {
        if (current in docs.indices) captureEditor(docs[current])
        for (d in docs) if (d.dirty) saveDoc(d, silent = true) {}
    }

    private fun saveDoc(d: Doc, silent: Boolean, done: (Boolean) -> Unit) {
        val text = d.text
        d.dirty = false
        refreshTabLabel(docs.indexOf(d))
        updateTitle()
        io.execute {
            val err = try { FileIO.write(this, d.ref, text); null } catch (e: Exception) { e.message ?: e.toString() }
            main.post {
                if (err != null) {
                    d.dirty = true
                    refreshTabLabel(docs.indexOf(d))
                    updateTitle()
                    toast("Не удалось сохранить: $err")
                    done(false)
                } else {
                    if (!silent) toast("Сохранено: ${d.name}")
                    done(true)
                }
            }
        }
    }

    override fun onEdited() {
        val d = docs.getOrNull(current) ?: return
        if (!d.dirty) {
            d.dirty = true
            refreshTabLabel(current)
        }
        updateTitle()
        main.removeCallbacks(autosaveTask)
        main.postDelayed(autosaveTask, 1500)
        main.removeCallbacks(completionTask)
        main.postDelayed(completionTask, 70)
        if (findBar.visibility == View.VISIBLE) scheduleFind()
        if (preview != null && panel.visibility == View.VISIBLE && previewBox.visibility == View.VISIBLE) {
            main.removeCallbacks(previewTask)
            main.postDelayed(previewTask, 900)
        }
        if (codePreviewLang != null && panel.visibility == View.VISIBLE && consoleBox.visibility == View.VISIBLE) {
            main.removeCallbacks(codePreviewTask)
            main.postDelayed(codePreviewTask, 350)
        }
    }

    override fun onCursorMoved() {
        if (current < 0) return
        updateTitle()
        main.removeCallbacks(completionTask)
        main.postDelayed(completionTask, 90)
    }

    override fun onFontSizeChanged(sp: Float) {
        prefs.fontSize = sp
    }

    private fun updateCompletions() {
        completions.removeAllViews()
        if (!prefs.autocomplete || current < 0) return
        val t = editor.text ?: return
        val cur = editor.selectionStart
        if (cur < 0 || cur != editor.selectionEnd) return
        val lang = docs[current].lang
        val list = Completer.suggest(t, cur, lang)
        for (w in list) {
            val chip = TextView(this)
            chip.text = w
            chip.typeface = Typeface.MONOSPACE
            chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            chip.gravity = Gravity.CENTER
            chip.setPadding(dp(14), 0, dp(14), 0)
            chip.setBackgroundResource(R.drawable.chip_bg)
            chip.setTextColor(resolveAttr(com.google.android.material.R.attr.colorOnSecondaryContainer))
            chip.setOnClickListener {
                val tt = editor.text ?: return@setOnClickListener
                val c = editor.selectionStart
                val p = Completer.prefixAt(tt, c, lang)
                var end = c
                while (end < tt.length && (tt[end].isLetterOrDigit() || tt[end] == '_')) end++
                editor.undoStack.breakGroup()
                tt.replace(c - p.length, end, w)
                editor.undoStack.breakGroup()
            }
            completions.addView(chip, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(36)).apply { setMargins(dp(3), 0, dp(3), 0) })
        }
        if (list.isNotEmpty()) completionScroll.scrollTo(0, 0)
    }

    private fun resolveAttr(attr: Int): Int {
        val tv = TypedValue()
        theme.resolveAttribute(attr, tv, true)
        return tv.data
    }

    override fun onKey(action: KeyAction) {
        if (current < 0) return
        if (action != KeyAction.Voice && !editor.hasFocus()) editor.requestFocus()
        when (action) {
            is KeyAction.Insert -> editor.insertText(action.text)
            KeyAction.Tab -> editor.insertIndent()
            KeyAction.Outdent -> editor.outdent()
            KeyAction.Left -> editor.moveChars(-1)
            KeyAction.Right -> editor.moveChars(1)
            KeyAction.Up -> editor.moveLines(-1)
            KeyAction.Down -> editor.moveLines(1)
            KeyAction.Home -> editor.moveHome()
            KeyAction.End -> editor.moveEnd()
            KeyAction.Undo -> editor.undo()
            KeyAction.Redo -> editor.redo()
            KeyAction.Comment -> editor.toggleComment()
            KeyAction.Select -> { editor.selectMode = !editor.selectMode; extraKeys.setSelectActive(editor.selectMode) }
            KeyAction.Voice -> toggleVoice()
        }
    }

    override fun onCursorDrag(dx: Int, dy: Int) {
        if (current < 0) return
        if (dx != 0) editor.moveChars(dx)
        if (dy != 0) editor.moveLines(dy)
    }

    private fun setupFindBar() {
        findText.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) { scheduleFind() }
        })
        listOf(optRegex, optCase, optWord).forEach { it.setOnCheckedChangeListener { _, _ -> scheduleFind() } }
        findText.setOnEditorActionListener { _, a, _ -> if (a == EditorInfo.IME_ACTION_SEARCH) { findNext(false); true } else false }
        findViewById<ImageButton>(R.id.findNext).setOnClickListener { findNext(false) }
        findViewById<ImageButton>(R.id.findPrev).setOnClickListener { findNext(true) }
        findViewById<ImageButton>(R.id.findClose).setOnClickListener { hideFind() }
        findViewById<Button>(R.id.replaceOne).setOnClickListener { replaceOne() }
        findViewById<Button>(R.id.replaceAll).setOnClickListener { replaceAll() }
    }

    private fun query() = TextSearch.Query(findText.text.toString(), optRegex.isChecked, optCase.isChecked, optWord.isChecked)

    private fun showFind(initial: String?) {
        findBar.visibility = View.VISIBLE
        val a = minOf(editor.selectionStart, editor.selectionEnd)
        val b = maxOf(editor.selectionStart, editor.selectionEnd)
        val sel = if (a in 0 until b) editor.text?.subSequence(a, b)?.toString() else null
        val q = initial ?: sel?.takeIf { !it.contains('\n') && it.length < 200 }
        if (q != null) findText.setText(q)
        findText.requestFocus()
        findText.selectAll()
        scheduleFind()
    }

    private fun hideFind() {
        findBar.visibility = View.GONE
        editor.setSearchHighlights(emptyList())
        editor.requestFocus()
    }

    private fun scheduleFind() {
        main.removeCallbacks(findTask)
        main.postDelayed(findTask, 150)
    }

    private fun updateFindMatches() {
        if (findBar.visibility != View.VISIBLE || current < 0) return
        val q = query()
        val err = if (q.regex) TextSearch.validate(q) else null
        if (err != null) {
            findCount.text = "ошибка"
            editor.setSearchHighlights(emptyList())
            return
        }
        val t = editor.text ?: return
        val all = TextSearch.findAll(t, q)
        editor.setSearchHighlights(all)
        val a = minOf(editor.selectionStart, editor.selectionEnd)
        val b = maxOf(editor.selectionStart, editor.selectionEnd)
        val idx = all.indexOfFirst { it.first == a && it.last + 1 == b }
        findCount.text = if (q.text.isEmpty()) "" else if (all.isEmpty()) "0" else "${if (idx >= 0) (idx + 1).toString() else "–"}/${all.size}"
    }

    private fun findNext(back: Boolean) {
        val t = editor.text ?: return
        val q = query()
        if (q.text.isEmpty()) return
        val from = if (back) minOf(editor.selectionStart, editor.selectionEnd) else maxOf(editor.selectionStart, editor.selectionEnd)
        val r = TextSearch.findNext(t, q, from, back)
        if (r == null) { findCount.text = "0"; return }
        editor.setSelection(r.first, r.last + 1)
        editor.bringPointIntoView(r.first)
        updateFindMatches()
    }

    private fun replaceOne() {
        val t = editor.text ?: return
        val q = query()
        if (q.text.isEmpty()) return
        val a = minOf(editor.selectionStart, editor.selectionEnd)
        val b = maxOf(editor.selectionStart, editor.selectionEnd)
        val repl = if (b > a) TextSearch.replacementFor(t, q, a until b, replaceText.text.toString()) else null
        if (repl != null) {
            editor.undoStack.breakGroup()
            t.replace(a, b, repl)
            editor.undoStack.breakGroup()
            editor.setSelection(a + repl.length)
        }
        findNext(false)
    }

    private fun replaceAll() {
        val t = editor.text ?: return
        val q = query()
        if (q.text.isEmpty()) return
        val (res, n) = try { TextSearch.replaceAll(t, q, replaceText.text.toString()) } catch (e: Exception) { toast("Ошибка: ${e.message}"); return }
        if (n == 0) { toast("Ничего не найдено"); return }
        val cur = editor.selectionStart
        editor.undoStack.breakGroup()
        t.replace(0, t.length, res)
        editor.undoStack.breakGroup()
        editor.setSelection(cur.coerceIn(0, res.length))
        toast("Заменено: $n")
        updateFindMatches()
    }

    private fun askGoToLine() {
        if (current < 0) return
        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            hint = "1 – ${editor.lineCount2}"
            setSingleLine(true)
        }
        val box = FrameLayout(this).apply { setPadding(dp(20), dp(8), dp(20), 0); addView(input) }
        val dlg = MaterialAlertDialogBuilder(this).setTitle(R.string.goto_line).setView(box)
            .setPositiveButton("Перейти") { _, _ -> input.text.toString().toIntOrNull()?.let { editor.goToLine(it) } }
            .setNegativeButton("Отмена", null).create()
        dlg.setOnShowListener {
            input.requestFocus()
            input.postDelayed({ (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).showSoftInput(input, 0) }, 150)
        }
        dlg.show()
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupPanel() {
        val collapseButton = findViewById<TextView>(R.id.panelCollapse)
        collapseButton.setOnClickListener { togglePanelCollapsed() }
        panelExpandedHeight = prefs.panelHeight.takeIf { it > dp(58) } ?: dp(280)
        consoleLang = prefs.consoleLang.takeIf { ConsoleLang.isKnown(it) } ?: "ru"
        findViewById<Button>(R.id.panelLang).setOnClickListener { pickCodePreviewLang() }
        findViewById<ImageButton>(R.id.panelFullscreen).setOnClickListener { togglePanelFullscreen() }
        findViewById<ImageButton>(R.id.panelClose).setOnClickListener { hidePanel() }
        findViewById<ImageButton>(R.id.panelClear).setOnClickListener { resetConsole() }
        findViewById<ImageButton>(R.id.panelClear).setOnLongClickListener {
            // Долгое нажатие на вкладке «Просмотр» — прежнее поведение: обновить предпросмотр.
            if (previewBox.visibility == View.VISIBLE) { refreshPreview(); true } else false
        }
        findViewById<ImageButton>(R.id.panelStop).setOnClickListener { stopRun() }
        findViewById<ImageButton>(R.id.panelCopy).setOnClickListener { copyConsole() }
        applyConsoleLangChrome()
        consoleText.setTextIsSelectable(true)
        consoleText.setLongClickable(true)
        findViewById<Button>(R.id.consoleSend).setOnClickListener { sendInput() }
        consoleInput.setOnEditorActionListener { _, a, _ -> if (a == EditorInfo.IME_ACTION_SEND || a == EditorInfo.IME_ACTION_DONE) { sendInput(); true } else false }
        panelTabs.addOnButtonCheckedListener { _, id, checked ->
            if (!checked || suppressPanelTabEvents) return@addOnButtonCheckedListener
            if (panelCollapsed) expandPanel()
            if (id == R.id.tabPreview) {
                consoleBox.visibility = View.GONE
                previewBox.visibility = View.VISIBLE
                val cur = docs.getOrNull(current)
                if (preview == null || cur == null || previewOwnerKey != cur.ref.key) openPreview()
            } else {
                consoleBox.visibility = View.VISIBLE
                previewBox.visibility = View.GONE
            }
        }
        val handle = findViewById<View>(R.id.panelHandle)
        var startY = 0f
        var startH = 0
        handle.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    if (panelFullscreen) setPanelFullscreen(false)
                    val wasCollapsed = panelCollapsed
                    if (wasCollapsed) expandPanel()
                    startY = e.rawY
                    startH = if (wasCollapsed) panelExpandedHeight else panel.height
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val host = findViewById<View>(R.id.main).height
                    val h = (startH + (startY - e.rawY)).toInt().coerceIn(dp(110), host)
                    panel.layoutParams = panel.layoutParams.apply { height = h }
                    panelExpandedHeight = h
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (!panelCollapsed) {
                        panelExpandedHeight = panel.height
                        prefs.panelHeight = panelExpandedHeight
                    }
                    true
                }
                else -> true
            }
        }
        if (prefs.panelHeight > 0) {
            panelExpandedHeight = prefs.panelHeight
            panel.layoutParams = panel.layoutParams.apply { height = panelExpandedHeight }
        }
    }

    private fun togglePanelCollapsed() {
        if (panelFullscreen) {
            setPanelFullscreen(false)
            return
        }
        if (panelCollapsed) {
            expandPanel()
        } else {
            if (panel.height > dp(58)) panelExpandedHeight = panel.height
            panelCollapsed = true
            panelContent.visibility = View.GONE
            panel.layoutParams = panel.layoutParams.apply { height = dp(58) }
            findViewById<TextView>(R.id.panelCollapse).apply {
                text = "▴"
                contentDescription = "Развернуть консоль"
            }
        }
    }

    private fun expandPanel() {
        if (!panelCollapsed) return
        panelCollapsed = false
        panelContent.visibility = View.VISIBLE
        panel.layoutParams = (panel.layoutParams as LinearLayout.LayoutParams).apply {
            height = panelExpandedHeight.coerceAtLeast(dp(120))
            weight = 0f
        }
        findViewById<TextView>(R.id.panelCollapse).apply {
            text = "▾"
            contentDescription = "Свернуть консоль"
        }
    }

    private fun showPanel(preview: Boolean) {
        panel.visibility = View.VISIBLE
        if (panelCollapsed) expandPanel()
        suppressPanelTabEvents = true
        try {
            panelTabs.check(if (preview) R.id.tabPreview else R.id.tabConsole)
        } finally {
            suppressPanelTabEvents = false
        }
        consoleBox.visibility = if (preview) View.GONE else View.VISIBLE
        previewBox.visibility = if (preview) View.VISIBLE else View.GONE
    }

    private fun hidePanel() {
        if (panelFullscreen) setPanelFullscreen(false)
        panel.visibility = View.GONE
    }

    private fun copyConsole() {
        if (pendingOut.isNotEmpty()) flushConsole()
        val text = if (codePreviewLang != null) consoleText.text.toString() else consoleBuf.toString()
        val cm = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("Консоль", text))
        toast(getString(R.string.copied))
    }

    private fun togglePanelFullscreen() = setPanelFullscreen(!panelFullscreen)

    private fun setPanelFullscreen(on: Boolean) {
        if (on == panelFullscreen) return
        val editorHost = findViewById<View>(R.id.editorHost)
        val extras = listOf(toolbar, tabs, editorHost, extraKeys, completionScroll, findBar)
        if (on) {
            if (panelCollapsed) expandPanel()
            if (panel.visibility != View.VISIBLE) panel.visibility = View.VISIBLE
            if (panel.height > dp(58)) panelExpandedHeight = panel.height
            fullscreenHidden.clear()
            for (v in extras) {
                fullscreenHidden.add(v to v.visibility)
                v.visibility = View.GONE
            }
            panel.layoutParams = (panel.layoutParams as LinearLayout.LayoutParams).apply {
                height = 0
                weight = 1f
            }
            panelFullscreen = true
        } else {
            for ((v, vis) in fullscreenHidden) v.visibility = vis
            fullscreenHidden.clear()
            panel.layoutParams = (panel.layoutParams as LinearLayout.LayoutParams).apply {
                height = panelExpandedHeight.coerceAtLeast(dp(120))
                weight = 0f
            }
            panelFullscreen = false
        }
        findViewById<ImageButton>(R.id.panelFullscreen).apply {
            setImageResource(if (panelFullscreen) R.drawable.ic_fullscreen_exit else R.drawable.ic_fullscreen)
            contentDescription = getString(if (panelFullscreen) R.string.console_fullscreen_exit else R.string.console_fullscreen)
        }
    }

    private fun pickCodePreviewLang() {
        val targets = org.ivanivorontsov.stroka.build.CodePreviewTranslator.TargetLang.entries
        val labels = (listOf("Вывод консоли") + targets.map { it.title }).toTypedArray()
        val checked = codePreviewLang?.let { targets.indexOf(it) + 1 } ?: 0
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.console_lang)
            .setSingleChoiceItems(labels, checked) { dlg, which ->
                codePreviewLang = if (which == 0) null else targets[which - 1]
                showPanel(preview = false)
                applyCodePreviewChrome()
                renderConsole()
                dlg.dismiss()
            }
            .setNegativeButton("Отмена", null)
            .show()
    }

    private fun applyCodePreviewChrome() {
        findViewById<Button>(R.id.panelLang).text = codePreviewLang?.shortLabel ?: getString(R.string.console_code_btn)
    }

    private fun pickConsoleLang() {
        val labels = ConsoleLang.langs.map { it.label + " — " + it.name }.toTypedArray()
        val checked = ConsoleLang.langs.indexOfFirst { it.id == consoleLang }.coerceAtLeast(0)
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.console_lang_menu)
            .setSingleChoiceItems(labels, checked) { dlg, which ->
                consoleLang = ConsoleLang.langs[which].id
                prefs.consoleLang = consoleLang
                applyConsoleLangChrome()
                renderConsole()
                preview?.let { applyPreviewLang(it) }
                dlg.dismiss()
            }
            .setNegativeButton("Отмена", null)
            .show()
    }

    private fun applyConsoleLangChrome() {
        applyCodePreviewChrome()
        findViewById<Button>(R.id.tabConsole).text = ConsoleLang.chrome("console", consoleLang)
        findViewById<Button>(R.id.tabPreview).text = ConsoleLang.chrome("preview", consoleLang)
        consoleInput.hint = ConsoleLang.chrome("input", consoleLang)
        findViewById<Button>(R.id.consoleSend).text = ConsoleLang.chrome("send", consoleLang)
    }

    private fun renderConsole() {
        if (pendingOut.isNotEmpty()) { flushConsole(); return }
        val target = codePreviewLang
        if (target != null) {
            val d = docs.getOrNull(current)
            if (d == null) {
                consoleText.text = "Откройте файл в редакторе, чтобы посмотреть предпросмотр на ${target.title}."
                panelStatus.text = "Предпросмотр: ${target.title}"
            } else {
                val liveSource = editor.text?.toString() ?: d.text
                consoleText.text = org.ivanivorontsov.stroka.build.CodePreviewTranslator.preview(liveSource, d.name, target)
                panelStatus.text = "Предпросмотр: ${target.title} · ${d.name}"
            }
            consoleText.setTextIsSelectable(true)
            consoleScroll.post { consoleScroll.scrollTo(0, 0) }
            return
        }
        if (consoleLang == "ru") {
            consoleText.setText(consoleBuf, TextView.BufferType.SPANNABLE)
        } else {
            consoleText.text = ConsoleLang.translate(consoleBuf.toString(), consoleLang)
        }
        consoleText.setTextIsSelectable(true)
        if (!consoleText.hasSelection()) {
            consoleScroll.post { consoleScroll.fullScroll(View.FOCUS_DOWN) }
        }
    }

    private fun applyPreviewLang(w: org.ivanivorontsov.stroka.run.RemotePreview) {
        val lang = consoleLang
        val js = """
            (function(){
              function go(){
                if(!window.StrokaI18n) return;
                window.StrokaI18n.setLang(${jsonQuote(lang)}, document);
                var sel = document.getElementById('loglang');
                if (sel) sel.value = ${jsonQuote(lang)};
              }
              if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', go); else go();
            })();
        """.trimIndent()
        w.setLangJs(js)
    }

    private fun jsonQuote(s: String) = "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\""


    // Батчинг вывода: программа, печатающая тысячи строк, раньше на каждую строку заново
    // перерисовывала весь текст консоли (и переводила его на другой язык) — интерфейс зависал.
    /** Номер запуска: вывод и завершение остановленного/сброшенного запуска больше не попадают в консоль. */
    private var consoleEpoch = 0
    private val pendingOut = ArrayList<Pair<String, Kind>>()
    private var pendingOutChars = 0
    private var flushScheduled = false
    private val flushConsoleTask = Runnable { flushConsole() }

    private fun appendConsole(s: String, kind: Kind) {
        if (s.isEmpty()) return
        pendingOut.add(s to kind)
        pendingOutChars += s.length
        if (pendingOutChars > 64_000) { flushConsole(); return }
        if (!flushScheduled) {
            flushScheduled = true
            main.postDelayed(flushConsoleTask, 40)
        }
    }

    private fun flushConsole() {
        main.removeCallbacks(flushConsoleTask)
        flushScheduled = false
        if (pendingOut.isEmpty()) return
        val batch = ArrayList(pendingOut)
        pendingOut.clear()
        pendingOutChars = 0
        for ((s, kind) in batch) appendConsoleNow(s, kind)
        renderConsole()
    }

    private fun appendConsoleNow(s: String, kind: Kind) {
        val start = consoleBuf.length
        consoleBuf.append(s)
        val color = when (kind) {
            Kind.ERR -> ContextCompat.getColor(this, R.color.console_err)
            Kind.INFO -> ContextCompat.getColor(this, R.color.console_info)
            Kind.INPUT -> ContextCompat.getColor(this, R.color.syn_string)
            Kind.OUT -> 0
        }
        if (color != 0) consoleBuf.setSpan(ForegroundColorSpan(color), start, consoleBuf.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        if (consoleBuf.length > 300_000) consoleBuf.delete(0, consoleBuf.length - 200_000)
    }

    private fun sendInput() {
        val line = consoleInput.text.toString()
        consoleInput.setText("")
        appendConsole(line + "\n", Kind.INPUT)
        if (python.isRunning) python.provideInput(line)
        if (jvm.isRunning) jvm.provideInput(line)
    }

    private fun stopRunSilent() {
        consoleEpoch++
        python.cancelPending()
        if (python.isRunning) python.stop()
        if (js.isRunning) js.stop()
        if (jvm.isRunning) jvm.stop()
    }

    /**
     * Кнопка сброса и очистки консоли: останавливает текущий запуск (в том числе зависший),
     * пересоздаёт зависший предпросмотр, очищает консоль и возвращает её в исходное состояние.
     */
    private fun resetConsole() {
        val wasRunning = python.isRunning || js.isRunning || jvm.isRunning
        consoleEpoch++
        stopRunSilent()
        liveRunSeq.incrementAndGet()
        main.removeCallbacks(previewTask)
        pendingOut.clear()
        pendingOutChars = 0
        main.removeCallbacks(flushConsoleTask)
        flushScheduled = false
        consoleBuf.clear()
        inputRow.visibility = View.GONE
        consoleInput.setText("")
        // Предпросмотр мог зависнуть в бесконечном цикле JS — уничтожаем его, при необходимости он создастся заново.
        preview?.let { w ->
            try { w.stopLoading(); w.destroy() } catch (_: Exception) {}
        }
        preview = null
        livePon = false
        if (codePreviewLang != null) { codePreviewLang = null; applyCodePreviewChrome() }
        renderConsole()
        panelStatus.text = if (wasRunning) "Сброшено: запуск остановлен, консоль очищена" else "Консоль очищена"
    }

    private fun runCurrent() {
        val d = docs.getOrNull(current) ?: return
        if (codePreviewLang != null) { codePreviewLang = null; applyCodePreviewChrome() }
        captureEditor(d)
        if (prefs.autosave) saveAllDirty()
        stopRunSilent()
        val code = d.text
        val cwd = (d.ref as? DocRef.Local)?.let { File(it.path).parent } ?: File(projectsDir, "Песочница").absolutePath
        when (d.lang) {
            Lang.PYTHON -> runPython(code, d.name, cwd)
            Lang.JAVASCRIPT -> runJs(code, d.name)
            Lang.TYPESCRIPT -> runTypeScript(code, d.name)
            Lang.PONYATNY -> runPonyatny(code, d.name)
            Lang.HTML, Lang.CSS, Lang.MARKDOWN -> openPreview()
            Lang.KOTLIN, Lang.JAVA -> runJvm(d)
            Lang.JSON -> showJsonPreview(d)
            else -> explainNotRunnable(d)
        }
    }

    /** Почему файл нельзя запустить и что можно сделать вместо этого. */
    private fun explainNotRunnable(d: Doc) {
        val why = when (d.lang) {
            Lang.C, Lang.CPP -> "C и C++ на телефоне пока не компилируются: в Строке нет компилятора C. Соберите на компьютере (gcc main.c -o main) или в GitHub Actions (меню → GitHub Actions)."
            Lang.TYPESCRIPT -> "TypeScript запускается напрямую встроенным исполнителем."
            Lang.GDSCRIPT -> "GDScript выполняется только внутри Godot. Откройте проект в Godot 4 на компьютере или в Godot для Android."
            Lang.ASM6502 -> "Ассемблер 6502 собирается dasm на компьютере (dasm game.asm -f3 -ogame.bin) и запускается в эмуляторе Stella."
            else -> if (d.name.endsWith(".kts", true)) "Kotlin Script (.kts) — это сценарий Gradle, а не программа. Для программы создайте .kt с fun main()." else "Файлы «${d.lang.title}» не запускаются: это данные или текст."
        }
        appendConsole("ℹ $why\n", Kind.INFO)
        showUniversalSourcePreview(d)
        panelStatus.text = "Не запускается: ${d.name}"
    }

    private fun showJsonPreview(d: Doc) {
        val t = d.text.trim()
        val pretty = try {
            if (t.startsWith("[")) org.json.JSONArray(t).toString(2) else org.json.JSONObject(t).toString(2)
        } catch (e: Exception) {
            appendConsole("JSON с ошибкой: ${e.message}\n", Kind.ERR)
            null
        }
        if (pretty != null) appendConsole("JSON корректен\n", Kind.INFO)
        showUniversalSourcePreview(if (pretty != null) Doc(d.ref, pretty) else d)
    }

    private fun renderLiveOutputPreview(doc: Doc, subtitle: String, body: String, running: Boolean = false) {
        previewOwnerKey = doc.ref.key
        showPanel(true)
        val escTitle = "${doc.lang.title} · ${doc.name}".replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        val escSub = subtitle.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        val escBody = body.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        val html = """
            <!doctype html>
            <html><head><meta charset="utf-8">
            <meta name="viewport" content="width=device-width, initial-scale=1">
            <style>
              body{margin:0;padding:16px;background:#0f172a;color:#e2e8f0;font:14px sans-serif}
              .tag{color:#93c5fd;font-weight:600;margin-bottom:6px}
              .sub{color:#94a3b8;font-size:12px;margin-bottom:12px}
              pre{white-space:pre-wrap;overflow-wrap:anywhere;background:#020617;padding:14px;border-radius:12px;line-height:1.5;font-family:monospace;min-height:80px}
              .badge{display:inline-block;padding:2px 8px;border-radius:999px;font-size:11px;margin-left:8px;background:${if (running) "#1d4ed8" else "#15803d"};color:#fff}
            </style></head><body>
            <div class="tag">$escTitle<span class="badge">${if (running) "Выполняется…" else "Готово"}</span></div>
            <div class="sub">$escSub</div>
            <pre>${escBody.ifEmpty { if (running) "Запуск…" else "(программа не вывела текст)" }}</pre>
            </body></html>
        """.trimIndent()
        ensurePreview().loadDataWithBaseURL("https://stroka.local/", html, "text/html", "utf-8", null)
    }

    private fun runJvm(d: Doc, showInPreview: Boolean = false) {
        if (python.isRunning || js.isRunning || jvm.isRunning) { stopRunSilent() }
        when (org.ivanivorontsov.stroka.build.JvmProgram.kind(d.name, d.text)) {
            org.ivanivorontsov.stroka.build.JvmProgram.Kind.ANDROID_ACTIVITY -> {
                if (org.ivanivorontsov.stroka.build.JvmProgram.usesResourceR(d.text)) {
                    MaterialAlertDialogBuilder(this).setTitle("Экран Android с XML-ресурсами")
                        .setMessage("Файл использует ресурсы R.* (R.layout / R.id). Живой предпросмотр без сборки поддерживает программный интерфейс Android (LinearLayout, TextView, Button, EditText и др.). Для XML-разметки соберите APK.")
                        .setPositiveButton("Собрать APK") { _, _ -> requestBuild("apk") }
                        .setNegativeButton("Отмена", null).show()
                    if (showInPreview) showUniversalSourcePreview(d)
                    return
                }
                appendConsole("▶ ${d.lang.title.lowercase()} ${d.name} (живой предпросмотр Android UI)\n", Kind.INFO)
                renderLiveOutputPreview(
                    d,
                    "Живой предпросмотр Android-экрана (kotlinc/ECJ → D8 → DexClassLoader) без сборки APK.",
                    "Открыт экран живого предпросмотра для ${d.name}.\nНажмите «▶» или обновите предпросмотр, чтобы запустить снова.",
                    running = false
                )
                panelStatus.text = "Живой предпросмотр: ${d.name}"
                LiveJvmActivity.sink = { text, err -> appendConsole(text, if (err) Kind.ERR else Kind.OUT) }
                LiveJvmActivity.pendingCode = d.text
                startActivity(Intent(this, LiveJvmActivity::class.java).putExtra(LiveJvmActivity.EXTRA_NAME, d.name))
                return
            }
            org.ivanivorontsov.stroka.build.JvmProgram.Kind.NONE -> {
                appendConsole(if (d.lang == Lang.KOTLIN) "ℹ Чтобы запустить файл Kotlin, добавьте fun main() { … } или класс Activity (программный UI запускается в живом предпросмотре без сборки APK).\n"
                    else "ℹ Чтобы запустить файл Java, добавьте public static void main(String[] args) или класс Activity.\n", Kind.INFO)
                if (showInPreview) showUniversalSourcePreview(d) else showPanel(false)
                return
            }
            else -> {}
        }
        val liveBuf = StringBuilder()
        if (showInPreview) {
            renderLiveOutputPreview(d, "Живой запуск ${d.lang.title} без сборки APK (kotlinc/ECJ → D8 → DexClassLoader).", "Компиляция…", running = true)
        } else {
            showPanel(false)
        }
        hideKeyboard()
        appendConsole("▶ ${d.lang.title.lowercase()} ${d.name}\n", Kind.INFO)
        panelStatus.text = "Компиляция…"
        inputRow.visibility = View.VISIBLE
        val epoch = ++consoleEpoch
        jvm.run(d.text, d.name, { BuildCoordinator.prepare(this) }, object : org.ivanivorontsov.stroka.run.JvmRunner.Sink {
            override fun onOutput(text: String, error: Boolean) {
                if (epoch != consoleEpoch) return
                if (text.startsWith("▶ запуск")) panelStatus.text = "Выполняется…"
                appendConsole(text, if (error) Kind.ERR else Kind.OUT)
                if (showInPreview) {
                    liveBuf.append(text)
                    renderLiveOutputPreview(d, "Живой запуск ${d.lang.title} без сборки APK.", liveBuf.toString(), running = true)
                }
            }
            override fun onFinished(code: Int, millis: Long) {
                if (epoch != consoleEpoch) return
                inputRow.visibility = View.GONE
                panelStatus.text = "Завершено: код $code, $millis мс"
                appendConsole("■ код выхода $code ($millis мс)\n", if (code == 0) Kind.INFO else Kind.ERR)
                if (showInPreview) {
                    renderLiveOutputPreview(d, "Завершено: код $code, $millis мс", liveBuf.toString(), running = false)
                }
            }
        })
    }

    private fun runTypeScript(code: String, name: String) {
        val jsCode = org.ivanivorontsov.stroka.build.TsStripper.strip(code)
        runJs(jsCode, name)
    }

    private fun runJsLivePreview(doc: Doc, jsCode: String, title: String) {
        previewOwnerKey = doc.ref.key
        previewDoc = null
        livePon = false
        showPanel(true)
        val escTitle = title.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        val payload = org.json.JSONObject.quote(jsCode)
        val html = """
            <!doctype html>
            <html><head><meta charset="utf-8">
            <meta name="viewport" content="width=device-width, initial-scale=1">
            <style>
              body{margin:0;padding:12px;background:#0f172a;color:#e2e8f0;font:14px sans-serif}
              .tag{color:#93c5fd;font-weight:600;margin-bottom:8px}
              #app{margin-bottom:10px}
              #canvas{max-width:100%;display:block;border-radius:8px}
              #out{white-space:pre-wrap;overflow-wrap:anywhere;background:#020617;padding:12px;border-radius:10px;font:13px monospace;line-height:1.45}
              .err{color:#f87171}
            </style></head><body>
            <div class="tag">$escTitle · живой запуск</div>
            <div id="app"></div>
            <canvas id="canvas" width="0" height="0"></canvas>
            <div id="out"></div>
            <script>
            (function(){
              var out = document.getElementById('out');
              function fmt(v){ if(typeof v==='string') return v; if(v instanceof Error) return v.stack||String(v); try{ var s=JSON.stringify(v,null,2); return s===undefined?String(v):s; }catch(e){ return String(v); } }
              function add(cls, args){ var d=document.createElement('div'); if(cls) d.className=cls; d.textContent=Array.prototype.map.call(args, fmt).join(' '); out.appendChild(d); }
              ['log','info','debug','warn','error'].forEach(function(k){ var o=console[k]; console[k]=function(){ if(o) o.apply(console, arguments); add(k==='error'?'err':'', arguments); }; });
              window.alert = function(m){ add('', [String(m)]); };
              try { (0, eval)($payload); } catch(e){ add('err', [(e && e.name ? e.name + ': ' : '') + (e && e.message ? e.message : String(e))]); }
              if (!out.childNodes.length && !document.getElementById('app').innerHTML.trim() && document.getElementById('canvas').width === 0) {
                add('', ['(программа выполнена без вывода)']);
              }
            })();
            </script></body></html>
        """.trimIndent()
        ensurePreview().loadDataWithBaseURL("https://stroka.local/", html, "text/html", "utf-8", null)
        panelStatus.text = "Живой просмотр: ${doc.name}"
    }

    private fun showCssStandalonePreview(doc: Doc) {
        previewOwnerKey = doc.ref.key
        previewDoc = null
        livePon = false
        showPanel(true)
        val html = """
            <!doctype html>
            <html><head><meta charset="utf-8">
            <meta name="viewport" content="width=device-width, initial-scale=1">
            <style>${doc.text}</style>
            </head><body>
            <h1>Заголовок (h1)</h1>
            <p>Пример абзаца для живого просмотра стилей <strong>${doc.name}</strong>.</p>
            <button type="button">Кнопка</button>
            <div class="card box container">Блок (.card .box .container)</div>
            </body></html>
        """.trimIndent()
        ensurePreview().loadDataWithBaseURL("https://stroka.local/", html, "text/html", "utf-8", null)
        panelStatus.text = "Просмотр CSS: ${doc.name}"
    }

    private fun showUniversalSourcePreview(doc: Doc) {
        previewOwnerKey = doc.ref.key
        previewDoc = null
        livePon = false
        showPanel(true)
        val escaped = doc.text
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
        val html = """
            <!doctype html>
            <html><head><meta charset="utf-8">
            <meta name="viewport" content="width=device-width, initial-scale=1">
            <style>
              body{margin:0;padding:16px;background:#111827;color:#e5e7eb;font:14px sans-serif}
              .tag{color:#93c5fd;font-weight:600;margin-bottom:12px}
              pre{white-space:pre-wrap;overflow-wrap:anywhere;background:#0b1220;padding:14px;border-radius:12px;line-height:1.5}
              .note{color:#9ca3af;font-size:12px;margin:10px 0}
            </style></head><body>
            <div class="tag">${doc.lang.title} · ${doc.name}</div>
            <div class="note">Универсальный предпросмотр исходного кода. Для языков без встроенного исполнителя показан исходник, а не имитация запуска.</div>
            <pre>$escaped</pre>
            </body></html>
        """.trimIndent()
        ensurePreview().loadDataWithBaseURL("https://stroka.local/", html, "text/html", "utf-8", null)
        panelStatus.text = "Предпросмотр исходника: ${doc.name}"
    }

    private fun runPython(code: String, name: String, cwd: String, showInPreview: Boolean = false) {
        if (python.isRunning || js.isRunning) { stopRunSilent() }
        val curDoc = docs.getOrNull(current)
        if (PythonRunner.usesNativeUi(code)) {
            showPanel(false)
            appendConsole("▶ python $name (интерфейс Android)\n", Kind.INFO)
            PythonUiActivity.sink = { text, err -> appendConsole(text, if (err) Kind.ERR else Kind.OUT) }
            PythonUiActivity.pendingCode = code
            startActivity(Intent(this, PythonUiActivity::class.java)
                .putExtra(PythonUiActivity.EXTRA_NAME, name)
                .putExtra(PythonUiActivity.EXTRA_CWD, cwd))
            return
        }
        val liveBuf = StringBuilder()
        var gotHtmlPreview = false
        if (showInPreview && curDoc != null) {
            renderLiveOutputPreview(curDoc, "Живой запуск Python 3.12 (Chaquopy).", "Выполняется…", running = true)
        } else {
            showPanel(false)
        }
        hideKeyboard()
        appendConsole("▶ python $name\n", Kind.INFO)
        panelStatus.text = "Python выполняется…"
        inputRow.visibility = View.VISIBLE
        val epoch = ++consoleEpoch
        python.run(code, name, cwd, object : PythonRunner.Sink {
            override fun onOutput(text: String, error: Boolean) {
                if (epoch != consoleEpoch) return
                appendConsole(text, if (error) Kind.ERR else Kind.OUT)
                if (showInPreview && !gotHtmlPreview && curDoc != null) {
                    liveBuf.append(text)
                    renderLiveOutputPreview(curDoc, "Живой запуск Python 3.12 (Chaquopy).", liveBuf.toString(), running = true)
                }
            }
            override fun onInputRequested(prompt: String) {
                if (epoch != consoleEpoch) return
                panelStatus.text = "Ждёт ввода…"
                consoleInput.requestFocus()
                (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).showSoftInput(consoleInput, 0)
            }
            override fun onPreview(html: String) {
                if (epoch != consoleEpoch) return
                gotHtmlPreview = true
                previewOwnerKey = curDoc?.ref?.key
                showPanel(true)
                val w = ensurePreview()
                w.loadDataWithBaseURL("https://stroka.local/", html, "text/html", "utf-8", null)
                panelStatus.text = "Просмотр: $name"
            }
            override fun onFinished(code: Int, millis: Long) {
                if (epoch != consoleEpoch) return
                inputRow.visibility = View.GONE
                panelStatus.text = "Завершено: код $code, $millis мс"
                appendConsole("■ код выхода $code ($millis мс)\n", if (code == 0) Kind.INFO else Kind.ERR)
                if (showInPreview && !gotHtmlPreview && curDoc != null) {
                    renderLiveOutputPreview(curDoc, "Python 3.12 · код $code, $millis мс", liveBuf.toString(), running = false)
                }
            }
        })
    }

    private fun runJs(code: String, name: String) {
        if (python.isRunning) python.stop()
        showPanel(false)
        appendConsole("▶ js $name\n", Kind.INFO)
        panelStatus.text = "JavaScript выполняется…"
        val epoch = ++consoleEpoch
        js.run(code, name, object : JsRunner.Sink {
            override fun onOutput(text: String, error: Boolean) { if (epoch != consoleEpoch) return; appendConsole(text, if (error) Kind.ERR else Kind.OUT) }
            override fun onPrompt(message: String, default: String, result: (String?) -> Unit) {
                val input = EditText(this@MainActivity).apply { setText(default); setSingleLine(true) }
                val box = FrameLayout(this@MainActivity).apply { setPadding(dp(20), dp(8), dp(20), 0); addView(input) }
                var answered = false
                MaterialAlertDialogBuilder(this@MainActivity).setTitle(message.ifBlank { "Ввод" }).setView(box)
                    .setPositiveButton("ОК") { _, _ -> answered = true; result(input.text.toString()) }
                    .setNegativeButton("Отмена") { _, _ -> answered = true; result(null) }
                    .setOnDismissListener { if (!answered) result(null) }.show()
            }
            override fun onFinished(code: Int, millis: Long) {
                if (epoch != consoleEpoch) return
                panelStatus.text = "Завершено: код $code, $millis мс"
                appendConsole("■ код выхода $code ($millis мс)\n", if (code == 0) Kind.INFO else Kind.ERR)
            }
        })
    }

    private fun stopRun() {
        python.cancelPending()
        if (python.isRunning) python.stop()
        if (js.isRunning) js.stop()
        if (jvm.isRunning) { jvm.stop(); appendConsole("Остановка: программа получит прерывание; бесконечный цикл без ввода может работать до выхода из Строки.\n", Kind.INFO) }
        consoleEpoch++
        // Зависший живой предпросмотр (бесконечный цикл в JS) останавливаем пересозданием WebView.
        if (livePon && previewBox.visibility == View.VISIBLE && preview != null) {
            liveRunSeq.incrementAndGet()
            preview?.let { w -> try { w.stopLoading(); w.destroy() } catch (_: Exception) {} }
            preview = null
            livePon = false
            appendConsole("■ предпросмотр остановлен\n", Kind.INFO)
            panelStatus.text = "Остановлено"
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun ensurePreview(): org.ivanivorontsov.stroka.run.RemotePreview {
        preview?.let { if (!it.isDestroyed) return it }
        val w = org.ivanivorontsov.stroka.run.RemotePreview(this)
        w.listener = object : org.ivanivorontsov.stroka.run.RemotePreview.Listener {
            override fun onPageFinished(url: String?) {
                if (preview === w) applyPreviewLang(w)
            }
            override fun onPrompt(message: String, default: String, reply: (String?) -> Unit) {
                val input = EditText(this@MainActivity).apply { setText(default); setSingleLine(true) }
                val box = FrameLayout(this@MainActivity).apply { setPadding(dp(20), dp(8), dp(20), 0); addView(input) }
                var answered = false
                MaterialAlertDialogBuilder(this@MainActivity).setTitle(message.ifBlank { "Ввод" }).setView(box)
                    .setPositiveButton("ОК") { _, _ -> answered = true; reply(input.text.toString()) }
                    .setNegativeButton("Отмена") { _, _ -> answered = true; reply(null) }
                    .setOnDismissListener { if (!answered) reply(null) }.show()
            }
            override fun onConsole(text: String, error: Boolean, line: Int) {
                appendConsole("[страница] $text" + (if (line > 0) " (стр. $line)" else "") + "\n", if (error) Kind.ERR else Kind.OUT)
            }
            override fun onUiEvent(event: String) {
                python.postUiEvent(event)
            }
            override fun onEngineLost() {
                if (preview === w) {
                    preview = null
                    livePon = false
                    appendConsole("Процесс предпросмотра был остановлен системой.\n", Kind.ERR)
                }
            }
        }
        previewBox.addView(w, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        preview = w
        applyPreviewLang(w)
        return w
    }

    private fun pickPreviewTarget(): Doc? {
        val d = docs.getOrNull(current) ?: return null
        if (d.lang == Lang.HTML || d.lang == Lang.MARKDOWN) return d
        if (d.lang == Lang.CSS) {
            val r = d.ref
            if (r is DocRef.Local) {
                val dir = File(r.path).parentFile
                val idx = File(dir, "index.html")
                if (idx.exists()) {
                    docs.firstOrNull { it.ref.key == DocRef.Local(idx.absolutePath).key }?.let { return it }
                    return Doc(DocRef.Local(idx.absolutePath), idx.readText())
                }
            }
        }
        return null
    }

    private fun openPreview() {
        val currentDoc = docs.getOrNull(current)
        showPanel(preview = true)
        if (currentDoc == null) {
            panelStatus.text = "Откройте файл для предпросмотра"
            return
        }
        captureEditor(currentDoc)
        val cwd = (currentDoc.ref as? DocRef.Local)?.let { File(it.path).parent } ?: File(projectsDir, "Песочница").absolutePath
        when (currentDoc.lang) {
            Lang.PONYATNY -> {
                if (ponIsInteractive(currentDoc.text)) {
                    runPonyatnyLive(currentDoc.text, currentDoc.name)
                } else {
                    runPonyatny(currentDoc.text, currentDoc.name, showInPreview = true)
                }
            }
            Lang.HTML, Lang.MARKDOWN -> {
                previewDoc = currentDoc
                previewOwnerKey = currentDoc.ref.key
                loadPreview(currentDoc)
            }
            Lang.CSS -> {
                val target = pickPreviewTarget()
                if (target != null) {
                    previewDoc = target
                    previewOwnerKey = currentDoc.ref.key
                    if (currentDoc.dirty && currentDoc.ref is DocRef.Local) {
                        saveDoc(currentDoc, silent = true) { loadPreview(target) }
                    } else {
                        loadPreview(target)
                    }
                } else {
                    showCssStandalonePreview(currentDoc)
                }
            }
            Lang.JAVASCRIPT -> runJsLivePreview(currentDoc, currentDoc.text, "JavaScript · ${currentDoc.name}")
            Lang.TYPESCRIPT -> runJsLivePreview(currentDoc, org.ivanivorontsov.stroka.build.TsStripper.strip(currentDoc.text), "TypeScript · ${currentDoc.name}")
            Lang.PYTHON -> runPython(currentDoc.text, currentDoc.name, cwd, showInPreview = true)
            Lang.KOTLIN, Lang.JAVA -> runJvm(currentDoc, showInPreview = true)
            Lang.JSON -> showJsonPreview(currentDoc)
            else -> showUniversalSourcePreview(currentDoc)
        }
    }

    private var livePon = false

    private fun refreshPreview() {
        val cur = docs.getOrNull(current) ?: return
        captureEditor(cur)
        when (cur.lang) {
            Lang.PONYATNY -> if (ponIsInteractive(cur.text)) runPonyatnyLive(cur.text, cur.name) else runPonyatny(cur.text, cur.name, showInPreview = true)
            Lang.HTML, Lang.MARKDOWN -> { previewDoc = cur; previewOwnerKey = cur.ref.key; loadPreview(cur) }
            Lang.CSS -> openPreview()
            Lang.JAVASCRIPT -> runJsLivePreview(cur, cur.text, "JavaScript · ${cur.name}")
            Lang.TYPESCRIPT -> runJsLivePreview(cur, org.ivanivorontsov.stroka.build.TsStripper.strip(cur.text), "TypeScript · ${cur.name}")
            Lang.JSON -> showJsonPreview(cur)
            else -> {
                if (previewOwnerKey != cur.ref.key) openPreview()
            }
        }
    }

    /** Консоль прямо в предпросмотре: console.log/warn/error и ошибки страницы видны под страницей. */
    private fun withLiveConsole(html: String): String {
        if (!prefs.previewConsole) return html
        val js = """<script>(function(){var b,l,full=false;function box(){if(b)return;b=document.createElement('div');b.id='__stroka_console';b.style.cssText='position:fixed;left:0;right:0;bottom:0;max-height:32%;overflow:auto;font:12px monospace;background:rgba(20,20,20,.92);color:#ddd;z-index:2147483647;border-top:1px solid #555';var h=document.createElement('div');h.style.cssText='padding:2px 6px;color:#9ab;display:flex;gap:8px;align-items:center';var t=document.createElement('span');t.textContent='консоль';h.appendChild(t);var fbtn=document.createElement('button');fbtn.textContent='на весь экран';fbtn.style.cssText='margin-left:auto;border:0;background:#243040;color:#fff;border-radius:8px;padding:2px 8px';fbtn.onclick=function(){full=!full;b.style.maxHeight=full?'100%':'32%';b.style.top=full?'0':'auto';fbtn.textContent=full?'свернуть':'на весь экран'};h.appendChild(fbtn);var x=document.createElement('span');x.textContent='✕';x.style.cursor='pointer';x.onclick=function(){b.style.display='none'};h.appendChild(x);b.appendChild(h);l=document.createElement('div');b.appendChild(l);(document.body||document.documentElement).appendChild(b)}
function add(c,a){try{box();b.style.display='block';var d=document.createElement('div');d.style.cssText='padding:1px 6px;white-space:pre-wrap;color:'+c;d.textContent=Array.prototype.map.call(a,function(x){if(typeof x==='string')return x;try{return JSON.stringify(x)}catch(e){return String(x)}}).join(' ');l.appendChild(d);b.scrollTop=b.scrollHeight}catch(e){}}
['log','info','warn','error'].forEach(function(k){var o=console[k];console[k]=function(){o.apply(console,arguments);var a=arguments;var f=function(){add(k==='error'?'#f88':k==='warn'?'#fd6':'#ddd',a)};document.body?f():addEventListener('DOMContentLoaded',f)}});
addEventListener('error',function(e){var f=function(){add('#f88',['Ошибка: '+e.message+(e.lineno?' (стр. '+e.lineno+')':'')])};document.body?f():addEventListener('DOMContentLoaded',f)});})();</script>"""
        val head = Regex("(?i)<head[^>]*>").find(html)
        return if (head != null) html.substring(0, head.range.last + 1) + js + html.substring(head.range.last + 1) else js + html
    }

    private fun loadPreview(target: Doc) {
        val w = ensurePreview()
        w.stopLoading()
        val base = (target.ref as? DocRef.Local)?.let { "file://" + File(it.path).parent + "/" }
        val html = if (target.lang == Lang.MARKDOWN) MarkdownHtml.render(target.text, isNight()) else withLiveConsole(target.text)
        panelStatus.text = "Просмотр: ${target.name}"
        w.loadDataWithBaseURL(base, html, "text/html", "utf-8", null)
    }

    private fun showGitMenu() {
        val d = docs.getOrNull(current)
        val start = (d?.ref as? DocRef.Local)?.let { File(it.path).parentFile }
        val repo = git.findRepoRoot(start)
        val items = ArrayList<Pair<String, () -> Unit>>()
        if (repo != null) {
            items.add("Статус (${repo.name})" to { gitTask("status") { git.status(repo) } })
            items.add("Что изменилось" to { gitTask("diff") { git.diffSummary(repo) } })
            items.add("Получить (pull)" to { gitTask("pull") { git.pull(repo, creds()) } })
            items.add("Коммит всех изменений…" to { askCommit(repo, push = false) })
            items.add("Коммит и отправить (push)…" to { askCommit(repo, push = true) })
            items.add("Отправить (push)" to { gitTask("push") { git.push(repo, creds()) } })
            items.add("Ветки…" to { showBranches(repo) })
            items.add("Создать pull request…" to { askPullRequest(repo) })
        } else if (start != null && start.absolutePath.startsWith(projectsDir.absolutePath + "/")) {
            val projectRoot = generateSequence(start) { it.parentFile }.first { it.parentFile == projectsDir }
            items.add("Создать репозиторий в «${projectRoot.name}»…" to { askInit(projectRoot) })
        }
        items.add("Клонировать репозиторий…" to { askClone(projectsDir) })
        MaterialAlertDialogBuilder(this).setTitle(if (repo != null) "Git: ${repo.name}" else "Git")
            .setItems(items.map { it.first }.toTypedArray()) { _, i -> items[i].second() }
            .setNegativeButton("Закрыть", null).show()
    }

    private fun creds(): GitOps.Creds = GitOps.Creds(prefs.gitUser, SecureStore(this).get("github_token"), prefs.gitName, prefs.gitEmail)

    private fun gitTask(name: String, after: (() -> Unit)? = null, work: () -> Unit) {
        if (prefs.autosave) saveAllDirty()
        showPanel(false)
        appendConsole("▶ git $name\n", Kind.INFO)
        panelStatus.text = "git $name…"
        val token = SecureStore(this).get("github_token")
        gitIo.execute {
            try {
                work()
                main.post { panelStatus.text = "git $name: готово"; after?.invoke() }
            } catch (e: Throwable) {
                var msg = e.message ?: e.toString()
                if (!token.isNullOrEmpty()) msg = msg.replace(token, "***")
                main.post {
                    appendConsole("Ошибка: $msg\n", Kind.ERR)
                    if (msg.contains("not authorized", true) || msg.contains("Authentication", true) || msg.contains("401") || msg.contains("403")) {
                        appendConsole("Проверьте логин и токен в Настройки → Git и GitHub.\n", Kind.INFO)
                    }
                    panelStatus.text = "git $name: ошибка"
                }
            }
        }
    }

    private fun askCommit(repo: File, push: Boolean) {
        askName("Сообщение коммита", "", "что изменено") { msg ->
            gitTask(if (push) "commit + push" else "commit") {
                git.commit(repo, msg, creds())
                if (push) git.push(repo, creds())
            }
        }
    }

    private fun showBranches(repo: File) {
        gitIo.execute {
            val list = try { git.branches(repo) } catch (e: Exception) { main.post { toast(e.message ?: "Ошибка Git") }; return@execute }
            main.post {
                val names = listOf("+ Новая ветка…") + list.mapIndexed { i, b -> if (i == 0) "● $b (текущая)" else b }
                MaterialAlertDialogBuilder(this).setTitle("Ветки")
                    .setItems(names.toTypedArray()) { _, i ->
                        when {
                            i == 0 -> askName("Имя новой ветки", "", "feature/имя") { n -> gitTask("branch") { git.createBranch(repo, n.trim()) } }
                            i > 1 -> gitTask("checkout") { git.checkout(repo, list[i - 1]) }
                        }
                    }.setNegativeButton("Закрыть", null).show()
            }
        }
    }

    private fun askPullRequest(repo: File) {
        val token = SecureStore(this).get("github_token").orEmpty()
        val slug = GitHubApi.repoFromRemote(git.remoteUrl(repo))
        if (slug == null) { toast("origin не указывает на репозиторий GitHub"); return }
        if (token.isBlank()) { toast("Сначала сохраните GitHub-токен в Настройки → Git и GitHub"); return }
        val branch = git.currentBranch(repo)
        askName("Заголовок pull request ($branch → основная ветка)", "", "Что сделано") { title ->
            gitTask("pull request") {
                val api = GitHubApi(token)
                git.push(repo, creds())
                val base = api.defaultBranch(slug)
                if (base == branch) throw IllegalStateException("Вы в основной ветке $base. Создайте отдельную ветку (Git → Ветки) и сделайте в ней коммит.")
                val url = api.createPullRequest(slug, branch, base, title.trim())
                main.post {
                    appendConsole("Pull request создан: $url\n", Kind.INFO)
                    try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } catch (_: Exception) {}
                }
            }
        }
    }

    private fun askInit(dir: File) {
        askName("Адрес на GitHub (можно пусто)", "https://github.com/${prefs.gitUser.ifBlank { "user" }}/${dir.name}.git") { url ->
            gitTask("init") { git.init(dir, url.takeIf { it.startsWith("http") }) }
        }
    }

    private fun askClone(parent: File) {
        askName("Адрес репозитория", "https://github.com/", "https://github.com/user/repo.git") { url ->
            val name = url.trimEnd('/').substringAfterLast('/').removeSuffix(".git").ifBlank { "repo" }
            var target = File(parent, name)
            var n = 1
            while (target.exists()) { n++; target = File(parent, "$name$n") }
            val t = target
            gitTask("clone", after = {
                treeAdapter.restoreExpanded(listOf("file:" + t.absolutePath))
                treeAdapter.refresh()
                drawer.openDrawer(GravityCompat.START)
            }) { git.clone(url, t, creds()) }
        }
    }

    private fun setupVoicePanel() {
        findViewById<ImageButton>(R.id.voiceClose).setOnClickListener { stopVoice() }
        findViewById<ImageButton>(R.id.voiceHelp).setOnClickListener { showVoiceHelp() }
        voiceLangBtn.text = prefs.voiceLang.uppercase()
        voiceLangBtn.setOnClickListener {
            prefs.voiceLang = if (prefs.voiceLang == "ru") "en" else "ru"
            voiceLangBtn.text = prefs.voiceLang.uppercase()
            if (voice.isActive) voice.start(prefs.voiceLang, prefs.voiceEngine)
        }
        refreshVoiceMode()
        voiceModeBtn.setOnClickListener { chooseVoiceMode() }
    }

    private fun refreshVoiceMode() {
        voiceModeBtn.text = when (prefs.voiceMode) { "constructs" -> "ВСЁ"; "off" -> "ТЕКСТ"; else -> "БЛОКИ" }
        voiceModeBtn.contentDescription = when (prefs.voiceMode) {
            "constructs" -> "Голосовые шаблоны: блоки и полные конструкции"
            "off" -> "Голосовые шаблоны выключены, обычная диктовка"
            else -> "Голосовые шаблоны: блоки кода"
        }
    }

    private fun chooseVoiceMode() {
        val values = listOf("blocks", "constructs", "off")
        val labels = arrayOf("Блоки кода", "Блоки и полные конструкции", "Обычная диктовка")
        MaterialAlertDialogBuilder(this)
            .setTitle("Голосовые шаблоны")
            .setSingleChoiceItems(labels, values.indexOf(prefs.voiceMode).coerceAtLeast(0)) { dialog, which ->
                prefs.voiceMode = values[which]
                voiceLiteralMode = null
                refreshVoiceMode()
                dialog.dismiss()
            }
            .setNegativeButton("Закрыть", null)
            .show()
    }

    private fun toggleVoice() {
        if (voice.isActive) { stopVoice(); return }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            micPermission.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        startVoice()
    }

    private fun startVoice() {
        voicePanel.visibility = View.VISIBLE
        voiceStatus.text = "Запуск микрофона…"
        voicePartial.text = ""
        voiceLangBtn.text = prefs.voiceLang.uppercase()
        extraKeys.setMicActive(true)
        voice.start(prefs.voiceLang, prefs.voiceEngine)
    }

    private fun stopVoice() {
        voice.stop(silent = true)
        voicePanel.visibility = View.GONE
        extraKeys.setMicActive(false)
    }

    override fun onListening(engine: String) {
        voiceStatus.text = "Слушаю · $engine"
    }

    override fun onPartial(text: String) {
        voicePartial.text = text
    }

    override fun onFinal(text: String) {
        voicePartial.text = ""
        val d = docs.getOrNull(current)
        val actions = VoiceMapper.map(text, d?.lang ?: Lang.PLAIN, d?.name, prefs.voiceMode, voiceLiteralMode)
        voiceLast.text = "«$text» → " + actions.joinToString(" ") { describe(it) }
        for (a in actions) applyVoice(a)
    }

    override fun onFinalCandidates(candidates: List<String>) {
        val language = docs.getOrNull(current)?.lang ?: Lang.PLAIN
        onFinal(VoiceMapper.bestCandidate(candidates, language))
    }

    override fun onStopped() {
        voicePanel.visibility = View.GONE
        extraKeys.setMicActive(false)
    }

    override fun onError(message: String) {
        toast(message)
    }

    private fun describe(a: VoiceAction): String = when (a) {
        is VoiceAction.Insert -> "«${a.text}»"
        is VoiceAction.InsertBlock -> "[шаблон: ${a.title}]"
        VoiceAction.NewLine -> "⏎"
        VoiceAction.Indent -> "⇥"
        VoiceAction.Outdent -> "⇤"
        VoiceAction.Save -> "[сохранить]"
        VoiceAction.Run -> "[запуск]"
        VoiceAction.Undo -> "[отменить]"
        VoiceAction.Redo -> "[повторить]"
        is VoiceAction.Find -> "[найти ${a.query}]"
        is VoiceAction.GoToLine -> "[строка ${a.line}]"
        is VoiceAction.SetLiteralMode -> if (a.kind == null) "[конец буквального режима]" else "[буквальный режим: ${a.kind}]"
        VoiceAction.OpenVisualBuilder -> "[сайт в редакторе]"
        else -> "[" + a.javaClass.simpleName + "]"
    }

    fun applyVoice(a: VoiceAction) {
        if (current < 0 && a !is VoiceAction.StopListening && a != VoiceAction.OpenVisualBuilder) return
        when (a) {
            is VoiceAction.Insert -> {
                val t = editor.text ?: return
                val c = minOf(editor.selectionStart, editor.selectionEnd).coerceAtLeast(0)
                val prev = if (c > 0) t[c - 1] else ' '
                val first = a.text.firstOrNull() ?: return
                val needSpace = (prev.isLetterOrDigit() || prev == ')' || prev == '"') && (first.isLetterOrDigit() || first == '"')
                editor.insertText(if (needSpace) " " + a.text else a.text)
            }
            is VoiceAction.InsertBlock -> {
                val t = editor.text ?: return
                val c = minOf(editor.selectionStart, editor.selectionEnd).coerceAtLeast(0)
                val prefix = if (c > 0 && t[c - 1] != '\n') "\n" else ""
                val suffix = if (c < t.length && t[c] != '\n') "\n" else ""
                editor.insertText(prefix + a.code.trim('\n') + suffix)
            }
            VoiceAction.NewLine -> editor.insertText("\n")
            VoiceAction.Indent -> editor.insertIndent()
            VoiceAction.Outdent -> editor.outdent()
            VoiceAction.Save -> saveCurrent(silent = false)
            VoiceAction.Run -> runCurrent()
            VoiceAction.Undo -> editor.undo()
            VoiceAction.Redo -> editor.redo()
            VoiceAction.SelectAll -> editor.selectAll()
            VoiceAction.Copy -> editor.onTextContextMenuItem(android.R.id.copy)
            VoiceAction.Paste -> editor.onTextContextMenuItem(android.R.id.paste)
            VoiceAction.Cut -> editor.onTextContextMenuItem(android.R.id.cut)
            VoiceAction.Backspace -> editor.backspace()
            VoiceAction.DeleteWord -> editor.deleteWord()
            VoiceAction.DeleteLine -> editor.deleteLine()
            VoiceAction.LineStart -> editor.moveHome()
            VoiceAction.LineEnd -> editor.moveEnd()
            VoiceAction.Comment -> editor.toggleComment()
            VoiceAction.StopListening, VoiceAction.Close -> stopVoice()
            is VoiceAction.SetLiteralMode -> {
                voiceLiteralMode = a.kind
                voiceStatus.text = if (a.kind == null) "Слушаю · команды" else if (a.kind == "comment") "Диктую комментарий" else "Буквальный ввод"
            }
            VoiceAction.OpenVisualBuilder -> insertWebsiteFromVoice()
            is VoiceAction.Find -> showFind(a.query.ifBlank { null })

            is VoiceAction.GoToLine -> editor.goToLine(a.line)
        }
    }


    private fun insertWebsiteFromVoice() {
        val block = org.ivanivorontsov.stroka.core.VoiceCodeTemplates.generate("сделай сайт", Lang.HTML, "index.html", true)
        val html = block?.code ?: "<!DOCTYPE html>\n<html lang=\"ru\"><head><meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width,initial-scale=1\"><title>Сайт</title></head><body><h1>Новый сайт</h1><p>Страница создана голосом в «Строке».</p></body></html>\n"
        val existing = docs.getOrNull(current)
        if (existing != null && existing.lang == Lang.HTML) {
            if (current in docs.indices) captureEditor(docs[current])
            docs[current].text = html
            docs[current].dirty = true
            editor.setText(html)
            toast("Сайт вставлен в текущий HTML-файл")
            return
        }
        val dir = File(projectsDir, "сайт")
        dir.mkdirs()
        var f = File(dir, "index.html")
        var n = 2
        while (f.exists()) { f = File(dir, "index$n.html"); n++ }
        f.writeText(html)
        openRef(org.ivanivorontsov.stroka.files.DocRef.Local(f.absolutePath))
        treeAdapter.refresh()
        toast("Создан файл «${f.name}»")
    }

    private fun showVoiceHelp() {
        val tv = TextView(this)
        tv.text = VOICE_HELP
        tv.setTextIsSelectable(true)
        tv.setPadding(dp(22), dp(12), dp(22), dp(12))
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        val sv = ScrollView(this)
        sv.addView(tv)
        MaterialAlertDialogBuilder(this).setTitle("Голосовой ввод").setView(sv).setPositiveButton("Понятно", null).show()
    }


    inner class StrokaJs {
        @JavascriptInterface
        fun onUiEvent(event: String) {
            python.postUiEvent(event)
        }
    }

    private fun compileEnvFor(d: Doc): CompileEnv {
        val files = LinkedHashMap<String, String>()
        val local = d.ref as? DocRef.Local
        val root = local?.let { File(it.path).parentFile }
        if (root != null && root.isDirectory) {
            root.walkTopDown().maxDepth(8).forEach { f ->
                if (f.isFile && f.name.endsWith(".pon", ignoreCase = true)) {
                    val rel = f.relativeTo(root).invariantSeparatorsPath
                    files[rel] = f.readText(Charsets.UTF_8)
                }
            }
        }
        for (doc in docs) {
            val r = doc.ref as? DocRef.Local
            if (r != null && root != null) {
                val f = File(r.path)
                if ((f.canonicalPath == root.canonicalPath || f.canonicalPath.startsWith(root.canonicalPath + "/")) && doc.name.endsWith(".pon", ignoreCase = true)) {
                    files[f.relativeTo(root).invariantSeparatorsPath] = doc.text
                }
            } else if (doc.name.endsWith(".pon", ignoreCase = true)) {
                files[doc.name] = doc.text
            }
        }
        return CompileEnv(fileName = d.name, projectFiles = files, projectRoot = root, resources = resourcesUi.bundleFor(d))
    }

    private fun showAbout() {
        MaterialAlertDialogBuilder(this).setTitle("Строка ${BuildConfig.VERSION_NAME}")
            .setMessage("Редактор кода для телефона, версия " + BuildConfig.VERSION_NAME + ".\n\nЗапуск: Python 3.12 (включая программы с tkinter в панели «Просмотр»), JavaScript, язык «Понятный».\nСборка APK на телефоне: «Понятный», Java, JavaScript, HTML и Python (среда Chaquopy, лицензия MIT, из Строки). EXE — «Понятный» и JavaScript через QuickJS, Kotlin и Java с main (на компьютере нужна Java 17+). Пакет .deb — для Linux.\nСтандартные библиотеки «Понятного» и часть Java/JS-библиотек встроены; список лицензий — в настройках.\nГолос: Google SpeechRecognizer и офлайн Vosk.\nGit: JGit, токен хранится в Android Keystore.\n\nВесь новый код этой версии написан с помощью ИИ.\niPhone не поддерживается: по правилам Apple на нём нельзя собрать и установить APK.\n\nПроекты лежат в памяти приложения. Чтобы работать с папкой на телефоне, нажмите «Папка…» в панели файлов.")
            .setPositiveButton("ОК", null).show()
    }


    /** Окна, игры, кнопки, калькулятор — запускаются в предпросмотре так же, как в собранном APK. */
    private fun ponIsInteractive(code: String): Boolean =
        Regex("""(?<![\p{L}_])(окно|каждый_кадр|кнопка|поле_ввода|при_клике|при_клавише|залей|холст|стд/3д|сцена_3д)\s*\(|подключи\s+"стд/(игра|3д)"""", RegexOption.IGNORE_CASE).containsMatchIn(code) ||
            listOf("сложить", "вычесть", "умножить", "разделить").all { code.contains("функция $it") }

    private fun runPonyatnyLive(code: String, name: String) {
        val doc = docs.getOrNull(current)
        val ownerKey = doc?.ref?.key
        val seq = liveRunSeq.incrementAndGet()
        previewOwnerKey = ownerKey
        showPanel(true)
        panelStatus.text = "«Понятный»: компиляция…"
        val env = doc?.let { compileEnvFor(it) } ?: CompileEnv()
        previewIo.execute {
            try {
                val liveAssets = BuildCoordinator.preparePonLive(this)
                val files = OneFileBuild.ponWwwLive(code, name.substringBeforeLast('.'), liveAssets, env, name)
                val dir = File(cacheDir, "pon-live-$seq").apply { deleteRecursively(); mkdirs() }
                // Удаляем только каталоги более ранних запусков: раньше завершившийся прошлый запуск мог удалить каталог нового.
                cacheDir.listFiles { f -> f.isDirectory && f.name.startsWith("pon-live-") && f != dir && (f.name.removePrefix("pon-live-").toIntOrNull() ?: 0) < seq }?.forEach { it.deleteRecursively() }
                for ((n, b) in files) File(dir, n).apply { parentFile?.mkdirs(); writeBytes(b) }
                main.post {
                    if (liveRunSeq.get() != seq) return@post
                    previewDoc = null
                    previewOwnerKey = ownerKey
                    livePon = true
                    showPanel(true)
                    val w = ensurePreview()
                    w.stopLoading()
                    w.loadUrl("file://" + File(dir, "index.html").absolutePath)
                    panelStatus.text = "«Понятный»: $name (интерактивно)"
                }
            } catch (e: Throwable) {
                main.post {
                    if (liveRunSeq.get() != seq) return@post
                    livePon = false
                    showPanel(false)
                    appendConsole((e.message ?: e.toString()) + "\n", Kind.ERR)
                    panelStatus.text = "Ошибка компиляции: " + (e.message ?: "").lineSequence().lastOrNull { it.isNotBlank() }.orEmpty().take(120)
                }
            }
        }
    }

    private fun runPonyatny(code: String, name: String, showInPreview: Boolean = false) {
        if (python.isRunning || js.isRunning) { stopRunSilent() }
        if (ponIsInteractive(code)) { runPonyatnyLive(code, name); return }
        val curDoc = docs.getOrNull(current)
        val yadro = try { BuildCoordinator.yadroJs(this) } catch (e: Exception) {
            showPanel(false)
            appendConsole("Не удалось загрузить компилятор «Понятный»: ${e.message}\n", Kind.ERR)
            return
        }
        val liveBuf = StringBuilder()
        if (showInPreview && curDoc != null) {
            renderLiveOutputPreview(curDoc, "Живой запуск «Понятного».", "Выполняется…", running = true)
        } else {
            showPanel(false)
        }
        appendConsole("▶ понятный $name\n", Kind.INFO)
        panelStatus.text = "«Понятный» выполняется…"
        val epoch = ++consoleEpoch
        val ponSink = object : JsRunner.Sink {
            override fun onOutput(text: String, error: Boolean) {
                if (epoch != consoleEpoch) return
                appendConsole(text, if (error) Kind.ERR else Kind.OUT)
                if (showInPreview && curDoc != null) {
                    liveBuf.append(text)
                    renderLiveOutputPreview(curDoc, "Живой запуск «Понятного».", liveBuf.toString(), running = true)
                }
            }
            override fun onPrompt(message: String, default: String, result: (String?) -> Unit) {
                val input = EditText(this@MainActivity).apply { setText(default); setSingleLine(true) }
                val box = FrameLayout(this@MainActivity).apply { setPadding(dp(20), dp(8), dp(20), 0); addView(input) }
                var answered = false
                MaterialAlertDialogBuilder(this@MainActivity).setTitle(message.ifBlank { "Ввод" }).setView(box)
                    .setPositiveButton("ОК") { _, _ -> answered = true; result(input.text.toString()) }
                    .setNegativeButton("Отмена") { _, _ -> answered = true; result(null) }
                    .setOnDismissListener { if (!answered) result(null) }.show()
            }
            override fun onFinished(code: Int, millis: Long) {
                if (epoch != consoleEpoch) return
                panelStatus.text = "Завершено: код $code, $millis мс"
                appendConsole("■ код выхода $code ($millis мс)\n", if (code == 0) Kind.INFO else Kind.ERR)
                if (showInPreview && curDoc != null) {
                    renderLiveOutputPreview(curDoc, "Понятный · код $code, $millis мс", liveBuf.toString(), running = false)
                }
            }
        }
        // Подготовка скрипта (чтение ядра, библиотек, возможная загрузка «стд/…» по сети) — в фоне,
        // чтобы главный поток и кнопки «Стоп»/«Очистить» оставались отзывчивыми.
        val envDoc = docs[current]
        io.execute {
            val script = try {
                BuildCoordinator.runScript(code, yadro, compileEnvFor(envDoc))
            } catch (e: Throwable) {
                main.post {
                    if (epoch != consoleEpoch) return@post
                    appendConsole("Не удалось подготовить запуск «Понятного»: " + (e.message ?: e.toString()) + "\n", Kind.ERR)
                    panelStatus.text = "Ошибка запуска"
                }
                return@execute
            }
            main.post {
                if (epoch != consoleEpoch) return@post
                js.run(script, name, ponSink, enableSystemApi = true)
            }
        }
    }

    private fun pickBuildFolder() {
        openBuildFolder.launch(null)
    }

    private fun requestBuild(kind: String) {
        if (prefs.buildOutput.isBlank()) {
            pendingBuild = kind
            toast("Сначала выберите папку для готовых файлов")
            pickBuildFolder()
            return
        }
        startBuild(kind)
    }

    private fun startBuild(kind: String) {
        if (kind != "apk" && kind != "setup") { performBuild(kind); return }
        val setup = kind == "setup"
        val appName = EditText(this).apply {
            setSingleLine(true)
            hint = "Например Мой калькулятор"
            setText(prefs.buildAppName)
        }
        val version = EditText(this).apply {
            setSingleLine(true)
            hint = "Например 1.2.0"
            setText(prefs.buildVersionName)
        }
        val code = EditText(this).apply {
            setSingleLine(true)
            hint = "Положительное целое число"
            setText(prefs.buildVersionCode.toString())
            inputType = InputType.TYPE_CLASS_NUMBER
        }
        val publisher = EditText(this).apply {
            setSingleLine(true)
            hint = "Например Иван Воронцов"
            setText(prefs.buildPublisher)
        }
        val desktop = CheckBox(this).apply { text = "Ярлык на рабочем столе"; isChecked = prefs.setupDesktop }
        val startMenu = CheckBox(this).apply { text = "Ярлык в меню «Пуск»"; isChecked = prefs.setupStartMenu }
        val runAfter = CheckBox(this).apply { text = "Запустить программу после установки"; isChecked = prefs.setupRunAfter }
        val license = EditText(this).apply {
            hint = "Текст лицензии (необязательно) — установщик попросит принять"
            minLines = 2
            maxLines = 5
            setText(prefs.setupLicense)
        }
        val iconStatus = TextView(this).apply {
            text = when {
                prefs.buildIconUri.isNotBlank() -> "Иконка: фото из галереи"
                prefs.buildIconEmoji.isNotBlank() -> "Иконка: ${prefs.buildIconEmoji}"
                else -> "Иконка: стандартная"
            }
        }
        val photo = Button(this).apply { text = "Выбрать фото из галереи" }
        val emoji = Button(this).apply { text = "Случайный эмодзи" }
        val reset = Button(this).apply { text = "Стандартная иконка" }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(8), dp(24), 0)
            addView(TextView(this@MainActivity).apply { text = "Название приложения" })
            addView(appName)
            addView(TextView(this@MainActivity).apply { text = "Версия приложения" })
            addView(version)
            if (setup) {
                addView(TextView(this@MainActivity).apply { text = "Издатель" })
                addView(publisher)
                addView(desktop)
                addView(startMenu)
                addView(runAfter)
                addView(license)
            } else {
                addView(TextView(this@MainActivity).apply { text = "Version code (увеличивайте при обновлении)" })
                addView(code)
            }
            addView(iconStatus)
            addView(photo)
            addView(emoji)
            addView(reset)
        }
        val saveSetup = {
            prefs.buildPublisher = publisher.text.toString().trim()
            prefs.setupDesktop = desktop.isChecked
            prefs.setupStartMenu = startMenu.isChecked
            prefs.setupRunAfter = runAfter.isChecked
            prefs.setupLicense = license.text.toString().trim()
        }
        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(if (setup) "Установщик Windows" else "Параметры сборки APK")
            .setView(ScrollView(this).apply { addView(content) })
            .setPositiveButton("Собрать") { _, _ ->
                val name = appName.text.toString().trim()
                val v = version.text.toString().trim()
                val n = code.text.toString().toIntOrNull()
                if (name.isBlank() || name.length > 60 || name.any { it == '/' || it == 92.toChar() || it.isISOControl() } ||
                    !v.matches(Regex("[0-9A-Za-z][0-9A-Za-z.+_-]{0,31}")) || n == null || n < 1) {
                    toast("Укажите название до 60 символов без разделителей пути, корректную версию и version code")
                    return@setPositiveButton
                }
                prefs.buildAppName = name
                prefs.buildVersionName = v
                prefs.buildVersionCode = n
                if (setup) saveSetup()
                performBuild(kind)
            }
            .setNegativeButton("Отмена", null)
            .create()
        photo.setOnClickListener {
            prefs.buildAppName = appName.text.toString().trim().ifBlank { prefs.buildAppName }
            prefs.buildVersionName = version.text.toString().trim().ifBlank { prefs.buildVersionName }
            prefs.buildVersionCode = code.text.toString().toIntOrNull() ?: prefs.buildVersionCode
            if (setup) saveSetup()
            iconOptionsKind = kind
            dialog.dismiss()
            openBuildIcon.launch(arrayOf("image/png", "image/jpeg", "image/webp"))
        }
        emoji.setOnClickListener {
            prefs.buildIconEmoji = IconComposer.randomEmoji()
            prefs.buildIconUri = ""
            iconStatus.text = "Иконка: ${prefs.buildIconEmoji}"
        }
        reset.setOnClickListener {
            prefs.buildIconEmoji = ""
            prefs.buildIconUri = ""
            iconStatus.text = "Иконка: стандартная"
        }
        dialog.show()
    }

    private fun performBuild(kind: String) {
        val d = docs.getOrNull(current) ?: run { toast("Откройте файл программы"); return }
        captureEditor(d)
        if (!skipResourceCheck) {
            val miss = resourcesUi.missing(d)
            if (miss.isNotEmpty()) {
                MaterialAlertDialogBuilder(this)
                    .setTitle("Не хватает ресурсов: ${miss.size}")
                    .setMessage("Код обращается к файлам, которых нет:\n" + miss.take(8).joinToString("\n") { "• " + it.display } + (if (miss.size > 8) "\n…" else "") + "\n\nБез них программа не покажет эти картинки или звуки.")
                    .setPositiveButton("Выбрать файлы") { _, _ -> resourcesUi.open() }
                    .setNegativeButton("Собрать без них") { _, _ -> skipResourceCheck = true; try { performBuild(kind) } finally { skipResourceCheck = false } }
                    .setNeutralButton("Отмена", null).show()
                return
            }
        }
        if (prefs.autosave) saveAllDirty()
        val setupOk = d.lang == Lang.PONYATNY || d.lang == Lang.C || d.lang == Lang.CPP || d.lang == Lang.GO || d.lang == Lang.JAVA || d.lang == Lang.KOTLIN || d.lang == Lang.PYTHON || d.name.endsWith(".exe", true)
        val allowed = setupOk || d.lang == Lang.JAVASCRIPT || d.lang == Lang.HTML
        if (kind != "deb" && !allowed) {
            MaterialAlertDialogBuilder(this)
                .setTitle("Сборка")
                .setMessage("На телефоне собираются APK из «Понятного», Java, Kotlin, Python, JavaScript и HTML. EXE и установщик Windows — из «Понятного», JavaScript (EXE), Kotlin и Java (нужна Java на компьютере), а установщик ещё из C/C++, Go, Python или готового .exe. Пакет .deb — из тех же языков плюс HTML и shell.")
                .setPositiveButton("ОК", null).show()
            return
        }
        if (kind == "setup" && !setupOk) {
            MaterialAlertDialogBuilder(this)
                .setTitle("Установщик Windows")
                .setMessage("Установщик без JavaScript собирается из программы на «Понятном» (машинный код), Kotlin и Java (на компьютере нужна Java 17+), C/C++, Go, Python или из готового .exe. Для JavaScript используйте «Собрать EXE» (QuickJS).")
                .setPositiveButton("ОК", null).show()
            return
        }
        if (kind.startsWith("native-") && d.lang != Lang.PONYATNY) {
            MaterialAlertDialogBuilder(this).setTitle("Нативная сборка")
                .setMessage("Нативный компилятор (машинный код x86-64 без Node.js) есть только у «Понятного» 2.8. Откройте файл .pon.")
                .setPositiveButton("ОК", null).show()
            return
        }
        if (kind == "exe" && d.lang != Lang.PONYATNY && d.lang != Lang.JAVASCRIPT && d.lang != Lang.KOTLIN && d.lang != Lang.JAVA) {
            MaterialAlertDialogBuilder(this)
                .setTitle("Сборка EXE")
                .setMessage("Переносной EXE собирается из «Понятного» и JavaScript (QuickJS) или из Kotlin и Java с функцией main (внутри один файл, на компьютере нужна Java 17+). Для C, Go и Python выберите «Установщик Windows».")
                .setPositiveButton("ОК", null).show()
            return
        }
        val tree = try { Uri.parse(prefs.buildOutput) } catch (e: Exception) { null }
        if (tree == null) { pendingBuild = kind; pickBuildFolder(); return }
        showPanel(false)
        appendConsole("Сборка ${kind.uppercase()} «${d.name}»…\n", Kind.INFO)
        panelStatus.text = "Сборка…"
        val source = d.text
        val fileName = if (d.lang.exts.isEmpty() || d.lang.exts.any { d.name.lowercase().endsWith(".$it") }) d.name
            else d.name.substringBeforeLast('.') + "." + d.lang.exts.first()
        val label = prefs.buildAppName.trim().ifBlank { d.name.substringBeforeLast('.').ifBlank { "Программа" } }
        val safeFileLabel = label.map { if (it == '/' || it == 92.toChar() || it == ':' || it == '*' || it == '?' || it == '"' || it == '<' || it == '>' || it == '|') '_' else it }.joinToString("").trim().take(60).ifBlank { "Программа" }
        val t0 = System.nanoTime()
        io.execute {
            try {
                val assets = BuildCoordinator.prepare(this@MainActivity)
                val work = File(cacheDir, "build-one")
                work.deleteRecursively()
                work.mkdirs()
                val env = compileEnvFor(d)
                if (kind == "apk") {
                    val tmp = File(work, safeFileLabel + "-" + prefs.buildVersionName + ".apk")
                    val iconPng = when {
                        prefs.buildIconUri.isNotBlank() -> IconComposer.fromUri(this@MainActivity, Uri.parse(prefs.buildIconUri))
                        prefs.buildIconEmoji.isNotBlank() -> IconComposer.emojiPng(prefs.buildIconEmoji)
                        else -> null
                    }
                    val apk = OneFileBuild.buildApk(source, fileName, label, work, assets, tmp, { msg ->
                        main.post { appendConsole(msg + "\n", Kind.INFO) }
                    }, env, prefs.buildVersionName, prefs.buildVersionCode, iconPng)
                    val uri = BuildCoordinator.writeToTree(this@MainActivity, tree, apk.name, apk.readBytes())
                    val ms = (System.nanoTime() - t0) / 1_000_000L
                    main.post {
                        appendConsole("Готово за $ms мс: ${apk.name} (${apk.length()} байт) записан в выбранную папку.\n", Kind.INFO)
                        panelStatus.text = "Сборка готова"
                        toast("APK готов")
                        try { BuildCoordinator.mimeOpen(this@MainActivity, uri) } catch (_: Exception) {}
                    }
                } else if (kind == "setup") {
                    val iconPng = when {
                        prefs.buildIconUri.isNotBlank() -> IconComposer.fromUri(this@MainActivity, Uri.parse(prefs.buildIconUri))
                        prefs.buildIconEmoji.isNotBlank() -> IconComposer.emojiPng(prefs.buildIconEmoji)
                        else -> null
                    }
                    val opts = SetupOptions(
                        title = label, version = prefs.buildVersionName, publisher = prefs.buildPublisher,
                        desktopShortcut = prefs.setupDesktop, startMenu = prefs.setupStartMenu, runAfter = prefs.setupRunAfter,
                        license = prefs.setupLicense, icon = iconPng?.let { IconComposer.pixels(it) }
                    )
                    val tmp = File(work, safeFileLabel + "-" + prefs.buildVersionName + "-Setup.exe")
                    val srcFile = (d.ref as? DocRef.Local)?.let { java.io.File(it.path).takeIf { f -> f.isFile } }
                    val setupExe = OneFileBuild.buildSetup(source, fileName, label, work, assets, tmp, { msg ->
                        main.post { appendConsole(msg + "\n", Kind.INFO) }
                    }, env, opts, srcFile)
                    val uri = BuildCoordinator.writeToTree(this@MainActivity, tree, setupExe.name, setupExe.readBytes())
                    val ms = (System.nanoTime() - t0) / 1_000_000L
                    main.post {
                        appendConsole("Готово за $ms мс: ${setupExe.name} (${setupExe.length()} байт) — установщик Windows без JavaScript. Перенесите на компьютер с Windows и запустите. Тихая установка: /S, папка: /D=…\n", Kind.INFO)
                        panelStatus.text = "Сборка готова"
                        toast("Установщик готов")
                    }
                } else if (kind.startsWith("native-")) {
                    val target = kind.removePrefix("native-")
                    val out = File(work, safeFileLabel + if (target == "windows") ".exe" else "")
                    val bin = OneFileBuild.buildNative(source, target, assets, out, { msg -> main.post { appendConsole(msg + "\n", Kind.INFO) } }, env)
                    BuildCoordinator.writeToTree(this@MainActivity, tree, bin.name, bin.readBytes())
                    BuildCoordinator.writeFilesToTree(this@MainActivity, tree, env.resources.files)
                    val ms = (System.nanoTime() - t0) / 1_000_000L
                    main.post {
                        appendConsole("Готово за $ms мс: ${bin.name} (${bin.length()} байт) — программа в машинном коде для " + (if (target == "windows") "Windows x64" else "Linux x86-64 (chmod +x перед запуском)") + ".\n", Kind.INFO)
                        panelStatus.text = "Сборка готова"
                        toast("Нативная программа готова")
                    }
                } else if (kind == "deb") {
                    val tmp = File(work, safeFileLabel + ".deb")
                    val deb = OneFileBuild.buildLinuxDeb(source, fileName, label, prefs.buildVersionName.ifBlank { "1.0" }, work, assets, tmp, { msg ->
                        main.post { appendConsole(msg + "\n", Kind.INFO) }
                    }, env)
                    BuildCoordinator.writeToTree(this@MainActivity, tree, deb.name, deb.readBytes())
                    val ms = (System.nanoTime() - t0) / 1_000_000L
                    main.post {
                        appendConsole("Готово за $ms мс: ${deb.name} (${deb.length()} байт). На Linux: sudo dpkg -i ${deb.name}\n", Kind.INFO)
                        panelStatus.text = "Сборка готова"
                        toast("Пакет .deb готов")
                    }
                } else {
                    val tmp = File(work, safeFileLabel + ".exe")
                    val exe = OneFileBuild.buildExe(source, fileName, label, work, assets, tmp, { msg ->
                        main.post { appendConsole(msg + "\n", Kind.INFO) }
                    }, env)
                    val uri = BuildCoordinator.writeToTree(this@MainActivity, tree, exe.name, exe.readBytes())
                    BuildCoordinator.writeFilesToTree(this@MainActivity, tree, env.resources.files)
                    val ms = (System.nanoTime() - t0) / 1_000_000L
                    val note = if (d.lang == Lang.KOTLIN || d.lang == Lang.JAVA)
                        " На компьютере с Windows нужна Java 17 или новее: окно консоли само не закроется."
                    else ""
                    main.post {
                        appendConsole("Готово за $ms мс: ${exe.name} (${exe.length()} байт) записан в выбранную папку.$note\n", Kind.INFO)
                        panelStatus.text = "Сборка готова"
                        toast("EXE готов")
                        try { BuildCoordinator.mimeOpen(this@MainActivity, uri) } catch (_: Exception) {}
                    }
                }
            } catch (e: Throwable) {
                val msg = e.message ?: e.toString()
                val ms = (System.nanoTime() - t0) / 1_000_000L
                main.post {
                    appendConsole("Сборка не удалась (${ms} мс).\n$msg\n", Kind.ERR)
                    panelStatus.text = "Ошибка сборки"
                    MaterialAlertDialogBuilder(this@MainActivity).setTitle("Сборка не удалась").setMessage(msg).setPositiveButton("ОК", null).show()
                }
            }
        }
    }

    private fun askDecompile() {
        MaterialAlertDialogBuilder(this).setTitle("Разобрать в «Понятный»")
            .setItems(arrayOf("Этот файл", "Выбрать APK, JAR или другую программу…")) { _, i ->
                if (i == 0) decompileCurrent() else openDecompile.launch(arrayOf("*/*"))
            }
            .setNegativeButton("Отмена", null).show()
    }

    private fun decompileCurrent() {
        val d = docs.getOrNull(current) ?: run { toast("Откройте файл"); return }
        captureEditor(d)
        val local = (d.ref as? DocRef.Local)?.let { File(it.path).takeIf { f -> f.isFile && f.length() < 40L * 1024 * 1024 } }
        io.execute {
            try {
                val bytes = local?.readBytes() ?: d.text.toByteArray(Charsets.UTF_8)
                val pon = ToPonyatny.convert(d.name, bytes)
                main.post { openGeneratedPon(d.name, pon) }
            } catch (e: Exception) {
                main.post { toast(e.message ?: "Не удалось разобрать") }
            }
        }
    }

    private fun openGeneratedPon(sourceName: String, pon: String) {
        val base = sourceName.substringBeforeLast('.').ifBlank { "разобрано" }.map {
            if (it == '/' || it == '\\' || it == ':') '_' else it
        }.joinToString("").take(40).ifBlank { "разобрано" }
        val dir = (docs.getOrNull(current)?.ref as? DocRef.Local)?.let { File(it.path).parentFile } ?: projectsDir
        dir.mkdirs()
        var f = File(dir, "$base.pon")
        var n = 2
        while (f.exists()) { f = File(dir, "$base-$n.pon"); n++ }
        f.writeText(pon)
        treeAdapter.refresh()
        openRef(DocRef.Local(f.absolutePath))
        toast("Открыт ${f.name}")
    }

    private fun findInProject() {
        val d = docs.getOrNull(current)
        val start = (d?.ref as? DocRef.Local)?.let { File(it.path).parentFile }
        val root = start?.let { dir ->
            generateSequence(dir) { it.parentFile }.firstOrNull { it.parentFile == projectsDir }
                ?: git.findRepoRoot(dir) ?: dir
        }
        if (root == null || !root.isDirectory) {
            toast("Откройте файл из папки проекта")
            return
        }
        askName("Найти в проекте", "", "текст или имя функции") { q ->
            if (q.isBlank()) return@askName
            runIo({ org.ivanivorontsov.stroka.core.ProjectSearch.search(root, q) }) { hits ->
                if (hits.isNullOrEmpty()) {
                    toast("Ничего не найдено")
                    return@runIo
                }
                val labels = hits.map { h -> h.file.name + ":" + h.line + "  " + h.preview }.toTypedArray()
                MaterialAlertDialogBuilder(this).setTitle("Найдено: ${hits.size}")
                    .setItems(labels) { _, i ->
                        val h = hits[i]
                        val ref = DocRef.Local(h.file.absolutePath)
                        val idx = docs.indexOfFirst { it.ref.key == ref.key }
                        if (idx >= 0) {
                            selectTab(idx)
                            editor.goToLine(h.line)
                        } else {
                            runIo({ FileIO.read(this, ref) }) { text ->
                                if (text == null) return@runIo
                                docs.add(Doc(ref, text))
                                rebuildTabs()
                                selectTab(docs.size - 1)
                                editor.goToLine(h.line)
                            }
                        }
                    }
                    .setNegativeButton("Закрыть", null).show()
            }
        }
    }

    /** Версия встроенного «Понятного» из самого компилятора (yadro.js: VERSION: "…"), запасной вариант — ponyatny/VERSION.txt. */
    private var cachedPonyatnyVersion: String? = null

    private fun ponyatnyVersion(): String {
        cachedPonyatnyVersion?.let { return it }
        val v = readPonyatnyVersion()
        cachedPonyatnyVersion = v
        return v
    }

    private fun readPonyatnyVersion(): String {
        try {
            val yadro = BuildCoordinator.assetText(this, "ponyatny/yadro.js")
            Regex("VERSION:\\s*\"([0-9][0-9A-Za-z.\\-]*)\"").find(yadro)?.groupValues?.get(1)?.let { return it }
        } catch (_: Exception) {}
        return try { BuildCoordinator.assetText(this, "ponyatny/VERSION.txt").trim().split(Regex("\\s+")).lastOrNull { it.firstOrNull()?.isDigit() == true }.orEmpty().removePrefix("v") } catch (_: Exception) { "" }
    }

    private fun showPonyatnyHelp() {
        val version = ponyatnyVersion()
        val text = try {
            val raw = BuildCoordinator.assetText(this, "ponyatny/СИНТАКСИС.md")
            // Версия в заголовке справки берётся из встроенного компилятора, а не из устаревшего текста файла.
            if (version.isBlank()) raw else raw.replaceFirst(Regex("версия\\s+[0-9][0-9.]*"), "версия " + version)
        } catch (e: Exception) { "Не удалось открыть справку: " + (e.message ?: "") }
        val helpTitle = if (version.isBlank()) "Язык «Понятный»" else "Язык «Понятный» " + version
        val view = ScrollView(this).apply {
            addView(TextView(this@MainActivity).apply {
                this.text = text
                setTextIsSelectable(true)
                textSize = 14f
                setPadding(dp(20), dp(12), dp(20), dp(12))
            })
        }
        MaterialAlertDialogBuilder(this).setTitle(helpTitle).setView(view).setPositiveButton("Закрыть", null).show()
    }

    private fun openAiChat() {
        val d = docs.getOrNull(current)
        if (d != null) captureEditor(d)
        val i = Intent(this, AiChatActivity::class.java)
        if (d != null) {
            i.putExtra(AiChatActivity.EXTRA_CODE, d.text)
            i.putExtra(AiChatActivity.EXTRA_NAME, d.name)
            i.putExtra(AiChatActivity.EXTRA_LANG, d.lang.name)
            when (val ref = d.ref) {
                is DocRef.Local -> {
                    val local = File(ref.path)
                    val parent = local.parentFile
                    val root = parent?.let { dir -> generateSequence(dir) { it.parentFile }.firstOrNull { it.parentFile == projectsDir } ?: dir }
                    if (root != null) {
                        i.putExtra(AiChatActivity.EXTRA_PROJECT_ROOT, root.canonicalPath)
                        val snapshot = ProjectContext.collect(root, local)
                        if (snapshot.isNotBlank()) i.putExtra(AiChatActivity.EXTRA_PROJECT_CONTEXT, snapshot)
                    }
                }
                is DocRef.Saf -> {
                    val tree = ref.treeUri
                    if (!tree.isNullOrBlank()) {
                        val treeUri = Uri.parse(tree)
                        i.putExtra(AiChatActivity.EXTRA_PROJECT_SAF_URI, tree)
                        val snapshot = ProjectContext.collectSaf(this, treeUri, Uri.parse(ref.uri))
                        if (snapshot.isNotBlank()) i.putExtra(AiChatActivity.EXTRA_PROJECT_CONTEXT, snapshot)
                    }
                }
            }
        }
        startActivity(i)
    }

    private fun showAiComing() {
        MaterialAlertDialogBuilder(this)
            .setTitle("Чат с ИИ")
            .setMessage("ИИ в Строке задуман как в «ИванКоде»: один непрерывный чат, правка кода в проекте и повторная сборка при ошибках (до 5 попыток). В настройках уже есть поля для адреса API, модели и ключа. Полноценное окно чата будет в следующем обновлении; ключ храните только в настройках, в чат и в репозиторий он не попадает.")
            .setPositiveButton("Настройки") { _, _ -> startActivity(Intent(this, SettingsActivity::class.java)) }
            .setNegativeButton("Закрыть", null).show()
    }

    private fun hideKeyboard() {
        (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(editor.windowToken, 0)
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    companion object {
        private const val WELCOME = "print(\"Привет! Это «Строка» — редактор кода для телефона.\")\n\n\ndef square(n):\n    return n * n\n\n\nfor i in range(1, 6):\n    print(i, \"→\", square(i))\n\nname = input(\"Как тебя зовут? \")\nprint(f\"Рад знакомству, {name}!\")\n"

        private val VOICE_HELP = """
Нажмите 🎤 на панели над клавиатурой. Кнопка RU/EN переключает язык.

Символы (говорите словами):
скобка / скобка закрыть → ( )
фигурная скобка / фигурная закрыть → { }
квадратная скобка / квадратная закрыть → [ ]
кавычка → " (вторая закрывает), одинарная кавычка → '
точка с запятой ; · двоеточие : · запятая , · точка .
равно = · двойное равно == · не равно != · плюс, минус, звёздочка, слэш
больше > · меньше < · стрелка -> · жирная стрелка =>
подчёркивание _ · решётка # · пробел
новая строка — перенос с автоотступом
отступ / убрать отступ

English: open paren, close paren, open brace, close brace, open bracket, quote, semicolon, colon, comma, dot, equals, double equals, not equal, new line, tab, indent, underscore.

Имена: «кэмел user name» → userName, «снейк max speed» → max_speed, «капс max speed» → MAX_SPEED, «паскаль my class» → MyClass, «с большой буквы» — следующее слово с заглавной, «буквально точка» — вставить слово как есть.
Числа словами становятся цифрами: «двадцать пять» → 25. «икс», «игрек» → x, y.

Команды (отдельной фразой):
сохранить · запустить · отменить · повторить
найти <текст> · перейти к строке <номер>
выделить всё · копировать · вставить · вырезать
стереть · удалить слово · удалить строку
в начало строки · в конец строки · закомментировать
стоп — выключить микрофон
English: save, run, undo, redo, find <text>, go to line <n>, select all, copy, paste, delete line, stop.
Если фраза похожа на обычный текст, начните с «команда …».

Без интернета работает офлайн-модель Vosk: скачайте её в Настройки → Голосовой ввод.
""".trim()
    }
}
