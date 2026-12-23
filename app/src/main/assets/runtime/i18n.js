(function (root, factory) {
  if (typeof module === "object" && module.exports) module.exports = factory();
  else root.StrokaI18n = factory();
})(typeof self !== "undefined" ? self : this, function () {
  var LANGS = [
    { id: "ru", label: "RU", name: "Русский" },
    { id: "en", label: "EN", name: "English" },
    { id: "pl", label: "PL", name: "Polski" },
    { id: "es", label: "ES", name: "Español" }
  ];

  var PHRASES = {
    en: {
      "программа": "Program",
      "консоль": "Console",
      "на весь экран": "Full screen",
      "свернуть": "Collapse",
      "ввод": "Input",
      "ок": "OK",
      "ошибка": "Error",
      "ошибка.": "Error.",
      "случайный танец": "Random dance",
      "вкл / выкл автосмену": "Toggle auto-switch",
      "вкл/выкл автосмену": "Toggle auto-switch",
      "танцующий человечек": "Dancing figure",
      "привет, мир!": "Hello, world!",
      "привет мир": "Hello world",
      "нажимайте кнопки в окне.": "Press the buttons in the window.",
      "ваше имя": "Your name",
      "сейчас: красный — стой": "Now: red — stop",
      "игра окончена!": "Game over!",
      "код выхода": "Exit code",
      "язык предпросмотра": "Preview language",
      "язык консоли": "Console language",
      "предпросмотр кода": "Code preview",
      "вывод консоли": "Console output",
      "нет исходного кода для предпросмотра.": "No source code for preview."
    },
    pl: {
      "программа": "Program",
      "консоль": "Konsola",
      "на весь экран": "Pełny ekran",
      "свернуть": "Zwiń",
      "ввод": "Wpisz",
      "ок": "OK",
      "ошибка": "Błąd",
      "ошибка.": "Błąd.",
      "случайный танец": "Losowy taniec",
      "вкл / выкл автосмену": "Włącz / wyłącz autozmianę",
      "вкл/выкл автосмену": "Włącz / wyłącz autozmianę",
      "танцующий человечек": "Tańcząca postać",
      "привет, мир!": "Witaj, świecie!",
      "привет мир": "Witaj świecie",
      "нажимайте кнопки в окне.": "Naciskaj przyciski w oknie.",
      "ваше имя": "Twoje imię",
      "сейчас: красный — стой": "Teraz: czerwony — stój",
      "игра окончена!": "Koniec gry!",
      "код выхода": "Kod wyjścia",
      "язык предпросмотра": "Język podglądu",
      "язык консоли": "Język konsoli",
      "предпросмотр кода": "Podgląd kodu",
      "вывод консоли": "Wyjście konsoli",
      "нет исходного кода для предпросмотра.": "Brak kodu źródłowego do podglądu."
    },
    es: {
      "программа": "Programa",
      "консоль": "Consola",
      "на весь экран": "Pantalla completa",
      "свернуть": "Contraer",
      "ввод": "Entrada",
      "ок": "OK",
      "ошибка": "Error",
      "ошибка.": "Error.",
      "случайный танец": "Baile aleatorio",
      "вкл / выкл автосмену": "Activar / desactivar cambio automático",
      "вкл/выкл автосмену": "Activar / desactivar cambio automático",
      "танцующий человечек": "Figura bailando",
      "привет, мир!": "¡Hola, mundo!",
      "привет мир": "Hola mundo",
      "нажимайте кнопки в окне.": "Pulsa los botones de la ventana.",
      "ваше имя": "Tu nombre",
      "сейчас: красный — стой": "Ahora: rojo — alto",
      "игра окончена!": "¡Fin del juego!",
      "код выхода": "Código de salida",
      "язык предпросмотра": "Idioma de vista previa",
      "язык консоли": "Idioma de la consola",
      "предпросмотр кода": "Vista previa del código",
      "вывод консоли": "Salida de la consola",
      "нет исходного кода для предпросмотра.": "No hay código fuente para previsualizar."
    }
  };

  var WORDS = {
    en: {
      "и": "and", "или": "or", "не": "not", "да": "yes", "нет": "no",
      "привет": "hello", "мир": "world", "программа": "program", "консоль": "console",
      "ошибка": "error", "строка": "line", "ввод": "input", "вывод": "output",
      "кнопка": "button", "окно": "window", "имя": "name", "текст": "text",
      "танец": "dance", "танцы": "dances", "случайный": "random", "автосмена": "auto-switch",
      "автосмену": "auto-switch", "вкл": "on", "выкл": "off", "через": "in",
      "секунду": "second", "секунды": "seconds", "человек": "person", "человечек": "figure",
      "танцующий": "dancing", "прыжки": "jumps", "прыжок": "jump", "сейчас": "now",
      "красный": "red", "жёлтый": "yellow", "желтый": "yellow", "зелёный": "green", "зеленый": "green",
      "стой": "stop", "жди": "wait", "иди": "go", "очки": "score", "промахи": "misses",
      "из": "of", "игра": "game", "окончена": "over", "поймано": "caught", "звёзд": "stars", "звезд": "stars",
      "нажимайте": "press", "кнопки": "buttons", "ваше": "your", "привет": "hello",
      "готово": "done", "завершено": "finished", "выполняется": "running",
      "понятный": "Ponyatny", "калькулятор": "calculator", "сложить": "add",
      "вычесть": "subtract", "умножить": "multiply", "разделить": "divide",
      "счёт": "count", "счет": "count", "число": "number", "список": "list",
      "файл": "file", "папка": "folder", "сохранить": "save", "открыть": "open",
      "закрыть": "close", "старт": "start", "стоп": "stop", "пауза": "pause",
      "новый": "new", "старый": "old", "большой": "big", "маленький": "small",
      "левый": "left", "правый": "right", "верх": "top", "низ": "bottom",
      "день": "day", "ночь": "night", "время": "time", "дата": "date"
    },
    pl: {
      "и": "i", "или": "lub", "не": "nie", "да": "tak", "нет": "nie",
      "привет": "cześć", "мир": "świat", "программа": "program", "консоль": "konsola",
      "ошибка": "błąd", "строка": "wiersz", "ввод": "wpis", "вывод": "wyjście",
      "кнопка": "przycisk", "окно": "okno", "имя": "imię", "текст": "tekst",
      "танец": "taniec", "танцы": "tańce", "случайный": "losowy", "автосмена": "autozmiana",
      "автосмену": "autozmianę", "вкл": "wł.", "выкл": "wył.", "через": "za",
      "секунду": "sekundę", "секунды": "sekundy", "человек": "człowiek", "человечек": "postać",
      "танцующий": "tańczący", "прыжки": "skoki", "прыжок": "skok", "сейчас": "teraz",
      "красный": "czerwony", "жёлтый": "żółty", "желтый": "żółty", "зелёный": "zielony", "зеленый": "zielony",
      "стой": "stój", "жди": "czekaj", "иди": "idź", "очки": "punkty", "промахи": "pudła",
      "из": "z", "игра": "gra", "окончена": "skończona", "поймано": "złapano", "звёзд": "gwiazd", "звезд": "gwiazd",
      "нажимайте": "naciskaj", "кнопки": "przyciski", "ваше": "twoje",
      "готово": "gotowe", "завершено": "zakończono", "выполняется": "działa",
      "калькулятор": "kalkulator", "счёт": "licznik", "счет": "licznik", "число": "liczba",
      "файл": "plik", "папка": "folder", "сохранить": "zapisz", "открыть": "otwórz",
      "закрыть": "zamknij", "старт": "start", "стоп": "stop", "пауза": "pauza",
      "новый": "nowy", "старый": "stary", "большой": "duży", "маленький": "mały",
      "день": "dzień", "ночь": "noc", "время": "czas", "дата": "data"
    },
    es: {
      "и": "y", "или": "o", "не": "no", "да": "sí", "нет": "no",
      "привет": "hola", "мир": "mundo", "программа": "programa", "консоль": "consola",
      "ошибка": "error", "строка": "línea", "ввод": "entrada", "вывод": "salida",
      "кнопка": "botón", "окно": "ventana", "имя": "nombre", "текст": "texto",
      "танец": "baile", "танцы": "bailes", "случайный": "aleatorio", "автосмена": "cambio automático",
      "автосмену": "cambio automático", "вкл": "activar", "выкл": "desactivar", "через": "en",
      "секунду": "segundo", "секунды": "segundos", "человек": "persona", "человечек": "figura",
      "танцующий": "bailando", "прыжки": "saltos", "прыжок": "salto", "сейчас": "ahora",
      "красный": "rojo", "жёлтый": "amarillo", "желтый": "amarillo", "зелёный": "verde", "зеленый": "verde",
      "стой": "alto", "жди": "espera", "иди": "sigue", "очки": "puntos", "промахи": "fallos",
      "из": "de", "игра": "juego", "окончена": "terminado", "поймано": "atrapadas", "звёзд": "estrellas", "звезд": "estrellas",
      "нажимайте": "pulsa", "кнопки": "botones", "ваше": "tu",
      "готово": "listo", "завершено": "terminado", "выполняется": "en ejecución",
      "калькулятор": "calculadora", "счёт": "cuenta", "счет": "cuenta", "число": "número",
      "файл": "archivo", "папка": "carpeta", "сохранить": "guardar", "открыть": "abrir",
      "закрыть": "cerrar", "старт": "inicio", "стоп": "parar", "пауза": "pausa",
      "новый": "nuevo", "старый": "viejo", "большой": "grande", "маленький": "pequeño",
      "день": "día", "ночь": "noche", "время": "tiempo", "дата": "fecha"
    }
  };

  function norm(s) {
    return String(s || "").toLowerCase().replace(/ё/g, "е").replace(/\s+/g, " ").trim();
  }

  function translate(text, lang) {
    var src = text == null ? "" : String(text);
    if (!src || !lang || lang === "ru") return src;
    var phrases = PHRASES[lang] || {};
    var words = WORDS[lang] || {};
    var key = norm(src);
    if (phrases[key]) return preserveCase(src, phrases[key]);
    var parts = src.split(/([^\p{L}\p{N}_]+)/u);
    var changed = false;
    var out = parts.map(function (part) {
      if (!part || /^[^\p{L}\p{N}_]+$/u.test(part)) return part;
      var w = words[norm(part)];
      if (!w) return part;
      changed = true;
      return preserveCase(part, w);
    }).join("");
    return changed ? out : src;
  }

  function preserveCase(original, translated) {
    if (!original) return translated;
    if (original === original.toUpperCase() && original !== original.toLowerCase()) return translated.toUpperCase();
    var first = original.charAt(0);
    if (first === first.toUpperCase() && first !== first.toLowerCase()) {
      return translated.charAt(0).toUpperCase() + translated.slice(1);
    }
    return translated;
  }

  var current = "ru";
  var observing = false;
  var applying = false;
  var fillPatched = false;
  var originals = typeof WeakMap === "function" ? new WeakMap() : null;

  function remember(el, prop, value) {
    if (!originals) return;
    var bag = originals.get(el);
    if (!bag) { bag = {}; originals.set(el, bag); }
    if (bag[prop] === undefined) bag[prop] = value;
  }

  function originalOf(el, prop, fallback) {
    if (!originals) return fallback;
    var bag = originals.get(el);
    return bag && bag[prop] !== undefined ? bag[prop] : fallback;
  }

  var observer = null;
  var observedTarget = null;
  var OBS_OPTS = { childList: true, subtree: true };

  function setText(el, next) {
    if (el && el.textContent !== next) el.textContent = next;
  }

  function applyNode(node, lang) {
    if (!node || node.nodeType !== 1) return;
    if (node.tagName === "SCRIPT" || node.tagName === "STYLE" || node.id === "loglang" || node.id === "logcode" || node.id === "log") return;
    if (node.childNodes) {
      for (var i = 0; i < node.childNodes.length; i++) {
        var ch = node.childNodes[i];
        if (ch.nodeType === 3) {
          var raw = originalOf(ch, "text", ch.nodeValue);
          remember(ch, "text", raw);
          var next = translate(raw, lang);
          if (ch.nodeValue !== next) ch.nodeValue = next;
        } else if (ch.nodeType === 1) {
          applyNode(ch, lang);
        }
      }
    }
    if (node.placeholder !== undefined) {
      var origPh = node.getAttribute("data-stroka-ph") || node.placeholder;
      remember(node, "placeholder", origPh);
      if (!node.getAttribute("data-stroka-ph")) node.setAttribute("data-stroka-ph", originalOf(node, "placeholder", origPh));
      var nextPh = translate(originalOf(node, "placeholder", origPh), lang);
      if (node.placeholder !== nextPh) node.placeholder = nextPh;
    }
    if (node.tagName === "INPUT" && (node.type === "button" || node.type === "submit")) {
      remember(node, "value", node.value);
      var nextVal = translate(originalOf(node, "value", node.value), lang);
      if (node.value !== nextVal) node.value = nextVal;
    }
  }

  function patchFillText(win) {
    if (fillPatched || !win || !win.CanvasRenderingContext2D) return;
    var proto = win.CanvasRenderingContext2D.prototype;
    if (!proto || proto.__strokaFillText) return;
    var orig = proto.fillText;
    proto.fillText = function (text, x, y, maxWidth) {
      var shown = translate(text, current);
      if (maxWidth === undefined) return orig.call(this, shown, x, y);
      return orig.call(this, shown, x, y, maxWidth);
    };
    var origStroke = proto.strokeText;
    if (origStroke) {
      proto.strokeText = function (text, x, y, maxWidth) {
        var shown = translate(text, current);
        if (maxWidth === undefined) return origStroke.call(this, shown, x, y);
        return origStroke.call(this, shown, x, y, maxWidth);
      };
    }
    proto.__strokaFillText = true;
    fillPatched = true;
  }

  function chrome(doc, lang) {
    var title = doc.getElementById("logtitle");
    var full = doc.getElementById("logfull");
    var prompt = doc.getElementById("promptin");
    var ok = doc.getElementById("promptok");
    var langLab = doc.getElementById("loglanglabel");
    var codeLab = doc.getElementById("logcodelabel");
    var codeSel = doc.getElementById("logcode");
    setText(title, translate("Консоль", lang));
    if (full) setText(full, translate(full.getAttribute("data-full") === "1" ? "Свернуть" : "На весь экран", lang));
    if (prompt) {
      var ph = translate("Ввод", lang);
      if (prompt.placeholder !== ph) prompt.placeholder = ph;
    }
    setText(ok, translate("ОК", lang));
    setText(langLab, translate("Язык предпросмотра", lang));
    setText(codeLab, translate("Предпросмотр кода", lang));
    if (codeSel && codeSel.querySelector) {
      var outOpt = codeSel.querySelector('option[value=""]');
      if (outOpt) setText(outOpt, translate("Вывод консоли", lang));
    }
    var bar = doc.getElementById("__stroka_preview_bar");
    if (bar) {
      var lab = bar.querySelector("[data-role=label]");
      setText(lab, translate("Язык предпросмотра", lang === "ru" ? "ru" : lang) || "Language");
    }
  }

  function apply(doc, lang, fromObserver) {
    doc = doc || (typeof document !== "undefined" ? document : null);
    if (!doc || applying) return;
    var prev = current;
    current = lang || "ru";
    applying = true;
    if (observer) {
      try { observer.disconnect(); } catch (_) {}
    }
    try {
      if (doc.documentElement && doc.documentElement.lang !== current) doc.documentElement.lang = current;
      patchFillText(doc.defaultView);
      applyNode(doc.body || doc.documentElement, current);
      chrome(doc, current);
      var shell = (doc && doc.defaultView && doc.defaultView.StrokaShell) || (typeof globalThis !== "undefined" && globalThis.StrokaShell) || (typeof root !== "undefined" && root.StrokaShell);
      if (!fromObserver && prev !== current && shell && shell.relanguage) {
        shell.relanguage(current);
      }
    } finally {
      if (observer) {
        try { if (typeof observer.takeRecords === "function") observer.takeRecords(); } catch (_) {}
        if (observedTarget) {
          try { observer.observe(observedTarget, OBS_OPTS); } catch (_) {}
        }
      }
      applying = false;
    }
  }

  function observe(doc) {
    if (observing || !doc || typeof MutationObserver === "undefined") return;
    observedTarget = doc.documentElement || doc.body;
    if (!observedTarget) return;
    observing = true;
    observer = new MutationObserver(function (records) {
      if (applying || current === "ru") return;
      var hasAdded = false;
      for (var i = 0; i < records.length; i++) {
        if (records[i].addedNodes && records[i].addedNodes.length > 0) {
          hasAdded = true;
          break;
        }
      }
      if (hasAdded) apply(doc, current, true);
    });
    observer.observe(observedTarget, OBS_OPTS);
  }

  function setLang(lang, doc) {
    if (!LANGS.some(function (x) { return x.id === lang; })) lang = "ru";
    apply(doc, lang, false);
    observe(doc || (typeof document !== "undefined" ? document : null));
    return current;
  }

  function enablePreviewBar(doc) {
    doc = doc || document;
    if (doc.getElementById("__stroka_preview_bar")) return;
    var bar = doc.createElement("div");
    bar.id = "__stroka_preview_bar";
    bar.style.cssText = "position:sticky;top:0;z-index:20;display:flex;gap:6px;align-items:center;flex-wrap:wrap;padding:8px 12px;background:#15202b;color:#e8eef5;font:13px system-ui,sans-serif";
    var lab = doc.createElement("span");
    lab.setAttribute("data-role", "label");
    lab.textContent = "Язык предпросмотра";
    bar.appendChild(lab);
    LANGS.forEach(function (item) {
      var b = doc.createElement("button");
      b.type = "button";
      b.textContent = item.label;
      b.setAttribute("data-lang", item.id);
      b.style.cssText = "border:0;border-radius:8px;padding:4px 8px;background:#243040;color:#fff";
      b.onclick = function () { setLang(item.id, doc); };
      bar.appendChild(b);
    });
    var host = doc.body || doc.documentElement;
    host.insertBefore(bar, host.firstChild);
  }

  return {
    langs: LANGS,
    translate: translate,
    setLang: setLang,
    apply: apply,
    enablePreviewBar: enablePreviewBar,
    current: function () { return current; }
  };
});
