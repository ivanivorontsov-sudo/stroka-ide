(function () {
  var title = document.getElementById("title");
  var logEl = document.getElementById("log");
  var logBar = document.getElementById("logbar");
  var logTitle = document.getElementById("logtitle");
  var logFull = document.getElementById("logfull");
  var logLang = document.getElementById("loglang");
  var logCode = document.getElementById("logcode");
  var logMenu = document.getElementById("logmenu");
  var logMenuPop = document.getElementById("logmenupop");
  var calc = document.getElementById("calc");
  var screen = document.getElementById("screen");
  var meta = window.__STROKA__ || { title: "Программа", mode: "auto" };
  var codePreviews = (meta && meta.codePreviews) || {};
  var CODE_LABELS = {
    ponyatny: "Понятный",
    javascript: "JavaScript",
    python: "Python",
    java: "Java",
    kotlin: "Kotlin",
    c: "C"
  };
  var lines = [];
  var fullscreen = false;
  var codeLang = "";
  if (title) title.textContent = meta.title || "Программа";

  function i18n() { return window.StrokaI18n; }
  function lang() { return i18n() ? i18n().current() : "ru"; }
  function tr(s) { return i18n() ? i18n().translate(s, lang()) : s; }

  function renderLog() {
    if (codeLang) {
      if (logEl.setAttribute) logEl.setAttribute("data-code-preview", "1");
      var src = Object.prototype.hasOwnProperty.call(codePreviews, codeLang) ? codePreviews[codeLang] : "";
      logEl.textContent = src || tr("Нет исходного кода для предпросмотра.");
      logEl.scrollTop = 0;
      if (logTitle) logTitle.textContent = tr("Консоль") + " · " + (CODE_LABELS[codeLang] || codeLang);
      return;
    }
    if (logEl.removeAttribute) logEl.removeAttribute("data-code-preview");
    logEl.textContent = "";
    for (var i = 0; i < lines.length; i++) {
      var d = document.createElement("span");
      if (lines[i].err) d.className = "err";
      d.appendChild(document.createTextNode(tr(lines[i].text) + "\n"));
      logEl.appendChild(d);
    }
    logEl.scrollTop = logEl.scrollHeight;
    if (logTitle) logTitle.textContent = tr("Консоль");
  }

  function showLog() {
    logEl.hidden = false;
    logEl.classList.add("has-output");
    if (logBar) logBar.classList.add("visible");
  }

  function setFullscreen(on) {
    fullscreen = !!on;
    logEl.classList.toggle("fullscreen", fullscreen);
    if (logBar) logBar.classList.toggle("fullscreen", fullscreen);
    if (logFull) {
      logFull.setAttribute("data-full", fullscreen ? "1" : "0");
      logFull.textContent = tr(fullscreen ? "Свернуть" : "На весь экран");
    }
  }

  function setCodeLang(next) {
    codeLang = (next && CODE_LABELS[next]) ? next : "";
    if (logCode && logCode.value !== codeLang) logCode.value = codeLang;
    if (codeLang) showLog();
    renderLog();
  }

  function log(s, err) {
    lines.push({ text: String(s), err: !!err });
    showLog();
    if (!codeLang) renderLog();
  }

  window.StrokaShell = {
    relanguage: function () { renderLog(); if (logFull) logFull.textContent = tr(fullscreen ? "Свернуть" : "На весь экран"); },
    setCodeLang: setCodeLang,
    codeLang: function () { return codeLang; }
  };

  if (logFull) logFull.onclick = function () { setFullscreen(!fullscreen); };
  if (logMenu && logMenuPop) {
    logMenu.onclick = function (ev) {
      ev.stopPropagation();
      logMenuPop.hidden = !logMenuPop.hidden;
    };
    document.addEventListener("click", function (ev) {
      if (!logMenuPop.hidden && !logMenuPop.contains(ev.target) && ev.target !== logMenu) {
        logMenuPop.hidden = true;
      }
    });
  }
  if (logCode) logCode.onchange = function () {
    setCodeLang(logCode.value);
    if (logMenuPop) logMenuPop.hidden = true;
  };
  if (logLang) logLang.onchange = function () {
    if (i18n()) i18n().setLang(logLang.value, document);
    if (logMenuPop) logMenuPop.hidden = true;
  };

  var Y = window.PonyatnyYadro;
  var io = window.StrokaRuntime.makeIo(log);
  var R = Y ? Y.makeRuntime(io) : null;
  // Защита от зависаний: счётчик шагов ловит бесконечные циклы, а предел времени (8 с без возврата
  // в цикл событий) — слишком долгий расчёт. В обработчиках кадров счётчик и время начинаются заново.
  if (R && typeof R.g === "function") {
    var __g0 = R.g, __t0 = Date.now();
    R.g = function () {
      __g0();
      if ((R.steps & 4095) === 0 && Date.now() - __t0 > 8000) {
        var e = new Error("программа работает слишком долго — возможно, цикл никогда не заканчивается");
        e.isPon = true; e.fatal = true; throw e;
      }
    };
    if (typeof R.callback === "function") {
      var __cb0 = R.callback;
      R.callback = function (f, a) { __t0 = Date.now(); return __cb0.call(R, f, a); };
    }
  }
  window.__R = R;
  function fn(name) {
    var g = window["$" + name] || window[name];
    if (typeof g === "function") return g;
    return null;
  }
  function hasCalc() {
    return !!(fn("сложить") && fn("вычесть") && fn("умножить") && fn("разделить"));
  }
  try {
    if (typeof window.__strokaMain === "function") window.__strokaMain(R);
  } catch (e) {
    var __m = window.StrokaRuntime.showErr(e, R); if (__m) log(__m, true);
  }
  if (i18n() && lang() !== "ru") i18n().apply(document, lang());
  if (meta.mode === "calc" || (meta.mode === "auto" && hasCalc())) {
    calc.hidden = false;
    var cur = "0", acc = null, op = null, fresh = true;
    function put(v) { cur = String(v); screen.textContent = cur; }
    function num() { return parseFloat(cur.replace(",", ".")) || 0; }
    function apply(a, o, b) {
      var f = ({ "+": "сложить", "-": "вычесть", "*": "умножить", "/": "разделить" })[o];
      var impl = fn(f);
      if (!impl) throw new Error("Нет функции «" + f + "»");
      var r = impl(a, b);
      if (R && R.show) return r;
      return r;
    }
    function pretty(v) {
      if (R && R.show) return R.show(v);
      if (typeof v === "number") return String(Math.round(v * 1e10) / 1e10).replace(".", ",");
      return String(v);
    }
    calc.addEventListener("click", function (ev) {
      var b = ev.target.closest("button");
      if (!b) return;
      var k = b.getAttribute("data-k");
      try {
        if (k === "C") { acc = op = null; fresh = true; put("0"); return; }
        if (k === "⌫") { put(cur.length > 1 ? cur.slice(0, -1) : "0"); fresh = false; return; }
        if (k === "±") { put((-num()).toString().replace(".", ",")); return; }
        if (k === "%") { put((num() / 100).toString().replace(".", ",")); return; }
        if ("0123456789".indexOf(k) >= 0) {
          if (fresh || cur === "0") { put(k); fresh = false; } else put(cur + k);
          return;
        }
        if (k === ".") {
          if (fresh) { put("0,"); fresh = false; return; }
          if (cur.indexOf(",") < 0 && cur.indexOf(".") < 0) put(cur + ",");
          return;
        }
        if (k === "=") {
          if (op && acc != null) { put(pretty(apply(acc, op, num()))); acc = num(); op = null; fresh = true; }
          return;
        }
        if ("+-*/".indexOf(k) >= 0) {
          if (op && acc != null && !fresh) put(pretty(apply(acc, op, num())));
          acc = num(); op = k; fresh = true;
        }
      } catch (e) {
        var __m = window.StrokaRuntime.showErr(e, R); if (__m) log(__m, true);
        put("Ошибка");
        fresh = true;
      }
    });
  }
})();
