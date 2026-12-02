// Собирает нативный компилятор «Понятного» (src/nativ, MIT) в один файл для WebView Строки.
// node bundle-nativ.js <папка src/nativ> <выход nativ.js>
"use strict";
const fs = require("fs"), path = require("path");
const [dir, out] = process.argv.slice(2);
const mods = ["asm", "obraz", "vstroennye", "kodogen", "niz", "index"];
const rt = {};
for (const f of fs.readdirSync(path.join(dir, "rt"))) if (f.endsWith(".niz")) rt[f.slice(0, -4)] = fs.readFileSync(path.join(dir, "rt", f), "utf8");
let s = "/* Нативный компилятор «Понятный» (x86-64 ELF/PE), лицензия MIT. Собран tools/ponyatny/bundle-nativ.js */\n(function (root) {\n\"use strict\";\n";
// Небольшая замена Buffer из Node: компилятору нужны только эти методы
s += `class Buffer extends Uint8Array {
  static alloc(n) { return new Buffer(n); }
  static from(x, enc) { if (typeof x === "string") { const u = new TextEncoder().encode(x); const b = new Buffer(u.length); b.set(u); return b; } const b = new Buffer(x.length); for (let i = 0; i < x.length; i++) b[i] = x[i]; return b; }
  static byteLength(s) { return new TextEncoder().encode(String(s)).length; }
  dv() { return new DataView(this.buffer, this.byteOffset, this.byteLength); }
  writeDoubleLE(v, o) { this.dv().setFloat64(o || 0, v, true); return (o || 0) + 8; }
  readBigInt64LE(o) { return this.dv().getBigInt64(o || 0, true); }
  readBigUInt64LE(o) { return this.dv().getBigUint64(o || 0, true); }
  write(str, o) { o = o || 0; let i = 0; for (; i < str.length && o + i < this.length; i++) this[o + i] = str.charCodeAt(i) & 255; return i; }
}
const process = { platform: "linux" };
const __m = {}, __f = {};
function require(p) { const k = p.replace("./", "").replace(/\\.js$/, ""); if (k === "rt-sborka") return __RT; if (!__m[k]) { const module = { exports: {} }; __m[k] = module; __f[k](module, module.exports); } return __m[k].exports; }
const __RT = ${JSON.stringify(rt)};
`;
for (const m of mods) {
  let src = fs.readFileSync(path.join(dir, m + ".js"), "utf8");
  if (m === "index") src = src.replace(/const fs = require\("fs"\)[\s\S]*?else RT = require\("\.\/rt-sborka\.js"\);/, "RT = require(\"./rt-sborka.js\");");
  s += "__f[" + JSON.stringify(m) + "] = function (module, exports) {\n" + src + "\n};\n";
}
s += "root.PonyatnyNativ = require(\"./index\");\n})(typeof window !== \"undefined\" ? window : globalThis);\n";
fs.writeFileSync(out, s);
console.log(out, s.length);
