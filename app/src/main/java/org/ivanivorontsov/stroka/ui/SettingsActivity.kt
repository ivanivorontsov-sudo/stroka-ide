package org.ivanivorontsov.stroka.ui

import android.os.Bundle
import android.text.InputType
import android.widget.EditText
import android.widget.ScrollView
import android.widget.TextView
import android.widget.LinearLayout
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.activity.result.contract.ActivityResultContracts
import org.ivanivorontsov.stroka.build.BuildCoordinator
import org.ivanivorontsov.stroka.build.DeviceSigningKey
import java.io.File
import java.security.KeyStore
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.preference.EditTextPreference
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import org.ivanivorontsov.stroka.R
import org.ivanivorontsov.stroka.core.ExtraKeys
import org.ivanivorontsov.stroka.voice.VoskModels

class SettingsActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)
        val bar = findViewById<MaterialToolbar>(R.id.settingsToolbar)
        bar.setNavigationOnClickListener { finish() }
        Insets.applyTopBar(bar)
        val host = findViewById<android.view.View>(R.id.settingsHost)
        ViewCompat.setOnApplyWindowInsetsListener(host) { v, insets ->
            val i = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout() or WindowInsetsCompat.Type.ime())
            v.updatePadding(left = i.left, right = i.right, bottom = i.bottom)
            insets
        }
        if (savedInstanceState == null) {
            supportFragmentManager.beginTransaction().replace(R.id.settingsHost, Fragment()).commit()
        }
    }

    class Fragment : PreferenceFragmentCompat() {
        private var downloading: Thread? = null
        private var exportPassword: CharArray? = null
        private val exportKey = registerForActivityResult(ActivityResultContracts.CreateDocument("application/x-pkcs12")) { uri ->
            val pass = exportPassword
            exportPassword = null
            if (uri != null && pass != null) {
                try {
                    val data = DeviceSigningKey.export(requireContext(), pass)
                    requireContext().contentResolver.openOutputStream(uri, "w")?.use { it.write(data) }
                        ?: throw IllegalStateException("Не удалось открыть файл назначения")
                    Toast.makeText(requireContext(), "Ключ подписи экспортирован. Храните файл и пароль в надёжном месте.", Toast.LENGTH_LONG).show()
                } catch (e: Exception) {
                    Toast.makeText(requireContext(), "Ошибка экспорта: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
        private val importKey = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) askSigningKeyPassword(uri)
        }

        override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
            setPreferencesFromResource(R.xml.prefs, rootKey)
            findPreference<Preference>("licenses")?.setOnPreferenceClickListener { showLicenses(); true }
            findPreference<Preference>("github_actions")?.setOnPreferenceClickListener { startActivity(android.content.Intent(requireContext(), GitHubActionsActivity::class.java)); true }
            val prefs = Prefs(requireContext())
            findPreference<Preference>("theme")?.setOnPreferenceChangeListener { _, _ ->
                view?.post { prefs.applyTheme() }
                true
            }
            findPreference<EditTextPreference>("extra_keys")?.apply {
                if (text.isNullOrBlank()) text = ExtraKeys.DEFAULT
                summaryProvider = Preference.SummaryProvider<EditTextPreference> { it.text?.take(60) ?: "" }
                setOnBindEditTextListener { it.setSingleLine(false); it.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or InputType.TYPE_TEXT_FLAG_MULTI_LINE }
            }
            listOf("git_name", "git_email", "git_user").forEach { k ->
                findPreference<EditTextPreference>(k)?.setOnBindEditTextListener { it.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS; it.setSingleLine(true) }
            }
            updateModelSummaries()
            for (lang in listOf("ru", "en")) {
                findPreference<Preference>("vosk_$lang")?.setOnPreferenceClickListener { onModelClick(lang); true }
            }
            val tokenPref = findPreference<Preference>("git_token")
            updateTokenSummary(tokenPref)
            tokenPref?.setOnPreferenceClickListener { askToken(it); true }
            val aiPref = findPreference<Preference>("ai_key")
            updateAiSummary(aiPref)
            aiPref?.setOnPreferenceClickListener { askAiKey(it); true }
            findPreference<Preference>("signing_key_export")?.setOnPreferenceClickListener { exportSigningKey(); true }
            findPreference<Preference>("signing_key_import")?.setOnPreferenceClickListener { importKey.launch(arrayOf("application/x-pkcs12", "application/octet-stream", "*/*")); true }
        }

        private fun passwordField(hintText: String) = EditText(requireContext()).apply {
            hint = hintText
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setSingleLine(true)
        }

        private fun exportSigningKey() {
            val ctx = requireContext()
            val fp = try { DeviceSigningKey.getOrCreate(ctx).sha256 } catch (e: Exception) {
                Toast.makeText(ctx, "Ключ недоступен: ${e.message}", Toast.LENGTH_LONG).show(); return
            }
            val box = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; setPadding(48, 8, 48, 0) }
            val p1 = passwordField("Новый пароль файла (не короче 8)")
            val p2 = passwordField("Повторите пароль")
            box.addView(p1); box.addView(p2)
            MaterialAlertDialogBuilder(ctx)
                .setTitle("Экспорт ключа подписи")
                .setMessage("Это личный ключ этого телефона (SHA-256 сертификата: ${fp.take(23)}…).\n\n" +
                    "Сохраните его: без этого файла на новом телефоне или после переустановки Строки обновления ваших приложений " +
                    "не встанут поверх уже установленных — придётся удалять их вместе с данными.\n\n" +
                    "Файл позволяет подписывать приложения от вашего имени: не отправляйте его другим и не кладите в Git.")
                .setView(box)
                .setPositiveButton("Сохранить файл…") { _, _ ->
                    val a = p1.text.toString(); val b = p2.text.toString()
                    when {
                        a.length < 8 -> Toast.makeText(ctx, "Пароль слишком короткий", Toast.LENGTH_LONG).show()
                        a != b -> Toast.makeText(ctx, "Пароли не совпадают", Toast.LENGTH_LONG).show()
                        else -> { exportPassword = a.toCharArray(); exportKey.launch("stroka-signing-key.p12") }
                    }
                }
                .setNegativeButton("Отмена", null).show()
        }

        private fun askSigningKeyPassword(uri: android.net.Uri) {
            val password = passwordField("Пароль файла ключа")
            MaterialAlertDialogBuilder(requireContext()).setTitle("Импорт ключа подписи")
                .setMessage("Импорт заменит ключ, которым Строка подписывает новые APK (PKCS#12: .p12/.pfx). " +
                    "Приложения, собранные прежним ключом, не обновятся APK с новой подписью. Прежний ключ сохранится резервной копией внутри Строки.")
                .setView(password)
                .setPositiveButton("Проверить и импортировать") { _, _ ->
                    try {
                        val ctx = requireContext()
                        val data = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                            ?: throw IllegalStateException("Не удалось прочитать выбранный файл")
                        val k = DeviceSigningKey.import(ctx, data, password.text.toString().toCharArray())
                        Toast.makeText(ctx, "Ключ импортирован (SHA-256 ${k.sha256.take(23)}…).", Toast.LENGTH_LONG).show()
                    } catch (e: Exception) { Toast.makeText(requireContext(), "Импорт не выполнен: ${e.message}", Toast.LENGTH_LONG).show() }
                }.setNegativeButton("Отмена", null).show()
        }

        private fun showLicenses() {
            val text = try {
                requireContext().assets.open("libs/LICENSES.md").bufferedReader(Charsets.UTF_8).use { it.readText() }
            } catch (e: Exception) {
                "Не удалось прочитать список лицензий: ${e.message}"
            }
            val view = ScrollView(requireContext()).apply {
                val pad = (16 * resources.displayMetrics.density).toInt()
                addView(TextView(requireContext()).apply {
                    this.text = text
                    setPadding(pad, pad, pad, pad)
                    textSize = 14f
                    setTextIsSelectable(true)
                })
            }
            MaterialAlertDialogBuilder(requireContext())
                .setTitle("Лицензии")
                .setView(view)
                .setPositiveButton("ОК", null)
                .show()
        }

        private fun updateTokenSummary(p: Preference?) {
            val has = SecureStore(requireContext()).has("github_token")
            p?.summary = if (has) "Сохранён в зашифрованном виде (Android Keystore). Нажмите, чтобы заменить или удалить" else "Не задан. Нужен для push и приватных репозиториев"
        }

        private fun askToken(p: Preference) {
            val ctx = requireContext()
            val input = EditText(ctx).apply {
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
                hint = "ghp_… или github_pat_…"
                setSingleLine(true)
            }
            val box = LinearLayout(ctx).apply {
                setPadding(48, 16, 48, 0)
                addView(input, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            }
            MaterialAlertDialogBuilder(ctx)
                .setTitle("Токен GitHub")
                .setMessage("Создайте fine-grained токен на github.com → Settings → Developer settings с правами Contents: Read and write и Actions: Read and write для управления workflow. Токен хранится только на этом телефоне в зашифрованном виде.")
                .setView(box)
                .setPositiveButton("Сохранить") { _, _ ->
                    val v = input.text.toString().trim()
                    if (v.isNotEmpty()) {
                        SecureStore(ctx).put("github_token", v)
                        Toast.makeText(ctx, "Токен сохранён", Toast.LENGTH_SHORT).show()
                    }
                    updateTokenSummary(p)
                }
                .setNeutralButton("Удалить") { _, _ ->
                    SecureStore(ctx).put("github_token", null)
                    updateTokenSummary(p)
                }
                .setNegativeButton("Отмена", null)
                .show()
        }

        private fun updateModelSummaries() {
            val ctx = context ?: return
            for ((lang, info) in VoskModels.models) {
                findPreference<Preference>("vosk_$lang")?.summary =
                    if (VoskModels.isInstalled(ctx, lang)) "Скачана. Нажмите, чтобы удалить" else "Не скачана (~${info.sizeMb} МБ). Нажмите, чтобы скачать"
            }
        }

        private fun onModelClick(lang: String) {
            val ctx = requireContext()
            val info = VoskModels.models[lang] ?: return
            if (downloading != null) {
                Toast.makeText(ctx, "Уже идёт загрузка", Toast.LENGTH_SHORT).show()
                return
            }
            if (VoskModels.isInstalled(ctx, lang)) {
                MaterialAlertDialogBuilder(ctx).setTitle("Удалить модель (${info.title})?")
                    .setPositiveButton("Удалить") { _, _ -> VoskModels.delete(ctx, lang); updateModelSummaries() }
                    .setNegativeButton("Отмена", null).show()
                return
            }
            MaterialAlertDialogBuilder(ctx).setTitle("Скачать офлайн-модель")
                .setMessage("Модель Vosk (${info.title}), около ${info.sizeMb} МБ, с alphacephei.com. Лучше по Wi‑Fi.")
                .setPositiveButton("Скачать") { _, _ ->
                    val pref = findPreference<Preference>("vosk_$lang")
                    downloading = VoskModels.download(ctx.applicationContext, lang, { p ->
                        pref?.summary = if (p < 0) "Загрузка…" else if (p < 90) "Загрузка: $p%" else if (p < 100) "Распаковка…" else "Готово"
                    }) { err ->
                        downloading = null
                        if (err != null) Toast.makeText(ctx, "Ошибка: $err", Toast.LENGTH_LONG).show()
                        updateModelSummaries()
                    }
                }
                .setNegativeButton("Отмена", null).show()
        }


            private fun updateAiSummary(p: Preference?) {
                val has = SecureStore(requireContext()).has("ai_key")
                p?.summary = if (has) "Ключ сохранён в защищённом хранилище" else "Не задан"
            }

            private fun askAiKey(p: Preference) {
                val ctx = requireContext()
                val input = EditText(ctx).apply { setSingleLine(true); inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD }
                MaterialAlertDialogBuilder(ctx)
                    .setTitle("Ключ API ИИ")
                    .setView(input)
                    .setPositiveButton("Сохранить") { _, _ ->
                        val v = input.text.toString().trim().ifBlank { null }
                        SecureStore(ctx).put("ai_key", v)
                        updateAiSummary(p)
                    }
                    .setNeutralButton("Удалить") { _, _ ->
                        SecureStore(ctx).put("ai_key", null)
                        updateAiSummary(p)
                    }
                    .setNegativeButton("Отмена", null)
                    .show()
            }

        override fun onDestroy() {
            super.onDestroy()
            downloading?.interrupt()
        }
    }
}
