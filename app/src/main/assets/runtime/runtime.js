(function (root) {
  function showErr(e, R) {
    if (e && e.isExit) return;
    if (R && R.featureCatch && R.featureCatch(e)) return;
    var m = e && e.isPon ? e.message : (R && R.explain ? R.explain(e) : String(e && e.message ? e.message : e));
    var line = R && R.L ? "Строка " + R.L + ": " : "";
    return "Ошибка. " + line + m;
  }
  function makeIo(log, errCls) {
    return {
      write: function (s) { log(String(s), false); },
      writeErr: function (s) { log(String(s), true); },
      ask: function (q) { var v = window.prompt(q || "Ввод", ""); return v === null || v === undefined ? null : v; },
      feature: function (s) { log("✔ " + String(s), false); },
      gfx: root.PonyatnyGrafika ? root.PonyatnyGrafika.create(document, { mount: document.getElementById("outwrap") || document.body, error: function (m) { log("Ошибка. " + m, true); } }) : undefined,
      gfx3d: root.PonyatnyGrafika3D ? root.PonyatnyGrafika3D.create(document, { mount: document.getElementById("outwrap") || document.body, error: function (m) { log("Ошибка. " + m, true); } }) : undefined,
      maxSteps: 5000000,
      fs: root.StrokaFiles || undefined,
      args: [],
      system: window.StrokaSystem || null
    };
  }

  // Файлы ресурсов игры (модели .obj/.gltf, данные), упакованные рядом с index.html.
  // прочитай_файл("модель.obj") читает их синхронно; содержимое текстовых ресурсов заранее
  // кладётся в stroka-res.js (window.__STROKA_RES__), запасной путь — синхронный запрос.
  root.StrokaFiles = {
    norm: function (p) {
      var s = String(p || "").replace(/\\/g, "/");
      while (s.indexOf("./") === 0) s = s.slice(2);
      return s.replace(/^\/+/, "");
    },
    embedded: function (p) {
      var m = root.__STROKA_RES__;
      if (!m) return undefined;
      var k = this.norm(p);
      if (Object.prototype.hasOwnProperty.call(m, k)) return m[k];
      var base = k.slice(k.lastIndexOf("/") + 1);
      if (Object.prototype.hasOwnProperty.call(m, base)) return m[base];
      return undefined;
    },
    fetchSync: function (p) {
      try {
        var x = new XMLHttpRequest();
        x.open("GET", this.norm(p), false);
        x.overrideMimeType && x.overrideMimeType("text/plain; charset=utf-8");
        x.send(null);
        if (x.status === 0 || (x.status >= 200 && x.status < 300)) return x.responseText;
      } catch (e) {}
      return undefined;
    },
    readFileSync: function (p) {
      var v = this.embedded(p);
      if (v === undefined) v = this.fetchSync(p);
      if (v === undefined) throw new Error("файл не найден");
      return v;
    },
    existsSync: function (p) {
      if (this.embedded(p) !== undefined) return true;
      return this.fetchSync(p) !== undefined;
    },
    writeFileSync: function () { throw new Error("запись файлов в собранной игре недоступна"); }
  };
  root.StrokaRuntime = { showErr: showErr, makeIo: makeIo };
})(window);
