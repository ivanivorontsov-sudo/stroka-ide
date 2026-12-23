package org.ivanivorontsov.stroka.ui

/**
 * Предпросмотр текстов консоли и интерфейса на русском, английском, польском и испанском.
 * Словарь совпадает с assets/runtime/i18n.js.
 */
object ConsoleLang {
    data class Lang(val id: String, val label: String, val name: String)

    val langs = listOf(
        Lang("ru", "RU", "Русский"),
        Lang("en", "EN", "English"),
        Lang("pl", "PL", "Polski"),
        Lang("es", "ES", "Español")
    )

    fun isKnown(id: String) = langs.any { it.id == id }

    fun translate(text: String, lang: String): String {
        if (text.isEmpty() || lang == "ru" || !isKnown(lang)) return text
        val phrases = PHRASES[lang].orEmpty()
        val words = WORDS[lang].orEmpty()
        val key = norm(text)
        phrases[key]?.let { return preserveCase(text, it) }
        val parts = SPLIT.split(text)
        var changed = false
        val out = StringBuilder()
        for (part in parts) {
            if (part.isEmpty()) continue
            if (part.any { !it.isLetterOrDigit() && it != '_' }) {
                out.append(part)
                continue
            }
            val w = words[norm(part)]
            if (w != null) {
                changed = true
                out.append(preserveCase(part, w))
            } else out.append(part)
        }
        return if (changed) out.toString() else text
    }

    fun chrome(id: String, lang: String): String = translate(
        when (id) {
            "console" -> "Консоль"
            "preview" -> "Просмотр"
            "fullscreen" -> "На весь экран"
            "collapse" -> "Свернуть"
            "input" -> "Ввод для программы"
            "send" -> "Ввод"
            else -> id
        },
        lang
    )

    private val SPLIT = Regex("([^\\p{L}\\p{N}_]+)")

    private fun norm(s: String) = s.lowercase().replace('ё', 'е').replace(Regex("\\s+"), " ").trim()

    private fun preserveCase(original: String, translated: String): String {
        if (original.isEmpty()) return translated
        if (original == original.uppercase() && original != original.lowercase()) return translated.uppercase()
        val first = original.first()
        return if (first.isUpperCase() && !first.isLowerCase()) {
            translated.replaceFirstChar { it.uppercase() }
        } else translated
    }

    private val PHRASES = mapOf(
        "en" to mapOf(
            "программа" to "Program",
            "консоль" to "Console",
            "просмотр" to "Preview",
            "на весь экран" to "Full screen",
            "свернуть" to "Collapse",
            "ввод" to "Input",
            "ввод для программы" to "Input for the program",
            "случайный танец" to "Random dance",
            "вкл / выкл автосмену" to "Toggle auto-switch",
            "танцующий человечек" to "Dancing figure",
            "привет, мир!" to "Hello, world!",
            "ошибка." to "Error."
        ),
        "pl" to mapOf(
            "программа" to "Program",
            "консоль" to "Konsola",
            "просмотр" to "Podgląd",
            "на весь экран" to "Pełny ekran",
            "свернуть" to "Zwiń",
            "ввод" to "Wpisz",
            "ввод для программы" to "Wpis dla programu",
            "случайный танец" to "Losowy taniec",
            "вкл / выкл автосмену" to "Włącz / wyłącz autozmianę",
            "танцующий человечек" to "Tańcząca postać",
            "привет, мир!" to "Witaj, świecie!",
            "ошибка." to "Błąd."
        ),
        "es" to mapOf(
            "программа" to "Programa",
            "консоль" to "Consola",
            "просмотр" to "Vista previa",
            "на весь экран" to "Pantalla completa",
            "свернуть" to "Contraer",
            "ввод" to "Entrada",
            "ввод для программы" to "Entrada para el programa",
            "случайный танец" to "Baile aleatorio",
            "вкл / выкл автосмену" to "Activar / desactivar cambio automático",
            "танцующий человечек" to "Figura bailando",
            "привет, мир!" to "¡Hola, mundo!",
            "ошибка." to "Error."
        )
    )

    private val WORDS = mapOf(
        "en" to mapOf(
            "и" to "and", "или" to "or", "привет" to "hello", "мир" to "world",
            "программа" to "program", "консоль" to "console", "ошибка" to "error",
            "строка" to "line", "ввод" to "input", "танец" to "dance", "случайный" to "random",
            "автосмена" to "auto-switch", "автосмену" to "auto-switch", "вкл" to "on", "выкл" to "off",
            "через" to "in", "человечек" to "figure", "танцующий" to "dancing", "прыжки" to "jumps",
            "кнопка" to "button", "окно" to "window", "имя" to "name", "готово" to "done",
            "завершено" to "finished", "калькулятор" to "calculator"
        ),
        "pl" to mapOf(
            "и" to "i", "или" to "lub", "привет" to "cześć", "мир" to "świat",
            "программа" to "program", "консоль" to "konsola", "ошибка" to "błąd",
            "строка" to "wiersz", "ввод" to "wpis", "танец" to "taniec", "случайный" to "losowy",
            "автосмена" to "autozmiana", "автосмену" to "autozmianę", "вкл" to "wł.", "выкл" to "wył.",
            "через" to "za", "человечек" to "postać", "танцующий" to "tańczący", "прыжки" to "skoki",
            "кнопка" to "przycisk", "окно" to "okno", "имя" to "imię", "готово" to "gotowe",
            "завершено" to "zakończono", "калькулятор" to "kalkulator"
        ),
        "es" to mapOf(
            "и" to "y", "или" to "o", "привет" to "hola", "мир" to "mundo",
            "программа" to "programa", "консоль" to "consola", "ошибка" to "error",
            "строка" to "línea", "ввод" to "entrada", "танец" to "baile", "случайный" to "aleatorio",
            "автосмена" to "cambio automático", "автосмену" to "cambio automático", "вкл" to "activar", "выкл" to "desactivar",
            "через" to "en", "человечек" to "figura", "танцующий" to "bailando", "прыжки" to "saltos",
            "кнопка" to "botón", "окно" to "ventana", "имя" to "nombre", "готово" to "listo",
            "завершено" to "terminado", "калькулятор" to "calculadora"
        )
    )
}
