/* Нативный компилятор «Понятный» (x86-64 ELF/PE), лицензия MIT. Собран tools/ponyatny/bundle-nativ.js */
(function (root) {
"use strict";
class Buffer extends Uint8Array {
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
function require(p) { const k = p.replace("./", "").replace(/\.js$/, ""); if (k === "rt-sborka") return __RT; if (!__m[k]) { const module = { exports: {} }; __m[k] = module; __f[k](module, module.exports); } return __m[k].exports; }
const __RT = {"builtins":"// Встроенные функции «Понятного» (те же, что в режиме JavaScript).\nextern sin(f) -> f from \"m\";\nextern cos(f) -> f from \"m\";\nextern tan(f) -> f from \"m\";\nextern atan(f) -> f from \"m\";\nextern atan2(f, f) -> f from \"m\";\nextern exp(f) -> f from \"m\";\nextern log(f) -> f from \"m\";\nconst PI_BITS = 3.141592653589793;\nglobal rt_B;      // словарь «имя → функция» для встроенных, взятых как значение\nglobal rt_rand;\nfn A0(argc, argv) { if (argc > 0) { return argv[0]; } return UNDEF; }\nfn A1(argc, argv) { if (argc > 1) { return argv[1]; } return UNDEF; }\nfn A2(argc, argv) { if (argc > 2) { return argv[2]; } return UNDEF; }\nfn NUMF(v, what) { return rt_num(v, what); }\n// ----- ввод и вывод -----\nfn b_sprosi(F, self, argc, argv) {\n  var q = A0(argc, argv);\n  if (q != UNDEF) { var qs = rt_show(q); if ((qs & LOW48)->blen) { out_write(S(qs), (qs & LOW48)->blen); out_write(\" \", 1); } }\n  out_flush();\n  var a = read_line();\n  if (a == NUL) { err_cstr(\"Ввод закончился — программа завершена.\"); rt_exit(0); }\n  return a;\n}\nfn to_num(v) {\n  if (isnum(v)) { return v; }\n  if (v == TRUEV) { return 1.0; }\n  if (v == FALSEV) { return 0.0; }\n  if (is_t(v, T_STR)) {\n    var t = str_trim(v, 1, 1); var p = t & LOW48; var s = p->sp; var n = p->blen;\n    var buf = xmalloc(n + 1); memcpy(buf, s, n + 1);\n    var i = 0; while (i < n) { if (ld8(buf + i) == ',') { st8(buf + i, '.'); break; } i += 1; }\n    var r = parse_js_number(buf, n);\n    free(buf);\n    if (r == UNDEF) { rt_failf(\"не получается превратить «%s» в число\", S(v), 0, 0); }\n    return r;\n  }\n  rt_failf(\"не получается превратить «%s» в число\", type_name(v), 0, 0); return 0;\n}\nfn digit_val(c) { if (c >= '0' && c <= '9') { return c - '0'; } if (c >= 'a' && c <= 'z') { return c - 'a' + 10; } if (c >= 'A' && c <= 'Z') { return c - 'A' + 10; } return 99; }\n// как Number(текст) в JavaScript; UNDEF — не число\nfn parse_js_number(s, n) {\n  if (n == 0) { return UNDEF; }\n  var i = 0; var neg = 0;\n  if (n > 2 && ld8(s) == '0') {\n    var c1 = ld8(s + 1); var base = 0;\n    if (c1 == 'x' || c1 == 'X') { base = 16; } if (c1 == 'o' || c1 == 'O') { base = 8; } if (c1 == 'b' || c1 == 'B') { base = 2; }\n    if (base) {\n      var acc = 0.0; i = 2;\n      while (i < n) { var dv = digit_val(ld8(s + i)); if (dv >= base) { return UNDEF; } acc = fadd(fmul(acc, i2f(base)), i2f(dv)); i += 1; }\n      return acc;\n    }\n  }\n  if (ld8(s) == '+' || ld8(s) == '-') { i = 1; }\n  if (strcmp(s + i, \"Infinity\") == 0) { if (ld8(s) == '-') { return -1e400; } return 1e400; }\n  var digits = 0; var j = i;\n  while (j < n && ld8(s + j) >= '0' && ld8(s + j) <= '9') { j += 1; digits += 1; }\n  if (j < n && ld8(s + j) == '.') { j += 1; while (j < n && ld8(s + j) >= '0' && ld8(s + j) <= '9') { j += 1; digits += 1; } }\n  if (digits == 0) { return UNDEF; }\n  if (j < n && (ld8(s + j) == 'e' || ld8(s + j) == 'E')) {\n    j += 1; if (j < n && (ld8(s + j) == '+' || ld8(s + j) == '-')) { j += 1; }\n    var ed = 0; while (j < n && ld8(s + j) >= '0' && ld8(s + j) <= '9') { j += 1; ed += 1; }\n    if (ed == 0) { return UNDEF; }\n  }\n  if (j != n) { return UNDEF; }\n  return strtod(s, 0);\n}\nfn b_chislo(F, self, argc, argv) { return to_num(A0(argc, argv)); }\nfn b_stroka(F, self, argc, argv) { return rt_show(A0(argc, argv)); }\nfn b_logicheskoe(F, self, argc, argv) { return BOOLV(rt_truth(A0(argc, argv))); }\nfn b_dlina(F, self, argc, argv) {\n  var v = A0(argc, argv);\n  if (is_t(v, T_STR)) { return i2f((v & LOW48)->clen); }\n  if (is_t(v, T_LIST)) { return i2f(LEN(v)); }\n  if (is_t(v, T_DICT) || is_t(v, T_SET)) { return i2f(dict_live(v)); }\n  rt_failf(\"длину можно узнать у строки, списка или словаря, а не у «%s»\", type_name(v), 0, 0); return 0;\n}\nfn b_dobav(F, self, argc, argv) { var l = A0(argc, argv); if (!is_t(l, T_LIST)) { rt_fail(\"добавлять можно только в список\"); } return m_l_add(0, l, argc - 1, argv + 8); }\nfn b_uberi(F, self, argc, argv) {\n  var l = A0(argc, argv);\n  if (is_t(l, T_LIST)) { return m_l_remove(0, l, argc - 1, argv + 8); }\n  if (is_t(l, T_DICT)) { return m_d_remove(0, l, argc - 1, argv + 8); }\n  rt_fail(\"убирать можно только из списка или словаря\"); return 0;\n}\nfn rand01() {\n  if (rt_rand == 0) { rt_rand = time(0) * 6364136223846793005 + 1442695040888963407; if (rt_rand == 0) { rt_rand = 1; } }\n  var x = rt_rand; x = x ^ (x << 13); x = x ^ (x >>> 7); x = x ^ (x << 17); rt_rand = x;\n  return fdiv(i2f(x >>> 11), 9007199254740992.0);\n}\nfn b_sluchajnoe(F, self, argc, argv) {\n  var a = A0(argc, argv); var b = A1(argc, argv);\n  if (a == UNDEF) { return rand01(); }\n  if (b == UNDEF) { b = a; a = 1.0; }\n  rt_num(a, \"начало\"); rt_num(b, \"конец\");\n  return fadd(ffloor(fmul(rand01(), fadd(fsub(b, a), 1.0))), a);\n}\nfn b_okrugli(F, self, argc, argv) {\n  var v = rt_num(A0(argc, argv), \"значение\"); var k = A1(argc, argv);\n  var kk = 0.0; if (k != UNDEF && rt_truth(k)) { kk = k; }\n  var m = js_pow(10.0, kk);\n  return fdiv(js_round(fmul(v, m)), m);\n}\nfn b_koren(F, self, argc, argv) { var v = rt_num(A0(argc, argv), \"значение\"); if (flt(v, 0.0)) { rt_fail(\"корень из отрицательного числа не извлекается\"); } return fsqrt(v); }\nfn b_modul(F, self, argc, argv) { return rt_num(A0(argc, argv), \"значение\") & 0x7FFFFFFFFFFFFFFF; }\nfn b_bolshimi(F, self, argc, argv) { return str_map(need_str(A0(argc, argv), \"значение\"), 1, 0); }\nfn b_malenkimi(F, self, argc, argv) { return str_map(need_str(A0(argc, argv), \"значение\"), 0, 0); }\nfn b_soedini(F, self, argc, argv) { var l = A0(argc, argv); if (!is_t(l, T_LIST)) { rt_fail(\"соединять можно только список\"); } return m_l_join(0, l, argc - 1, argv + 8); }\nfn b_ot(F, self, argc, argv) {\n  var a = rt_num(A0(argc, argv), \"начало\"); var b = rt_num(A1(argc, argv), \"конец\"); var st = A2(argc, argv);\n  if (st == UNDEF) { st = 1.0; } else { st = rt_step(st); }\n  var r = list_new(16); var i = a;\n  while ((fgt(st, 0.0) && fle(i, b)) || (flt(st, 0.0) && fge(i, b))) { list_push(r, i); if (LEN(r) > 10000000) { rt_fail(\"слишком длинный список\"); } i = fadd(i, st); }\n  return r;\n}\nfn b_tip(F, self, argc, argv) { return cstr(type_name(A0(argc, argv))); }\nfn b_summa(F, self, argc, argv) { var l = A0(argc, argv); if (!is_t(l, T_LIST)) { rt_fail(\"сумму можно посчитать только у списка\"); } return m_l_sum(0, l, 0, 0); }\nfn pick_list(argc, argv) { if (argc == 1 && is_t(argv[0], T_LIST)) { return argv[0]; } return rt_list(argc, argv); }\nfn b_maks(F, self, argc, argv) { var l = pick_list(argc, argv); if (LEN(l) == 0) { rt_fail(\"у пустого списка нет максимума\"); } var r = ITEMS(l)[0]; var i = 1; while (i < LEN(l)) { var y = ITEMS(l)[i]; if (rt_gt(y, r) == TRUEV) { r = y; } i += 1; } return r; }\nfn b_min(F, self, argc, argv) { var l = pick_list(argc, argv); if (LEN(l) == 0) { rt_fail(\"у пустого списка нет минимума\"); } var r = ITEMS(l)[0]; var i = 1; while (i < LEN(l)) { var y = ITEMS(l)[i]; if (rt_lt(y, r) == TRUEV) { r = y; } i += 1; } return r; }\nfn b_celoe(F, self, argc, argv) { return ftrunc(rt_num(A0(argc, argv), \"значение\")); }\nfn b_stepen(F, self, argc, argv) { return rt_pow(A0(argc, argv), A1(argc, argv)); }\nfn b_vremya(F, self, argc, argv) { return os_time(); }\nfn b_data_sejchas(F, self, argc, argv) {\n  var t[1]; t[0] = time(0); var tm = localtime(t);\n  var d = dict_new(0);\n  dict_set(d, cstr(\"год\"), i2f(lds32(tm + 20) + 1900)); dict_set(d, cstr(\"месяц\"), i2f(lds32(tm + 16) + 1)); dict_set(d, cstr(\"день\"), i2f(lds32(tm + 12)));\n  dict_set(d, cstr(\"час\"), i2f(lds32(tm + 8))); dict_set(d, cstr(\"минута\"), i2f(lds32(tm + 4))); dict_set(d, cstr(\"секунда\"), i2f(lds32(tm)));\n  var wd = lds32(tm + 24); if (wd == 0) { wd = 7; }\n  dict_set(d, cstr(\"день_недели\"), i2f(wd));\n  return d;\n}\nfn b_pauza(F, self, argc, argv) { var ms = rt_num(A0(argc, argv), \"пауза в миллисекундах\"); if (flt(ms, 0.0) || fgt(ms, 60000.0)) { rt_fail(\"пауза должна быть от 0 до 60000 миллисекунд\"); } if (rt_fast) { return NUL; } os_sleep_ms(f2i(ms)); return NUL; }\n// toFixed из JavaScript: половина округляется вверх (от нуля по модулю)\nfn to_fixed(x, f, out) {\n  var buf[16]; var neg = flt(x, 0.0); var ax = x & 0x7FFFFFFFFFFFFFFF;\n  if (fge(ax, 1e21)) { js_num(x, out); return 0; }\n  snprintf(buf, 120, \"%.40f\", F(ax));\n  var dot = 0; while (ld8(buf + dot) != '.') { dot += 1; }\n  var dg[16]; var nd = 0; var i = 0;\n  while (i < dot) { st8(dg + nd, ld8(buf + i)); nd += 1; i += 1; }\n  var intd = nd; i = 0;\n  while (i < f) { st8(dg + nd, ld8(buf + dot + 1 + i)); nd += 1; i += 1; }\n  if (ld8(buf + dot + 1 + f) >= '5') {\n    var k = nd - 1; var carry = 1;\n    while (k >= 0 && carry) { var c = ld8(dg + k) + 1; if (c > '9') { st8(dg + k, '0'); } else { st8(dg + k, c); carry = 0; } k -= 1; }\n    if (carry) { memmove(dg + 1, dg, nd); st8(dg, '1'); nd += 1; intd += 1; }\n  }\n  var o = out; var allzero = 1; i = 0; while (i < nd) { if (ld8(dg + i) != '0') { allzero = 0; } i += 1; }\n  if (neg && !allzero) { st8(o, '-'); o += 1; }\n  memcpy(o, dg, intd); o += intd;\n  if (f > 0) { st8(o, '.'); o += 1; memcpy(o, dg + intd, f); o += f; }\n  st8(o, 0);\n  return 0;\n}\nfn b_format_chisla(F, self, argc, argv) {\n  var v = rt_num(A0(argc, argv), \"число\"); var kv = A1(argc, argv); var n = 2;\n  if (kv != UNDEF) { var kf = rt_num(kv, \"знаков после запятой\"); if (flt(kf, 0.0) || fgt(kf, 10.0)) { rt_fail(\"знаков после запятой — от 0 до 10\"); } n = f2i(kf); }\n  var s[8]; to_fixed(v & 0x7FFFFFFFFFFFFFFF, n, s);\n  var b = sb_new();\n  var nz = 0; var i = 0; while (ld8(s + i)) { var ch = ld8(s + i); if (ch >= '1' && ch <= '9') { nz = 1; } i += 1; }\n  if (flt(v, 0.0) && nz) { sb_cs(b, \"-\"); }\n  var dot = 0; while (ld8(s + dot) && ld8(s + dot) != '.') { dot += 1; }\n  i = 0;\n  while (i < dot) { if (i > 0 && (dot - i) % 3 == 0) { sb_cs(b, \" \"); } sb_add(b, s + i, 1); i += 1; }\n  if (ld8(s + dot) == '.') { sb_cs(b, \",\"); sb_cs(b, s + dot + 1); }\n  return sb_done(b);\n}\nfn b_sinus(F, self, argc, argv) { return sin(rt_num(A0(argc, argv), \"угол в радианах\")); }\nfn b_kosinus(F, self, argc, argv) { return cos(rt_num(A0(argc, argv), \"угол в радианах\")); }\nfn b_tangens(F, self, argc, argv) { return tan(rt_num(A0(argc, argv), \"угол в радианах\")); }\nfn b_arktangens(F, self, argc, argv) { var y = A0(argc, argv); var x = A1(argc, argv); if (x == UNDEF) { return atan(rt_num(y, \"число\")); } return atan2(rt_num(y, \"y\"), rt_num(x, \"x\")); }\nfn b_eksponenta(F, self, argc, argv) { return exp(rt_num(A0(argc, argv), \"степень\")); }\nfn b_logarifm(F, self, argc, argv) {\n  var v = rt_num(A0(argc, argv), \"число\"); if (fle(v, 0.0)) { rt_fail(\"логарифм есть только у положительного числа\"); }\n  var b = A1(argc, argv); if (b == UNDEF) { return log(v); }\n  return fdiv(log(v), log(rt_num(b, \"основание\")));\n}\nfn b_vniz(F, self, argc, argv) { return ffloor(rt_num(A0(argc, argv), \"число\")); }\nfn b_vverh(F, self, argc, argv) { return fceil(rt_num(A0(argc, argv), \"число\")); }\nfn file_fail(what, p) { rt_failf(\"не удалось %s файл «%s»\", what, S(p), 0); return 0; }\nfn b_prochitaj_fajl(F, self, argc, argv) { var p = need_str(A0(argc, argv), \"путь к файлу\"); var r = read_file(S(p)); if (r == UNDEF) { file_fail(\"прочитать\", p); } return r; }\nfn b_zapishi_fajl(F, self, argc, argv) { var p = need_str(A0(argc, argv), \"путь к файлу\"); if (!write_file(S(p), rt_show(A1(argc, argv)), 0)) { file_fail(\"записать\", p); } return NUL; }\nfn b_dopishi_fajl(F, self, argc, argv) { var p = need_str(A0(argc, argv), \"путь к файлу\"); if (!write_file(S(p), rt_show(A1(argc, argv)), 1)) { file_fail(\"дописать\", p); } return NUL; }\nfn b_fajl_est(F, self, argc, argv) { var p = need_str(A0(argc, argv), \"путь к файлу\"); return BOOLV(file_exists(S(p))); }\nfn b_spisok_fajlov(F, self, argc, argv) { var p = need_str(A0(argc, argv), \"путь к файлу\"); var l = list_dir(S(p)); if (l == NUL) { file_fail(\"прочитать папку\", p); } return list_sort(l, UNDEF); }\nfn b_udali_fajl(F, self, argc, argv) { var p = need_str(A0(argc, argv), \"путь к файлу\"); if (!os_unlink(S(p))) { file_fail(\"удалить\", p); } return NUL; }\nfn b_sozdaj_papku(F, self, argc, argv) { var p = need_str(A0(argc, argv), \"путь к файлу\"); if (!os_mkdirs(S(p))) { file_fail(\"создать папку\", p); } return NUL; }\nfn b_vyhod(F, self, argc, argv) { var c = A0(argc, argv); var code = 0; if (!ISNIL(c)) { code = f2i(rt_num(c, \"код выхода\")); } rt_exit(code); return NUL; }\nfn b_prover(F, self, argc, argv) {\n  if (!rt_truth(A0(argc, argv))) {\n    var m = A1(argc, argv);\n    if (m == UNDEF) { var nb[16]; if (rt_L) { snprintf(nb, 100, \"проверка не прошла (строка %d)\", rt_L); } else { snprintf(nb, 100, \"проверка не прошла\"); } m = cstr(nb); }\n    rt_throw(m);\n  }\n  return NUL;\n}\nfn b_mnozhestvo(F, self, argc, argv) { var l = A0(argc, argv); if (l == UNDEF) { return dict_new(1); } return set_of(l); }\nfn b_nacelo(F, self, argc, argv) { var a = rt_num(A0(argc, argv), \"делимое\"); var b = rt_num(A1(argc, argv), \"делитель\"); if (feq(b, 0.0)) { rt_fail(\"делить на ноль нельзя\"); } return ffloor(fdiv(a, b)); }\nfn b_ekzemplyar(F, self, argc, argv) {\n  var v = A0(argc, argv); var c = A1(argc, argv);\n  if (is_t(c, T_STR)) { return BOOLV(rt_isa(v, S(c), UNDEF)); }\n  if (is_t(c, T_IFACE)) { return BOOLV(iface_ok(v, c)); }\n  if (is_t(c, T_CLASS)) { return BOOLV(instance_of(v, c)); }\n  if (is_t(c, T_FN)) { return FALSEV; }\n  rt_fail(\"второе значение в «экземпляр» — класс, интерфейс или название типа\"); return 0;\n}\nfn b_simvol(F, self, argc, argv) {\n  var n = rt_num(A0(argc, argv), \"код символа\");\n  if (!is_int(n) || flt(n, 0.0) || fgt(n, 1114111.0)) { rt_failf(\"нет символа с кодом %s\", cshow(n), 0, 0); }\n  var o[1]; var k = utf8_enc(f2i(n), o); return strn(o, k);\n}\nfn b_kod(F, self, argc, argv) { return m_s_code(0, need_str(A0(argc, argv), \"символ\"), 0, 0); }\nfn bit_int(v) { rt_num(v, \"число\"); if (!is_int(v)) { rt_failf(\"побитовые операции работают только с целыми числами, а получено: %s\", cshow(v), 0, 0); } return to_int32(v); }\nfn to_int32(v) { var d = fmod(ftrunc(v), 4294967296.0); var x = f2i(d); x = x & 0xFFFFFFFF; if (x >= 0x80000000) { x = x - 0x100000000; } return x; }\nfn b_bit_i(F, self, argc, argv) { return i2f(bit_int(A0(argc, argv)) & bit_int(A1(argc, argv))); }\nfn b_bit_ili(F, self, argc, argv) { return i2f(bit_int(A0(argc, argv)) | bit_int(A1(argc, argv))); }\nfn b_bit_iskl(F, self, argc, argv) { return i2f(bit_int(A0(argc, argv)) ^ bit_int(A1(argc, argv))); }\nfn b_bit_ne(F, self, argc, argv) { return i2f(~bit_int(A0(argc, argv))); }\nfn i32w(x) { x = x & 0xFFFFFFFF; if (x >= 0x80000000) { x = x - 0x100000000; } return x; }\nfn b_sdvig_vlevo(F, self, argc, argv) { var a = bit_int(A0(argc, argv)); var b = bit_int(A1(argc, argv)) & 31; return i2f(i32w(a << b)); }\nfn b_sdvig_vpravo(F, self, argc, argv) { var a = bit_int(A0(argc, argv)); var b = bit_int(A1(argc, argv)) & 31; return i2f(a >> b); }\nfn b_sdvig_vpravo_bez_znaka(F, self, argc, argv) { var a = bit_int(A0(argc, argv)) & 0xFFFFFFFF; var b = bit_int(A1(argc, argv)) & 31; return i2f(a >>> b); }\nfn b_numeruj(F, self, argc, argv) { var l = rt_iter(A0(argc, argv)); var r = list_new(LEN(l)); var i = 0; while (i < LEN(l)) { list_push(r, pair(i2f(i), ITEMS(l)[i])); i += 1; } st8((r & LOW48) + 3, 1); return r; }\nfn b_poparno(F, self, argc, argv) {\n  var x = rt_iter(A0(argc, argv)); rt_tmp[7] = x; var y = rt_iter(A1(argc, argv)); rt_tmp[8] = y;\n  var n = LEN(x); if (LEN(y) < n) { n = LEN(y); }\n  var r = list_new(n); var i = 0; while (i < n) { list_push(r, pair(ITEMS(x)[i], ITEMS(y)[i])); i += 1; }\n  st8((r & LOW48) + 3, 1); rt_tmp[7] = UNDEF; rt_tmp[8] = UNDEF; return r;\n}\nfn b_razmer(F, self, argc, argv) {\n  var v = A0(argc, argv);\n  if (ISNIL(v)) { return 0.0; } if (v == TRUEV || v == FALSEV) { return 1.0; } if (isnum(v)) { return 8.0; }\n  if (is_t(v, T_STR)) { return i2f((v & LOW48)->clen * 2); }\n  if (is_t(v, T_LIST)) { return i2f(LEN(v)); }\n  if (is_t(v, T_DICT) || is_t(v, T_SET)) { return i2f(dict_live(v)); }\n  if (is_ref(v)) { return 8.0; }\n  if (is_t(v, T_OBJ)) { var l = list_new(8); keys_into(l, (v & LOW48)->fields); var c = (v & LOW48)->ocls; while (is_t(c, T_CLASS)) { keys_into(l, (c & LOW48)->methods); keys_into(l, (c & LOW48)->getters); c = (c & LOW48)->parent; } var u = m_l_unique(0, l, 0, 0); return i2f(LEN(u)); }\n  return 0.0;\n}\nfn pad_to(b, s, width, left) {\n  var p = s & LOW48; var k = width - p->clen;\n  if (left) { sb_v(b, s); } while (k > 0) { sb_cs(b, \" \"); k -= 1; } if (!left) { sb_v(b, s); }\n  return 0;\n}\nfn b_format(F, self, argc, argv) {\n  var fmt = A0(argc, argv);\n  if (!is_t(fmt, T_STR)) { rt_failf(\"шаблон для «формат» должен быть строкой, а получено: %s\", type_name(fmt), 0, 0); }\n  var s = S(fmt); var n = (fmt & LOW48)->blen; var b = sb_new(); var i = 0; var ai = 1;\n  while (i < n) {\n    var c = ld8(s + i);\n    if (c != '%') { sb_add(b, s + i, 1); i += 1; continue; }\n    var j = i + 1; var left = 0; var width = 0; var prec = -1;\n    if (j < n && ld8(s + j) == '-') { left = 1; j += 1; }\n    while (j < n && ld8(s + j) >= '0' && ld8(s + j) <= '9') { width = width * 10 + ld8(s + j) - '0'; j += 1; }\n    if (j < n && ld8(s + j) == '.' && j + 1 < n && ld8(s + j + 1) >= '0' && ld8(s + j + 1) <= '9') { j += 1; prec = 0; while (j < n && ld8(s + j) >= '0' && ld8(s + j) <= '9') { prec = prec * 10 + ld8(s + j) - '0'; j += 1; } }\n    var spec = 0; if (j < n) { spec = ld8(s + j); }\n    if (spec == 0 || strchr_in(\"%sdifFgGxXoc\", spec) == 0) { sb_add(b, s + i, 1); i += 1; continue; }\n    i = j + 1;\n    if (spec == '%') { sb_cs(b, \"%\"); continue; }\n    if (ai >= argc) { rt_fail(\"в шаблоне «формат» не хватает значений\"); }\n    var a = argv[ai]; ai += 1;\n    var str = UNDEF; var nb[16];\n    if (spec == 's') { str = rt_show(a); }\n    else if (spec == 'c') { if (isnum(a)) { var o[1]; var k = utf8_enc(f2i(a), o); str = strn(o, k); } else { str = str_sub(rt_show(a), 0, 1); } }\n    else if (spec == 'd' || spec == 'i') { str = rt_show_js(ftrunc(rt_num(a, \"число\"))); }\n    else if (spec == 'x' || spec == 'X' || spec == 'o') {\n      var u = to_int32(rt_num(a, \"число\")) & 0xFFFFFFFF;\n      if (spec == 'x') { snprintf(nb, 100, \"%llx\", u); } else if (spec == 'X') { snprintf(nb, 100, \"%llX\", u); } else { snprintf(nb, 100, \"%llo\", u); }\n      str = cstr(nb);\n    } else {\n      var x = rt_num(a, \"число\");\n      if (prec < 0 && (spec == 'f' || spec == 'F')) { prec = 6; }\n      if (prec < 0) { str = rt_show_js(x); } else { var fb[48]; if (fne(x, x) || feq(x, 1e400) || feq(x, -1e400)) { js_num(x, fb); } else { to_fixed(x, prec, fb); } str = cstr(fb); }\n      if (spec == 'F' || spec == 'G') { str = str_map(str, 1, 0); }\n    }\n    if (width) { pad_to(b, str, width, left); } else { sb_v(b, str); }\n  }\n  if (ai < argc) { rt_failf(\"в «формат» передано слишком много значений: использовано %d, а передано %d\", ai - 1, argc - 1, 0); }\n  return sb_done(b);\n}\nfn strchr_in(s, c) { var i = 0; while (ld8(s + i)) { if (ld8(s + i) == c) { return 1; } i += 1; } return 0; }\nfn rt_show_js(x) { var nb[8]; js_num(x, nb); return cstr(nb); }\n// ----- файл как объект -----\nglobal rt_FileCls;\nfn file_path(self) { return dict_get((self & LOW48)->fields, cstr(\"путь\")); }\nfn f_read(F, self, argc, argv) { var p = file_path(self); var r = read_file(S(p)); if (r == UNDEF) { file_fail(\"прочитать\", p); } return r; }\nfn f_write(F, self, argc, argv) { var p = file_path(self); if (!write_file(S(p), rt_show(A0(argc, argv)), 0)) { file_fail(\"записать\", p); } return NUL; }\nfn f_append(F, self, argc, argv) { var p = file_path(self); if (!write_file(S(p), rt_show(A0(argc, argv)), 1)) { file_fail(\"дописать\", p); } return NUL; }\nfn f_close(F, self, argc, argv) { return NUL; }\nfn f_enter(F, self, argc, argv) { return self; }\nfn b_otkroj(F, self, argc, argv) {\n  var p = need_str(A0(argc, argv), \"путь к файлу\"); var m = A1(argc, argv); var md = 0;\n  if (ISNIL(m)) { md = cstr(\"читать\"); } else { md = rt_show(m); }\n  var c = S(md);\n  if (strcmp(c, \"читать\") != 0 && strcmp(c, \"r\") != 0 && strcmp(c, \"писать\") != 0 && strcmp(c, \"w\") != 0 && strcmp(c, \"дописать\") != 0 && strcmp(c, \"a\") != 0) { rt_failf(\"режим файла «%s»: напишите «читать», «писать» или «дописать»\", c, 0, 0); }\n  var o = rt_obj_new(rt_FileCls);\n  dict_set((o & LOW48)->fields, cstr(\"путь\"), p); dict_set((o & LOW48)->fields, cstr(\"режим\"), md);\n  return o;\n}\n// ----- шутки и прочее -----\nfn plantain_ok(v) { return ISNIL(v) || (isnum(v) && (fne(v, v) || feq(v, 1e400) || feq(v, -1e400))); }\nfn b_prilozhit_podorozhnik(F, self, argc, argv) { var v = A0(argc, argv); if (plantain_ok(v)) { return cstr(\"Да вроде работает\"); } return v; }\nfn rt_avos_msg() { rt_say(\"Штатный режим, расходимся\"); return 0; }\nfn rt_feature_show(e) {\n  var b = sb_new();\n  if (rt_color) { sb_cs(b, \"\\e[32m\"); } else { sb_cs(b, \"✔ \"); }\n  if (rt_L) { var nb[4]; snprintf(nb, 30, \"Строка %d: \", rt_L); sb_cs(b, nb); }\n  sb_v(b, rt_errtext(e)); sb_cs(b, \" — Фича активирована\");\n  if (rt_color) { sb_cs(b, \"\\e[0m\"); }\n  out_write(b[0], b[1]); out_write(\"\\n\", 1); sb_free(b);\n  return 0;\n}\nfn b_sdelat_vid(F, self, argc, argv) {\n  var f = A0(argc, argv);\n  if (f == UNDEF) { rt_feature = 1; return NUL; }\n  if (!is_t(f, T_FN)) { rt_fail(\"в «сделать_вид_что_так_и_задумано» можно передать функцию или ничего\"); }\n  var d = rt_depth; var r = NUL;\n  try { r = rt_callv(f, 0, 0); } catch { rt_depth = d; rt_feature_show(rt_exc); r = NUL; }\n  return r;\n}\nfn rt_integral(f, a, b, n, h) {\n  if (!is_t(f, T_FN)) { rt_fail(\"интегрировать можно только функцию\"); }\n  rt_num(a, \"начало отрезка\"); rt_num(b, \"конец отрезка\");\n  var N = 1000;\n  if (!ISNIL(n)) { N = f2i(js_round(rt_num(n, \"число шагов\"))); }\n  else if (!ISNIL(h)) { rt_num(h, \"шаг\"); if (fle(h, 0.0)) { rt_fail(\"шаг интеграла должен быть больше нуля\"); } N = f2i(js_round(fdiv(fsub(b, a) & 0x7FFFFFFFFFFFFFFF, h))); }\n  if (N < 2) { N = 2; }\n  if (N % 2) { N += 1; }\n  if (N > 10000000) { rt_fail(\"слишком много шагов в интеграле (больше 10 000 000)\"); }\n  var dx = fdiv(fsub(b, a), i2f(N)); var sum = 0.0; var i = 0;\n  while (i <= N) {\n    var y = call1(f, fadd(a, fmul(i2f(i), dx)));\n    if (!isnum(y)) { rt_failf(\"под интегралом должно получаться число, а получено: %s\", cshow(y), 0, 0); }\n    if (i == 0 || i == N) { sum = fadd(sum, y); } else if (i % 2) { sum = fadd(sum, fmul(4.0, y)); } else { sum = fadd(sum, fmul(2.0, y)); }\n    i += 1;\n  }\n  var r = fdiv(fmul(sum, dx), 3.0);\n  if (fne(r, r) || feq(r, 1e400) || feq(r, -1e400)) { return r; }\n  var buf[8]; snprintf(buf, 60, \"%.11e\", F(r)); return strtod(buf, 0);\n}\nfn b_integral(F, self, argc, argv) { return rt_integral(A0(argc, argv), A1(argc, argv), A2(argc, argv), ARG(argc, argv, 3), NUL); }\nfn b_koroche(F, self, argc, argv) {\n  var s = rt_show(A0(argc, argv)); var nv = A1(argc, argv); var k = 40;\n  if (nv != UNDEF) { k = f2i(ffloor(rt_num(nv, \"длина\"))); if (k < 1) { k = 1; } }\n  var cl = (s & LOW48)->clen; if (cl <= k) { return s; }\n  var m = k - 1; if (m < 1) { m = 1; }\n  return rt_plus(str_sub(s, 0, m), cstr(\"…\"));\n}\nfn b_bryuki(F, self, argc, argv) {\n  var v = A0(argc, argv);\n  if (ISNIL(v)) { return cstr(\"элегантные шорты\"); }\n  if (isnum(v)) { return rt_show(v); }\n  if (v == TRUEV) { return 1.0; } if (v == FALSEV) { return 0.0; }\n  if (is_t(v, T_STR)) {\n    var t = str_trim(v, 1, 1); var n = (t & LOW48)->blen;\n    if (n) { var buf = xmalloc(n + 1); memcpy(buf, S(t), n + 1); var i = 0; while (i < n) { if (ld8(buf + i) == ',') { st8(buf + i, '.'); break; } i += 1; } var r = parse_js_number(buf, n); free(buf); if (r != UNDEF) { return r; } }\n    return rt_iter(v);\n  }\n  if (is_t(v, T_LIST)) { return list_join(v, UNDEF); }\n  return rt_show(v);\n}\nfn b_cigel(F, self, argc, argv) { rt_fast = 1; return NUL; }\nfn b_mielofon(F, self, argc, argv) {\n  var v = A0(argc, argv); var m = dict_new(0); var i = 0;\n  if (is_t(v, T_DICT)) { while (i < dict_n(v)) { var k = dict_k(v, i); if (k != UNDEF) { dict_set(m, k, dict_v(v, i)); } i += 1; } }\n  else if (is_t(v, T_OBJ)) { var f = (v & LOW48)->fields; while (i < dict_n(f)) { var k2 = dict_k(f, i); if (k2 != UNDEF && !is_t(dict_v(f, i), T_FN)) { dict_set(m, k2, dict_v(f, i)); } i += 1; } }\n  else { dict_set(m, rt_K[4], v); }\n  var b = sb_new(); sb_cs(b, \"Миелофон читает мысли («\"); sb_cs(b, type_name(v)); sb_cs(b, \"»):\"); var hdr = sb_done(b);\n  rt_say(S(hdr));\n  i = 0;\n  while (i < dict_n(m)) { var k3 = dict_k(m, i); if (k3 != UNDEF) { var b2 = sb_new(); sb_cs(b2, \"  \"); show_to(b2, k3, 0, 0); sb_cs(b2, \" = \"); show_to(b2, dict_v(m, i), 1, 0); var line = sb_done(b2); rt_say(S(line)); } i += 1; }\n  return m;\n}\nfn b_zamurovali(F, self, argc, argv) { var m = A0(argc, argv); var s = cstr(\"Замуровали, демоны!\"); if (m != UNDEF) { s = rt_plus(rt_plus(s, cstr(\" \")), rt_show(m)); } rt_throw(s); return 0; }\nfn b_smutnye(F, self, argc, argv) { var v = A0(argc, argv); var b = sb_new(); sb_cs(b, \"Меня терзают смутные сомнения: \"); show_to(b, v, 1, 0); sb_cs(b, \" (\"); sb_cs(b, type_name(v)); sb_cs(b, \")\"); sb_add(b, \"\", 0); err_cstr(b[0]); sb_free(b); return v; }\nfn b_kachel(F, self, argc, argv) { var a = rt_iter(A0(argc, argv)); var n = LEN(a); var i = n - 2; while (i >= 0) { list_push(a, ITEMS(a)[i]); i -= 1; } return a; }\nfn b_elektronik(F, self, argc, argv) { var f = A0(argc, argv); if (!is_t(f, T_FN)) { rt_fail(\"Электронику нужно поручить функцию\"); } var r = rt_callv(f, argc - 1, argv + 8); rt_say(\"Электроник сделал всё за Сыроежкина\"); return r; }\nfn b_nu_pogodi(F, self, argc, argv) { var ms = A0(argc, argv); if (ms == UNDEF) { ms = 1000.0; } var a[1]; a[0] = ms; return b_pauza(0, UNDEF, 1, a); }\nfn b_ressi(F, self, argc, argv) { var a = rt_iter(A0(argc, argv)); var x = A1(argc, argv); var i = 0; while (i < LEN(a)) { if (rt_eqb(ITEMS(a)[i], x)) { return i2f(i); } i += 1; } return -1.0; }\nfn b_peresekayutsya(F, self, argc, argv) {\n  var i = 0; while (i < 8) { rt_num(ARG(argc, argv, i), \"координата\"); i += 1; }\n  var x1 = argv[0]; var y1 = argv[1]; var w1 = argv[2]; var h1 = argv[3]; var x2 = argv[4]; var y2 = argv[5]; var w2 = argv[6]; var h2 = argv[7];\n  return BOOLV(flt(x1, fadd(x2, w2)) && flt(x2, fadd(x1, w1)) && flt(y1, fadd(y2, h2)) && flt(y2, fadd(y1, h1)));\n}\nfn b_net(F, self, argc, argv) { rt_fail(\"эта встроенная функция недоступна в нативной сборке\"); return 0; }\n\nfn regb(name, code) { var k = cstr(name); rt_tmp[6] = k; dict_set(rt_B, k, rt_fn(code, 0, name, 0, 99)); rt_tmp[6] = UNDEF; return 0; }\nfn rt_init() {\n  gc_root(rt_K, 16); gc_root(rt_M, 8); gc_root(rt_tmp, 16); gc_root(&rt_B, 1); gc_root(&rt_FileCls, 1);\n  rt_K[0] = cstr(\"строкой\"); rt_K[1] = cstr(\"создать\"); rt_K[2] = cstr(\"сообщение\"); rt_K[3] = cstr(\"длина\"); rt_K[4] = cstr(\"значение\"); rt_K[5] = cstr(\"Ошибка\");\n  init_methods();\n  rt_B = dict_new(0);\n  var fc = rt_class_new(cstr(\"файл\"), NUL); rt_FileCls = fc;\n  rt_class_add(fc, 0, cstr(\"прочитай\"), rt_fn(f_read, 0, \"прочитай\", 0, 99));\n  rt_class_add(fc, 0, cstr(\"запиши\"), rt_fn(f_write, 0, \"запиши\", 0, 99));\n  rt_class_add(fc, 0, cstr(\"допиши\"), rt_fn(f_append, 0, \"допиши\", 0, 99));\n  rt_class_add(fc, 0, cstr(\"закрой\"), rt_fn(f_close, 0, \"закрой\", 0, 99));\n  rt_class_add(fc, 0, cstr(\"закрыть\"), rt_fn(f_close, 0, \"закрыть\", 0, 99));\n  rt_class_add(fc, 0, cstr(\"войти\"), rt_fn(f_enter, 0, \"войти\", 0, 99));\n  rt_class_add(fc, 0, cstr(\"выйти\"), rt_fn(f_close, 0, \"выйти\", 0, 99));\n  rt_init_builtins();\n  return 0;\n}\n","core":"// Среда выполнения «Понятного» на «Низе»: значения, сборщик мусора, строки, списки, словари.\n// Значение — 64-битное слово (NaN-упаковка): число double как есть; остальное — с меткой в старших 16 битах.\nconst UNDEF = 0xFFF9000000000000;\nconst NUL = 0xFFF9000000000001;\nconst FALSEV = 0xFFF9000000000002;\nconst TRUEV = 0xFFF9000000000003;\nconst HEAPTAG = 0xFFFA000000000000;\nconst PTRTAG = 0xFFFB000000000000;\nconst LOW48 = 0x0000FFFFFFFFFFFF;\nconst NANV = 0x7FF8000000000000;\nconst T_UNDEF = 0; const T_NULL = 1; const T_BOOL = 2; const T_NUM = 3; const T_PTR = 4;\nconst T_STR = 5; const T_LIST = 6; const T_DICT = 7; const T_SET = 8; const T_FN = 9; const T_OBJ = 10; const T_CLASS = 11; const T_BOX = 12; const T_IFACE = 13; const T_BUF = 14;\nconst CELL = 96;\nconst CHUNK_CELLS = 43690;\nstruct Hd { hdr }\nstruct Str : Hd { blen, clen, shash, sp }\nstruct List : Hd { len, cap, items }\nstruct Dict : Hd { live, dn, dcap, hcap, ents, idx }\nstruct Fn : Hd { code, env, nenv, arity, fname, cptr, fself }\nstruct Cls : Hd { cname, parent, methods, getters, setters, statics, cinit, ctors, cifaces, cnative }\nstruct Obj : Hd { ocls, fields }\nstruct Box : Hd { bv }\nstruct Iface : Hd { iname, imethods }\nstruct Buf : Hd { bsize, bdata, bowned }\n\nextern malloc(i) -> i;\nextern calloc(i, i) -> i;\nextern realloc(i, i) -> i;\nextern free(i) -> v;\nextern memcpy(i, i, i) -> i;\nextern memmove(i, i, i) -> i;\nextern memcmp(i, i, i) -> i32;\nextern memset(i, i, i) -> i;\nextern strlen(i) -> i;\nextern strcmp(i, i) -> i32;\nextern strncmp(i, i, i) -> i32;\nextern strtod(i, i) -> f;\nextern exit(i) -> v;\n@linux extern snprintf(i, i, i, ...) -> i32;\n@windows extern snprintf(i, i, i, ...) -> i32 from \"c\" as \"_snprintf\";\n\nglobal rt_handler;\nglobal rt_exc;\nglobal rt_L;\nglobal rt_mute;\nglobal rt_depth;\nglobal rt_fast;\nglobal rt_feature;\nglobal rt_color;\nglobal rt_tmp[16];\n\ninline fn isnum(v) { return (v >>> 48) < 0xFFF9; }\ninline fn isheap(v) { return (v >>> 48) == 0xFFFA; }\ninline fn P(v) { return v & LOW48; }\ninline fn HV(p) { return p | HEAPTAG; }\ninline fn BOOLV(b) { return FALSEV + (b != 0); }\ninline fn ISNIL(v) { return v == UNDEF || v == NUL; }\nfn vtype(v) {\n  var top = v >>> 48;\n  if (top < 0xFFF9) { return T_NUM; }\n  if (top == 0xFFFA) { return ld8(v & LOW48); }\n  if (v == UNDEF) { return T_UNDEF; }\n  if (v == NUL) { return T_NULL; }\n  if (top == 0xFFFB) { return T_PTR; }\n  return T_BOOL;\n}\ninline fn is_t(v, t) { return isheap(v) && ld8(v & LOW48) == t; }\nfn xmalloc(n) { if (n < 8) { n = 8; } var p = malloc(n); if (p == 0) { oom(); } return p; }\nfn xrealloc(p, n) { if (n < 8) { n = 8; } var q = realloc(p, n); if (q == 0) { oom(); } return q; }\nfn oom() { err_cstr(\"Ошибка. Не хватает памяти\"); exit(1); return 0; }\n\n// ===================== Сборщик мусора =====================\nglobal gc_chunks[512];\nglobal gc_nchunks;\nglobal gc_free;\nglobal gc_since;\nglobal gc_threshold = 100000;\nglobal gc_total;\nglobal gc_lo = 0x7FFFFFFFFFFFFFFF;\nglobal gc_hi;\nglobal gc_bottom;\nglobal gc_roots[256];\nglobal gc_nroots;\nglobal gc_mstack;\nglobal gc_msp;\nglobal gc_mcap;\nglobal gc_off;\n\nfn gc_root(p, n) { if (gc_nroots < 128) { gc_roots[2 * gc_nroots] = p; gc_roots[2 * gc_nroots + 1] = n; gc_nroots += 1; } return 0; }\nfn gc_add_chunk() {\n  var n = CHUNK_CELLS;\n  var base = calloc(n, CELL);\n  if (base == 0 || gc_nchunks >= 512) { oom(); }\n  gc_chunks[gc_nchunks] = base; gc_nchunks += 1;\n  if (base < gc_lo) { gc_lo = base; }\n  if (base + n * CELL > gc_hi) { gc_hi = base + n * CELL; }\n  var i = n - 1;\n  while (i >= 0) { var c = base + i * CELL; st(c + 8, gc_free); gc_free = c; i -= 1; }\n  gc_total += n;\n  return 0;\n}\nfn gc_push(p) {\n  if (ld8(p + 1)) { return 0; }\n  st8(p + 1, 1);\n  if (gc_msp == gc_mcap) { if (gc_mcap == 0) { gc_mcap = 4096; } else { gc_mcap = gc_mcap * 2; } gc_mstack = xrealloc(gc_mstack, gc_mcap * 8); }\n  gc_mstack[gc_msp] = p; gc_msp += 1;\n  return 0;\n}\nfn gc_mark(v) { if ((v >>> 48) == 0xFFFA) { var p = v & LOW48; if (p) { gc_push(p); } } return 0; }\nfn gc_scan_word(w) {\n  if ((w >>> 48) == 0xFFFA) { w = w & LOW48; }\n  if (w < gc_lo || w >= gc_hi) { return 0; }\n  var i = 0;\n  while (i < gc_nchunks) {\n    var b = gc_chunks[i];\n    if (w >= b && w < b + CHUNK_CELLS * CELL) {\n      var c = b + ((w - b) / CELL) * CELL;\n      if (ld8(c)) { gc_push(c); }\n      return 0;\n    }\n    i += 1;\n  }\n  return 0;\n}\nfn gc_trace(p) {\n  var t = ld8(p);\n  var i = 0;\n  if (t == T_LIST) { var a = p->items; var n = p->len; while (i < n) { gc_mark(a[i]); i += 1; } return 0; }\n  if (t == T_DICT || t == T_SET) { var e = p->ents; var m = p->dn; while (i < m) { if (e[2 * i] != UNDEF) { gc_mark(e[2 * i]); gc_mark(e[2 * i + 1]); } i += 1; } return 0; }\n  if (t == T_FN) { var env = p->env; var k = p->nenv; while (i < k) { gc_mark(env[i]); i += 1; } gc_mark(p->fself); return 0; }\n  if (t == T_OBJ) { gc_mark(p->ocls); gc_mark(p->fields); return 0; }\n  if (t == T_CLASS) { gc_mark(p->cname); gc_mark(p->parent); gc_mark(p->methods); gc_mark(p->getters); gc_mark(p->setters); gc_mark(p->statics); gc_mark(p->cinit); gc_mark(p->ctors); gc_mark(p->cifaces); gc_mark(p->cnative); return 0; }\n  if (t == T_BOX) { gc_mark(p->bv); return 0; }\n  if (t == T_IFACE) { gc_mark(p->iname); gc_mark(p->imethods); return 0; }\n  return 0;\n}\nfn gc_finalize(p) {\n  var t = ld8(p);\n  if (t == T_STR) { free(p->sp); return 0; }\n  if (t == T_LIST) { free(p->items); return 0; }\n  if (t == T_DICT || t == T_SET) { free(p->ents); free(p->idx); return 0; }\n  if (t == T_FN) { if (p->env) { free(p->env); } return 0; }\n  if (t == T_BUF) { if (p->bowned) { free(p->bdata); } return 0; }\n  return 0;\n}\nfn gc_collect() {\n  gc_msp = 0;\n  var sp = getsp();\n  while (sp < gc_bottom) { gc_scan_word(ld(sp)); sp += 8; }\n  var r = 0;\n  while (r < gc_nroots) { var base = gc_roots[2 * r]; var n = gc_roots[2 * r + 1]; var j = 0; while (j < n) { gc_mark(base[j]); j += 1; } r += 1; }\n  gc_mark(rt_exc);\n  var k = 0; while (k < 16) { gc_mark(rt_tmp[k]); k += 1; }\n  while (gc_msp) { gc_msp -= 1; gc_trace(gc_mstack[gc_msp]); }\n  var live = 0;\n  var i = 0;\n  while (i < gc_nchunks) {\n    var b = gc_chunks[i];\n    var c = 0;\n    while (c < CHUNK_CELLS) {\n      var h = b + c * CELL;\n      if (ld8(h)) {\n        if (ld8(h + 1)) { st8(h + 1, 0); live += 1; }\n        else { gc_finalize(h); memset(h, 0, CELL); st(h + 8, gc_free); gc_free = h; }\n      }\n      c += 1;\n    }\n    i += 1;\n  }\n  gc_since = 0;\n  gc_threshold = live; if (gc_threshold < 100000) { gc_threshold = 100000; }\n  if (gc_total - live < gc_total / 4) { gc_add_chunk(); }\n  return 0;\n}\nfn gc_alloc(t) {\n  if (gc_since >= gc_threshold && gc_off == 0) { gc_collect(); }\n  if (gc_free == 0) { gc_add_chunk(); }\n  var c = gc_free;\n  gc_free = ld(c + 8);\n  memset(c, 0, CELL);\n  st8(c, t);\n  gc_since += 1;\n  return c;\n}\n\n// ===================== Исключения =====================\nfn rt_throw(v) {\n  rt_exc = v;\n  if (rt_handler == 0) { rt_uncaught(); }\n  throw_unwind();\n  return 0;\n}\nfn rt_fail(cmsg) { rt_throw(cstr(cmsg)); return 0; }\nglobal fbuf[128];\nfn rt_failf(fmt, a, b, c) { snprintf(fbuf, 1000, fmt, a, b, c); st8(fbuf + 1000, 0); rt_fail(fbuf); return 0; }\nfn rt_enter() { rt_depth += 1; if (rt_depth > 20000) { rt_depth -= 50; rt_fail(\"слишком глубокая рекурсия — функция вызывает себя слишком много раз\"); } return 0; }\n\n// ===================== Строки =====================\nfn utf8_count(s, n) { var c = 0; var i = 0; while (i < n) { if ((ld8(s + i) & 0xC0) != 0x80) { c += 1; } i += 1; } return c; }\nfn str_own(s, blen) {\n  if (blen > 100000000) { free(s); rt_fail(\"слишком длинная строка (больше 100 миллионов символов)\"); }\n  var p = gc_alloc(T_STR);\n  p->sp = s; p->blen = blen; p->clen = utf8_count(s, blen);\n  return HV(p);\n}\nfn strn(s, blen) {\n  if (blen > 100000000) { rt_fail(\"слишком длинная строка (больше 100 миллионов символов)\"); }\n  var b = xmalloc(blen + 1); memcpy(b, s, blen); st8(b + blen, 0);\n  return str_own(b, blen);\n}\nfn cstr(s) { return strn(s, strlen(s)); }\ninline fn S(v) { return (v & LOW48)->sp; }\nfn str_hash(p) {\n  if (p->shash) { return p->shash; }\n  var h = 2166136261; var s = p->sp; var n = p->blen; var i = 0;\n  while (i < n) { h = ((h ^ ld8(s + i)) * 16777619) & 0xFFFFFFFF; i += 1; }\n  if (h == 0) { h = 1; }\n  p->shash = h; return h;\n}\nfn str_eq(a, b) { if (a == b) { return 1; } var x = a & LOW48; var y = b & LOW48; if (x->blen != y->blen) { return 0; } return memcmp(x->sp, y->sp, x->blen) == 0; }\nfn str_eqc(v, c) { return is_t(v, T_STR) && strcmp(S(v), c) == 0; }\n// построитель строк: структура в памяти [s, n, cap]\nfn sb_new() { var b = xmalloc(24); b[0] = 0; b[1] = 0; b[2] = 0; return b; }\nfn sb_add(b, s, n) {\n  if (b[1] + n + 1 > b[2]) { var c = (b[1] + n + 1) * 2; if (c < 32) { c = 32; } b[2] = c; b[0] = xrealloc(b[0], c); }\n  memcpy(b[0] + b[1], s, n); b[1] = b[1] + n; st8(b[0] + b[1], 0);\n  return 0;\n}\nfn sb_cs(b, s) { return sb_add(b, s, strlen(s)); }\nfn sb_byte(b, c) { if (b[1] + 2 > b[2]) { sb_add(b, \"\", 0); var cc = (b[1] + 2) * 2; if (cc < 32) { cc = 32; } b[2] = cc; b[0] = xrealloc(b[0], cc); } st8(b[0] + b[1], c); b[1] = b[1] + 1; st8(b[0] + b[1], 0); return 0; }\nfn sb_v(b, v) { var p = v & LOW48; return sb_add(b, p->sp, p->blen); }\nfn sb_done(b) {\n  var s = b[0]; var n = b[1]; free(b);\n  if (s == 0) { return strn(\"\", 0); }\n  return str_own(s, n);\n}\nfn sb_free(b) { if (b[0]) { free(b[0]); } free(b); return 0; }\n// декодирование UTF-8: возвращает длину, код пишет в out[0]\nfn utf8_dec(s, n, i, out) {\n  var c = ld8(s + i);\n  if (c < 0x80) { out[0] = c; return 1; }\n  var len = 1;\n  if (c >= 0xF0) { len = 4; } else if (c >= 0xE0) { len = 3; } else if (c >= 0xC0) { len = 2; }\n  if (len == 1 || i + len > n) { out[0] = 0xFFFD; return 1; }\n  var r = c & 0x07; if (len == 2) { r = c & 0x1F; } if (len == 3) { r = c & 0x0F; }\n  var k = 1; while (k < len) { r = (r << 6) | (ld8(s + i + k) & 0x3F); k += 1; }\n  out[0] = r; return len;\n}\nfn utf8_enc(cp, o) {\n  if (cp < 0x80) { st8(o, cp); return 1; }\n  if (cp < 0x800) { st8(o, 0xC0 | (cp >> 6)); st8(o + 1, 0x80 | (cp & 0x3F)); return 2; }\n  if (cp < 0x10000) { st8(o, 0xE0 | (cp >> 12)); st8(o + 1, 0x80 | ((cp >> 6) & 0x3F)); st8(o + 2, 0x80 | (cp & 0x3F)); return 3; }\n  st8(o, 0xF0 | (cp >> 18)); st8(o + 1, 0x80 | ((cp >> 12) & 0x3F)); st8(o + 2, 0x80 | ((cp >> 6) & 0x3F)); st8(o + 3, 0x80 | (cp & 0x3F)); return 4;\n}\nfn str_off(p, ci) {\n  if (p->blen == p->clen) { if (ci < p->blen) { return ci; } return p->blen; }\n  var c = 0; var i = 0; var s = p->sp; var n = p->blen;\n  while (i < n) { if ((ld8(s + i) & 0xC0) != 0x80) { if (c == ci) { return i; } c += 1; } i += 1; }\n  return n;\n}\nfn str_sub(v, a, b) {\n  var p = v & LOW48;\n  if (a < 0) { a = 0; } if (b > p->clen) { b = p->clen; } if (b < a) { b = a; }\n  var oa = str_off(p, a); var ob = str_off(p, b);\n  return strn(p->sp + oa, ob - oa);\n}\n\n// ===================== Числа → текст (как в JavaScript) =====================\nglobal nbuf[8];\nfn js_num(x, out) {\n  if (fne(x, x)) { memcpy(out, \"NaN\", 4); return 0; }\n  if (feq(x, 0.0)) { memcpy(out, \"0\", 2); return 0; }\n  if (feq(x, 1e400)) { memcpy(out, \"Infinity\", 9); return 0; }\n  if (feq(x, -1e400)) { memcpy(out, \"-Infinity\", 10); return 0; }\n  if (feq(ftrunc(x), x) && flt(x, 1e15) && fgt(x, -1e15)) {\n    var iv = f2i(x); var o2 = out; if (iv < 0) { st8(o2, '-'); o2 += 1; iv = -iv; }\n    var tmpd[3]; var k = 0; while (iv > 0) { st8(tmpd + k, '0' + iv % 10); iv = iv / 10; k += 1; }\n    while (k > 0) { k -= 1; st8(o2, ld8(tmpd + k)); o2 += 1; } st8(o2, 0); return 0;\n  }\n  var buf[8];\n  var p = 1;\n  while (p <= 17) { snprintf(buf, 60, \"%.*e\", p - 1, F(x)); if (feq(strtod(buf, 0), x)) { break; } p += 1; }\n  var digits[4]; var nd = 0; var neg = 0; var q = buf;\n  if (ld8(q) == '-') { neg = 1; q += 1; }\n  while (ld8(q) && ld8(q) != 'e') { var ch = ld8(q); if (ch >= '0' && ch <= '9') { st8(digits + nd, ch); nd += 1; } q += 1; }\n  while (nd > 1 && ld8(digits + nd - 1) == '0') { nd -= 1; }\n  // показатель\n  q += 1; var esign = 1; if (ld8(q) == '-') { esign = -1; q += 1; } else if (ld8(q) == '+') { q += 1; }\n  var e = 0; while (ld8(q) >= '0' && ld8(q) <= '9') { e = e * 10 + ld8(q) - '0'; q += 1; }\n  e = e * esign;\n  var n = e + 1; var o = out; var i = 0;\n  if (neg) { st8(o, '-'); o += 1; }\n  if (nd <= n && n <= 21) { memcpy(o, digits, nd); o += nd; i = 0; while (i < n - nd) { st8(o, '0'); o += 1; i += 1; } st8(o, 0); return 0; }\n  if (0 < n && n <= 21) { memcpy(o, digits, n); o += n; st8(o, '.'); o += 1; memcpy(o, digits + n, nd - n); o += nd - n; st8(o, 0); return 0; }\n  if (-6 < n && n <= 0) { st8(o, '0'); st8(o + 1, '.'); o += 2; i = 0; while (i < -n) { st8(o, '0'); o += 1; i += 1; } memcpy(o, digits, nd); o += nd; st8(o, 0); return 0; }\n  st8(o, ld8(digits)); o += 1;\n  if (nd > 1) { st8(o, '.'); o += 1; memcpy(o, digits + 1, nd - 1); o += nd - 1; }\n  var ex = n - 1; var sg = '+'; if (ex < 0) { sg = '-'; ex = -ex; }\n  snprintf(o, 16, \"e%c%d\", sg, ex);\n  return 0;\n}\nfn js_round(x) {\n  if (fne(x, x) || feq(x, 1e400) || feq(x, -1e400)) { return x; }\n  var r = ffloor(x);\n  if (fge(fsub(x, r), 0.5)) { r = fadd(r, 1.0); }\n  if (feq(r, 0.0) && flt(x, 0.0)) { return -0.0; }\n  return r;\n}\nfn fmt_num(n, out) {\n  if (fne(n, n)) { memcpy(out, \"не число\", 16); return 0; }\n  if (feq(n, 1e400)) { memcpy(out, \"бесконечность\", 27); return 0; }\n  if (feq(n, -1e400)) { memcpy(out, \"-бесконечность\", 28); return 0; }\n  var r = fdiv(js_round(fmul(n, 1e10)), 1e10);\n  js_num(r, out);\n  var c = out; while (ld8(c)) { if (ld8(c) == '.') { st8(c, ','); break; } c += 1; }\n  return 0;\n}\n\n// ===================== Списки =====================\nfn list_new(cap) { if (cap < 4) { cap = 4; } var p = gc_alloc(T_LIST); p->items = xmalloc(cap * 8); p->cap = cap; p->len = 0; return HV(p); }\nfn list_push(lv, x) {\n  var l = lv & LOW48;\n  if (l->len == l->cap) { if (l->len > 10000000) { rt_fail(\"слишком длинный список (больше 10 миллионов элементов)\"); } l->cap = l->cap * 2; l->items = xrealloc(l->items, l->cap * 8); }\n  var a = l->items; a[l->len] = x; l->len = l->len + 1;\n  return 0;\n}\nfn rt_list(n, items) { var l = list_new(n); var p = l & LOW48; memcpy(p->items, items, n * 8); p->len = n; return l; }\ninline fn LEN(v) { return (v & LOW48)->len; }\ninline fn ITEMS(v) { return (v & LOW48)->items; }\n\n// ===================== Словари и множества =====================\nfn dict_new(set) {\n  var t = T_DICT; if (set) { t = T_SET; }\n  var p = gc_alloc(t);\n  p->dcap = 8; p->ents = xmalloc(16 * 8); p->hcap = 16; p->idx = xmalloc(16 * 8);\n  var i = 0; while (i < 16) { p->idx[i] = -1; i += 1; }\n  return HV(p);\n}\nfn key_hash(k) {\n  if (isnum(k)) { if (feq(k, 0.0)) { return 0; } if (fne(k, k)) { return 7; } return ((k ^ (k >>> 32)) * 2654435761) & 0x7FFFFFFF; }\n  if (is_t(k, T_STR)) { return str_hash(k & LOW48); }\n  return ((k >>> 4) * 2654435761) & 0x7FFFFFFF;\n}\nfn key_eq(a, b) {\n  if (a == b) { return 1; }\n  if (isnum(a)) { return isnum(b) && (feq(a, b) || (fne(a, a) && fne(b, b))); }\n  if (is_t(a, T_STR) && is_t(b, T_STR)) { return str_eq(a, b); }\n  return 0;\n}\nfn dict_find(p, k) {\n  var h = key_hash(k); var m = p->hcap - 1; var idx = p->idx; var e = p->ents;\n  var i = h & m;\n  while (1) {\n    var j = idx[i];\n    if (j == -1) { return -1; }\n    if (j >= 0) { if (key_eq(e[2 * j], k)) { return j; } }\n    i = (i + 1) & m;\n  }\n  return -1;\n}\nfn dict_rehash(p) {\n  var e = p->ents; var w = 0; var i = 0; var n = p->dn;\n  while (i < n) { if (e[2 * i] != UNDEF) { e[2 * w] = e[2 * i]; e[2 * w + 1] = e[2 * i + 1]; w += 1; } i += 1; }\n  p->dn = w;\n  while (p->hcap < (w + 1) * 2) { p->hcap = p->hcap * 2; }\n  p->idx = xrealloc(p->idx, p->hcap * 8);\n  var idx = p->idx; var m = p->hcap - 1;\n  i = 0; while (i < p->hcap) { idx[i] = -1; i += 1; }\n  var j = 0;\n  while (j < w) { var s = key_hash(e[2 * j]) & m; while (idx[s] != -1) { s = (s + 1) & m; } idx[s] = j; j += 1; }\n  return 0;\n}\nfn dict_set(dv, k, v) {\n  var p = dv & LOW48;\n  var j = dict_find(p, k);\n  if (j >= 0) { p->ents[2 * j + 1] = v; return 0; }\n  if (p->dn == p->dcap) {\n    if (p->live < p->dn / 2) { dict_rehash(p); }\n    if (p->dn == p->dcap) { p->dcap = p->dcap * 2; p->ents = xrealloc(p->ents, p->dcap * 16); }\n  }\n  if ((p->dn + 1) * 2 > p->hcap) { p->hcap = p->hcap * 2; dict_rehash(p); }\n  var e = p->ents; e[2 * p->dn] = k; e[2 * p->dn + 1] = v;\n  var m = p->hcap - 1; var s = key_hash(k) & m; var idx = p->idx;\n  while (idx[s] >= 0) { s = (s + 1) & m; }\n  idx[s] = p->dn; p->dn = p->dn + 1; p->live = p->live + 1;\n  return 0;\n}\n// возвращает значение или UNDEF, если ключа нет\nfn dict_get(dv, k) { var p = dv & LOW48; var j = dict_find(p, k); if (j < 0) { return UNDEF; } return p->ents[2 * j + 1]; }\nfn dict_has(dv, k) { return dict_find(dv & LOW48, k) >= 0; }\nfn dict_del(dv, k) {\n  var p = dv & LOW48; var j = dict_find(p, k); if (j < 0) { return UNDEF; }\n  var e = p->ents; var old = e[2 * j + 1];\n  var m = p->hcap - 1; var s = key_hash(k) & m; var idx = p->idx;\n  while (1) { if (idx[s] == j) { idx[s] = -2; break; } s = (s + 1) & m; }\n  e[2 * j] = UNDEF; e[2 * j + 1] = UNDEF; p->live = p->live - 1;\n  return old;\n}\nfn dict_clear(dv) { var p = dv & LOW48; p->dn = 0; p->live = 0; var i = 0; while (i < p->hcap) { p->idx[i] = -1; i += 1; } return 0; }\nfn dict_live(dv) { return (dv & LOW48)->live; }\n// перебор: dict_n — число слотов, dict_k(i)/dict_v(i); пропуск UNDEF ключей\nfn dict_n(dv) { return (dv & LOW48)->dn; }\nfn dict_k(dv, i) { return (dv & LOW48)->ents[2 * i]; }\nfn dict_v(dv, i) { return (dv & LOW48)->ents[2 * i + 1]; }\nfn rt_box(v) { var p = gc_alloc(T_BOX); p->bv = v; return HV(p); }\nfn rt_fn(code, nenv, name, min, max) {\n  var p = gc_alloc(T_FN);\n  p->code = code; p->nenv = nenv; p->fname = name; p->arity = min | (max << 16); p->fself = UNDEF;\n  if (nenv) { p->env = calloc(nenv, 8); }\n  return HV(p);\n}\ninline fn ENV(f) { return (f & LOW48)->env; }\n","extras":"// Дополнительные функции среды, которые вызывает переводчик.\nglobal rt_ErrCls;\nfn err_init(F, self, argc, argv) { rt_set(self, rt_K[2], cstr(\"ошибка\")); return NUL; }\nfn err_create(F, self, argc, argv) { if (argc > 0 && argv[0] != UNDEF) { rt_set(self, rt_K[2], argv[0]); } return NUL; }\nfn err_str(F, self, argc, argv) { return rt_show(rt_get(self, rt_K[2])); }\nfn rt_err_class() {\n  if (rt_ErrCls) { return rt_ErrCls; }\n  gc_root(&rt_ErrCls, 1);\n  var c = rt_class_new(rt_K[5], NUL); rt_ErrCls = c;\n  rt_class_init(c, rt_fn(err_init, 0, \"__init\", 0, 99));\n  rt_class_add(c, 0, rt_K[1], rt_fn(err_create, 0, \"создать\", 0, 1));\n  rt_class_add(c, 0, rt_K[0], rt_fn(err_str, 0, \"строкой\", 0, 0));\n  st8((c & LOW48) + 3, ld8((c & LOW48) + 3) | 2);\n  return c;\n}\nfn rt_args_list() {\n  var l = list_new(4); rt_tmp[7] = l; var i = 1;\n  while (i < rt_argc) { list_push(l, cstr(rt_argv[i])); i += 1; }\n  rt_tmp[7] = UNDEF; return l;\n}\nfn mref_call(F, self, argc, argv) { var e = ENV(F); return rt_call(e[0], e[1], argc, argv); }\nfn rt_methodref(o, name) {\n  if (ISNIL(o)) { rt_fail(\"нельзя взять «::» у «ничего»\"); }\n  rt_tmp[8] = o; rt_tmp[9] = name;\n  var f = rt_fn(mref_call, 2, \"метод\", 0, 99); var e = ENV(f); e[0] = o; e[1] = name;\n  rt_tmp[8] = UNDEF; rt_tmp[9] = UNDEF; return f;\n}\nfn obj_has_m(o, name) { return is_t(o, T_OBJ) && is_t(cls_lookup((o & LOW48)->ocls, 0, cstr(name)), T_FN); }\nfn rt_with_enter(m) {\n  if (ISNIL(m)) { rt_fail(\"у «с … как» должно быть значение\"); }\n  if (obj_has_m(m, \"войти\")) { return rt_call(m, cstr(\"войти\"), 0, 0); }\n  if (obj_has_m(m, \"открыть\")) { return rt_call(m, cstr(\"открыть\"), 0, 0); }\n  return m;\n}\nfn rt_with_exit(m) {\n  if (ISNIL(m)) { return 0; }\n  if (obj_has_m(m, \"выйти\")) { rt_call(m, cstr(\"выйти\"), 0, 0); }\n  else if (obj_has_m(m, \"закрыть\")) { rt_call(m, cstr(\"закрыть\"), 0, 0); }\n  else if (obj_has_m(m, \"закрой\")) { rt_call(m, cstr(\"закрой\"), 0, 0); }\n  return 0;\n}\nfn rt_user_error(v) { rt_throw(v); return 0; }\nfn rt_this_ctor(self, argc, argv) {\n  if (is_t(self, T_OBJ)) {\n    var cc = (self & LOW48)->ocls;\n    while (is_t(cc, T_CLASS)) {\n      var cl = (cc & LOW48)->ctors;\n      if (is_t(cl, T_LIST) && LEN(cl) > 1) { return rt_callf(pick_ctor(cl, argc), self, argc, argv); }\n      cc = (cc & LOW48)->parent;\n    }\n  }\n  return rt_call(self, rt_K[1], argc, argv);\n}\n// ---- ссылки (&x, *п) ----\nglobal rt_RefCls;\nfn ref_f(r, i) { return dict_get((r & LOW48)->fields, i2f(i)); }\nfn rt_deref(r) {\n  if (!(is_t(r, T_OBJ) && (r & LOW48)->ocls == rt_RefCls)) { rt_failf(\"звёздочку «*» можно ставить только перед ссылкой (например: *п), а получено: %s\", type_name(r), 0, 0); }\n  var k = f2i(ref_f(r, 0)); var a = ref_f(r, 1);\n  if (k == 0) { return (a & LOW48)->bv; }\n  if (k == 1) { return ld(f2i(a)); }\n  if (k == 2) { return rt_idx(a, ref_f(r, 2)); }\n  return rt_get(a, ref_f(r, 2));\n}\nfn rt_deref_set(r, v) {\n  if (!(is_t(r, T_OBJ) && (r & LOW48)->ocls == rt_RefCls)) { rt_fail(\"присваивать через «*» можно только ссылке\"); }\n  var k = f2i(ref_f(r, 0)); var a = ref_f(r, 1);\n  if (k == 0) { (a & LOW48)->bv = v; } else if (k == 1) { st(f2i(a), v); } else if (k == 2) { rt_setidx(a, ref_f(r, 2), v); } else { rt_set(a, ref_f(r, 2), v); }\n  return v;\n}\nfn ref_getter(F, self, argc, argv) { return rt_deref(self); }\nfn ref_setter(F, self, argc, argv) { return rt_deref_set(self, A0(argc, argv)); }\nfn rt_ref(k, a, b) {\n  if (!rt_RefCls) {\n    gc_root(&rt_RefCls, 1);\n    var c = rt_class_new(cstr(\"ссылка\"), NUL); rt_RefCls = c;\n    rt_class_add(c, 1, cstr(\"значение\"), rt_fn(ref_getter, 0, \"значение\", 0, 0));\n    rt_class_add(c, 2, cstr(\"значение\"), rt_fn(ref_setter, 0, \"значение\", 1, 1));\n  }\n  var o = rt_obj_new(rt_RefCls); var f = (o & LOW48)->fields;\n  dict_set(f, 0.0, i2f(k)); dict_set(f, 1.0, a); dict_set(f, 2.0, b);\n  return o;\n}\nfn is_ref(v) { return rt_RefCls && is_t(v, T_OBJ) && (v & LOW48)->ocls == rt_RefCls; }\n// ---- задачи (асинхронные функции и потоки выполняются сразу) ----\nglobal rt_TaskCls;\nfn rt_task_call(code, F, self, argc, argv) {\n  if (!rt_TaskCls) { gc_root(&rt_TaskCls, 1); rt_TaskCls = rt_class_new(cstr(\"задача\"), NUL); }\n  var d = rt_depth; var v = NUL; var e = UNDEF;\n  try { v = callptr(code, F, self, argc, argv); } catch { rt_depth = d; e = rt_exc; }\n  var o = rt_obj_new(rt_TaskCls); var f = (o & LOW48)->fields;\n  dict_set(f, 0.0, v); dict_set(f, 1.0, e);\n  return o;\n}\nfn rt_await(v) {\n  if (rt_TaskCls && is_t(v, T_OBJ) && (v & LOW48)->ocls == rt_TaskCls) {\n    var f = (v & LOW48)->fields; var e = dict_get(f, 1.0);\n    if (e != UNDEF) { rt_throw(e); }\n    return dict_get(f, 0.0);\n  }\n  return v;\n}\n// ---- ленивые переменные ----\nfn rt_lazy(f) { var l = list_new(3); list_push(l, FALSEV); list_push(l, NUL); list_push(l, f); return l; }\nfn rt_force(l) {\n  var it = ITEMS(l);\n  if (it[0] == FALSEV) { var v = rt_callv(it[2], 0, 0); it = ITEMS(l); it[1] = v; it[0] = TRUEV; }\n  return ITEMS(l)[1];\n}\n","ffi":"// Вызов функций из .so / .dll (FFI), буферы и указатели.\nextern strnlen(i, i) -> i;\n@linux extern dlopen(i, i) -> i from \"dl\";\n@linux extern dlsym(i, i) -> i from \"dl\";\n@windows extern LoadLibraryW(i) -> i from \"kernel32\";\n@windows extern GetProcAddress(i, i) -> i from \"kernel32\";\nconst K_I8 = 1; const K_U8 = 2; const K_I16 = 3; const K_U16 = 4; const K_I32 = 5; const K_U32 = 6; const K_I64 = 7; const K_U64 = 8;\nconst K_F32 = 9; const K_F64 = 10; const K_PTR = 11; const K_STR = 12; const K_VOID = 13; const K_BOOL = 14;\nfn ptrv(p) { if (p == 0) { return NUL; } return PTRTAG | (p & LOW48); }\nfn os_dlopen(name) {\n  if (WINDOWS) { var w = wpath(name); var h = LoadLibraryW(w); free(w); return h; }\n  return dlopen(name, 2);\n}\nfn os_dlsym(h, name) { if (WINDOWS) { return GetProcAddress(h, name); } return dlsym(h, name); }\nfn b_biblioteka(F, self, argc, argv) {\n  var v = A0(argc, argv); var l = v;\n  if (is_t(v, T_STR)) { l = rt_list(1, argv); }\n  if (!is_t(l, T_LIST)) { rt_fail(\"«библиотека» ждёт имя файла библиотеки или список имён\"); }\n  var i = 0;\n  while (i < LEN(l)) { var nm = ITEMS(l)[i]; need_str(nm, \"имя библиотеки\"); var h = os_dlopen(S(nm)); if (h) { return ptrv(h); } i += 1; }\n  rt_failf(\"не удалось загрузить библиотеку «%s» — установите её в систему\", cshow(ITEMS(l)[0]), 0, 0);\n  return NUL;\n}\nfn ffi_kind(s, n) {\n  if (n == 0) { return 0; }\n  if (n == 2 && memcmp(s, \"i8\", 2) == 0) { return K_I8; } if (n == 2 && memcmp(s, \"u8\", 2) == 0) { return K_U8; }\n  if (n == 3 && memcmp(s, \"i16\", 3) == 0) { return K_I16; } if (n == 3 && memcmp(s, \"u16\", 3) == 0) { return K_U16; }\n  if (n == 3 && memcmp(s, \"i32\", 3) == 0) { return K_I32; } if (n == 3 && memcmp(s, \"u32\", 3) == 0) { return K_U32; }\n  if (n == 3 && memcmp(s, \"int\", 3) == 0) { return K_I32; }\n  if (n == 3 && memcmp(s, \"i64\", 3) == 0) { return K_I64; } if (n == 3 && memcmp(s, \"u64\", 3) == 0) { return K_U64; }\n  if (n == 3 && memcmp(s, \"f32\", 3) == 0) { return K_F32; } if (n == 3 && memcmp(s, \"f64\", 3) == 0) { return K_F64; }\n  if (n == 5 && memcmp(s, \"float\", 5) == 0) { return K_F32; } if (n == 6 && memcmp(s, \"double\", 6) == 0) { return K_F64; }\n  if (n == 3 && memcmp(s, \"ptr\", 3) == 0) { return K_PTR; } if (n == 3 && memcmp(s, \"str\", 3) == 0) { return K_STR; }\n  if (n == 1 && ld8(s) == 'v') { return K_VOID; }\n  if (n == 4 && memcmp(s, \"void\", 4) == 0) { return K_VOID; } if (n == 4 && memcmp(s, \"bool\", 4) == 0) { return K_BOOL; }\n  return -1;\n}\n// сигнатура \"i32(ptr, f32)\" → буфер [ret, n, k0...]\nfn ffi_sig(sv) {\n  var s = S(sv); var n = (sv & LOW48)->blen;\n  var k = xmalloc(8 * 40); var i = 0; var st = 0; var cnt = 0;\n  while (i < n && ld8(s + i) != '(') { i += 1; }\n  if (i >= n) { rt_failf(\"неправильная сигнатура «%s»: нужно так: \\\"i32(ptr, f32)\\\"\", s, 0, 0); }\n  var e = i; while (e > 0 && ld8(s + e - 1) == ' ') { e -= 1; }\n  var r = ffi_kind(s, e); if (e == 0) { r = K_VOID; }\n  if (r < 0) { rt_failf(\"неизвестный тип в сигнатуре «%s»\", s, 0, 0); }\n  k[0] = r; i += 1;\n  while (i < n) {\n    while (i < n && ld8(s + i) == ' ') { i += 1; }\n    st = i; while (i < n && ld8(s + i) != ',' && ld8(s + i) != ')' && ld8(s + i) != ' ') { i += 1; }\n    var t = ffi_kind(s + st, i - st);\n    while (i < n && ld8(s + i) == ' ') { i += 1; }\n    if (t > 0) { if (cnt >= 38 || t == K_VOID) { rt_failf(\"неправильная сигнатура «%s»\", s, 0, 0); } k[2 + cnt] = t; cnt += 1; }\n    else if (t < 0) { rt_failf(\"неизвестный тип в сигнатуре «%s»\", s, 0, 0); }\n    if (i < n && ld8(s + i) == ')') { break; }\n    i += 1;\n  }\n  k[1] = cnt;\n  return k;\n}\nfn ffi_arg_int(v, k) {\n  if (isnum(v)) { if (fne(v, v)) { return 0; } if (fge(v, 9.2e18)) { return 0x7FFFFFFFFFFFFFFF; } if (fge(v, 0.0)) { return f2i(ftrunc(v)); } return f2i(ftrunc(v)); }\n  if (v == TRUEV) { return 1; } if (v == FALSEV || ISNIL(v)) { return 0; }\n  if ((v >>> 48) == 0xFFFB) { return v & LOW48; }\n  if (is_t(v, T_BUF)) { return (v & LOW48)->bdata; }\n  if (is_t(v, T_STR)) { return S(v); }\n  rt_failf(\"значение типа «%s» нельзя передать во внешнюю функцию\", type_name(v), 0, 0);\n  return 0;\n}\nfn ffi_call(F, self, argc, argv) {\n  var e = ENV(F); var fp = e[0] & LOW48; var k = e[1] & LOW48; k = (k)->bdata;\n  var n = k[1];\n  if (argc != n) { rt_failf(\"внешняя функция «%s» ждёт значений: %d, а передано: %d\", S(e[2]), n, argc); }\n  var ir[6]; var xr[8]; var stk[12]; var xout[1];\n  var j = 0; while (j < 6) { ir[j] = 0; j += 1; } j = 0; while (j < 8) { xr[j] = 0; j += 1; } j = 0; while (j < 12) { stk[j] = 0; j += 1; }\n  var ni = 0; var nx = 0; var ns = 0; var i = 0;\n  while (i < n) {\n    var t = k[2 + i]; var v = argv[i]; var bits = 0; var isf = 0;\n    if (t == K_F64) { bits = rt_num(v, \"значение\"); isf = 1; }\n    else if (t == K_F32) { bits = f2f32(rt_num(v, \"значение\")) & 0xFFFFFFFF; isf = 1; }\n    else { bits = ffi_arg_int(v, t); }\n    if (WINDOWS) {\n      if (i < 4) { ir[i] = bits; if (isf) { xr[i] = bits; } }\n      else { if (ns >= 12) { rt_fail(\"слишком много значений для внешней функции\"); } stk[ns] = bits; ns += 1; }\n    } else {\n      if (isf && nx < 8) { xr[nx] = bits; nx += 1; }\n      else if (!isf && ni < 6) { ir[ni] = bits; ni += 1; }\n      else { if (ns >= 12) { rt_fail(\"слишком много значений для внешней функции\"); } stk[ns] = bits; ns += 1; }\n    }\n    i += 1;\n  }\n  var r = ffi_raw(fp, ir, xr, stk, xout);\n  var rk = k[0];\n  if (rk == K_VOID) { return NUL; }\n  if (rk == K_F64) { return xout[0]; }\n  if (rk == K_F32) { return f32tof(xout[0] & 0xFFFFFFFF); }\n  if (rk == K_I32) { r = r & 0xFFFFFFFF; if (r & 0x80000000) { r = r - 0x100000000; } return i2f(r); }\n  if (rk == K_U32) { return i2f(r & 0xFFFFFFFF); }\n  if (rk == K_I8) { r = r & 0xFF; if (r & 0x80) { r -= 0x100; } return i2f(r); }\n  if (rk == K_U8) { return i2f(r & 0xFF); }\n  if (rk == K_I16) { r = r & 0xFFFF; if (r & 0x8000) { r -= 0x10000; } return i2f(r); }\n  if (rk == K_U16) { return i2f(r & 0xFFFF); }\n  if (rk == K_BOOL) { return BOOLV(r & 0xFF); }\n  if (rk == K_PTR) { return ptrv(r); }\n  if (rk == K_STR) { if (r == 0) { return NUL; } return cstr(r); }\n  return i2f(r);\n}\nfn buf_new(size, data, owned) { var p = gc_alloc(T_BUF); p->bsize = size; p->bdata = data; p->bowned = owned; return HV(p); }\nfn b_vneshnyaya(F, self, argc, argv) {\n  var lib = A0(argc, argv); var nm = A1(argc, argv); var sg = ARG(argc, argv, 2);\n  need_str(nm, \"имя функции\"); need_str(sg, \"сигнатура\");\n  if ((lib >>> 48) != 0xFFFB) { rt_fail(\"первым значением «внешняя_функция» ждёт библиотеку из «библиотека(…)»\"); }\n  var fp = os_dlsym(lib & LOW48, S(nm));\n  if (fp == 0) { rt_failf(\"в библиотеке нет функции «%s»\", S(nm), 0, 0); }\n  var k = ffi_sig(sg);\n  var f = rt_fn(ffi_call, 3, S(nm), 0, 99);\n  var e = ENV(f); e[0] = ptrv(fp); e[2] = nm;\n  e[1] = buf_new(320, k, 1);\n  return f;\n}\n// указатель на функцию → вызываемое значение\nfn b_funkciya_po_adresu(F, self, argc, argv) {\n  var p = A0(argc, argv); var sg = A1(argc, argv); need_str(sg, \"сигнатура\");\n  if ((p >>> 48) != 0xFFFB) { rt_fail(\"«функция_по_адресу» ждёт указатель\"); }\n  var k = ffi_sig(sg);\n  var f = rt_fn(ffi_call, 3, \"внешняя\", 0, 99);\n  var e = ENV(f); e[0] = p; e[2] = cstr(\"внешняя\"); e[1] = buf_new(320, k, 1);\n  return f;\n}\n// ---- буферы ----\nfn b_bufer(F, self, argc, argv) {\n  var n = rt_num(A0(argc, argv), \"размер буфера\");\n  if (flt(n, 0.0) || fgt(n, 2.0e9)) { rt_fail(\"размер буфера должен быть от 0 до 2 000 000 000 байт\"); }\n  var sz = f2i(ftrunc(n)); var d = calloc(sz + 8, 1);\n  return buf_new(sz, d, 1);\n}\nfn buf_list(argc, argv, t, w) {\n  var l = rt_iter(A0(argc, argv)); var n = LEN(l);\n  var b = buf_new(n * w, calloc(n * w + 8, 1), 1);\n  var i = 0; while (i < n) { buf_put((b & LOW48)->bdata, i * w, t, ITEMS(l)[i]); i += 1; }\n  return b;\n}\nfn b_bufer_f32(F, self, argc, argv) { return buf_list(argc, argv, K_F32, 4); }\nfn b_bufer_f64(F, self, argc, argv) { return buf_list(argc, argv, K_F64, 8); }\nfn b_bufer_i32(F, self, argc, argv) { return buf_list(argc, argv, K_I32, 4); }\nfn b_bufer_u16(F, self, argc, argv) { return buf_list(argc, argv, K_U16, 2); }\nfn b_bufer_u8(F, self, argc, argv) { return buf_list(argc, argv, K_U8, 1); }\nfn buf_width(t) { if (t == K_I8 || t == K_U8 || t == K_BOOL) { return 1; } if (t == K_I16 || t == K_U16) { return 2; } if (t == K_I32 || t == K_U32 || t == K_F32) { return 4; } return 8; }\nfn buf_put(d, off, t, v) {\n  if (t == K_F64) { st(d + off, rt_num(v, \"значение\")); return 0; }\n  if (t == K_F32) { st32(d + off, f2f32(rt_num(v, \"значение\"))); return 0; }\n  var x = ffi_arg_int(v, t); var w = buf_width(t);\n  if (w == 1) { st8(d + off, x); } else if (w == 2) { st16(d + off, x); } else if (w == 4) { st32(d + off, x); } else { st(d + off, x); }\n  return 0;\n}\nfn buf_get(d, off, t) {\n  if (t == K_F64) { return ld(d + off); }\n  if (t == K_F32) { return f32tof(ld32(d + off)); }\n  if (t == K_PTR) { return ptrv(ld(d + off)); }\n  if (t == K_STR) { var p = ld(d + off); if (p == 0) { return NUL; } return cstr(p); }\n  if (t == K_I8) { var a = ld8(d + off); if (a & 0x80) { a -= 0x100; } return i2f(a); }\n  if (t == K_U8) { return i2f(ld8(d + off)); }\n  if (t == K_I16) { var b = ld16(d + off); if (b & 0x8000) { b -= 0x10000; } return i2f(b); }\n  if (t == K_U16) { return i2f(ld16(d + off)); }\n  if (t == K_I32) { return i2f(lds32(d + off)); }\n  if (t == K_U32) { return i2f(ld32(d + off)); }\n  if (t == K_BOOL) { return BOOLV(ld8(d + off)); }\n  return i2f(ld(d + off));\n}\nfn buf_args(self, argc, argv, what) {\n  var tv = ARG(argc, argv, 0); need_str(tv, \"тип\");\n  var t = ffi_kind(S(tv), (tv & LOW48)->blen);\n  if (t <= 0 || t == K_VOID) { rt_failf(\"неизвестный тип «%s» (можно i8 u8 i16 u16 i32 u32 i64 u64 f32 f64 ptr str bool)\", S(tv), 0, 0); }\n  var o = rt_num(ARG(argc, argv, 1), \"смещение\");\n  var off = f2i(ftrunc(o)); var w = buf_width(t);\n  if (flt(o, 0.0) || off + w > (self & LOW48)->bsize) { rt_failf(\"смещение %d за пределами буфера (размер %d байт)\", off, (self & LOW48)->bsize, 0); }\n  rt_tmp[10] = t; return off;\n}\nfn m_buf_write(F, self, argc, argv) { var off = buf_args(self, argc, argv, \"запиши\"); buf_put((self & LOW48)->bdata, off, rt_tmp[10], ARG(argc, argv, 2)); return self; }\nfn m_buf_read(F, self, argc, argv) { var off = buf_args(self, argc, argv, \"читай\"); return buf_get((self & LOW48)->bdata, off, rt_tmp[10]); }\nfn m_buf_size(F, self, argc, argv) { return i2f((self & LOW48)->bsize); }\nfn m_buf_addr(F, self, argc, argv) { var o = 0; if (argc > 0) { o = f2i(ftrunc(rt_num(argv[0], \"смещение\"))); } return ptrv((self & LOW48)->bdata + o); }\nfn m_buf_str(F, self, argc, argv) { var o = 0; if (argc > 0) { o = f2i(ftrunc(rt_num(argv[0], \"смещение\"))); } if (o < 0 || o >= (self & LOW48)->bsize) { return cstr(\"\"); } return strn((self & LOW48)->bdata + o, strnlen((self & LOW48)->bdata + o, (self & LOW48)->bsize - o)); }\nfn m_buf_list(F, self, argc, argv) {\n  var tv = ARG(argc, argv, 0); need_str(tv, \"тип\"); var t = ffi_kind(S(tv), (tv & LOW48)->blen);\n  if (t <= 0 || t == K_VOID) { rt_fail(\"неизвестный тип элементов буфера\"); }\n  var w = buf_width(t); var n = (self & LOW48)->bsize / w; var l = list_new(n); var i = 0;\n  while (i < n) { list_push(l, buf_get((self & LOW48)->bdata, i * w, t)); i += 1; }\n  return l;\n}\n// чтение памяти по указателю (для структур, которые вернула внешняя функция)\nfn b_po_adresu(F, self, argc, argv) {\n  var p = A0(argc, argv); var n = rt_num(A1(argc, argv), \"размер\");\n  if ((p >>> 48) != 0xFFFB) { rt_fail(\"«по_адресу» ждёт указатель\"); }\n  return buf_new(f2i(ftrunc(n)), p & LOW48, 0);\n}\nfn init_buf_methods() {\n  var d = dict_new(0); rt_M[5] = d;\n  reg(d, \"запиши\", m_buf_write); reg(d, \"читай\", m_buf_read); reg(d, \"размер\", m_buf_size); reg(d, \"адрес\", m_buf_addr);\n  reg(d, \"строка\", m_buf_str); reg(d, \"список\", m_buf_list);\n  return 0;\n}\n// ---- обратные вызовы: библиотека вызывает функцию Понятного ----\nglobal rt_cb_x[8]; global rt_cb_xret;\nglobal rt_cb_list;           // список [функция, сигнатура-буфер] по слотам (корень для сборщика мусора)\nglobal rt_cb_n;\nfn ffi_cb(slot, a0, a1, a2, a3, a4, a5) {\n  var ent = ITEMS(rt_cb_list)[slot]; var f = ITEMS(ent)[0]; var k = ((ITEMS(ent)[1]) & LOW48)->bdata;\n  var n = k[1]; var ia[6]; ia[0] = a0; ia[1] = a1; ia[2] = a2; ia[3] = a3; ia[4] = a4; ia[5] = a5;\n  var av = xmalloc(8 * (n + 1)); var i = 0; var ni = 0; var nx = 0;\n  while (i < n) {\n    var t = k[2 + i]; var bits = 0; var v = NUL;\n    if (t == K_F64 || t == K_F32) { if (WINDOWS) { bits = rt_cb_x[i]; } else { bits = rt_cb_x[nx]; nx += 1; } if (t == K_F32) { v = f32tof(bits & 0xFFFFFFFF); } else { v = bits; } }\n    else { if (WINDOWS) { bits = ia[i]; } else { bits = ia[ni]; ni += 1; }\n      if (t == K_I32) { bits = bits & 0xFFFFFFFF; if (bits & 0x80000000) { bits -= 0x100000000; } v = i2f(bits); }\n      else if (t == K_U32) { v = i2f(bits & 0xFFFFFFFF); } else if (t == K_U8) { v = i2f(bits & 0xFF); } else if (t == K_I8) { bits = bits & 0xFF; if (bits & 0x80) { bits -= 0x100; } v = i2f(bits); }\n      else if (t == K_U16) { v = i2f(bits & 0xFFFF); } else if (t == K_I16) { bits = bits & 0xFFFF; if (bits & 0x8000) { bits -= 0x10000; } v = i2f(bits); }\n      else if (t == K_BOOL) { v = BOOLV(bits & 0xFF); } else if (t == K_PTR) { v = ptrv(bits); } else if (t == K_STR) { if (bits) { v = cstr(bits); } } else { v = i2f(bits); } }\n    av[i] = v; i += 1;\n  }\n  var r = rt_callv(f, n, av); free(av);\n  var rk = k[0]; rt_cb_xret = 0;\n  if (rk == K_VOID) { return 0; }\n  if (rk == K_F64) { rt_cb_xret = rt_num(r, \"результат\"); return 0; }\n  if (rk == K_F32) { rt_cb_xret = f2f32(rt_num(r, \"результат\")) & 0xFFFFFFFF; return 0; }\n  return ffi_arg_int(r, rk);\n}\ncabi fn ffi_cb0(a, b, c, d, e, f) { return ffi_cb(0, a, b, c, d, e, f); }\ncabi fn ffi_cb1(a, b, c, d, e, f) { return ffi_cb(1, a, b, c, d, e, f); }\ncabi fn ffi_cb2(a, b, c, d, e, f) { return ffi_cb(2, a, b, c, d, e, f); }\ncabi fn ffi_cb3(a, b, c, d, e, f) { return ffi_cb(3, a, b, c, d, e, f); }\ncabi fn ffi_cb4(a, b, c, d, e, f) { return ffi_cb(4, a, b, c, d, e, f); }\ncabi fn ffi_cb5(a, b, c, d, e, f) { return ffi_cb(5, a, b, c, d, e, f); }\ncabi fn ffi_cb6(a, b, c, d, e, f) { return ffi_cb(6, a, b, c, d, e, f); }\ncabi fn ffi_cb7(a, b, c, d, e, f) { return ffi_cb(7, a, b, c, d, e, f); }\nfn b_obratnyj_vyzov(F, self, argc, argv) {\n  var f = A0(argc, argv); var sg = A1(argc, argv);\n  if (!is_t(f, T_FN)) { rt_fail(\"«обратный_вызов» ждёт функцию и сигнатуру, например обратный_вызов(сравни, \\\"i32(ptr, ptr)\\\")\"); }\n  need_str(sg, \"сигнатура\");\n  var k = ffi_sig(sg);\n  if (k[1] > 6 || (WINDOWS && k[1] > 4)) { rt_fail(\"у обратного вызова может быть не больше 6 значений (в Windows — 4)\"); }\n  if (rt_cb_n >= 8) { rt_fail(\"обратных вызовов может быть не больше 8 на программу\"); }\n  if (!rt_cb_list) { rt_cb_list = list_new(8); gc_root(&rt_cb_list, 1); }\n  var ent = list_new(2); list_push(ent, f); list_push(ent, buf_new(320, k, 1));\n  list_push(rt_cb_list, ent);\n  var s = rt_cb_n; rt_cb_n += 1; var p = 0;\n  if (s == 0) { p = &ffi_cb0; } else if (s == 1) { p = &ffi_cb1; } else if (s == 2) { p = &ffi_cb2; } else if (s == 3) { p = &ffi_cb3; }\n  else if (s == 4) { p = &ffi_cb4; } else if (s == 5) { p = &ffi_cb5; } else if (s == 6) { p = &ffi_cb6; } else { p = &ffi_cb7; }\n  return ptrv(p);\n}\n","g2":"// 2D-окна, графика и элементы интерфейса для нативной сборки: тот же набор функций, что в src/grafika.js,\n// поверх SDL2 (рисование через SDL_Renderer). Текст — встроенный шрифт 8×16 (shrift.niz, GNU Unifont).\n// Картинки: PNG/JPG через SDL2_image, если она есть в системе, иначе BMP средствами SDL2.\nglobal g2_on; global g2_win; global g2_ren; global g2_canvas; global g2_cw; global g2_ch; global g2_ww; global g2_wh;\nglobal g2_title; global g2_font; global g2_f[48]; global g2_img; global g2_audio;\nglobal g2_vals[8];   // 0 функция кадра, 1 обработчики клика, 2 обработчики клавиш, 3 элементы, 4 картинки, 5 нажатые клавиши\nextern getenv(i) -> i;\nglobal g2_stopped; global g2_mx; global g2_my; global g2_md; global g2_focus; global g2_dirty;\nglobal gr_lo[32]; global gr_hi[32]; global gr_base[32]; global gr_n;\nfn g2_sym(i, name) { var p = os_dlsym(g3_sdl, name); if (p == 0) { rt_failf(\"в библиотеке SDL2 нет функции «%s» (нужна SDL2 2.0.18 или новее)\", name, 0, 0); } g2_f[i] = p; return 0; }\nfn g2_vals_init() {\n  if (g2_vals[1]) { return 0; }\n  g2_vals[0] = NUL; g2_vals[6] = NUL; g2_vals[7] = NUL; g2_vals[1] = list_new(4); g2_vals[2] = list_new(4); g2_vals[3] = list_new(8); g2_vals[4] = list_new(4); g2_vals[5] = list_new(8);\n  gc_root(&g2_vals, 8);\n  return 0;\n}\nfn g2_init() {\n  if (g2_on) { return 0; }\n  if (g3_win) { rt_fail(\"в одной программе нельзя смешивать 2D-окно и 3D-окно (г3_окно)\"); }\n  g2_vals_init();\n  if (!g3_sdl) { g3_load_sdl(); }\n  if (ccall(g3_f[1], \"u32->i32\", 0x20) != 0) { rt_failf(\"SDL не запустился: %s\", ccall(g3_f[11], \"->i\"), 0, 0); }\n  g2_sym(0, \"SDL_CreateRenderer\"); g2_sym(1, \"SDL_SetRenderDrawColor\"); g2_sym(2, \"SDL_RenderClear\"); g2_sym(3, \"SDL_RenderFillRectF\");\n  g2_sym(4, \"SDL_RenderDrawRectF\"); g2_sym(5, \"SDL_RenderDrawLineF\"); g2_sym(6, \"SDL_RenderPresent\"); g2_sym(7, \"SDL_CreateTexture\");\n  g2_sym(8, \"SDL_SetRenderTarget\"); g2_sym(9, \"SDL_RenderCopyF\"); g2_sym(10, \"SDL_CreateTextureFromSurface\"); g2_sym(11, \"SDL_SetTextureColorMod\");\n  g2_sym(12, \"SDL_SetTextureBlendMode\"); g2_sym(13, \"SDL_SetRenderDrawBlendMode\"); g2_sym(14, \"SDL_SetWindowSize\"); g2_sym(15, \"SDL_StartTextInput\");\n  g2_sym(16, \"SDL_Delay\"); g2_sym(17, \"SDL_QueryTexture\"); g2_sym(18, \"SDL_SetTextureAlphaMod\"); g2_sym(19, \"SDL_SetWindowTitle\");\n  g2_sym(20, \"SDL_InitSubSystem\"); g2_sym(21, \"SDL_OpenAudioDevice\"); g2_sym(22, \"SDL_PauseAudioDevice\"); g2_sym(23, \"SDL_QueueAudio\");\n  g2_sym(24, \"SDL_RenderReadPixels\"); g2_sym(25, \"SDL_GetQueuedAudioSize\");\n  var t = g2_title; if (!t) { t = \"Понятный\"; }\n  g2_ww = g2_cw; g2_wh = g2_ch; if (g2_ww < 1) { g2_ww = 480; } if (g2_wh < 1) { g2_wh = 120; }\n  g2_win = ccall(g3_f[3], \"i,i32,i32,i32,i32,u32->i\", t, 0x2FFF0000, 0x2FFF0000, g2_ww, g2_wh, 0x4);\n  if (!g2_win) { rt_failf(\"не удалось открыть окно: %s\", ccall(g3_f[11], \"->i\"), 0, 0); }\n  g2_ren = ccall(g2_f[0], \"i,i32,u32->i\", g2_win, -1, 0x2 | 0x8);\n  if (!g2_ren) { g2_ren = ccall(g2_f[0], \"i,i32,u32->i\", g2_win, -1, 0x1 | 0x8); }\n  if (!g2_ren) { rt_failf(\"не удалось начать рисование: %s\", ccall(g3_f[11], \"->i\"), 0, 0); }\n  ccall(g2_f[13], \"i,i32->i32\", g2_ren, 1);\n  g2_font_init();\n  g2_on = 1; g2_focus = 0; g2_dirty = 1;\n  if (g2_cw > 0) { g2_make_canvas(); }\n  ccall(g2_f[15], \"->v\");\n  return 0;\n}\nfn g2_make_canvas() {\n  g2_canvas = ccall(g2_f[7], \"i,u32,i32,i32,i32->i\", g2_ren, 0x16362004, 2, g2_cw, g2_ch);\n  if (!g2_canvas) { rt_failf(\"не удалось создать холст: %s\", ccall(g3_f[11], \"->i\"), 0, 0); }\n  ccall(g2_f[12], \"i,i32->i32\", g2_canvas, 1);\n  ccall(g2_f[8], \"i,i->i32\", g2_ren, g2_canvas);\n  ccall(g2_f[1], \"i,u8,u8,u8,u8->i32\", g2_ren, 0, 0, 0, 255); ccall(g2_f[2], \"i->i32\", g2_ren);\n  return 0;\n}\nfn g2_canvas_need() {\n  if (g2_cw == 0) { g2_cw = 640; g2_ch = 480; if (g2_on) { g2_make_canvas(); g2_dirty = 1; } }\n  g2_init();\n  return 0;\n}\nfn hexv(c) { if (c >= '0' && c <= '9') { return c - '0'; } if (c >= 'a' && c <= 'f') { return c - 'a' + 10; } if (c >= 'A' && c <= 'F') { return c - 'A' + 10; } return 0; }\nfn g2_font_init() {\n  var rs = font_ranges(); var n = strlen(rs); var i = 0; var base = 0; gr_n = 0;\n  while (i < n) {\n    var lo = 0; var hi = 0;\n    while (i < n && ld8(rs + i) != ',') { lo = lo * 16 + hexv(ld8(rs + i)); i += 1; } i += 1;\n    while (i < n && ld8(rs + i) != ';') { hi = hi * 16 + hexv(ld8(rs + i)); i += 1; } i += 1;\n    gr_lo[gr_n] = lo; gr_hi[gr_n] = hi; gr_base[gr_n] = base; base += hi - lo + 1; gr_n += 1;\n  }\n  var cnt = font_count(); var w = cnt * 8; var px = calloc(w * 16 * 4, 1); var hx = font_hex(); var g = 0;\n  while (g < cnt) {\n    var row = 0;\n    while (row < 16) {\n      var b = hexv(ld8(hx + g * 32 + row * 2)) * 16 + hexv(ld8(hx + g * 32 + row * 2 + 1)); var bit = 0;\n      while (bit < 8) { if (b & (0x80 >> bit)) { st32(px + ((row * w) + g * 8 + bit) * 4, 0xFFFFFFFF); } bit += 1; }\n      row += 1;\n    }\n    g += 1;\n  }\n  var s = ccall(g3_f[15], \"i,i32,i32,i32,i32,u32,u32,u32,u32->i\", px, w, 16, 32, w * 4, 0xFF, 0xFF00, 0xFF0000, 0xFF000000);\n  g2_font = ccall(g2_f[10], \"i,i->i\", g2_ren, s);\n  ccall(g3_f[16], \"i->v\", s); free(px);\n  ccall(g2_f[12], \"i,i32->i32\", g2_font, 1);\n  return 0;\n}\nfn g2_glyph(cp) {\n  var i = 0; while (i < gr_n) { if (cp >= gr_lo[i] && cp <= gr_hi[i]) { return gr_base[i] + cp - gr_lo[i]; } i += 1; }\n  if (cp == 0x401) { return g2_glyph(0x415); } if (cp == 0x451) { return g2_glyph(0x435); }\n  return g2_glyph('?');\n}\nfn g2_cplen(s) { var n = strlen(s); var i = 0; var c = 0; var o[1]; while (i < n) { i += utf8_dec(s, n, i, o); c += 1; } return c; }\n// текст в текущую цель рисования; размер — высота в пикселях\nfn g2_text(x, y, s, r, g, b, size) {\n  var n = strlen(s); var i = 0; var o[1]; var src[2]; var dst[2];\n  var sc = fdiv(size, 16.0); var cx = x;\n  ccall(g2_f[11], \"i,u8,u8,u8->i32\", g2_font, r, g, b);\n  while (i < n) {\n    i += utf8_dec(s, n, i, o);\n    if (o[0] == 10) { y = fadd(y, size); cx = x; continue; }\n    var gi = g2_glyph(o[0]);\n    st32(src, gi * 8); st32(src + 4, 0); st32(src + 8, 8); st32(src + 12, 16);\n    st32(dst, f2f32(cx)); st32(dst + 4, f2f32(y)); st32(dst + 8, f2f32(fmul(8.0, sc))); st32(dst + 12, f2f32(size));\n    ccall(g2_f[9], \"i,i,i,i->i32\", g2_ren, g2_font, src, dst);\n    cx = fadd(cx, fmul(8.0, sc));\n  }\n  return 0;\n}\n// ---- цвета ----\nglobal g2_r; global g2_g; global g2_b;\nfn g2_named(n) {\n  var t = n;\n  if (str_eqc(t, \"красный\")) { return 0xe53935; } if (str_eqc(t, \"зелёный\") || str_eqc(t, \"зеленый\")) { return 0x43a047; }\n  if (str_eqc(t, \"синий\")) { return 0x1e88e5; } if (str_eqc(t, \"голубой\")) { return 0x4fc3f7; } if (str_eqc(t, \"жёлтый\") || str_eqc(t, \"желтый\")) { return 0xfdd835; }\n  if (str_eqc(t, \"оранжевый\")) { return 0xfb8c00; } if (str_eqc(t, \"фиолетовый\")) { return 0x8e24aa; } if (str_eqc(t, \"розовый\")) { return 0xec407a; }\n  if (str_eqc(t, \"белый\")) { return 0xffffff; } if (str_eqc(t, \"чёрный\") || str_eqc(t, \"черный\")) { return 0; } if (str_eqc(t, \"серый\")) { return 0x9e9e9e; }\n  if (str_eqc(t, \"коричневый\")) { return 0x6d4c41; } if (str_eqc(t, \"бирюзовый\")) { return 0x26a69a; } if (str_eqc(t, \"золотой\")) { return 0xffd54f; }\n  if (str_eqc(t, \"небесный\")) { return 0x87ceeb; } if (str_eqc(t, \"прозрачный\")) { return -1; }\n  if (str_eqc(t, \"white\")) { return 0xffffff; } if (str_eqc(t, \"black\")) { return 0; } if (str_eqc(t, \"red\")) { return 0xff0000; } if (str_eqc(t, \"green\")) { return 0x008000; }\n  if (str_eqc(t, \"blue\")) { return 0x0000ff; } if (str_eqc(t, \"yellow\")) { return 0xffff00; } if (str_eqc(t, \"gray\") || str_eqc(t, \"grey\")) { return 0x808080; }\n  return -2;\n}\n// разобрать цвет в g2_r/g/b; 0 — прозрачный (ничего не рисовать)\nfn g2_color(v, def) {\n  var c = def;\n  if (!ISNIL(v) && v != UNDEF) {\n    var tt[1]; tt[0] = rt_show(v); var lo = b_malenkimi(0, UNDEF, 1, tt);\n    var s = S(lo); var n = strlen(s);\n    if (n > 0 && ld8(s) == '#') {\n      if (n == 4) { c = hexv(ld8(s + 1)) * 0x110000 + hexv(ld8(s + 2)) * 0x1100 + hexv(ld8(s + 3)) * 0x11; }\n      else if (n >= 7) { c = 0; var i = 1; while (i < 7) { c = c * 16 + hexv(ld8(s + i)); i += 1; } }\n    } else { var k = g2_named(lo); if (k == -1) { return 0; } if (k >= 0) { c = k; } }\n  }\n  g2_r = (c >> 16) & 255; g2_g = (c >> 8) & 255; g2_b = c & 255;\n  ccall(g2_f[1], \"i,u8,u8,u8,u8->i32\", g2_ren, g2_r, g2_g, g2_b, 255);\n  return 1;\n}\nfn NF(v, what) { return rt_num(v, what); }\nfn OPT(argc, argv, i) { var v = ARG(argc, argv, i); return v; }\n// ---- функции языка ----\nfn b_okno(F, self, argc, argv) {\n  var t = ARG(argc, argv, 0); var w = ARG(argc, argv, 1); var h = ARG(argc, argv, 2);\n  if (isnum(t)) { h = w; w = t; t = UNDEF; }\n  var wi = 640; var hi = 480; if (!ISNIL(w) && w != UNDEF) { wi = NI(w, \"ширина\"); } if (!ISNIL(h) && h != UNDEF) { hi = NI(h, \"высота\"); }\n  if (wi < 1 || hi < 1 || wi > 8192 || hi > 8192) { rt_fail(\"размер окна должен быть от 1 до 8192 точек\"); }\n  if (!ISNIL(t) && t != UNDEF) { var ts = rt_show(t); g2_vals_init(); g2_vals[6] = ts; g2_title = S(ts); if (g2_on) { ccall(g2_f[19], \"i,i->v\", g2_win, g2_title); } }\n  if (g2_cw == 0) { g2_cw = wi; g2_ch = hi; if (g2_on) { g2_make_canvas(); g2_dirty = 1; } }\n  g2_init();\n  return NUL;\n}\nfn b_zalej(F, self, argc, argv) { g2_canvas_need(); if (g2_color(A0(argc, argv), 0)) { ccall(g2_f[2], \"i->i32\", g2_ren); } return NUL; }\nfn g2_frect(x, y, w, h, fill) {\n  var r[2]; st32(r, f2f32(x)); st32(r + 4, f2f32(y)); st32(r + 8, f2f32(w)); st32(r + 12, f2f32(h));\n  if (fill) { ccall(g2_f[3], \"i,i->i32\", g2_ren, r); } else { ccall(g2_f[4], \"i,i->i32\", g2_ren, r); }\n  return 0;\n}\nfn b_pryamougolnik(F, self, argc, argv) {\n  g2_canvas_need();\n  var x = NF(A0(argc, argv), \"x\"); var y = NF(ARG(argc, argv, 1), \"y\"); var w = NF(ARG(argc, argv, 2), \"ширина\"); var h = NF(ARG(argc, argv, 3), \"высота\");\n  if (g2_color(ARG(argc, argv, 4), 0xffffff)) { g2_frect(x, y, w, h, ARG(argc, argv, 5) != FALSEV); }\n  return NUL;\n}\nfn g2_line(x1, y1, x2, y2) { ccall(g2_f[5], \"i,f32,f32,f32,f32->i32\", g2_ren, x1, y1, x2, y2); return 0; }\nfn b_krug(F, self, argc, argv) {\n  g2_canvas_need();\n  var x = NF(A0(argc, argv), \"x\"); var y = NF(ARG(argc, argv, 1), \"y\"); var r = NF(ARG(argc, argv, 2), \"радиус\");\n  if (flt(r, 0.0)) { r = 0.0; }\n  if (!g2_color(ARG(argc, argv, 3), 0xffffff)) { return NUL; }\n  if (ARG(argc, argv, 4) == FALSEV) {\n    var n = 48; var i = 0; var px = fadd(x, r); var py = y;\n    while (i < n) {\n      i += 1; var a = fdiv(fmul(6.283185307179586, i2f(i)), i2f(n));\n      var nx = fadd(x, fmul(r, cos(a))); var ny = fadd(y, fmul(r, sin(a)));\n      g2_line(px, py, nx, ny); px = nx; py = ny;\n    }\n    return NUL;\n  }\n  var ri = f2i(fceil(r)); var dy = -ri;\n  while (dy <= ri) {\n    var d = i2f(dy); var q = fsub(fmul(r, r), fmul(d, d));\n    if (fge(q, 0.0)) { var hw = fsqrt(q); g2_frect(fsub(x, hw), fadd(y, d), fmul(2.0, hw), 1.0, 1); }\n    dy += 1;\n  }\n  return NUL;\n}\nfn b_liniya(F, self, argc, argv) {\n  g2_canvas_need();\n  var x1 = NF(A0(argc, argv), \"x1\"); var y1 = NF(ARG(argc, argv, 1), \"y1\"); var x2 = NF(ARG(argc, argv, 2), \"x2\"); var y2 = NF(ARG(argc, argv, 3), \"y2\");\n  if (!g2_color(ARG(argc, argv, 4), 0xffffff)) { return NUL; }\n  var wv = ARG(argc, argv, 5); var w = 1.0; if (isnum(wv)) { w = wv; }\n  if (fle(w, 1.0)) { g2_line(x1, y1, x2, y2); return NUL; }\n  var dx = fsub(x2, x1); var dy = fsub(y2, y1); var len = fsqrt(fadd(fmul(dx, dx), fmul(dy, dy)));\n  if (feq(len, 0.0)) { return NUL; }\n  var nx = fdiv(fmul(-1.0, dy), len); var ny = fdiv(dx, len);\n  var k = f2i(fceil(w)); var i = 0;\n  while (i < k) { var o = fsub(fmul(i2f(i), fdiv(w, i2f(k))), fdiv(w, 2.0)); g2_line(fadd(x1, fmul(nx, o)), fadd(y1, fmul(ny, o)), fadd(x2, fmul(nx, o)), fadd(y2, fmul(ny, o))); i += 1; }\n  return NUL;\n}\nfn b_risuj_tekst(F, self, argc, argv) {\n  g2_canvas_need();\n  // порядок как в примерах: рисуй_текст(x, y, текст, …); принимается и порядок из документации: рисуй_текст(текст, x, y, …)\n  var a0 = A0(argc, argv); var a1 = ARG(argc, argv, 1); var a2 = ARG(argc, argv, 2);\n  var x; var y; var tv;\n  if (!isnum(a0) && a0 != UNDEF && a0 != NUL && isnum(a1) && isnum(a2)) { tv = a0; x = a1; y = a2; }\n  else { x = NF(a0, \"x\"); y = NF(a1, \"y\"); tv = a2; }\n  var t = rt_show(tv);\n  var sz = ARG(argc, argv, 4); var size = 16.0; if (isnum(sz) && fgt(sz, 0.0)) { size = sz; }\n  if (!g2_color(ARG(argc, argv, 3), 0xffffff)) { return NUL; }\n  g2_text(x, y, S(t), g2_r, g2_g, g2_b, size);\n  return NUL;\n}\n// загрузка картинки: SDL2_image (PNG, JPG …), если есть в системе, иначе BMP\nfn g2_load_surface(path) {\n  if (!g2_img) {\n    if (WINDOWS) { g2_img = os_dlopen(\"SDL2_image.dll\"); } else { g2_img = os_dlopen(\"libSDL2_image-2.0.so.0\"); if (!g2_img) { g2_img = os_dlopen(\"libSDL2_image.so\"); } }\n    if (!g2_img) { g2_img = -1; }\n  }\n  if (g2_img != -1) { var f = os_dlsym(g2_img, \"IMG_Load\"); if (f) { var s = ccall(f, \"i->i\", path); if (s) { return s; } } }\n  var rw = ccall(g3_f[13], \"i,i->i\", path, \"rb\");\n  if (!rw) { return 0; }\n  return ccall(g3_f[17], \"i,i32->i\", rw, 1);\n}\nfn g2_need_img(path) {\n  var s = g2_load_surface(path);\n  if (!s) {\n    if (g2_img == -1) { rt_failf(\"не удалось загрузить картинку «%s». Без библиотеки SDL2_image читаются только BMP; для PNG и JPG установите SDL2_image (Linux: пакет libsdl2-image-2.0-0, Windows: SDL2_image.dll рядом с программой)\", path, 0, 0); }\n    rt_failf(\"не удалось загрузить картинку «%s»\", path, 0, 0);\n  }\n  return s;\n}\nfn b_kartinka(F, self, argc, argv) {\n  g2_canvas_need();\n  var p = rt_show(A0(argc, argv)); var l = g2_vals[4]; var i = 0; var tex = 0;\n  while (i + 1 < LEN(l)) { if (key_eq(ITEMS(l)[i], p) && (ITEMS(l)[i + 1] >>> 48) == 0xFFFB) { tex = ITEMS(l)[i + 1] & LOW48; break; } i += 2; }\n  if (!tex) {\n    var s = g2_need_img(S(p)); tex = ccall(g2_f[10], \"i,i->i\", g2_ren, s); ccall(g3_f[16], \"i->v\", s);\n    list_push(l, p); list_push(l, ptrv(tex));\n  }\n  var wq[1]; var hq[1]; wq[0] = 0; hq[0] = 0; ccall(g2_f[17], \"i,i,i,i,i->i32\", tex, 0, 0, wq, hq);\n  var x = NF(ARG(argc, argv, 1), \"x\"); var y = NF(ARG(argc, argv, 2), \"y\");\n  var w = i2f(lds32(wq)); var h = i2f(lds32(hq));\n  var wv = ARG(argc, argv, 3); var hv = ARG(argc, argv, 4);\n  if (isnum(wv) && isnum(hv)) { w = wv; h = hv; }\n  var d[2]; st32(d, f2f32(x)); st32(d + 4, f2f32(y)); st32(d + 8, f2f32(w)); st32(d + 12, f2f32(h));\n  ccall(g2_f[9], \"i,i,i,i->i32\", g2_ren, tex, 0, d);\n  return NUL;\n}\nfn b_kazhdyj_kadr(F, self, argc, argv) {\n  var f = A0(argc, argv); if (!is_t(f, T_FN)) { rt_fail(\"в «каждый_кадр» нужно передать функцию\"); }\n  g2_canvas_need(); g2_vals[0] = f; g2_stopped = 0; return NUL;\n}\nfn g2_has_key(name) { var l = g2_vals[5]; var i = 0; while (i < LEN(l)) { if (key_eq(ITEMS(l)[i], name)) { return i + 1; } i += 1; } return 0; }\nfn b_klavisha_2d(F, self, argc, argv) {\n  g2_vals_init();\n  var k = b_malenkimi(0, UNDEF, 1, argv); if (argc < 1) { return FALSEV; }\n  if (g2_has_key(k)) { return TRUEV; }\n  // русская буква = клавиша на том же месте латинской раскладки\n  var ru = \"йцукенгшщзхъфывапролджэячсмитьбю\"; var en = \"qwertyuiop[]asdfghjkl;'zxcvbnm,.\"; var s = S(k);\n  if (strlen(s) == 2) { var o[1]; utf8_dec(s, 2, 0, o); var i = 0; var j = 0; var c[1]; while (i < 64) { var ln = utf8_dec(ru, 64, i, c); if (c[0] == o[0]) { var e = strn(en + j, 1); return BOOLV(g2_has_key(e) != 0); } i += ln; j += 1; } }\n  return FALSEV;\n}\nfn b_mysh_2d(F, self, argc, argv) {\n  var d = dict_new(0); dict_set(d, cstr(\"x\"), i2f(g2_mx)); dict_set(d, cstr(\"y\"), i2f(g2_my)); dict_set(d, cstr(\"нажата\"), BOOLV(g2_md));\n  return d;\n}\nfn b_pri_klike(F, self, argc, argv) { var f = A0(argc, argv); if (!is_t(f, T_FN)) { rt_fail(\"в «при_клике» нужно передать функцию\"); } g2_canvas_need(); list_push(g2_vals[1], f); return NUL; }\nfn b_pri_klavishe(F, self, argc, argv) { var f = A0(argc, argv); if (!is_t(f, T_FN)) { rt_fail(\"в «при_клавише» нужно передать функцию\"); } g2_init(); list_push(g2_vals[2], f); return NUL; }\nfn b_stop_igra(F, self, argc, argv) { g2_stopped = 1; g2_vals[0] = NUL; return NUL; }\n// элементы: список [вид, текст, функция, x, y, w, h]; вид 1 кнопка, 2 надпись, 3 поле\nfn g2_widget(kind, text, f) {\n  g2_init();\n  var w = list_new(7); list_push(w, i2f(kind)); list_push(w, text); list_push(w, f);\n  list_push(w, i2f(0)); list_push(w, i2f(0)); list_push(w, i2f(0)); list_push(w, i2f(0));\n  list_push(g2_vals[3], w); g2_dirty = 1;\n  return i2f(LEN(g2_vals[3]));\n}\nfn b_knopka(F, self, argc, argv) { var f = ARG(argc, argv, 1); if (!is_t(f, T_FN)) { rt_fail(\"второе значение у «кнопка» — функция, которая выполнится при нажатии\"); } return g2_widget(1, rt_show(A0(argc, argv)), f); }\nfn b_nadpis(F, self, argc, argv) { var t = A0(argc, argv); if (t == UNDEF) { t = cstr(\"\"); } return g2_widget(2, rt_show(t), NUL); }\nfn b_pole_vvoda(F, self, argc, argv) { var t = A0(argc, argv); if (t == UNDEF) { t = cstr(\"\"); } var id = g2_widget(3, cstr(\"\"), rt_show(t)); return id; }\nfn g2_get_w(id) {\n  g2_vals_init(); var n = f2i(ftrunc(rt_num(id, \"номер элемента\")));\n  if (n < 1 || n > LEN(g2_vals[3])) { rt_failf(\"нет элемента окна с номером %d\", n, 0, 0); }\n  return ITEMS(g2_vals[3])[n - 1];\n}\nfn b_znachenie_polya(F, self, argc, argv) { var w = g2_get_w(A0(argc, argv)); return ITEMS(w)[1]; }\nfn b_zadaj_tekst(F, self, argc, argv) { var w = g2_get_w(A0(argc, argv)); ITEMS(w)[1] = rt_show(ARG(argc, argv, 1)); g2_dirty = 1; return NUL; }\nfn b_pishchi(F, self, argc, argv) {\n  var fv = A0(argc, argv); var mv = ARG(argc, argv, 1);\n  var fr = 440.0; if (isnum(fv) && fgt(fv, 0.0)) { fr = fv; } var ms = 200; if (isnum(mv)) { ms = f2i(ftrunc(mv)); } if (ms < 1 || ms > 5000) { ms = 200; }\n  if (!g2_on) { g2_init(); }\n  if (g2_audio == 0) {\n    g2_audio = -1;\n    if (ccall(g2_f[20], \"u32->i32\", 0x10) == 0) {\n      var want = calloc(32, 1); var have = calloc(32, 1);\n      st32(want, 44100); st16(want + 4, 0x8010); st8(want + 6, 1); st16(want + 8, 1024);\n      var id = ccall(g2_f[21], \"i,i32,i,i,i32->u32\", 0, 0, want, have, 0);\n      if (id > 0) { g2_audio = id; ccall(g2_f[22], \"u32,i32->v\", id, 0); }\n    }\n  }\n  if (g2_audio <= 0) { return NUL; }\n  var n = 44100 * ms / 1000; var buf = xmalloc(n * 2 + 2); var per = fdiv(44100.0, fr); var i = 0;\n  while (i < n) { var ph = fsub(fdiv(i2f(i), per), ffloor(fdiv(i2f(i), per))); var v = 3000; if (fge(ph, 0.5)) { v = -3000; } st16(buf + i * 2, v); i += 1; }\n  ccall(g2_f[23], \"u32,i,u32->i32\", g2_audio, buf, n * 2); free(buf);\n  return NUL;\n}\nfn b_shirina_ekrana(F, self, argc, argv) { g2_canvas_need(); return i2f(g2_cw); }\nfn b_vysota_ekrana(F, self, argc, argv) { g2_canvas_need(); return i2f(g2_ch); }\n// ---- раскладка элементов и кадр ----\nfn g2_layout() {\n  var l = g2_vals[3]; var n = LEN(l);\n  var pw = g2_cw; if (n > 0 && pw < 480) { pw = 480; }\n  var top = g2_ch; if (top > 0 && n > 0) { top += 8; } else if (n > 0) { top = 8; }\n  var x = 8; var y = top; var i = 0;\n  while (i < n) {\n    var w = ITEMS(l)[i]; var k = f2i(ITEMS(w)[0]); var ww = 0;\n    if (k == 1) { ww = g2_cplen(S(ITEMS(w)[1])) * 8 + 28; } else if (k == 2) { ww = g2_cplen(S(ITEMS(w)[1])) * 8 + 4; } else { ww = 220; }\n    if (x + ww > pw - 8 && x > 8) { x = 8; y += 42; }\n    ITEMS(w)[3] = i2f(x); ITEMS(w)[4] = i2f(y); ITEMS(w)[5] = i2f(ww); ITEMS(w)[6] = i2f(34);\n    x += ww + 8; i += 1;\n  }\n  var wh = g2_ch; if (n > 0) { wh = y + 34 + 8; }\n  if (pw < 1) { pw = 480; } if (wh < 1) { wh = 120; }\n  if (pw != g2_ww || wh != g2_wh) { g2_ww = pw; g2_wh = wh; ccall(g2_f[14], \"i,i32,i32->v\", g2_win, pw, wh); }\n  g2_dirty = 0;\n  return 0;\n}\nfn g2_present() { return g2_frame_out(0); }\nfn g2_frame_out(snap) {\n  if (g2_dirty) { g2_layout(); }\n  ccall(g2_f[8], \"i,i->i32\", g2_ren, 0);\n  ccall(g2_f[1], \"i,u8,u8,u8,u8->i32\", g2_ren, 0xF4, 0xF1, 0xEA, 255); ccall(g2_f[2], \"i->i32\", g2_ren);\n  if (g2_canvas) { var d[2]; st32(d, f2f32(0.0)); st32(d + 4, f2f32(0.0)); st32(d + 8, f2f32(i2f(g2_cw))); st32(d + 12, f2f32(i2f(g2_ch))); ccall(g2_f[9], \"i,i,i,i->i32\", g2_ren, g2_canvas, 0, d); }\n  var l = g2_vals[3]; var i = 0;\n  while (i < LEN(l)) {\n    var w = ITEMS(l)[i]; var k = f2i(ITEMS(w)[0]);\n    var x = ITEMS(w)[3]; var y = ITEMS(w)[4]; var ww = ITEMS(w)[5]; var hh = ITEMS(w)[6];\n    if (k == 1) {\n      ccall(g2_f[1], \"i,u8,u8,u8,u8->i32\", g2_ren, 0x2e, 0x8b, 0x57, 255); g2_frect(x, y, ww, hh, 1);\n      g2_text(fadd(x, 14.0), fadd(y, 9.0), S(ITEMS(w)[1]), 255, 255, 255, 16.0);\n    } else if (k == 2) {\n      g2_text(fadd(x, 2.0), fadd(y, 9.0), S(ITEMS(w)[1]), 0x22, 0x22, 0x22, 16.0);\n    } else {\n      ccall(g2_f[1], \"i,u8,u8,u8,u8->i32\", g2_ren, 255, 255, 255, 255); g2_frect(x, y, ww, hh, 1);\n      if (g2_focus == i + 1) { ccall(g2_f[1], \"i,u8,u8,u8,u8->i32\", g2_ren, 0x2d, 0x4a, 0x7a, 255); } else { ccall(g2_f[1], \"i,u8,u8,u8,u8->i32\", g2_ren, 0xbb, 0xbb, 0xbb, 255); }\n      g2_frect(x, y, ww, hh, 0);\n      var t = ITEMS(w)[1];\n      if ((t & LOW48)->blen == 0 && g2_focus != i + 1) { g2_text(fadd(x, 8.0), fadd(y, 9.0), S(ITEMS(w)[2]), 0x99, 0x99, 0x99, 16.0); }\n      else {\n        g2_text(fadd(x, 8.0), fadd(y, 9.0), S(t), 0x22, 0x22, 0x22, 16.0);\n        if (g2_focus == i + 1) { var cx = fadd(x, i2f(8 + g2_cplen(S(t)) * 8)); ccall(g2_f[1], \"i,u8,u8,u8,u8->i32\", g2_ren, 0x22, 0x22, 0x22, 255); g2_line(cx, fadd(y, 8.0), cx, fadd(y, 26.0)); }\n      }\n    }\n    i += 1;\n  }\n  if (snap) { g2_snapshot(snap); }\n  ccall(g2_f[6], \"i->v\", g2_ren);\n  if (g2_canvas) { ccall(g2_f[8], \"i,i->i32\", g2_ren, g2_canvas); }\n  return 0;\n}\nfn g2_cp_str(cp) {\n  var b = sb_new();\n  if (cp < 0x80) { sb_byte(b, cp); } else if (cp < 0x800) { sb_byte(b, 0xC0 | (cp >> 6)); sb_byte(b, 0x80 | (cp & 63)); }\n  else { sb_byte(b, 0xE0 | (cp >> 12)); sb_byte(b, 0x80 | ((cp >> 6) & 63)); sb_byte(b, 0x80 | (cp & 63)); }\n  return sb_done(b);\n}\nfn g2_keyname(sym) {\n  if (sym == 0x4000004F) { return cstr(\"вправо\"); } if (sym == 0x40000050) { return cstr(\"влево\"); } if (sym == 0x40000051) { return cstr(\"вниз\"); } if (sym == 0x40000052) { return cstr(\"вверх\"); }\n  if (sym == 32) { return cstr(\"пробел\"); } if (sym == 13 || sym == 0x40000058) { return cstr(\"ввод\"); } if (sym == 27) { return cstr(\"выход\"); } if (sym == 8) { return cstr(\"стереть\"); } if (sym == 9) { return cstr(\"таб\"); }\n  if (sym == 0x400000E1 || sym == 0x400000E5) { return cstr(\"шифт\"); } if (sym == 0x400000E0 || sym == 0x400000E4) { return cstr(\"контрол\"); }\n  if (sym >= 'A' && sym <= 'Z') { sym += 32; }\n  if (sym >= 0x410 && sym <= 0x42F) { sym += 0x20; }\n  if (sym > 32 && sym < 0x40000000) { return g2_cp_str(sym); }\n  return NUL;\n}\nfn g2_call_all(l, argc, a) { var i = 0; while (i < LEN(l)) { rt_callv(ITEMS(l)[i], argc, a); i += 1; } return 0; }\nfn g2_click(x, y) {\n  var l = g2_vals[3]; var i = 0;\n  if (y < g2_ch && x < g2_cw) {\n    g2_focus = 0; g2_md = 1; g2_mx = x; g2_my = y;\n    var a[2]; a[0] = i2f(x); a[1] = i2f(y); g2_call_all(g2_vals[1], 2, a); return 0;\n  }\n  while (i < LEN(l)) {\n    var w = ITEMS(l)[i]; var wx = f2i(ITEMS(w)[3]); var wy = f2i(ITEMS(w)[4]); var ww = f2i(ITEMS(w)[5]); var wh = f2i(ITEMS(w)[6]);\n    if (x >= wx && x < wx + ww && y >= wy && y < wy + wh) {\n      var k = f2i(ITEMS(w)[0]);\n      if (k == 1) { g2_focus = 0; rt_callv(ITEMS(w)[2], 0, 0); } else if (k == 3) { g2_focus = i + 1; }\n      return 0;\n    }\n    i += 1;\n  }\n  g2_focus = 0;\n  return 0;\n}\nfn g2_edit_back() {\n  if (!g2_focus) { return 0; }\n  var w = ITEMS(g2_vals[3])[g2_focus - 1]; var t = ITEMS(w)[1]; var s = S(t); var n = (t & LOW48)->blen;\n  if (n == 0) { return 0; }\n  var e = n - 1; while (e > 0 && (ld8(s + e) & 0xC0) == 0x80) { e -= 1; }\n  ITEMS(w)[1] = strn(s, e); return 0;\n}\nfn g2_poll() {\n  var ev = calloc(64, 1); var run = 1;\n  while (ccall(g3_f[7], \"i->i32\", ev) != 0) {\n    var t = ld32(ev);\n    if (t == 0x100) { run = 0; }\n    else if (t == 0x300) {\n      var nm = g2_keyname(lds32(ev + 20));\n      if (g2_focus && lds32(ev + 20) == 8) { g2_edit_back(); }\n      if (!ISNIL(nm)) {\n        if (!g2_has_key(nm)) { list_push(g2_vals[5], nm); }\n        if (!g2_focus) { var a[1]; a[0] = nm; g2_call_all(g2_vals[2], 1, a); }\n      }\n    } else if (t == 0x301) {\n      var nm2 = g2_keyname(lds32(ev + 20));\n      if (!ISNIL(nm2)) { var j = g2_has_key(nm2); if (j) { var l = g2_vals[5]; var q = j - 1; while (q + 1 < LEN(l)) { ITEMS(l)[q] = ITEMS(l)[q + 1]; q += 1; } (l & LOW48)->len -= 1; } }\n    } else if (t == 0x303) {\n      if (g2_focus) { var w = ITEMS(g2_vals[3])[g2_focus - 1]; var b = sb_new(); sb_v(b, ITEMS(w)[1]); sb_cs(b, ev + 12); ITEMS(w)[1] = sb_done(b); }\n    } else if (t == 0x400) { if (lds32(ev + 24) < g2_ch) { g2_mx = lds32(ev + 20); g2_my = lds32(ev + 24); } }\n    else if (t == 0x401) { g2_click(lds32(ev + 20), lds32(ev + 24)); }\n    else if (t == 0x402) { g2_md = 0; }\n  }\n  free(ev);\n  return run;\n}\n// снимок окна в BMP (для проверок без экрана): переменная окружения PONYATNY_SNIMOK=путь.bmp\nfn g2_snapshot(path) {\n  var w = g2_ww; var h = g2_wh; var px = xmalloc(w * h * 4 + 4);\n  ccall(g2_f[24], \"i,i,u32,i,i32->i32\", g2_ren, 0, 0x16762004, px, w * 4);\n  var s = ccall(g3_f[15], \"i,i32,i32,i32,i32,u32,u32,u32,u32->i\", px, w, h, 32, w * 4, 0xFF, 0xFF00, 0xFF0000, 0);\n  var rw = ccall(g3_f[13], \"i,i->i\", path, \"wb\");\n  if (s && rw) { ccall(g3_f[14], \"i,i,i32->i32\", s, rw, 1); }\n  if (s) { ccall(g3_f[16], \"i->v\", s); }\n  free(px);\n  return 0;\n}\n// главный цикл окна: после конца программы, пока окно не закрыто\nfn g2_main_loop() {\n  if (!g2_on) { return 0; }\n  out_flush();\n  var snap = getenv(\"PONYATNY_SNIMOK\"); var frames = 0;\n  var last = ccall(g3_f[9], \"->u32\");\n  while (1) {\n    if (!g2_poll()) { break; }\n    var now = ccall(g3_f[9], \"->u32\");\n    if (!ISNIL(g2_vals[0]) && !g2_stopped) {\n      var a[1]; var dt = fdiv(i2f(now - last), 1000.0); if (frames == 0) { dt = 0.0; } if (fgt(dt, 0.25)) { dt = 0.25; } a[0] = dt;\n      rt_callv(g2_vals[0], 1, a);\n    }\n    last = now;\n    frames += 1;\n    if (snap && frames == 3) { g2_frame_out(snap); out_flush(); break; }\n    g2_present();\n    out_flush();\n    var spent = ccall(g3_f[9], \"->u32\") - now; if (spent < 16) { ccall(g2_f[16], \"u32->v\", 16 - spent); }\n  }\n  return 0;\n}\n","g3":"// Слой 3D для нативной сборки: SDL2 (окно, ввод) + OpenGL 3.3 core. Библиотеки грузятся из системы при первом вызове.\nglobal g3_sdl; global g3_win; global g3_ctx; global g3_run; global g3_w; global g3_h;\nglobal g3_f[80];      // адреса функций\nglobal g3_keys;       // SDL_GetKeyboardState\nglobal g3_mx; global g3_my; global g3_mdx; global g3_mdy; global g3_mb;\nglobal g3_meshes; global g3_nmesh; global g3_capm;\nfn g3_sym(i, name) {\n  var p = 0;\n  if (i < 40) { p = os_dlsym(g3_sdl, name); } else { p = ccall(g3_f[0], \"i->i\", name); }\n  if (p == 0) { rt_failf(\"в системной библиотеке нет функции «%s» (нужны SDL2 и OpenGL 3.3)\", name, 0, 0); }\n  g3_f[i] = p; return 0;\n}\nfn g3_need() { if (!g3_win) { rt_fail(\"сначала откройте окно: г3_окно(ширина, высота, заголовок) или 3д.окно(…)\"); } return 0; }\nfn g3_load_sdl() {\n  if (WINDOWS) { g3_sdl = os_dlopen(\"SDL2.dll\"); }\n  else { g3_sdl = os_dlopen(\"libSDL2-2.0.so.0\"); if (!g3_sdl) { g3_sdl = os_dlopen(\"libSDL2.so\"); } }\n  if (!g3_sdl) { rt_fail(\"не найдена библиотека SDL2 — установите её (Linux: пакет libsdl2-2.0-0, Windows: положите SDL2.dll рядом с программой)\"); }\n  g3_sym(0, \"SDL_GL_GetProcAddress\"); g3_sym(1, \"SDL_Init\"); g3_sym(2, \"SDL_GL_SetAttribute\"); g3_sym(3, \"SDL_CreateWindow\");\n  g3_sym(4, \"SDL_GL_CreateContext\"); g3_sym(5, \"SDL_GL_SetSwapInterval\"); g3_sym(6, \"SDL_GL_SwapWindow\"); g3_sym(7, \"SDL_PollEvent\");\n  g3_sym(8, \"SDL_GetKeyboardState\"); g3_sym(9, \"SDL_GetTicks\"); g3_sym(10, \"SDL_SetRelativeMouseMode\"); g3_sym(11, \"SDL_GetError\");\n  g3_sym(12, \"SDL_GL_GetDrawableSize\"); g3_sym(13, \"SDL_RWFromFile\"); g3_sym(14, \"SDL_SaveBMP_RW\"); g3_sym(15, \"SDL_CreateRGBSurfaceFrom\");\n  g3_sym(16, \"SDL_FreeSurface\"); g3_sym(17, \"SDL_LoadBMP_RW\"); g3_sym(18, \"SDL_ConvertSurfaceFormat\"); g3_sym(19, \"SDL_Quit\");\n  g3_sym(20, \"SDL_DestroyWindow\");\n  return 0;\n}\nfn g3_load_gl() {\n  g3_sym(40, \"glClearColor\"); g3_sym(41, \"glClear\"); g3_sym(42, \"glEnable\"); g3_sym(43, \"glViewport\");\n  g3_sym(44, \"glCreateShader\"); g3_sym(45, \"glShaderSource\"); g3_sym(46, \"glCompileShader\"); g3_sym(47, \"glGetShaderiv\");\n  g3_sym(48, \"glGetShaderInfoLog\"); g3_sym(49, \"glCreateProgram\"); g3_sym(50, \"glAttachShader\"); g3_sym(51, \"glLinkProgram\");\n  g3_sym(52, \"glGetProgramiv\"); g3_sym(53, \"glGetProgramInfoLog\"); g3_sym(54, \"glUseProgram\"); g3_sym(55, \"glGenVertexArrays\");\n  g3_sym(56, \"glBindVertexArray\"); g3_sym(57, \"glGenBuffers\"); g3_sym(58, \"glBindBuffer\"); g3_sym(59, \"glBufferData\");\n  g3_sym(60, \"glVertexAttribPointer\"); g3_sym(61, \"glEnableVertexAttribArray\"); g3_sym(62, \"glDrawArrays\"); g3_sym(63, \"glDrawElements\");\n  g3_sym(64, \"glGetUniformLocation\"); g3_sym(65, \"glUniform1f\"); g3_sym(66, \"glUniform1i\"); g3_sym(67, \"glUniform2f\");\n  g3_sym(68, \"glUniform3f\"); g3_sym(69, \"glUniform4f\"); g3_sym(70, \"glUniformMatrix4fv\"); g3_sym(71, \"glGenTextures\");\n  g3_sym(72, \"glBindTexture\"); g3_sym(73, \"glTexImage2D\"); g3_sym(74, \"glTexParameteri\"); g3_sym(75, \"glGenerateMipmap\");\n  g3_sym(76, \"glActiveTexture\"); g3_sym(77, \"glReadPixels\"); g3_sym(78, \"glDisable\"); g3_sym(79, \"glBlendFunc\");\n  return 0;\n}\nfn NI(v, what) { return f2i(ftrunc(rt_num(v, what))); }\nfn b_g3_okno(F, self, argc, argv) {\n  var w = NI(A0(argc, argv), \"ширина\"); var h = NI(A1(argc, argv), \"высота\"); var t = ARG(argc, argv, 2);\n  if (t == UNDEF) { t = cstr(\"Понятный 3D\"); }\n  t = rt_show(t);\n  if (g3_win) { rt_fail(\"окно уже открыто\"); }\n  g3_load_sdl();\n  if (ccall(g3_f[1], \"u32->i32\", 0x20) != 0) { rt_failf(\"SDL не запустился: %s\", ccall(g3_f[11], \"->i\"), 0, 0); }\n  ccall(g3_f[2], \"i32,i32->i32\", 17, 3); ccall(g3_f[2], \"i32,i32->i32\", 18, 3); ccall(g3_f[2], \"i32,i32->i32\", 21, 1);\n  ccall(g3_f[2], \"i32,i32->i32\", 5, 1); ccall(g3_f[2], \"i32,i32->i32\", 6, 24);\n  g3_win = ccall(g3_f[3], \"i,i32,i32,i32,i32,u32->i\", S(t), 0x2FFF0000, 0x2FFF0000, w, h, 0x2 | 0x4 | 0x20);\n  if (!g3_win) { rt_failf(\"не удалось открыть окно: %s\", ccall(g3_f[11], \"->i\"), 0, 0); }\n  g3_ctx = ccall(g3_f[4], \"i->i\", g3_win);\n  if (!g3_ctx) { rt_failf(\"не удалось создать контекст OpenGL 3.3: %s\", ccall(g3_f[11], \"->i\"), 0, 0); }\n  ccall(g3_f[5], \"i32->i32\", 1);\n  g3_load_gl();\n  g3_w = w; g3_h = h; g3_size();\n  ccall(g3_f[42], \"u32->v\", 0x0B71);\n  g3_keys = ccall(g3_f[8], \"i->i\", 0);\n  g3_capm = 64; g3_meshes = xmalloc(g3_capm * 32); g3_nmesh = 0;\n  return NUL;\n}\nfn g3_size() { var a[1]; var b[1]; a[0] = 0; b[0] = 0; ccall(g3_f[12], \"i,i,i->v\", g3_win, a, b); g3_w = lds32(a); g3_h = lds32(b); ccall(g3_f[43], \"i32,i32,i32,i32->v\", 0, 0, g3_w, g3_h); return 0; }\nfn g3_shader_fail(kind, sh) {\n  var log = calloc(4096, 1); ccall(g3_f[48], \"u32,i32,i,i->v\", sh, 4000, 0, log);\n  var b = sb_new(); sb_cs(b, kind); sb_cs(b, \" шейдер не скомпилировался: \"); sb_cs(b, log); free(log);\n  rt_throw(sb_done(b)); return 0;\n}\nfn g3_compile(type, src, kind) {\n  var sh = ccall(g3_f[44], \"u32->u32\", type);\n  var pp[1]; pp[0] = S(src);\n  ccall(g3_f[45], \"u32,i32,i,i->v\", sh, 1, pp, 0);\n  ccall(g3_f[46], \"u32->v\", sh);\n  var ok[1]; ok[0] = 0; ccall(g3_f[47], \"u32,u32,i->v\", sh, 0x8B81, ok);\n  if (ld32(ok) == 0) { g3_shader_fail(kind, sh); }\n  return sh;\n}\nfn b_g3_shejder(F, self, argc, argv) {\n  g3_need();\n  var vs = need_str(A0(argc, argv), \"вершинный шейдер\"); var fs = need_str(A1(argc, argv), \"фрагментный шейдер\");\n  var v = g3_compile(0x8B31, vs, \"вершинный\"); var f = g3_compile(0x8B30, fs, \"фрагментный\");\n  var p = ccall(g3_f[49], \"->u32\");\n  ccall(g3_f[50], \"u32,u32->v\", p, v); ccall(g3_f[50], \"u32,u32->v\", p, f); ccall(g3_f[51], \"u32->v\", p);\n  var ok[1]; ok[0] = 0; ccall(g3_f[52], \"u32,u32,i->v\", p, 0x8B82, ok);\n  if (ld32(ok) == 0) {\n    var log = calloc(4096, 1); ccall(g3_f[53], \"u32,i32,i,i->v\", p, 4000, 0, log);\n    var b = sb_new(); sb_cs(b, \"шейдеры не связались: \"); sb_cs(b, log); free(log); rt_throw(sb_done(b));\n  }\n  return i2f(p);\n}\nfn g3_floats(l) {\n  var n = LEN(l); var d = xmalloc(n * 4 + 4); var i = 0;\n  while (i < n) { st32(d + i * 4, f2f32(rt_num(ITEMS(l)[i], \"координата\"))); i += 1; }\n  return d;\n}\nfn b_g3_mesh(F, self, argc, argv) {\n  g3_need();\n  var verts = rt_iter(A0(argc, argv)); var lay = rt_iter(A1(argc, argv)); var idx = ARG(argc, argv, 2);\n  var nl = LEN(lay); var stride = 0; var i = 0;\n  if (nl == 0 || nl > 8) { rt_fail(\"раскладка вершины — список размеров атрибутов, например [3, 3, 2]\"); }\n  while (i < nl) { stride += NI(ITEMS(lay)[i], \"размер атрибута\"); i += 1; }\n  if (LEN(verts) % stride != 0) { rt_failf(\"в списке вершин %d чисел — это не кратно размеру вершины %d\", LEN(verts), stride, 0); }\n  var vao[1]; vao[0] = 0; ccall(g3_f[55], \"i32,i->v\", 1, vao); ccall(g3_f[56], \"u32->v\", ld32(vao));\n  var vbo[1]; vbo[0] = 0; ccall(g3_f[57], \"i32,i->v\", 1, vbo); ccall(g3_f[58], \"u32,u32->v\", 0x8892, ld32(vbo));\n  var d = g3_floats(verts); ccall(g3_f[59], \"u32,i,i,u32->v\", 0x8892, LEN(verts) * 4, d, 0x88E4); free(d);\n  var off = 0; i = 0;\n  while (i < nl) {\n    var sz = NI(ITEMS(lay)[i], \"размер атрибута\");\n    ccall(g3_f[60], \"u32,i32,u32,u8,i32,i->v\", i, sz, 0x1406, 0, stride * 4, off * 4);\n    ccall(g3_f[61], \"u32->v\", i);\n    off += sz; i += 1;\n  }\n  var count = LEN(verts) / stride; var indexed = 0;\n  if (!ISNIL(idx)) {\n    var il = rt_iter(idx); var n = LEN(il); var id = xmalloc(n * 4 + 4); i = 0;\n    while (i < n) { st32(id + i * 4, NI(ITEMS(il)[i], \"номер вершины\")); i += 1; }\n    var ebo[1]; ebo[0] = 0; ccall(g3_f[57], \"i32,i->v\", 1, ebo); ccall(g3_f[58], \"u32,u32->v\", 0x8893, ld32(ebo));\n    ccall(g3_f[59], \"u32,i,i,u32->v\", 0x8893, n * 4, id, 0x88E4); free(id);\n    count = n; indexed = 1;\n  }\n  ccall(g3_f[56], \"u32->v\", 0);\n  if (g3_nmesh >= g3_capm) { g3_capm *= 2; g3_meshes = xrealloc(g3_meshes, g3_capm * 32); }\n  var m = g3_meshes + g3_nmesh * 32; m[0] = ld32(vao); m[1] = count; m[2] = indexed; m[3] = 4;\n  g3_nmesh += 1;\n  return i2f(g3_nmesh);\n}\nfn b_g3_risuj(F, self, argc, argv) {\n  g3_need();\n  var id = NI(A0(argc, argv), \"меш\");\n  if (id < 1 || id > g3_nmesh) { rt_fail(\"нет такого меша\"); }\n  var m = g3_meshes + (id - 1) * 32; var mode = m[3];\n  var mv = A1(argc, argv); if (mv == cstr(\"линии\") || (is_t(mv, T_STR) && str_eqc(mv, \"линии\"))) { mode = 1; }\n  ccall(g3_f[56], \"u32->v\", m[0]);\n  if (m[2]) { ccall(g3_f[63], \"u32,i32,u32,i->v\", mode, m[1], 0x1405, 0); } else { ccall(g3_f[62], \"u32,i32,i32->v\", mode, 0, m[1]); }\n  ccall(g3_f[56], \"u32->v\", 0);\n  return NUL;\n}\nfn b_g3_ispolzovat(F, self, argc, argv) { g3_need(); ccall(g3_f[54], \"u32->v\", NI(A0(argc, argv), \"программа\")); return NUL; }\nfn g3_loc(p, name) { need_str(name, \"имя униформы\"); return ccall(g3_f[64], \"u32,i->i32\", NI(p, \"программа\"), S(name)); }\nfn b_g3_uniforma(F, self, argc, argv) {\n  g3_need();\n  var p = A0(argc, argv); var loc = g3_loc(p, A1(argc, argv)); var v = ARG(argc, argv, 2);\n  ccall(g3_f[54], \"u32->v\", NI(p, \"программа\"));\n  if (isnum(v)) { ccall(g3_f[65], \"i32,f32->v\", loc, v); return NUL; }\n  var l = rt_iter(v); var n = LEN(l); var it = ITEMS(l);\n  if (n == 2) { ccall(g3_f[67], \"i32,f32,f32->v\", loc, rt_num(it[0], \"x\"), rt_num(it[1], \"y\")); return NUL; }\n  if (n == 3) { ccall(g3_f[68], \"i32,f32,f32,f32->v\", loc, rt_num(it[0], \"x\"), rt_num(it[1], \"y\"), rt_num(it[2], \"z\")); return NUL; }\n  if (n == 4) { ccall(g3_f[69], \"i32,f32,f32,f32,f32->v\", loc, rt_num(it[0], \"x\"), rt_num(it[1], \"y\"), rt_num(it[2], \"z\"), rt_num(it[3], \"w\")); return NUL; }\n  if (n == 16) { var d = g3_floats(l); ccall(g3_f[70], \"i32,i32,u8,i->v\", loc, 1, 0, d); free(d); return NUL; }\n  rt_fail(\"униформа: число, вектор из 2–4 чисел или матрица из 16 чисел\");\n  return NUL;\n}\nfn b_g3_uniforma_c(F, self, argc, argv) { g3_need(); var p = A0(argc, argv); var loc = g3_loc(p, A1(argc, argv)); ccall(g3_f[54], \"u32->v\", NI(p, \"программа\")); ccall(g3_f[66], \"i32,i32->v\", loc, NI(ARG(argc, argv, 2), \"значение\")); return NUL; }\nfn g3_tex_upload(w, h, px) {\n  var t[1]; t[0] = 0; ccall(g3_f[71], \"i32,i->v\", 1, t); var id = ld32(t);\n  ccall(g3_f[72], \"u32,u32->v\", 0x0DE1, id);\n  ccall(g3_f[73], \"u32,i32,i32,i32,i32,i32,u32,u32,i->v\", 0x0DE1, 0, 0x1908, w, h, 0, 0x1908, 0x1401, px);\n  ccall(g3_f[75], \"u32->v\", 0x0DE1);\n  ccall(g3_f[74], \"u32,u32,i32->v\", 0x0DE1, 0x2801, 0x2703); ccall(g3_f[74], \"u32,u32,i32->v\", 0x0DE1, 0x2800, 0x2601);\n  ccall(g3_f[74], \"u32,u32,i32->v\", 0x0DE1, 0x2802, 0x2901); ccall(g3_f[74], \"u32,u32,i32->v\", 0x0DE1, 0x2803, 0x2901);\n  return i2f(id);\n}\nfn b_g3_tekstura(F, self, argc, argv) {\n  g3_need();\n  var w = NI(A0(argc, argv), \"ширина\"); var h = NI(A1(argc, argv), \"высота\"); var l = rt_iter(ARG(argc, argv, 2));\n  if (LEN(l) != w * h * 4) { rt_failf(\"в списке пикселей должно быть ширина × высота × 4 = %d чисел (R, G, B, A от 0 до 255), а их %d\", w * h * 4, LEN(l), 0); }\n  var px = xmalloc(w * h * 4 + 4); var i = 0;\n  while (i < w * h * 4) { st8(px + i, NI(ITEMS(l)[i], \"цвет\")); i += 1; }\n  var r = g3_tex_upload(w, h, px); free(px); return r;\n}\nfn b_g3_tekstura_fajl(F, self, argc, argv) {\n  g3_need();\n  var p = need_str(A0(argc, argv), \"путь к картинке\");\n  var s = g2_need_img(S(p));\n  var c = ccall(g3_f[18], \"i,u32,u32->i\", s, 0x16762004, 0); ccall(g3_f[16], \"i->v\", s);\n  if (!c) { rt_fail(\"не удалось преобразовать картинку\"); }\n  var w = lds32(c + 16); var h = lds32(c + 20); var pitch = lds32(c + 24); var px = ld(c + 32);\n  var buf = xmalloc(w * h * 4 + 4); var y = 0;\n  while (y < h) { memcpy(buf + (h - 1 - y) * w * 4, px + y * pitch, w * 4); y += 1; }\n  ccall(g3_f[16], \"i->v\", c);\n  var r = g3_tex_upload(w, h, buf); free(buf); return r;\n}\nfn b_g3_tekstura_slot(F, self, argc, argv) {\n  g3_need(); var t = NI(A0(argc, argv), \"текстура\"); var s = 0; if (argc > 1) { s = NI(argv[1], \"слот\"); }\n  ccall(g3_f[76], \"u32->v\", 0x84C0 + s); ccall(g3_f[72], \"u32,u32->v\", 0x0DE1, t); return NUL;\n}\nfn b_g3_ochistit(F, self, argc, argv) {\n  g3_need();\n  var r = 0.0; var g = 0.0; var b = 0.0; if (argc > 2) { r = rt_num(argv[0], \"красный\"); g = rt_num(argv[1], \"зелёный\"); b = rt_num(argv[2], \"синий\"); }\n  ccall(g3_f[40], \"f32,f32,f32,f32->v\", r, g, b, 1.0);\n  ccall(g3_f[41], \"u32->v\", 0x4000 | 0x100);\n  return NUL;\n}\nfn b_g3_rezhim(F, self, argc, argv) {\n  g3_need(); var m = need_str(A0(argc, argv), \"режим\"); var on = rt_truth(A1(argc, argv)); var cap = 0;\n  if (str_eqc(m, \"глубина\")) { cap = 0x0B71; } else if (str_eqc(m, \"отсечение\")) { cap = 0x0B44; } else if (str_eqc(m, \"прозрачность\")) { cap = 0x0BE2; ccall(g3_f[79], \"u32,u32->v\", 0x0302, 0x0303); }\n  else { rt_fail(\"режим: «глубина», «отсечение» или «прозрачность»\"); }\n  if (on) { ccall(g3_f[42], \"u32->v\", cap); } else { ccall(g3_f[78], \"u32->v\", cap); }\n  return NUL;\n}\nfn g3_poll() {\n  var ev = calloc(64, 1);\n  g3_mdx = 0; g3_mdy = 0;\n  while (ccall(g3_f[7], \"i->i32\", ev) != 0) {\n    var t = ld32(ev);\n    if (t == 0x100) { g3_run = 0; }\n    else if (t == 0x300 && ld32(ev + 16) == 41) { g3_run = 0; }\n    else if (t == 0x400) { g3_mx = lds32(ev + 20); g3_my = lds32(ev + 24); g3_mdx += lds32(ev + 28); g3_mdy += lds32(ev + 32); }\n    else if (t == 0x401) { g3_mb = g3_mb | (1 << (ld8(ev + 16) - 1)); }\n    else if (t == 0x402) { g3_mb = g3_mb & ~(1 << (ld8(ev + 16) - 1)); }\n    else if (t == 0x200 && ld8(ev + 12) == 6) { g3_size(); }\n  }\n  free(ev);\n  return 0;\n}\nfn b_g3_cikl(F, self, argc, argv) {\n  g3_need();\n  var f = A0(argc, argv);\n  if (!is_t(f, T_FN)) { rt_fail(\"«г3_цикл» ждёт функцию кадра: функция(дт) … конец\"); }\n  g3_run = 1;\n  var last = ccall(g3_f[9], \"->u32\");\n  while (g3_run) {\n    g3_poll();\n    if (!g3_run) { break; }\n    var now = ccall(g3_f[9], \"->u32\");\n    var dt = fdiv(i2f(now - last), 1000.0); last = now;\n    var a[1]; a[0] = dt;\n    rt_callv(f, 1, a);\n    out_flush();\n    ccall(g3_f[6], \"i->v\", g3_win);\n  }\n  return NUL;\n}\nfn b_g3_stop(F, self, argc, argv) { g3_run = 0; return NUL; }\nfn scancode_of(n) {\n  var s = S(n); var bl = (n & LOW48)->blen;\n  if (bl == 1) { var c = ld8(s); if (c >= 'a' && c <= 'z') { return 4 + c - 'a'; } if (c >= 'A' && c <= 'Z') { return 4 + c - 'A'; } if (c >= '1' && c <= '9') { return 30 + c - '1'; } if (c == '0') { return 39; } }\n  if (str_eqc(n, \"пробел\")) { return 44; } if (str_eqc(n, \"ввод\")) { return 40; } if (str_eqc(n, \"выход\")) { return 41; } if (str_eqc(n, \"стереть\")) { return 42; } if (str_eqc(n, \"таб\")) { return 43; }\n  if (str_eqc(n, \"вправо\")) { return 79; } if (str_eqc(n, \"влево\")) { return 80; } if (str_eqc(n, \"вниз\")) { return 81; } if (str_eqc(n, \"вверх\")) { return 82; }\n  if (str_eqc(n, \"шифт\")) { return 225; } if (str_eqc(n, \"контрол\")) { return 224; }\n  // русская раскладка: ц у к е н … по местам клавиш\n  var ru = \"йцукенгшщзхъфывапролджэячсмитьбю\"; var en = \"qwertyuiop[]asdfghjkl;'zxcvbnm,.\";\n  var o[1]; if (bl == 2) { utf8_dec(s, 2, 0, o); var i = 0; var k = 0; var ch[1]; while (i < 64) { var ln = utf8_dec(ru, 64, i, ch); if (ch[0] == o[0]) { var e = ld8(en + k); if (e >= 'a' && e <= 'z') { return 4 + e - 'a'; } return 0; } i += ln; k += 1; } }\n  return 0;\n}\nfn b_g3_klavisha(F, self, argc, argv) {\n  g3_need(); var n = need_str(A0(argc, argv), \"клавиша\"); var sc = scancode_of(n);\n  if (sc == 0) { rt_failf(\"неизвестная клавиша «%s»\", S(n), 0, 0); }\n  return BOOLV(ld8(g3_keys + sc));\n}\nfn b_g3_mysh(F, self, argc, argv) {\n  g3_need(); var l = list_new(5);\n  list_push(l, i2f(g3_mx)); list_push(l, i2f(g3_my)); list_push(l, BOOLV(g3_mb & 1)); list_push(l, i2f(g3_mdx)); list_push(l, i2f(g3_mdy));\n  return l;\n}\nfn b_g3_zahvat(F, self, argc, argv) { g3_need(); ccall(g3_f[10], \"i32->i32\", rt_truth(A0(argc, argv))); return NUL; }\nfn b_g3_razmer(F, self, argc, argv) { g3_need(); var l = list_new(2); list_push(l, i2f(g3_w)); list_push(l, i2f(g3_h)); return l; }\nfn b_g3_vremya(F, self, argc, argv) { g3_need(); return fdiv(i2f(ccall(g3_f[9], \"->u32\")), 1000.0); }\nfn b_g3_snimok(F, self, argc, argv) {\n  g3_need(); var p = need_str(A0(argc, argv), \"путь\");\n  var w = g3_w; var h = g3_h; var px = xmalloc(w * h * 4 + 4); var fl = xmalloc(w * h * 4 + 4);\n  ccall(g3_f[77], \"i32,i32,i32,i32,u32,u32,i->v\", 0, 0, w, h, 0x1908, 0x1401, px);\n  var y = 0; while (y < h) { memcpy(fl + (h - 1 - y) * w * 4, px + y * w * 4, w * 4); y += 1; }\n  var s = ccall(g3_f[15], \"i,i32,i32,i32,i32,u32,u32,u32,u32->i\", fl, w, h, 32, w * 4, 0xFF, 0xFF00, 0xFF0000, 0);\n  var rw = ccall(g3_f[13], \"i,i->i\", S(p), \"wb\");\n  if (!s || !rw) { rt_fail(\"не удалось сохранить снимок\"); }\n  ccall(g3_f[14], \"i,i,i32->i32\", s, rw, 1); ccall(g3_f[16], \"i->v\", s);\n  free(px); free(fl);\n  return NUL;\n}\n\nfn b_g3_tekst(F, self, argc, argv) { g3_need(); return NUL; }\nfn b_g3_panel(F, self, argc, argv) { g3_need(); return NUL; }\nfn b_g3_dzhojstik(F, self, argc, argv) {\n  g3_need();\n  var dx = 0.0; var dy = 0.0;\n  if (ld8(g3_keys + 4) || ld8(g3_keys + 80)) { dx = fsub(dx, 1.0); }\n  if (ld8(g3_keys + 7) || ld8(g3_keys + 79)) { dx = fadd(dx, 1.0); }\n  if (ld8(g3_keys + 26) || ld8(g3_keys + 82)) { dy = fsub(dy, 1.0); }\n  if (ld8(g3_keys + 22) || ld8(g3_keys + 81)) { dy = fadd(dy, 1.0); }\n  var l = list_new(2); list_push(l, dx); list_push(l, dy);\n  return l;\n}\nfn b_g3_knopka(F, self, argc, argv) {\n  g3_need();\n  if (!(g3_mb & 1)) { return FALSEV; }\n  var x = NI(ARG(argc, argv, 2), \"x\"); var y = NI(ARG(argc, argv, 3), \"y\");\n  var w = 120; if (argc > 4) { w = NI(ARG(argc, argv, 4), \"ш\"); }\n  var h = 44; if (argc > 5) { h = NI(ARG(argc, argv, 5), \"в\"); }\n  return BOOLV(g3_mx >= x && g3_mx <= x + w && g3_my >= y && g3_my <= y + h);\n}\nfn b_g3_tach(F, self, argc, argv) { g3_need(); return list_new(0); }\nfn b_g3_zvuk(F, self, argc, argv) { return NUL; }\n","json":"// JSON: в_json / из_json (как JSON.stringify / JSON.parse в режиме JS).\nfn json_str(b, v) {\n  var p = v & LOW48; var s = p->sp; var n = p->blen; var i = 0; var nb[2];\n  sb_byte(b, '\"');\n  while (i < n) {\n    var c = ld8(s + i);\n    if (c == '\"') { sb_cs(b, \"\\\\\\\"\"); }\n    else if (c == '\\\\') { sb_cs(b, \"\\\\\\\\\"); }\n    else if (c == 10) { sb_cs(b, \"\\\\n\"); }\n    else if (c == 13) { sb_cs(b, \"\\\\r\"); }\n    else if (c == 9) { sb_cs(b, \"\\\\t\"); }\n    else if (c == 8) { sb_cs(b, \"\\\\b\"); }\n    else if (c == 12) { sb_cs(b, \"\\\\f\"); }\n    else if (c < 32) { snprintf(nb, 16, \"\\\\u%04x\", c); sb_cs(b, nb); }\n    else { sb_byte(b, c); }\n    i += 1;\n  }\n  sb_byte(b, '\"');\n  return 0;\n}\nfn json_nl(b, ind, lvl) { if (ind > 0) { sb_byte(b, 10); var i = 0; while (i < ind * lvl) { sb_byte(b, ' '); i += 1; } } return 0; }\nfn json_key(b, k) {\n  if (is_t(k, T_STR)) { json_str(b, k); return 0; }\n  var t = 0; if (isnum(k)) { t = rt_show_js(k); } else { t = rt_show(k); } json_str(b, t); return 0;\n}\nfn json_to(b, v, ind, lvl) {\n  if (lvl > 200) { rt_fail(\"слишком глубокая вложенность значения\"); }\n  if (ISNIL(v)) { sb_cs(b, \"null\"); return 0; }\n  if (v == TRUEV) { sb_cs(b, \"true\"); return 0; }\n  if (v == FALSEV) { sb_cs(b, \"false\"); return 0; }\n  if (isnum(v)) { if (fne(v, v) || feq(v, 1e400) || feq(v, -1e400)) { sb_cs(b, \"null\"); return 0; } var nb[8]; js_num(v, nb); sb_cs(b, nb); return 0; }\n  if (is_t(v, T_STR)) { json_str(b, v); return 0; }\n  var i = 0; var first = 1;\n  if (is_t(v, T_LIST) || is_t(v, T_SET)) {\n    var l = v; if (is_t(v, T_SET)) { l = rt_iter(v); }\n    if (LEN(l) == 0) { sb_cs(b, \"[]\"); return 0; }\n    sb_byte(b, '[');\n    while (i < LEN(l)) { if (i) { sb_byte(b, ','); } json_nl(b, ind, lvl + 1); json_to(b, ITEMS(l)[i], ind, lvl + 1); i += 1; }\n    json_nl(b, ind, lvl); sb_byte(b, ']'); return 0;\n  }\n  var d = 0;\n  if (is_t(v, T_DICT)) { d = v; }\n  else if (is_t(v, T_OBJ)) { d = (v & LOW48)->fields; }\n  else { rt_failf(\"значение типа «%s» нельзя записать в JSON\", type_name(v), 0, 0); }\n  var n = dict_n(d);\n  sb_byte(b, '{');\n  while (i < n) {\n    var k = dict_k(d, i);\n    if (k != UNDEF && !(is_t(v, T_OBJ) && is_t(k, T_STR) && (k & LOW48)->blen >= 2 && ld8((k & LOW48)->sp) == '_' && ld8((k & LOW48)->sp + 1) == '_')) {\n      if (!first) { sb_byte(b, ','); }\n      first = 0;\n      json_nl(b, ind, lvl + 1); json_key(b, k); sb_byte(b, ':'); if (ind > 0) { sb_byte(b, ' '); }\n      json_to(b, dict_v(d, i), ind, lvl + 1);\n    }\n    i += 1;\n  }\n  if (first) { sb_byte(b, '}'); return 0; }\n  json_nl(b, ind, lvl); sb_byte(b, '}');\n  return 0;\n}\nfn b_v_json(F, self, argc, argv) {\n  var v = A0(argc, argv); var iv = A1(argc, argv); var ind = 0;\n  if (iv != UNDEF) { rt_num(iv, \"отступ\"); ind = f2i(ftrunc(iv)); if (flt(iv, 1.0)) { ind = 0; } if (ind > 10) { ind = 10; } }\n  if (v == UNDEF) { return NUL; }\n  var b = sb_new(); json_to(b, v, ind, 0); return sb_done(b);\n}\n// ---- разбор ----\nglobal jp_s; global jp_n; global jp_i;\nfn jp_fail(what) { rt_failf(\"текст не похож на JSON: %s (позиция %d)\", what, jp_i, 0); return 0; }\nfn jp_ws() { while (jp_i < jp_n) { var c = ld8(jp_s + jp_i); if (c == ' ' || c == 9 || c == 10 || c == 13) { jp_i += 1; } else { break; } } return 0; }\nfn jp_hex4() {\n  var r = 0; var k = 0;\n  while (k < 4) {\n    if (jp_i >= jp_n) { jp_fail(\"обрыв в \\\\u\"); }\n    var c = ld8(jp_s + jp_i); var d = 0;\n    if (c >= '0' && c <= '9') { d = c - '0'; } else if (c >= 'a' && c <= 'f') { d = c - 'a' + 10; } else if (c >= 'A' && c <= 'F') { d = c - 'A' + 10; } else { jp_fail(\"плохое \\\\u\"); }\n    r = r * 16 + d; jp_i += 1; k += 1;\n  }\n  return r;\n}\nfn jp_string() {\n  jp_i += 1; var b = sb_new(); var eb[2];\n  while (1) {\n    if (jp_i >= jp_n) { sb_free(b); jp_fail(\"незакрытая строка\"); }\n    var c = ld8(jp_s + jp_i);\n    if (c == '\"') { jp_i += 1; break; }\n    if (c < 32) { sb_free(b); jp_fail(\"управляющий символ в строке\"); }\n    if (c == '\\\\') {\n      jp_i += 1; if (jp_i >= jp_n) { jp_fail(\"обрыв строки\"); }\n      var e = ld8(jp_s + jp_i); jp_i += 1;\n      if (e == 'n') { sb_byte(b, 10); } else if (e == 't') { sb_byte(b, 9); } else if (e == 'r') { sb_byte(b, 13); }\n      else if (e == 'b') { sb_byte(b, 8); } else if (e == 'f') { sb_byte(b, 12); }\n      else if (e == '\"' || e == '\\\\' || e == '/') { sb_byte(b, e); }\n      else if (e == 'u') {\n        var cp = jp_hex4();\n        if (cp >= 0xD800 && cp < 0xDC00 && jp_i + 1 < jp_n && ld8(jp_s + jp_i) == '\\\\' && ld8(jp_s + jp_i + 1) == 'u') {\n          jp_i += 2; var lo = jp_hex4(); cp = 0x10000 + ((cp - 0xD800) << 10) + (lo - 0xDC00);\n        }\n        var k = utf8_enc(cp, eb); sb_add(b, eb, k);\n      } else { sb_free(b); jp_fail(\"плохая escape-последовательность\"); }\n    } else { sb_byte(b, c); jp_i += 1; }\n  }\n  return sb_done(b);\n}\nfn jp_value(depth) {\n  if (depth > 500) { jp_fail(\"слишком глубоко\"); }\n  jp_ws();\n  if (jp_i >= jp_n) { jp_fail(\"неожиданный конец\"); }\n  var c = ld8(jp_s + jp_i);\n  if (c == '\"') { return jp_string(); }\n  if (c == '{') {\n    jp_i += 1; var d = dict_new(0); jp_ws();\n    if (jp_i < jp_n && ld8(jp_s + jp_i) == '}') { jp_i += 1; return d; }\n    while (1) {\n      jp_ws(); if (jp_i >= jp_n || ld8(jp_s + jp_i) != '\"') { jp_fail(\"ожидался ключ в кавычках\"); }\n      var k = jp_string(); jp_ws();\n      if (jp_i >= jp_n || ld8(jp_s + jp_i) != ':') { jp_fail(\"ожидалось «:»\"); }\n      jp_i += 1;\n      var v = jp_value(depth + 1);\n      dict_set(d, k, v); jp_ws();\n      if (jp_i < jp_n && ld8(jp_s + jp_i) == ',') { jp_i += 1; continue; }\n      if (jp_i < jp_n && ld8(jp_s + jp_i) == '}') { jp_i += 1; return d; }\n      jp_fail(\"ожидалось «,» или «}»\");\n    }\n  }\n  if (c == '[') {\n    jp_i += 1; var l = list_new(4); jp_ws();\n    if (jp_i < jp_n && ld8(jp_s + jp_i) == ']') { jp_i += 1; return l; }\n    while (1) {\n      var x = jp_value(depth + 1); list_push(l, x); jp_ws();\n      if (jp_i < jp_n && ld8(jp_s + jp_i) == ',') { jp_i += 1; continue; }\n      if (jp_i < jp_n && ld8(jp_s + jp_i) == ']') { jp_i += 1; return l; }\n      jp_fail(\"ожидалось «,» или «]»\");\n    }\n  }\n  if (jp_n - jp_i >= 4 && memcmp(jp_s + jp_i, \"true\", 4) == 0) { jp_i += 4; return TRUEV; }\n  if (jp_n - jp_i >= 5 && memcmp(jp_s + jp_i, \"false\", 5) == 0) { jp_i += 5; return FALSEV; }\n  if (jp_n - jp_i >= 4 && memcmp(jp_s + jp_i, \"null\", 4) == 0) { jp_i += 4; return NUL; }\n  if (c == '-' || (c >= '0' && c <= '9')) {\n    var st = jp_i; if (c == '-') { jp_i += 1; }\n    if (jp_i >= jp_n || ld8(jp_s + jp_i) < '0' || ld8(jp_s + jp_i) > '9') { jp_fail(\"плохое число\"); }\n    if (ld8(jp_s + jp_i) == '0') { jp_i += 1; } else { while (jp_i < jp_n && ld8(jp_s + jp_i) >= '0' && ld8(jp_s + jp_i) <= '9') { jp_i += 1; } }\n    if (jp_i < jp_n && ld8(jp_s + jp_i) == '.') { jp_i += 1; if (jp_i >= jp_n || ld8(jp_s + jp_i) < '0' || ld8(jp_s + jp_i) > '9') { jp_fail(\"плохое число\"); } while (jp_i < jp_n && ld8(jp_s + jp_i) >= '0' && ld8(jp_s + jp_i) <= '9') { jp_i += 1; } }\n    if (jp_i < jp_n && (ld8(jp_s + jp_i) == 'e' || ld8(jp_s + jp_i) == 'E')) { jp_i += 1; if (jp_i < jp_n && (ld8(jp_s + jp_i) == '+' || ld8(jp_s + jp_i) == '-')) { jp_i += 1; } if (jp_i >= jp_n || ld8(jp_s + jp_i) < '0' || ld8(jp_s + jp_i) > '9') { jp_fail(\"плохое число\"); } while (jp_i < jp_n && ld8(jp_s + jp_i) >= '0' && ld8(jp_s + jp_i) <= '9') { jp_i += 1; } }\n    var nb[8]; var len = jp_i - st; if (len > 60) { len = 60; }\n    memcpy(nb, jp_s + st, len); st8(nb + len, 0);\n    return strtod(nb, 0);\n  }\n  jp_fail(\"неожиданный символ\");\n  return NUL;\n}\nfn b_iz_json(F, self, argc, argv) {\n  var t = A0(argc, argv);\n  need_str(t, \"текст JSON\");\n  var ss = jp_s; var sn = jp_n; var si = jp_i;\n  jp_s = (t & LOW48)->sp; jp_n = (t & LOW48)->blen; jp_i = 0;\n  var v = jp_value(0); jp_ws();\n  if (jp_i < jp_n) { jp_fail(\"лишние символы в конце\"); }\n  jp_s = ss; jp_n = sn; jp_i = si;\n  return v;\n}\n","methods":"// Встроенные функции значений: строки, списки, словари, множества, числа.\nfn ARG(argc, argv, i) { if (i < argc) { return argv[i]; } return UNDEF; }\nfn need_str(v, what) { if (!is_t(v, T_STR)) { if (what == 0) { what = \"значение\"; } rt_failf(\"%s должно быть строкой, а получено: %s\", what, type_name(v), 0); } return v; }\nfn need_fn(f, what) { if (!is_t(f, T_FN) && !is_t(f, T_CLASS)) { rt_failf(\"«%s» должно быть функцией, а получено: %s\", what, type_name(f), 0); } return f; }\nfn call1(f, a) { var x[1]; x[0] = a; return rt_callv(f, 1, x); }\nfn call2(f, a, b) { var x[2]; x[0] = a; x[1] = b; return rt_callv(f, 2, x); }\nfn no_regex() { rt_fail(\"шаблоны (регулярные выражения) пока не поддерживаются в нативной сборке — используйте «Понятный» через JavaScript\"); return 0; }\n// ---------- регистр букв ----------\nfn cp_upper(c) {\n  if (c >= 'a' && c <= 'z') { return c - 32; }\n  if (c >= 0x430 && c <= 0x44F) { return c - 32; }\n  if (c >= 0x450 && c <= 0x45F) { return c - 80; }\n  if (c >= 0xE0 && c <= 0xFE && c != 0xF7) { return c - 32; }\n  if (c >= 0x3B1 && c <= 0x3C9 && c != 0x3C2) { return c - 32; }\n  if (c == 0xFF) { return 0x178; }\n  return c;\n}\nfn cp_lower(c) {\n  if (c >= 'A' && c <= 'Z') { return c + 32; }\n  if (c >= 0x410 && c <= 0x42F) { return c + 32; }\n  if (c >= 0x400 && c <= 0x40F) { return c + 80; }\n  if (c >= 0xC0 && c <= 0xDE && c != 0xD7) { return c + 32; }\n  if (c >= 0x391 && c <= 0x3A9 && c != 0x3A2) { return c + 32; }\n  return c;\n}\nfn str_map(v, up, onlyFirst) {\n  var p = v & LOW48; var b = sb_new(); var i = 0; var tmp[1]; var o[1]; var first = 1;\n  while (i < p->blen) {\n    var n = utf8_dec(p->sp, p->blen, i, tmp); var c = tmp[0];\n    if (!onlyFirst || first) { if (up) { c = cp_upper(c); } else { c = cp_lower(c); } }\n    first = 0;\n    var k = utf8_enc(c, o); sb_add(b, o, k); i += n;\n  }\n  return sb_done(b);\n}\nfn is_ws(c) { return c == 32 || (c >= 9 && c <= 13) || c == 0xA0 || c == 0x1680 || (c >= 0x2000 && c <= 0x200A) || c == 0x2028 || c == 0x2029 || c == 0x202F || c == 0x205F || c == 0x3000 || c == 0xFEFF; }\nfn str_trim(v, left, right) {\n  var p = v & LOW48; var s = p->sp; var n = p->blen; var a = 0; var b = n; var tmp[1];\n  if (left) { while (a < n) { var k = utf8_dec(s, n, a, tmp); if (!is_ws(tmp[0])) { break; } a += k; } }\n  if (right) { while (b > a) { var j = b - 1; while (j > a && (ld8(s + j) & 0xC0) == 0x80) { j -= 1; } utf8_dec(s, n, j, tmp); if (!is_ws(tmp[0])) { break; } b = j; } }\n  return strn(s + a, b - a);\n}\nfn cp_index(v, byteoff) { if (byteoff < 0) { return -1; } return utf8_count(S(v), byteoff); }\nfn slice_idx(x, n, def) {\n  if (x == UNDEF) { return def; }\n  var d = ftrunc(x); if (fne(d, d)) { d = 0.0; }\n  if (flt(d, 0.0)) { d = fadd(d, i2f(n)); if (flt(d, 0.0)) { d = 0.0; } }\n  if (fgt(d, i2f(n))) { return n; }\n  return f2i(d);\n}\nfn split_str(s, sep) {\n  var r = list_new(4); var sp = sep & LOW48; var p = s & LOW48;\n  if (sp->blen == 0) { return rt_iter(s); }\n  var from = 0;\n  while (1) { var j = str_find(s, sep, from); if (j < 0) { break; } list_push(r, strn(p->sp + from, j - from)); from = j + sp->blen; }\n  list_push(r, strn(p->sp + from, p->blen - from));\n  return r;\n}\nfn m_upper(F, self, argc, argv) { return str_map(self, 1, 0); }\nfn m_lower(F, self, argc, argv) { return str_map(self, 0, 0); }\nfn m_capital(F, self, argc, argv) { return str_map(self, 1, 1); }\nfn m_trim(F, self, argc, argv) { return str_trim(self, 1, 1); }\nfn m_triml(F, self, argc, argv) { return str_trim(self, 1, 0); }\nfn m_trimr(F, self, argc, argv) { return str_trim(self, 0, 1); }\nfn m_s_contains(F, self, argc, argv) { return BOOLV(str_find(self, need_str(ARG(argc, argv, 0), \"что искать\"), 0) >= 0); }\nfn m_replace(F, self, argc, argv) {\n  var a = need_str(ARG(argc, argv, 0), \"что заменить\"); var bs = rt_show(ARG(argc, argv, 1));\n  var parts = split_str(self, a);\n  var b = sb_new(); var i = 0;\n  while (i < LEN(parts)) { if (i) { sb_v(b, bs); } sb_v(b, ITEMS(parts)[i]); i += 1; }\n  return sb_done(b);\n}\nfn m_split(F, self, argc, argv) {\n  var sep = ARG(argc, argv, 0);\n  if (ISNIL(sep)) {\n    var r = list_new(4); var p = self & LOW48; var i = 0; var tmp[1]; var start = -1;\n    while (i < p->blen) { var k = utf8_dec(p->sp, p->blen, i, tmp); if (is_ws(tmp[0])) { if (start >= 0) { list_push(r, strn(p->sp + start, i - start)); start = -1; } } else if (start < 0) { start = i; } i += k; }\n    if (start >= 0) { list_push(r, strn(p->sp + start, p->blen - start)); }\n    return r;\n  }\n  return split_str(self, need_str(sep, \"разделитель\"));\n}\nfn m_starts(F, self, argc, argv) { var x = need_str(ARG(argc, argv, 0), 0); var p = self & LOW48; var q = x & LOW48; return BOOLV(q->blen <= p->blen && memcmp(p->sp, q->sp, q->blen) == 0); }\nfn m_ends(F, self, argc, argv) { var x = need_str(ARG(argc, argv, 0), 0); var p = self & LOW48; var q = x & LOW48; return BOOLV(q->blen <= p->blen && memcmp(p->sp + p->blen - q->blen, q->sp, q->blen) == 0); }\nfn m_s_repeat(F, self, argc, argv) { return rt_mul(self, rt_num(ARG(argc, argv, 0), \"количество\")); }\nfn m_s_slice(F, self, argc, argv) {\n  var n = (self & LOW48)->clen;\n  var a = slice_idx(rt_num(ARG(argc, argv, 0), \"начало\"), n, 0);\n  var bv = ARG(argc, argv, 1); if (bv != UNDEF) { rt_num(bv, \"конец\"); }\n  var b = slice_idx(bv, n, n);\n  return str_sub(self, a, b);\n}\nfn m_s_find(F, self, argc, argv) { return i2f(cp_index(self, str_find(self, need_str(ARG(argc, argv, 0), 0), 0))); }\nfn m_s_findlast(F, self, argc, argv) {\n  var x = need_str(ARG(argc, argv, 0), 0); var last = -1; var from = 0;\n  while (1) { var j = str_find(self, x, from); if (j < 0) { break; } last = j; from = j + 1; if (from > (self & LOW48)->blen) { break; } }\n  return i2f(cp_index(self, last));\n}\nfn m_chars(F, self, argc, argv) { return rt_iter(self); }\nfn m_s_len(F, self, argc, argv) { return i2f((self & LOW48)->clen); }\nfn m_s_num(F, self, argc, argv) { return to_num(self); }\nfn m_s_rev(F, self, argc, argv) { var l = rt_iter(self); var b = sb_new(); var i = LEN(l) - 1; while (i >= 0) { sb_v(b, ITEMS(l)[i]); i -= 1; } return sb_done(b); }\nfn m_s_code(F, self, argc, argv) { var p = self & LOW48; if (p->blen == 0) { rt_fail(\"у пустой строки нет кода символа\"); } var tmp[1]; utf8_dec(p->sp, p->blen, 0, tmp); return i2f(tmp[0]); }\nfn m_regex(F, self, argc, argv) { return no_regex(); }\n// ---------- списки ----------\nfn m_l_add(F, self, argc, argv) { mutate(self); list_push(self, ARG(argc, argv, 0)); return self; }\nfn m_l_insert(F, self, argc, argv) {\n  mutate(self);\n  var n = LEN(self); var i = slice_idx(rt_num(ARG(argc, argv, 0), \"номер\"), n, 0);\n  list_push(self, UNDEF);\n  var a = ITEMS(self); memmove(a + 8 * (i + 1), a + 8 * i, 8 * (n - i)); a[i] = ARG(argc, argv, 1);\n  return self;\n}\nfn m_l_remove(F, self, argc, argv) {\n  mutate(self);\n  if (LEN(self) == 0) { rt_fail(\"нельзя убрать элемент из пустого списка\"); }\n  var iv = ARG(argc, argv, 0); if (iv == UNDEF) { iv = -1.0; }\n  var i = index_of(self, iv, LEN(self)); var a = ITEMS(self); var x = a[i];\n  memmove(a + 8 * i, a + 8 * (i + 1), 8 * (LEN(self) - i - 1)); (self & LOW48)->len = LEN(self) - 1;\n  return x;\n}\nfn m_l_len(F, self, argc, argv) { return i2f(LEN(self)); }\nfn m_l_contains(F, self, argc, argv) { return rt_has(ARG(argc, argv, 0), self); }\nfn m_l_find(F, self, argc, argv) { var x = ARG(argc, argv, 0); var i = 0; while (i < LEN(self)) { if (rt_eqb(x, ITEMS(self)[i])) { return i2f(i); } i += 1; } return -1.0; }\nfn list_join(l, sep) {\n  var b = sb_new(); var i = 0;\n  while (i < LEN(l)) { if (i && sep != UNDEF) { sb_v(b, sep); } show_to(b, ITEMS(l)[i], 0, 0); i += 1; }\n  return sb_done(b);\n}\nfn m_l_join(F, self, argc, argv) { var sep = ARG(argc, argv, 0); if (sep != UNDEF) { sep = rt_show(sep); } return list_join(self, sep); }\nglobal sort_fn;\nfn sort_cmp(a, b) {\n  var f = sort_fn;\n  if (f != UNDEF) { var r = rt_num(call2(f, a, b), \"результат сравнения\"); if (flt(r, 0.0)) { return -1; } if (fgt(r, 0.0)) { return 1; } return 0; }\n  if (isnum(a) && isnum(b)) { if (flt(a, b)) { return -1; } if (fgt(a, b)) { return 1; } return 0; }\n  return str_cmp(rt_show(a), rt_show(b));\n}\nfn list_sort(l, f) {\n  if (f != UNDEF) { need_fn(f, \"сравнение\"); }\n  var saved = sort_fn; sort_fn = f;\n  var n = LEN(l); var tmp = rt_list(n, ITEMS(l)); var a = ITEMS(l); var t = ITEMS(tmp);\n  var width = 1;\n  while (width < n) {\n    var i = 0;\n    while (i < n) {\n      var mid = i + width; var hi = i + 2 * width; if (mid > n) { mid = n; } if (hi > n) { hi = n; }\n      var x = i; var y = mid; var k = i;\n      while (x < mid && y < hi) { if (sort_cmp(a[y], a[x]) < 0) { t[k] = a[y]; y += 1; } else { t[k] = a[x]; x += 1; } k += 1; }\n      while (x < mid) { t[k] = a[x]; x += 1; k += 1; }\n      while (y < hi) { t[k] = a[y]; y += 1; k += 1; }\n      i += 2 * width;\n    }\n    memcpy(a, t, n * 8);\n    width = width * 2;\n  }\n  sort_fn = saved;\n  return l;\n}\nfn m_l_sort(F, self, argc, argv) { mutate(self); return list_sort(self, ARG(argc, argv, 0)); }\nfn m_l_sorted(F, self, argc, argv) { return list_sort(rt_list(LEN(self), ITEMS(self)), ARG(argc, argv, 0)); }\nfn m_l_reverse(F, self, argc, argv) { mutate(self); var a = ITEMS(self); var i = 0; var j = LEN(self) - 1; while (i < j) { var t = a[i]; a[i] = a[j]; a[j] = t; i += 1; j -= 1; } return self; }\nfn m_l_reversed(F, self, argc, argv) { var r = rt_list(LEN(self), ITEMS(self)); return m_l_reverse(0, r, 0, 0); }\nfn m_l_slice(F, self, argc, argv) {\n  var n = LEN(self);\n  var a = slice_idx(rt_num(ARG(argc, argv, 0), \"начало\"), n, 0);\n  var bv = ARG(argc, argv, 1); if (bv != UNDEF) { rt_num(bv, \"конец\"); }\n  var b = slice_idx(bv, n, n); if (b < a) { b = a; }\n  return rt_list(b - a, ITEMS(self) + 8 * a);\n}\nfn m_l_filter(F, self, argc, argv) { var f = need_fn(ARG(argc, argv, 0), \"условие\"); var r = list_new(4); var i = 0; while (i < LEN(self)) { var x = ITEMS(self)[i]; if (rt_truth(call1(f, x))) { list_push(r, x); } i += 1; } return r; }\nfn m_l_map(F, self, argc, argv) { var f = need_fn(ARG(argc, argv, 0), \"преобразование\"); var r = list_new(LEN(self)); var i = 0; while (i < LEN(self)) { list_push(r, call1(f, ITEMS(self)[i])); i += 1; } return r; }\nfn m_l_reduce(F, self, argc, argv) {\n  var f = need_fn(ARG(argc, argv, 0), \"функция\"); var i = 0; var acc = UNDEF;\n  if (argc >= 2 && argv[1] != UNDEF) { acc = argv[1]; } else { if (LEN(self) == 0) { rt_fail(\"нельзя свернуть пустой список без начального значения\"); } acc = ITEMS(self)[0]; i = 1; }\n  while (i < LEN(self)) { acc = call2(f, acc, ITEMS(self)[i]); i += 1; }\n  return acc;\n}\nfn m_l_each(F, self, argc, argv) { var f = need_fn(ARG(argc, argv, 0), \"функция\"); var i = 0; while (i < LEN(self)) { call1(f, ITEMS(self)[i]); i += 1; } return NUL; }\nfn m_l_sum(F, self, argc, argv) { var acc = 0.0; var i = 0; while (i < LEN(self)) { acc = rt_plus(acc, ITEMS(self)[i]); i += 1; } return acc; }\nfn m_l_first(F, self, argc, argv) { if (LEN(self)) { return ITEMS(self)[0]; } return NUL; }\nfn m_l_last(F, self, argc, argv) { if (LEN(self)) { return ITEMS(self)[LEN(self) - 1]; } return NUL; }\nfn m_l_copy(F, self, argc, argv) { return rt_list(LEN(self), ITEMS(self)); }\nfn m_l_empty(F, self, argc, argv) { return BOOLV(LEN(self) == 0); }\nfn m_l_clear(F, self, argc, argv) { mutate(self); (self & LOW48)->len = 0; return self; }\nfn m_l_any(F, self, argc, argv) { var f = need_fn(ARG(argc, argv, 0), \"условие\"); var i = 0; while (i < LEN(self)) { if (rt_truth(call1(f, ITEMS(self)[i]))) { return TRUEV; } i += 1; } return FALSEV; }\nfn m_l_all(F, self, argc, argv) { var f = need_fn(ARG(argc, argv, 0), \"условие\"); var i = 0; while (i < LEN(self)) { if (!rt_truth(call1(f, ITEMS(self)[i]))) { return FALSEV; } i += 1; } return TRUEV; }\nfn m_l_findwhere(F, self, argc, argv) { var f = need_fn(ARG(argc, argv, 0), \"условие\"); var i = 0; while (i < LEN(self)) { var x = ITEMS(self)[i]; if (rt_truth(call1(f, x))) { return x; } i += 1; } return NUL; }\nfn m_l_indexwhere(F, self, argc, argv) { var f = need_fn(ARG(argc, argv, 0), \"условие\"); var i = 0; while (i < LEN(self)) { if (rt_truth(call1(f, ITEMS(self)[i]))) { return i2f(i); } i += 1; } return -1.0; }\nfn m_l_unique(F, self, argc, argv) {\n  var r = list_new(4); var i = 0;\n  while (i < LEN(self)) { var x = ITEMS(self)[i]; var j = 0; var dup = 0; while (j < i) { if (rt_eqb(x, ITEMS(self)[j])) { dup = 1; break; } j += 1; } if (!dup) { list_push(r, x); } i += 1; }\n  return r;\n}\nfn m_l_toset(F, self, argc, argv) { return rt_setlit(LEN(self), ITEMS(self)); }\n// ---------- словари ----------\nfn m_d_keys(F, self, argc, argv) { return rt_iter(self); }\nfn m_d_values(F, self, argc, argv) { var r = list_new(dict_live(self)); var i = 0; while (i < dict_n(self)) { if (dict_k(self, i) != UNDEF) { list_push(r, dict_v(self, i)); } i += 1; } return r; }\nfn m_d_pairs(F, self, argc, argv) { return rt_pairs(self); }\nfn m_d_has(F, self, argc, argv) { return BOOLV(dict_has(self, ARG(argc, argv, 0))); }\nfn m_d_remove(F, self, argc, argv) { mutate(self); var v = dict_del(self, ARG(argc, argv, 0)); if (v == UNDEF) { return NUL; } return v; }\nfn m_d_get(F, self, argc, argv) { var v = dict_get(self, ARG(argc, argv, 0)); if (v != UNDEF) { return v; } v = ARG(argc, argv, 1); if (v == UNDEF) { return NUL; } return v; }\nfn m_d_len(F, self, argc, argv) { return i2f(dict_live(self)); }\nfn dict_copy(d) { var r = dict_new(is_t(d, T_SET)); var i = 0; while (i < dict_n(d)) { var k = dict_k(d, i); if (k != UNDEF) { dict_set(r, k, dict_v(d, i)); } i += 1; } return r; }\nfn m_d_copy(F, self, argc, argv) { return dict_copy(self); }\nfn m_d_empty(F, self, argc, argv) { return BOOLV(dict_live(self) == 0); }\nfn m_d_clear(F, self, argc, argv) { mutate(self); dict_clear(self); return self; }\nfn m_d_merge(F, self, argc, argv) {\n  var o = ARG(argc, argv, 0); if (!is_t(o, T_DICT)) { rt_fail(\"объединять словарь можно только со словарём\"); }\n  var r = dict_copy(self); var i = 0; while (i < dict_n(o)) { var k = dict_k(o, i); if (k != UNDEF) { dict_set(r, k, dict_v(o, i)); } i += 1; } return r;\n}\nfn m_d_each(F, self, argc, argv) { var f = need_fn(ARG(argc, argv, 0), \"функция\"); var i = 0; while (i < dict_n(self)) { var k = dict_k(self, i); if (k != UNDEF) { call2(f, k, dict_v(self, i)); } i += 1; } return NUL; }\n// ---------- множества ----------\nfn m_st_add(F, self, argc, argv) { mutate(self); dict_set(self, ARG(argc, argv, 0), TRUEV); return self; }\nfn m_st_remove(F, self, argc, argv) { mutate(self); return BOOLV(dict_del(self, ARG(argc, argv, 0)) != UNDEF); }\nfn m_st_has(F, self, argc, argv) { return BOOLV(dict_has(self, ARG(argc, argv, 0))); }\nfn m_st_list(F, self, argc, argv) { return rt_iter(self); }\nfn m_st_union(F, self, argc, argv) { var r = dict_copy(self); var l = rt_iter(ARG(argc, argv, 0)); var i = 0; while (i < LEN(l)) { dict_set(r, ITEMS(l)[i], TRUEV); i += 1; } return r; }\nfn set_of(v) { var l = rt_iter(v); return rt_setlit(LEN(l), ITEMS(l)); }\nfn m_st_inter(F, self, argc, argv) { var b = set_of(ARG(argc, argv, 0)); var r = dict_new(1); var i = 0; while (i < dict_n(self)) { var k = dict_k(self, i); if (k != UNDEF && dict_has(b, k)) { dict_set(r, k, TRUEV); } i += 1; } return r; }\nfn m_st_diff(F, self, argc, argv) { var b = set_of(ARG(argc, argv, 0)); var r = dict_new(1); var i = 0; while (i < dict_n(self)) { var k = dict_k(self, i); if (k != UNDEF && !dict_has(b, k)) { dict_set(r, k, TRUEV); } i += 1; } return r; }\nfn m_st_subset(F, self, argc, argv) { var b = set_of(ARG(argc, argv, 0)); var i = 0; while (i < dict_n(self)) { var k = dict_k(self, i); if (k != UNDEF && !dict_has(b, k)) { return FALSEV; } i += 1; } return TRUEV; }\nfn m_st_each(F, self, argc, argv) { var f = need_fn(ARG(argc, argv, 0), \"функция\"); var l = rt_iter(self); var i = 0; while (i < LEN(l)) { call1(f, ITEMS(l)[i]); i += 1; } return NUL; }\n// ---------- числа ----------\nfn m_n_round(F, self, argc, argv) { var a[2]; a[0] = self; a[1] = ARG(argc, argv, 0); var n = 2; if (a[1] == UNDEF) { n = 1; } return b_okrugli(0, UNDEF, n, a); }\nfn m_n_int(F, self, argc, argv) { return ftrunc(self); }\nfn m_n_str(F, self, argc, argv) { return rt_show(self); }\nfn m_n_abs(F, self, argc, argv) { return self & 0x7FFFFFFFFFFFFFFF; }\n\nfn reg(d, name, code) { var k = cstr(name); rt_tmp[6] = k; dict_set(d, k, rt_fn(code, 0, name, 0, 99)); rt_tmp[6] = UNDEF; return 0; }\nfn init_methods() {\n  init_buf_methods();\n  var i = 0; while (i < 5) { rt_M[i] = dict_new(0); i += 1; }\n  var s = rt_M[0];\n  reg(s, \"большими\", m_upper); reg(s, \"заглавными\", m_upper); reg(s, \"маленькими\", m_lower); reg(s, \"строчными\", m_lower);\n  reg(s, \"обрезать\", m_trim); reg(s, \"содержит\", m_s_contains); reg(s, \"заменить\", m_replace); reg(s, \"разделить\", m_split);\n  reg(s, \"начинается\", m_starts); reg(s, \"заканчивается\", m_ends); reg(s, \"повтори\", m_s_repeat); reg(s, \"срез\", m_s_slice);\n  reg(s, \"найди\", m_s_find); reg(s, \"символы\", m_chars); reg(s, \"длина\", m_s_len); reg(s, \"число\", m_s_num);\n  reg(s, \"с_заглавной\", m_capital); reg(s, \"перевёрнуто\", m_s_rev); reg(s, \"код\", m_s_code); reg(s, \"найди_последний\", m_s_findlast);\n  reg(s, \"обрезать_слева\", m_triml); reg(s, \"обрезать_справа\", m_trimr); reg(s, \"совпадает\", m_s_match); reg(s, \"найди_все\", m_s_findall); reg(s, \"заменить_шаблон\", m_s_rxreplace);\n  var l = rt_M[1];\n  reg(l, \"добавь\", m_l_add); reg(l, \"вставь\", m_l_insert); reg(l, \"убери\", m_l_remove); reg(l, \"длина\", m_l_len);\n  reg(l, \"содержит\", m_l_contains); reg(l, \"найди\", m_l_find); reg(l, \"соедини\", m_l_join); reg(l, \"сортируй\", m_l_sort);\n  reg(l, \"отсортировано\", m_l_sorted); reg(l, \"обрати\", m_l_reverse); reg(l, \"срез\", m_l_slice); reg(l, \"отфильтруй\", m_l_filter);\n  reg(l, \"преобразуй\", m_l_map); reg(l, \"свернуть\", m_l_reduce); reg(l, \"для_каждого\", m_l_each); reg(l, \"сумма\", m_l_sum);\n  reg(l, \"первый\", m_l_first); reg(l, \"последний\", m_l_last); reg(l, \"копия\", m_l_copy); reg(l, \"пусто\", m_l_empty);\n  reg(l, \"очисти\", m_l_clear); reg(l, \"любой\", m_l_any); reg(l, \"все\", m_l_all); reg(l, \"найди_где\", m_l_findwhere);\n  reg(l, \"номер_где\", m_l_indexwhere); reg(l, \"уникальные\", m_l_unique); reg(l, \"перевёрнуто\", m_l_reversed); reg(l, \"множество\", m_l_toset);\n  var d = rt_M[2];\n  reg(d, \"ключи\", m_d_keys); reg(d, \"значения\", m_d_values); reg(d, \"пары\", m_d_pairs); reg(d, \"есть\", m_d_has);\n  reg(d, \"убери\", m_d_remove); reg(d, \"получи\", m_d_get); reg(d, \"длина\", m_d_len); reg(d, \"копия\", m_d_copy);\n  reg(d, \"пусто\", m_d_empty); reg(d, \"очисти\", m_d_clear); reg(d, \"объедини\", m_d_merge); reg(d, \"для_каждого\", m_d_each);\n  var st = rt_M[3];\n  reg(st, \"добавь\", m_st_add); reg(st, \"убери\", m_st_remove); reg(st, \"содержит\", m_st_has); reg(st, \"есть\", m_st_has);\n  reg(st, \"длина\", m_d_len); reg(st, \"пусто\", m_d_empty); reg(st, \"очисти\", m_d_clear); reg(st, \"копия\", m_d_copy); reg(st, \"список\", m_st_list);\n  reg(st, \"объедини\", m_st_union); reg(st, \"пересечение\", m_st_inter); reg(st, \"разность\", m_st_diff); reg(st, \"подмножество\", m_st_subset); reg(st, \"для_каждого\", m_st_each);\n  var nm = rt_M[4];\n  reg(nm, \"округли\", m_n_round); reg(nm, \"целое\", m_n_int); reg(nm, \"строкой\", m_n_str); reg(nm, \"модуль\", m_n_abs);\n  return 0;\n}\n","obj":"// Классы, объекты, поля, вызовы, перебор.\n// ---------- подсказки ----------\nfn lev_cp(a, b) {\n  var A[64]; var B[64]; var d[4300];\n  var tmp[1]; var na = 0; var nb = 0; var la = strlen(a); var lb = strlen(b); var i = 0; var j = 0;\n  while (i < la && na < 64) { i += utf8_dec(a, la, i, tmp); A[na] = tmp[0]; na += 1; }\n  i = 0; while (i < lb && nb < 64) { i += utf8_dec(b, lb, i, tmp); B[nb] = tmp[0]; nb += 1; }\n  var w = nb + 1;\n  i = 0; while (i <= na) { d[i * w] = i; i += 1; }\n  j = 0; while (j <= nb) { d[j] = j; j += 1; }\n  i = 1;\n  while (i <= na) {\n    j = 1;\n    while (j <= nb) {\n      var x = d[(i - 1) * w + j] + 1; var y = d[i * w + j - 1] + 1; var z = d[(i - 1) * w + j - 1];\n      if (A[i - 1] != B[j - 1]) { z += 1; }\n      if (y < x) { x = y; } if (z < x) { x = z; }\n      d[i * w + j] = x; j += 1;\n    }\n    i += 1;\n  }\n  return d[na * w + nb];\n}\nglobal hint_buf[40];\n// names — список строк «Понятного»\nfn hint_names(w, names) {\n  var best = 0; var bd = 3; var i = 0;\n  while (i < LEN(names)) { var nm = ITEMS(names)[i]; var dd = lev_cp(w, S(nm)); if (dd < bd) { bd = dd; best = nm; } i += 1; }\n  if (best == 0) { st8(hint_buf, 0); return hint_buf; }\n  snprintf(hint_buf, 300, \" Возможно, вы имели в виду «%s»?\", S(best));\n  return hint_buf;\n}\nfn keys_into(l, d) { var i = 0; var n = dict_n(d); while (i < n) { var k = dict_k(d, i); if (is_t(k, T_STR)) { list_push(l, k); } i += 1; } return l; }\n\n// ---------- классы ----------\nfn cls_table(c, t) { var p = c & LOW48; if (t == 0) { return p->methods; } if (t == 1) { return p->getters; } if (t == 2) { return p->setters; } return p->statics; }\nfn cls_lookup(c, t, k) {\n  while (is_t(c, T_CLASS)) { var v = dict_get(cls_table(c, t), k); if (v != UNDEF) { return v; } c = (c & LOW48)->parent; }\n  return UNDEF;\n}\nfn cls_has_any(c, k) { return cls_lookup(c, 0, k) != UNDEF || cls_lookup(c, 1, k) != UNDEF || cls_lookup(c, 2, k) != UNDEF; }\nfn cls_name(c) { return S((c & LOW48)->cname); }\nfn obj_hint(o, k) {\n  var l = list_new(8); rt_tmp[4] = l;\n  keys_into(l, (o & LOW48)->fields);\n  var c = (o & LOW48)->ocls;\n  while (is_t(c, T_CLASS)) { keys_into(l, (c & LOW48)->methods); keys_into(l, (c & LOW48)->getters); keys_into(l, (c & LOW48)->setters); c = (c & LOW48)->parent; }\n  var h = hint_names(k, l); rt_tmp[4] = UNDEF; return h;\n}\nfn statics_hint(c, k) { var l = list_new(8); rt_tmp[4] = l; keys_into(l, (c & LOW48)->statics); var h = hint_names(k, l); rt_tmp[4] = UNDEF; return h; }\nfn rt_class_new(name, parent) {\n  if (!ISNIL(parent) && !is_t(parent, T_CLASS)) { rt_failf(\"наследовать можно только от класса, а не от «%s»\", type_name(parent), 0, 0); }\n  var p = gc_alloc(T_CLASS); var cv = HV(p);\n  rt_tmp[1] = cv;\n  p->cname = name; p->parent = NUL; if (!ISNIL(parent)) { p->parent = parent; }\n  p->cinit = NUL; p->ctors = NUL; p->cifaces = NUL; p->cnative = NUL;\n  p->methods = NUL; p->getters = NUL; p->setters = NUL; p->statics = NUL;\n  p->methods = dict_new(0); p->getters = dict_new(0); p->setters = dict_new(0); p->statics = dict_new(0);\n  rt_tmp[1] = UNDEF;\n  return cv;\n}\n// kind: 0 функция, 1 свойство (чтение), 2 запись, 3 общая\nfn rt_class_add(c, kind, k, f) { dict_set(cls_table(c, kind), k, f); return 0; }\nfn rt_class_init(c, f) { (c & LOW48)->cinit = f; return 0; }\nfn rt_class_struct(c, f) { (c & LOW48)->cinit = f; st8((c & LOW48) + 3, 1); return 0; }\nfn rt_class_ctor(c, f) { var p = c & LOW48; if (!is_t(p->ctors, T_LIST)) { p->ctors = list_new(4); } list_push(p->ctors, f); return 0; }\nfn bind_fn(f, self) {\n  var o = f & LOW48;\n  var r = rt_fn(o->code, o->nenv, o->fname, o->arity & 0xFFFF, o->arity >> 16);\n  var n = r & LOW48; var i = 0;\n  while (i < o->nenv) { n->env[i] = o->env[i]; i += 1; }\n  n->cptr = o->cptr; n->fself = self;\n  return r;\n}\nfn rt_callf(f, self, argc, argv) {\n  if (is_t(f, T_FN)) { var p = f & LOW48; if (p->fself != UNDEF) { self = p->fself; } return callptr(p->code, f, self, argc, argv); }\n  if (is_t(f, T_CLASS)) { return rt_new(f, argc, argv); }\n  rt_failf(\"«значение» — это не функция, а %s\", type_name(f), 0, 0); return 0;\n}\nfn rt_callv(f, argc, argv) { return rt_callf(f, UNDEF, argc, argv); }\nfn rt_apply(f, name, argc, argv) {\n  if (!is_t(f, T_FN) && !is_t(f, T_CLASS)) { rt_failf(\"«%s» — это не функция, а %s\", name, type_name(f), 0); }\n  return rt_callf(f, UNDEF, argc, argv);\n}\nfn rt_sapply(f, argc, argv) { if (ISNIL(f)) { return NUL; } return rt_apply(f, \"значение\", argc, argv); }\nfn rt_obj_new(c) { var o = gc_alloc(T_OBJ); o->ocls = c; o->fields = NUL; var ov = HV(o); rt_tmp[2] = ov; o->fields = dict_new(0); rt_tmp[2] = UNDEF; return ov; }\nfn run_init(c, o) {\n  var p = c & LOW48;\n  if (is_t(p->parent, T_CLASS)) { run_init(p->parent, o); }\n  if (is_t(p->cinit, T_FN)) { rt_callf(p->cinit, o, 0, 0); }\n  return 0;\n}\nfn pick_ctor(ctors, n) {\n  var i = 0; var loose = -1;\n  while (i < LEN(ctors)) {\n    var f = ITEMS(ctors)[i] & LOW48; var mn = f->arity & 0xFFFF; var mx = f->arity >> 16;\n    if (n >= mn && n <= mx) { if (n == mx) { return ITEMS(ctors)[i]; } if (loose < 0) { loose = i; } }\n    i += 1;\n  }\n  if (loose >= 0) { return ITEMS(ctors)[loose]; }\n  rt_failf(\"нет функции «создать» для %d значений\", n, 0, 0); return 0;\n}\nfn rt_new(c, argc, argv) {\n  if (!is_t(c, T_CLASS)) { rt_failf(\"«%s» — не класс\", type_name(c), 0, 0); }\n  var p = c & LOW48;\n  if (is_t(p->cnative, T_FN)) { return rt_callf(p->cnative, c, argc, argv); }\n  var o = rt_obj_new(c);\n  if (ld8(p + 3) & 1) { rt_callf(p->cinit, o, argc, argv); return o; }\n  run_init(c, o);\n  var cc = c;\n  while (is_t(cc, T_CLASS)) { if (is_t((cc & LOW48)->ctors, T_LIST) && LEN((cc & LOW48)->ctors) > 1) { rt_callf(pick_ctor((cc & LOW48)->ctors, argc), o, argc, argv); return o; } cc = (cc & LOW48)->parent; }\n  var m = cls_lookup(c, 0, rt_K[1]);\n  if (m != UNDEF) { rt_callf(m, o, argc, argv); }\n  else if (argc) { rt_failf(\"у класса «%s» нет функции «создать», поэтому ему нельзя передавать значения\", cls_name(c), 0, 0); }\n  return o;\n}\nfn rt_super_call(c, self, k, argc, argv) {\n  var par = (c & LOW48)->parent; var m = UNDEF;\n  if (is_t(par, T_CLASS)) {\n    m = cls_lookup(par, 0, k);\n    if (m == UNDEF && str_eqc(k, \"создать\") && is_t((par & LOW48)->ctors, T_LIST) && LEN((par & LOW48)->ctors) > 1) { m = pick_ctor((par & LOW48)->ctors, argc); }\n    if (m == UNDEF) { m = cls_lookup(par, 3, k); }\n  }\n  if (m != UNDEF) { return rt_callf(m, self, argc, argv); }\n  if (str_eqc(k, \"создать\")) { return NUL; }\n  rt_failf(\"у родителя нет функции «%s»\", S(k), 0, 0); return 0;\n}\nfn instance_of(v, c) {\n  if (!is_t(v, T_OBJ)) { return 0; }\n  var x = (v & LOW48)->ocls;\n  while (is_t(x, T_CLASS)) { if (x == c) { return 1; } x = (x & LOW48)->parent; }\n  return 0;\n}\nfn iface_ok(v, i) {\n  if (!is_t(v, T_OBJ)) { return 0; }\n  var l = (i & LOW48)->imethods; var j = 0;\n  while (j < LEN(l)) {\n    var k = ITEMS(l)[j]; var f = dict_get((v & LOW48)->fields, k);\n    if (f != UNDEF) { if (!is_t(f, T_FN)) { return 0; } } else if (cls_lookup((v & LOW48)->ocls, 0, k) == UNDEF) { return 0; }\n    j += 1;\n  }\n  return 1;\n}\nfn rt_iface(name, n, methods) { var f = gc_alloc(T_IFACE); f->iname = name; f->imethods = NUL; var r = HV(f); rt_tmp[3] = r; f->imethods = rt_list(n, methods); rt_tmp[3] = UNDEF; return r; }\nfn rt_implements(c, n, ifs) {\n  var k = 0;\n  while (k < n) {\n    var i = ifs[k];\n    if (is_t(i, T_IFACE)) {\n      var l = (i & LOW48)->imethods; var j = 0;\n      while (j < LEN(l)) { if (cls_lookup(c, 0, ITEMS(l)[j]) == UNDEF) { rt_failf(\"класс «%s» обещал «реализует %s», но в нём нет функции «%s»\", cls_name(c), S((i & LOW48)->iname), S(ITEMS(l)[j])); } j += 1; }\n    }\n    k += 1;\n  }\n  return 0;\n}\nfn rt_isa(v, t, c) {\n  if (strcmp(t, \"любое\") == 0) { return 1; }\n  if (is_t(c, T_CLASS) && (ld8((c & LOW48) + 3) & 2)) { return 1; }\n  if (is_t(c, T_CLASS)) { return instance_of(v, c); }\n  if (is_t(c, T_IFACE)) { return iface_ok(v, c); }\n  if (strcmp(t, \"целое\") == 0) { return isnum(v) && feq(ffloor(v), v) && fne(v, 1e400) && fne(v, -1e400); }\n  return strcmp(type_name(v), t) == 0;\n}\nfn rt_tp(v, t, name, c) {\n  if (strcmp(t, \"любое\") == 0) { return v; }\n  var ok = 0;\n  if (strcmp(t, \"Ошибка\") == 0) { ok = instance_of(v, c); } else { ok = rt_isa(v, t, c); }\n  if (!ok) { rt_failf(\"«%s» должно быть типа «%s», а получено: %s\", name, t, type_name(v)); }\n  return v;\n}\n\n// ---------- значения по ключу ----------\nfn mutate(o) { if (isheap(o) && ld8((o & LOW48) + 2)) { rt_fail(\"это значение объявлено «навсегда», его нельзя менять\"); } return 0; }\nfn rt_forever(v) {\n  if (!isheap(v)) { return v; }\n  var p = v & LOW48; var t = ld8(p); var i = 0; var n = 0;\n  if (ld8(p + 2)) { return v; }\n  if (t == T_LIST) { st8(p + 2, 1); while (i < LEN(v)) { rt_forever(ITEMS(v)[i]); i += 1; } }\n  else if (t == T_DICT) { st8(p + 2, 1); n = dict_n(v); while (i < n) { if (dict_k(v, i) != UNDEF) { rt_forever(dict_v(v, i)); } i += 1; } }\n  else if (t == T_SET) { st8(p + 2, 1); }\n  else if (t == T_OBJ) { st8(p + 2, 1); var f = p->fields; n = dict_n(f); while (i < n) { if (dict_k(f, i) != UNDEF) { rt_forever(dict_v(f, i)); } i += 1; } }\n  return v;\n}\nfn check_key(k) { if (!isnum(k) && !is_t(k, T_STR) && k != TRUEV && k != FALSEV) { rt_failf(\"ключом словаря может быть строка, число или логическое значение, а не «%s»\", type_name(k), 0, 0); } return k; }\nfn rt_dict(n, kv) { var d = dict_new(0); var i = 0; while (i < n) { dict_set(d, check_key(kv[2 * i]), kv[2 * i + 1]); i += 1; } return d; }\nfn rt_setlit(n, items) { var d = dict_new(1); var i = 0; while (i < n) { dict_set(d, items[i], TRUEV); i += 1; } return d; }\nfn is_int(v) { return isnum(v) && feq(ffloor(v), v) && fne(v, 1e400) && fne(v, -1e400); }\nfn index_of(o, iv, n) {\n  if (!is_int(iv)) { rt_failf(\"номер элемента должен быть целым числом, а получено: %s\", cshown(iv), 0, 0); }\n  var j = iv;\n  if (flt(iv, 0.0)) { j = fadd(i2f(n), iv); }\n  if (flt(j, 0.0) || fge(j, i2f(n))) {\n    var nb[8]; fmt_num(iv, nb);\n    var w = \"списке\"; if (is_t(o, T_STR)) { w = \"строке\"; }\n    rt_failf(\"в %s нет элемента с номером %s (элементов: %d, нумерация с 0)\", w, nb, n);\n  }\n  return f2i(j);\n}\nfn rt_idx(o, i) {\n  if (is_t(o, T_LIST)) {\n    var l = o & LOW48;\n    if (isnum(i) && fge(i, 0.0) && flt(i, i2f(l->len))) { var k = f2i(i); if (feq(i2f(k), i)) { return l->items[k]; } }\n    return l->items[index_of(o, i, l->len)];\n  }\n  if (is_t(o, T_STR)) { var j = index_of(o, i, (o & LOW48)->clen); return str_sub(o, j, j + 1); }\n  if (is_t(o, T_DICT)) { var r = dict_get(o, i); if (r == UNDEF) { rt_failf(\"в словаре нет ключа %s\", cshown(i), 0, 0); } return r; }\n  if (ISNIL(o)) { rt_fail(\"нельзя взять элемент у «ничего». Подсказка: используй «?.[ ]»\"); }\n  rt_failf(\"квадратные скобки можно использовать только со списком, строкой или словарём, а не с «%s»\", type_name(o), 0, 0); return 0;\n}\nfn rt_sidx(o, i) { if (ISNIL(o)) { return NUL; } if (is_t(o, T_DICT)) { var r = dict_get(o, i); if (r == UNDEF) { return NUL; } return r; } return rt_idx(o, i); }\nfn rt_setidx(o, i, v) {\n  if (is_t(o, T_LIST)) { mutate(o); ITEMS(o)[index_of(o, i, LEN(o))] = v; return 0; }\n  if (is_t(o, T_DICT)) { mutate(o); dict_set(o, check_key(i), v); return 0; }\n  if (is_t(o, T_STR)) { rt_fail(\"строку нельзя менять по буквам — создай новую строку\"); }\n  rt_fail(\"квадратные скобки можно использовать только со списком или словарём\"); return 0;\n}\nglobal rt_M[8]; // таблицы функций: 0 строка, 1 список, 2 словарь, 3 множество, 4 число\nfn methods_for(o) {\n  if (isnum(o)) { return rt_M[4]; }\n  var t = vtype(o);\n  if (t == T_STR) { return rt_M[0]; } if (t == T_LIST) { return rt_M[1]; } if (t == T_DICT) { return rt_M[2]; } if (t == T_SET) { return rt_M[3]; } if (t == T_BUF) { return rt_M[5]; }\n  return UNDEF;\n}\nfn find_method(o, k) { var t = methods_for(o); if (t == UNDEF) { return UNDEF; } return dict_get(t, k); }\nfn method_hint(o, k) { var t = methods_for(o); if (t == UNDEF) { st8(hint_buf, 0); return hint_buf; } var l = list_new(8); rt_tmp[4] = l; keys_into(l, t); var h = hint_names(k, l); rt_tmp[4] = UNDEF; return h; }\nfn rt_get(o, k) {\n  var ks = S(k); var r = UNDEF;\n  if (ISNIL(o)) { rt_failf(\"нельзя взять «%s» у «ничего». Подсказка: используй «?.», чтобы безопасно пропустить\", ks, 0, 0); }\n  if (is_t(o, T_CLASS)) { r = cls_lookup(o, 3, k); if (r != UNDEF) { if (is_t(r, T_FN)) { return bind_fn(r, o); } return r; } rt_failf(\"у класса «%s» нет общего поля или общей функции «%s».%s\", cls_name(o), ks, statics_hint(o, ks)); }\n  if (k == rt_K[3] || str_eq(k, rt_K[3])) {\n    if (is_t(o, T_STR)) { return i2f((o & LOW48)->clen); }\n    if (is_t(o, T_LIST)) { return i2f(LEN(o)); }\n    if (is_t(o, T_DICT) || is_t(o, T_SET)) { return i2f(dict_live(o)); }\n  }\n  if (is_t(o, T_DICT)) { r = dict_get(o, k); if (r == UNDEF) { var l = list_new(8); rt_tmp[4] = l; keys_into(l, o); rt_failf(\"в словаре нет ключа «%s».%s\", ks, hint_names(ks, l), 0); } return r; }\n  if (is_t(o, T_OBJ)) {\n    var ob = o & LOW48;\n    r = dict_get(ob->fields, k); if (r != UNDEF) { return r; }\n    r = cls_lookup(ob->ocls, 1, k); if (r != UNDEF) { return rt_callf(r, o, 0, 0); }\n    r = cls_lookup(ob->ocls, 0, k); if (r != UNDEF) { return bind_fn(r, o); }\n    if (cls_lookup(ob->ocls, 2, k) != UNDEF) { return NUL; }\n    rt_failf(\"у «%s» нет поля «%s».%s\", cls_name(ob->ocls), ks, obj_hint(o, ks));\n  }\n  var m = find_method(o, k);\n  if (m != UNDEF) { return bind_fn(m, o); }\n  rt_failf(\"у значения типа «%s» нет поля «%s»\", type_name(o), ks, 0); return 0;\n}\nfn rt_sget(o, k) {\n  if (ISNIL(o)) { return NUL; }\n  if (is_t(o, T_DICT)) { var r = dict_get(o, k); if (r == UNDEF) { return NUL; } return r; }\n  if (is_t(o, T_OBJ) && !dict_has((o & LOW48)->fields, k) && !cls_has_any((o & LOW48)->ocls, k)) { return NUL; }\n  return rt_get(o, k);\n}\nfn rt_set(o, k, v) {\n  var ks = S(k); var f = UNDEF;\n  if (is_t(o, T_DICT)) { mutate(o); dict_set(o, k, v); return 0; }\n  if (is_t(o, T_CLASS)) { f = cls_lookup(o, 3, k); if (f == UNDEF || is_t(f, T_FN)) { rt_failf(\"у класса «%s» нет общего поля «%s»\", cls_name(o), ks, 0); } dict_set((o & LOW48)->statics, k, v); return 0; }\n  if (is_t(o, T_OBJ)) {\n    if (strncmp(ks, \"__\", 2) == 0) { rt_failf(\"«%s» — внутреннее имя, его нельзя менять\", ks, 0, 0); }\n    mutate(o);\n    var ob = o & LOW48;\n    if (dict_has(ob->fields, k)) { dict_set(ob->fields, k, v); return 0; }\n    f = cls_lookup(ob->ocls, 2, k); if (f != UNDEF) { var a[1]; a[0] = v; rt_callf(f, o, 1, a); return 0; }\n    if (cls_lookup(ob->ocls, 1, k) != UNDEF) { rt_failf(\"свойство «%s» только для чтения\", ks, 0, 0); }\n    dict_set(ob->fields, k, v); return 0;\n  }\n  if (ISNIL(o)) { rt_failf(\"нельзя записать «%s» в «ничего». Подсказка: «?.» пропустит запись, если там ничего\", ks, 0, 0); }\n  rt_failf(\"нельзя добавить поле «%s» значению типа «%s»\", ks, type_name(o), 0); return 0;\n}\nfn rt_call(o, k, argc, argv) {\n  var ks = S(k); var f = UNDEF;\n  if (ISNIL(o)) { rt_failf(\"нельзя вызвать «%s» у «ничего». Подсказка: используй «?.»\", ks, 0, 0); }\n  if (is_t(o, T_CLASS)) { f = cls_lookup(o, 3, k); if (is_t(f, T_FN)) { return rt_callf(f, o, argc, argv); } rt_failf(\"у класса «%s» нет общей функции «%s».%s\", cls_name(o), ks, statics_hint(o, ks)); }\n  if (is_t(o, T_OBJ)) {\n    var ob = o & LOW48;\n    f = dict_get(ob->fields, k);\n    if (f != UNDEF) { if (is_t(f, T_FN) || is_t(f, T_CLASS)) { return rt_callf(f, o, argc, argv); } rt_failf(\"«%s» у «%s» — это поле, а не функция\", ks, cls_name(ob->ocls), 0); }\n    f = cls_lookup(ob->ocls, 0, k); if (f != UNDEF) { return rt_callf(f, o, argc, argv); }\n    f = cls_lookup(ob->ocls, 1, k); if (f != UNDEF) { var r = rt_callf(f, o, 0, 0); if (is_t(r, T_FN)) { return rt_callf(r, o, argc, argv); } rt_failf(\"«%s» у «%s» — это поле, а не функция\", ks, cls_name(ob->ocls), 0); }\n    rt_failf(\"у «%s» нет функции «%s».%s\", cls_name(ob->ocls), ks, obj_hint(o, ks));\n  }\n  if (is_t(o, T_DICT)) { f = dict_get(o, k); if (is_t(f, T_FN)) { return rt_callf(f, UNDEF, argc, argv); } }\n  var m = find_method(o, k);\n  if (m == UNDEF) { rt_failf(\"у значения типа «%s» нет функции «%s».%s\", type_name(o), ks, method_hint(o, ks)); }\n  return rt_callf(m, o, argc, argv);\n}\nfn rt_scall(o, k, argc, argv) { if (ISNIL(o)) { return NUL; } return rt_call(o, k, argc, argv); }\nfn rt_iter(v) {\n  var i = 0; var r = 0;\n  if (is_t(v, T_LIST)) { return rt_list(LEN(v), ITEMS(v)); }\n  if (is_t(v, T_STR)) {\n    var p = v & LOW48; r = list_new(p->clen); var tmp[1];\n    while (i < p->blen) { var n = utf8_dec(p->sp, p->blen, i, tmp); list_push(r, strn(p->sp + i, n)); i += n; }\n    return r;\n  }\n  if (is_t(v, T_DICT) || is_t(v, T_SET)) { r = list_new(dict_live(v)); var m = dict_n(v); while (i < m) { var k = dict_k(v, i); if (k != UNDEF) { list_push(r, k); } i += 1; } return r; }\n  rt_failf(\"перебирать «для каждого» можно список, строку, словарь или множество, а не «%s»\", type_name(v), 0, 0); return 0;\n}\nfn pair(a, b) { var x[2]; x[0] = a; x[1] = b; return rt_list(2, x); }\nfn rt_pairs(v) {\n  var i = 0; var r = 0;\n  if (is_t(v, T_DICT)) { r = list_new(dict_live(v)); var m = dict_n(v); while (i < m) { var k = dict_k(v, i); if (k != UNDEF) { list_push(r, pair(k, dict_v(v, i))); } i += 1; } return r; }\n  if (is_t(v, T_LIST) && ld8((v & LOW48) + 3)) { return v; }\n  if (is_t(v, T_LIST) || is_t(v, T_STR)) { var it = rt_iter(v); rt_tmp[5] = it; r = list_new(LEN(it)); while (i < LEN(it)) { list_push(r, pair(i2f(i), ITEMS(it)[i])); i += 1; } rt_tmp[5] = UNDEF; return r; }\n  rt_failf(\"перебирать пары можно у словаря, списка или строки, а не у «%s»\", type_name(v), 0, 0); return 0;\n}\nfn rt_unpack(v, n) {\n  var l = UNDEF;\n  if (is_t(v, T_LIST)) { l = v; } else if (is_t(v, T_STR)) { l = rt_iter(v); }\n  if (l == UNDEF) { rt_failf(\"справа от «=» должен быть список из %d значений, а получено: %s\", n, type_name(v), 0); }\n  if (LEN(l) != n) { rt_failf(\"слева имён: %d, а справа значений: %d\", n, LEN(l), 0); }\n  return l;\n}\nfn rt_count(v) { return ffloor(rt_num(v, \"количество повторов\")); }\nfn rt_step(v) { rt_num(v, \"шаг цикла\"); if (feq(v, 0.0)) { rt_fail(\"шаг цикла не может быть нулём\"); } return v; }\nfn rt_missing(name) { rt_failf(\"не передано значение для параметра «%s»\", name, 0, 0); return 0; }\nfn rt_enum(n, names, vals) {\n  var m = dict_new(0); var last = -1.0; var i = 0;\n  while (i < n) { var x = vals[i]; if (x == UNDEF) { x = fadd(last, 1.0); } if (isnum(x)) { last = x; } dict_set(m, names[i], x); i += 1; }\n  st8((m & LOW48) + 2, 1); return m;\n}\n","ops":"// Показ значений, вывод, логика, арифметика, сравнения.\nglobal rt_K[16];   // строковые константы среды: 0 «строкой», 1 «создать», 2 «сообщение», 3 «длина», 4 «значение», 5 «Ошибка»\nfn type_name(v) {\n  var t = vtype(v);\n  if (t == T_UNDEF || t == T_NULL) { return \"ничего\"; }\n  if (t == T_NUM) { return \"число\"; }\n  if (t == T_STR) { return \"строка\"; }\n  if (t == T_BOOL) { return \"логическое\"; }\n  if (t == T_LIST) { return \"список\"; }\n  if (t == T_DICT) { return \"словарь\"; }\n  if (t == T_SET) { return \"множество\"; }\n  if (t == T_IFACE) { return \"интерфейс\"; }\n  if (t == T_FN || t == T_CLASS) { return \"функция\"; }\n  if (t == T_OBJ) { return S(((v & LOW48)->ocls & LOW48)->cname); }\n  if (t == T_PTR) { return \"указатель\"; }\n  if (t == T_BUF) { return \"буфер\"; }\n  return \"значение\";\n}\nfn show_to(b, v, nested, depth) {\n  var nb[8];\n  if (depth > 200) { rt_fail(\"слишком глубокая вложенность значения\"); }\n  var t = vtype(v);\n  var i = 0; var first = 1; var n = 0;\n  if (t == T_UNDEF || t == T_NULL) { sb_cs(b, \"ничего\"); return 0; }\n  if (t == T_BOOL) { if (v == TRUEV) { sb_cs(b, \"истина\"); } else { sb_cs(b, \"ложь\"); } return 0; }\n  if (t == T_NUM) { fmt_num(v, nb); sb_cs(b, nb); return 0; }\n  if (t == T_STR) { if (nested) { sb_add(b, \"\\\"\", 1); } sb_v(b, v); if (nested) { sb_add(b, \"\\\"\", 1); } return 0; }\n  if (t == T_LIST) {\n    sb_add(b, \"[\", 1);\n    while (i < LEN(v)) { if (i) { sb_add(b, \", \", 2); } show_to(b, ITEMS(v)[i], 1, depth + 1); i += 1; }\n    sb_add(b, \"]\", 1); return 0;\n  }\n  if (t == T_DICT) {\n    sb_add(b, \"{\", 1); n = dict_n(v);\n    while (i < n) { var k = dict_k(v, i); if (k != UNDEF) { if (!first) { sb_add(b, \", \", 2); } first = 0; show_to(b, k, 1, depth + 1); sb_add(b, \": \", 2); show_to(b, dict_v(v, i), 1, depth + 1); } i += 1; }\n    sb_add(b, \"}\", 1); return 0;\n  }\n  if (t == T_SET) {\n    sb_cs(b, \"множество{\"); n = dict_n(v);\n    while (i < n) { var k2 = dict_k(v, i); if (k2 != UNDEF) { if (!first) { sb_add(b, \", \", 2); } first = 0; show_to(b, k2, 1, depth + 1); } i += 1; }\n    sb_add(b, \"}\", 1); return 0;\n  }\n  if (t == T_IFACE) { sb_cs(b, \"интерфейс \"); sb_v(b, (v & LOW48)->iname); return 0; }\n  if (t == T_FN || t == T_CLASS) { sb_cs(b, \"функция\"); return 0; }\n  if (t == T_PTR) { snprintf(nb, 60, \"указатель(%p)\", v & LOW48); sb_cs(b, nb); return 0; }\n  if (t == T_BUF) { snprintf(nb, 60, \"буфер(%lld байт)\", (v & LOW48)->bsize); sb_cs(b, nb); return 0; }\n  if (t == T_OBJ && is_ref(v)) { sb_cs(b, \"ссылка(значение: \"); show_to(b, rt_deref(v), 1, depth + 1); sb_add(b, \")\", 1); return 0; }\n  if (t == T_OBJ) {\n    var o = v & LOW48;\n    var fv = dict_get(o->fields, rt_K[0]);\n    var m = UNDEF;\n    if (fv == UNDEF) { m = cls_lookup(o->ocls, 0, rt_K[0]); } else if (is_t(fv, T_FN)) { m = fv; }\n    if (m != UNDEF) { var r = rt_callf(m, v, 0, 0); show_to(b, r, 0, depth + 1); return 0; }\n    sb_v(b, (o->ocls & LOW48)->cname); sb_add(b, \"(\", 1);\n    var f = o->fields; n = dict_n(f);\n    while (i < n) { var k3 = dict_k(f, i); if (k3 != UNDEF) { if (!first) { sb_add(b, \", \", 2); } first = 0; sb_v(b, k3); sb_add(b, \": \", 2); show_to(b, dict_v(f, i), 1, depth + 1); } i += 1; }\n    sb_add(b, \")\", 1); return 0;\n  }\n  sb_cs(b, \"значение\"); return 0;\n}\nfn rt_show(v) { if (is_t(v, T_STR)) { return v; } var b = sb_new(); show_to(b, v, 0, 0); return sb_done(b); }\nfn rt_shown(v) { var b = sb_new(); show_to(b, v, 1, 0); return sb_done(b); }\nfn cshow(v) { return S(rt_show(v)); }\nfn cshown(v) { return S(rt_shown(v)); }\nfn rt_print(n, items) {\n  if (rt_mute) { return 0; }\n  var b = sb_new(); var i = 0;\n  while (i < n) { if (i) { sb_add(b, \" \", 1); } show_to(b, items[i], 0, 0); i += 1; }\n  out_write(b[0], b[1]); out_write(\"\\n\", 1); sb_free(b);\n  return 0;\n}\nfn rt_eprint(n, items, debug) {\n  var b = sb_new(); var i = 0;\n  if (debug) { sb_cs(b, \"[отладка] \"); }\n  while (i < n) { if (i) { sb_add(b, \" \", 1); } show_to(b, items[i], 0, 0); i += 1; }\n  sb_add(b, \"\", 0);\n  err_cstr(b[0]); sb_free(b);\n  return 0;\n}\nfn rt_say(c) { if (rt_mute == 0) { out_write(c, strlen(c)); out_write(\"\\n\", 1); } return 0; }\nfn rt_tmpl(n, parts) { var b = sb_new(); var i = 0; while (i < n) { show_to(b, parts[i], 0, 0); i += 1; } return sb_done(b); }\n\n// ===================== Логика и арифметика =====================\nfn rt_truth(v) {\n  if (isnum(v)) { return fne(v, 0.0); }\n  if (v == TRUEV) { return 1; }\n  if (v == FALSEV || v == NUL || v == UNDEF) { return 0; }\n  if (is_t(v, T_STR)) { return (v & LOW48)->blen != 0; }\n  return 1;\n}\nfn arith_fail(op, a, b) { rt_failf(\"нельзя %s «%s» и «%s»\", op, type_name(a), type_name(b)); return 0; }\nfn rt_plus(a, b) {\n  if (isnum(a) && isnum(b)) { return fadd(a, b); }\n  if (is_t(a, T_STR) || is_t(b, T_STR)) {\n    var x = rt_show(a); rt_tmp[0] = x; var y = rt_show(b);\n    var xs = x & LOW48; var ys = y & LOW48;\n    var n = xs->blen + ys->blen;\n    if (n > 100000000) { rt_fail(\"слишком длинная строка (больше 100 миллионов символов)\"); }\n    var s = xmalloc(n + 1); memcpy(s, xs->sp, xs->blen); memcpy(s + xs->blen, ys->sp, ys->blen); st8(s + n, 0);\n    rt_tmp[0] = UNDEF;\n    return str_own(s, n);\n  }\n  if (is_t(a, T_LIST) && is_t(b, T_LIST)) {\n    var r = list_new(LEN(a) + LEN(b)); var rp = r & LOW48;\n    memcpy(rp->items, ITEMS(a), LEN(a) * 8); memcpy(rp->items + LEN(a) * 8, ITEMS(b), LEN(b) * 8); rp->len = LEN(a) + LEN(b);\n    return r;\n  }\n  arith_fail(\"сложить\", a, b); return 0;\n}\nfn rt_minus(a, b) { if (isnum(a) && isnum(b)) { return fsub(a, b); } arith_fail(\"вычесть\", a, b); return 0; }\nfn rt_mul(a, b) {\n  if (isnum(a) && isnum(b)) { return fmul(a, b); }\n  var nd = 0.0; var n = 0; var i = 0;\n  if (is_t(a, T_STR) && isnum(b)) {\n    nd = ffloor(b); if (flt(nd, 0.0) || fne(nd, nd)) { nd = 0.0; }\n    var s = a & LOW48;\n    if (fgt(fmul(i2f(s->clen), nd), 1e8)) { rt_fail(\"слишком длинная строка (больше 100 миллионов символов)\"); }\n    n = f2i(nd); var sb = sb_new(); while (i < n) { sb_add(sb, s->sp, s->blen); i += 1; } return sb_done(sb);\n  }\n  if (is_t(a, T_LIST) && isnum(b)) {\n    nd = ffloor(b); if (flt(nd, 0.0) || fne(nd, nd)) { nd = 0.0; }\n    if (fgt(fmul(i2f(LEN(a)), nd), 1e7)) { rt_fail(\"слишком длинный список (больше 10 миллионов элементов)\"); }\n    n = f2i(nd); var r = list_new(LEN(a) * n);\n    while (i < n) { var j = 0; while (j < LEN(a)) { list_push(r, ITEMS(a)[j]); j += 1; } i += 1; }\n    return r;\n  }\n  arith_fail(\"умножить\", a, b); return 0;\n}\nfn rt_div(a, b) { if (!isnum(a) || !isnum(b)) { arith_fail(\"разделить\", a, b); } if (feq(b, 0.0)) { rt_fail(\"делить на ноль нельзя\"); } return fdiv(a, b); }\nextern fmod(f, f) -> f from \"m\";\nextern pow(f, f) -> f from \"m\";\nfn rt_mod(a, b) { if (!isnum(a) || !isnum(b)) { arith_fail(\"найти остаток от деления\", a, b); } if (feq(b, 0.0)) { rt_fail(\"делить на ноль нельзя\"); } if (flt(a, 1e15) && fgt(a, -1e15) && flt(b, 1e15) && fgt(b, -1e15)) { var ia = f2i(a); var ib = f2i(b); if (feq(i2f(ia), a) && feq(i2f(ib), b)) { var r = ia % ib; if (r != 0 && ((r < 0) != (ib < 0))) { r += ib; } if (r == 0 && flt(a, 0.0)) { return fmod(fadd(fmod(a, b), b), b); } return i2f(r); } } return fmod(fadd(fmod(a, b), b), b); }\nfn js_pow(a, b) {\n  if (fne(b, b)) { return NANV; }\n  if (feq(b, 0.0)) { return 1.0; }\n  if ((feq(a, 1.0) || feq(a, -1.0)) && (feq(b, 1e400) || feq(b, -1e400))) { return NANV; }\n  return pow(a, b);\n}\nfn rt_pow(a, b) { if (!isnum(a) || !isnum(b)) { arith_fail(\"возвести в степень\", a, b); } return js_pow(a, b); }\nfn rt_num(v, what) { if (!isnum(v)) { if (what == 0) { what = \"значение\"; } rt_failf(\"%s должно быть числом, а получено: %s\", what, type_name(v), 0); } return v; }\nfn rt_neg(a) { if (isnum(a)) { return a ^ 0x8000000000000000; } rt_num(a, \"значение после минуса\"); return a; }\nfn rt_eqb(a, b) {\n  if (isnum(a) || isnum(b)) { return isnum(a) && isnum(b) && feq(a, b); }\n  if (a == b) { return 1; }\n  if (ISNIL(a) || ISNIL(b)) { return ISNIL(a) && ISNIL(b); }\n  var ta = vtype(a); var i = 0; var n = 0;\n  if (ta != vtype(b)) { return 0; }\n  if (ta == T_STR) { return str_eq(a, b); }\n  if (ta == T_LIST) { if (LEN(a) != LEN(b)) { return 0; } while (i < LEN(a)) { if (!rt_eqb(ITEMS(a)[i], ITEMS(b)[i])) { return 0; } i += 1; } return 1; }\n  if (ta == T_DICT) { if (dict_live(a) != dict_live(b)) { return 0; } n = dict_n(a); while (i < n) { var k = dict_k(a, i); if (k != UNDEF) { var o = dict_get(b, k); if (o == UNDEF || !rt_eqb(dict_v(a, i), o)) { return 0; } } i += 1; } return 1; }\n  if (ta == T_SET) { if (dict_live(a) != dict_live(b)) { return 0; } n = dict_n(a); while (i < n) { var k2 = dict_k(a, i); if (k2 != UNDEF && !dict_has(b, k2)) { return 0; } i += 1; } return 1; }\n  return 0;\n}\nfn rt_eq(a, b) { return BOOLV(rt_eqb(a, b)); }\nfn rt_ne(a, b) { return BOOLV(!rt_eqb(a, b)); }\nfn str_cmp(a, b) {\n  var x = a & LOW48; var y = b & LOW48;\n  var n = x->blen; if (y->blen < n) { n = y->blen; }\n  var c = memcmp(x->sp, y->sp, n);\n  if (c == 0) { if (x->blen < y->blen) { return -1; } if (x->blen > y->blen) { return 1; } return 0; }\n  if (c < 0) { return -1; } return 1;\n}\nfn cmp_slow(a, b, sym) {\n  if (is_t(a, T_STR) && is_t(b, T_STR)) { return str_cmp(a, b); }\n  rt_failf(\"нельзя сравнить «%s» и «%s» знаком «%s»\", type_name(a), type_name(b), sym); return 0;\n}\nfn rt_lt(a, b) { if (isnum(a) && isnum(b)) { return BOOLV(flt(a, b)); } return BOOLV(cmp_slow(a, b, \"<\") < 0); }\nfn rt_gt(a, b) { if (isnum(a) && isnum(b)) { return BOOLV(fgt(a, b)); } return BOOLV(cmp_slow(a, b, \">\") > 0); }\nfn rt_le(a, b) { if (isnum(a) && isnum(b)) { return BOOLV(fle(a, b)); } return BOOLV(cmp_slow(a, b, \"<=\") <= 0); }\nfn rt_ge(a, b) { if (isnum(a) && isnum(b)) { return BOOLV(fge(a, b)); } return BOOLV(cmp_slow(a, b, \">=\") >= 0); }\nfn str_find(h, nd, from) {\n  var hp = h & LOW48; var np = nd & LOW48;\n  if (np->blen == 0) { if (from <= hp->blen) { return from; } return -1; }\n  var i = from;\n  while (i + np->blen <= hp->blen) { if (memcmp(hp->sp + i, np->sp, np->blen) == 0) { return i; } i += 1; }\n  return -1;\n}\nfn rt_has(x, c) {\n  if (is_t(c, T_STR)) { return BOOLV(str_find(c, rt_show(x), 0) >= 0); }\n  if (is_t(c, T_LIST)) { var i = 0; while (i < LEN(c)) { if (rt_eqb(x, ITEMS(c)[i])) { return TRUEV; } i += 1; } return FALSEV; }\n  if (is_t(c, T_DICT) || is_t(c, T_SET)) { return BOOLV(dict_has(c, x)); }\n  rt_failf(\"проверять «в» можно только для строки, списка или словаря, а не для «%s»\", type_name(c), 0, 0); return 0;\n}\n","os":"// Связь с операционной системой: вывод, ввод, файлы, время, запуск программы.\n@linux extern write(i, i, i) -> i;\n@linux extern read(i, i, i) -> i;\n@linux extern isatty(i) -> i32;\n@linux extern fopen(i, i) -> i;\n@linux extern opendir(i) -> i;\n@linux extern readdir(i) -> i;\n@linux extern closedir(i) -> i32;\n@linux extern mkdir(i, i) -> i32;\n@linux extern unlink(i) -> i32;\n@linux extern access(i, i) -> i32;\n@linux extern usleep(i) -> i32;\n@linux extern clock_gettime(i, i) -> i32;\n@windows extern write(i, i, i) -> i32 from \"c\" as \"_write\";\n@windows extern read(i, i, i) -> i32 from \"c\" as \"_read\";\n@windows extern isatty(i) -> i32 from \"c\" as \"_isatty\";\n@windows extern _setmode(i, i) -> i32;\n@windows extern _wfopen(i, i) -> i;\n@windows extern _wmkdir(i) -> i32;\n@windows extern _wunlink(i) -> i32;\n@windows extern _waccess(i, i) -> i32;\n@windows extern SetConsoleOutputCP(i) -> i32 from \"kernel32\";\n@windows extern SetConsoleCP(i) -> i32 from \"kernel32\";\n@windows extern GetCommandLineW() -> i from \"kernel32\";\n@windows extern CommandLineToArgvW(i, i) -> i from \"shell32\";\n@windows extern WideCharToMultiByte(i, i, i, i, i, i, i, i) -> i32 from \"kernel32\";\n@windows extern MultiByteToWideChar(i, i, i, i, i, i) -> i32 from \"kernel32\";\n@windows extern Sleep(i) -> v from \"kernel32\";\n@windows extern FindFirstFileW(i, i) -> i from \"kernel32\";\n@windows extern FindNextFileW(i, i) -> i32 from \"kernel32\";\n@windows extern FindClose(i) -> i32 from \"kernel32\";\n@windows extern GetSystemTimeAsFileTime(i) -> v from \"kernel32\";\nextern fread(i, i, i, i) -> i;\nextern fwrite(i, i, i, i) -> i;\nextern fclose(i) -> i32;\nextern time(i) -> i;\nextern localtime(i) -> i;\n\nglobal obuf;\nglobal olen;\nfn out_flush() { var off = 0; while (off < olen) { var n = write(1, obuf + off, olen - off); if (n <= 0) { break; } off += n; } olen = 0; return 0; }\nfn out_write(s, n) {\n  if (n > 60000) { out_flush(); write(1, s, n); return 0; }\n  if (olen + n > 65536) { out_flush(); }\n  memcpy(obuf + olen, s, n); olen += n;\n  return 0;\n}\nfn err_cstr(s) { out_flush(); write(2, s, strlen(s)); write(2, \"\\n\", 1); return 0; }\n// чтение строки из stdin; возвращает строку «Понятного» или NUL при конце ввода\nglobal ibuf;\nglobal ipos;\nglobal ilen;\nglobal ieof;\nfn in_byte() {\n  if (ipos >= ilen) { if (ieof) { return -1; } ilen = read(0, ibuf, 65536); ipos = 0; if (ilen <= 0) { ilen = 0; ieof = 1; return -1; } }\n  var c = ld8(ibuf + ipos); ipos += 1; return c;\n}\nfn read_line() {\n  var b = sb_new(); var got = 0;\n  while (1) {\n    var c = in_byte();\n    if (c < 0) { break; }\n    got = 1;\n    if (c == 10) { break; }\n    sb_byte(b, c);\n  }\n  if (!got) { sb_free(b); return NUL; }\n  if (b[1] > 0 && ld8(b[0] + b[1] - 1) == 13) { b[1] = b[1] - 1; }\n  return sb_done(b);\n}\n// путь в «широкие» символы для Windows\nfn wpath(s) {\n  var n = MultiByteToWideChar(65001, 0, s, -1, 0, 0);\n  var w = xmalloc(n * 2 + 2);\n  MultiByteToWideChar(65001, 0, s, -1, w, n);\n  return w;\n}\nfn os_fopen(path, mode) {\n  if (WINDOWS) { var wp = wpath(path); var wm = wpath(mode); var f = _wfopen(wp, wm); free(wp); free(wm); return f; }\n  return fopen(path, mode);\n}\nfn read_file(path) {\n  var f = os_fopen(path, \"rb\"); if (f == 0) { return UNDEF; }\n  var b = sb_new(); var buf[1024];\n  while (1) { var n = fread(buf, 1, 8192, f); if (n <= 0) { break; } sb_add(b, buf, n); }\n  fclose(f);\n  return sb_done(b);\n}\nfn write_file(path, s, append) {\n  var m = \"wb\"; if (append) { m = \"ab\"; }\n  var f = os_fopen(path, m); if (f == 0) { return 0; }\n  var p = s & LOW48;\n  fwrite(p->sp, 1, p->blen, f); fclose(f); return 1;\n}\nfn file_exists(path) {\n  if (WINDOWS) { var wp = wpath(path); var r = _waccess(wp, 0); free(wp); return r == 0; }\n  return access(path, 0) == 0;\n}\nfn os_unlink(path) { if (WINDOWS) { var wp = wpath(path); var r = _wunlink(wp); free(wp); return r == 0; } return unlink(path) == 0; }\nfn os_mkdir1(path) { if (WINDOWS) { var wp = wpath(path); var r = _wmkdir(wp); free(wp); return r == 0; } return mkdir(path, 511) == 0; }\nfn os_mkdirs(path) {\n  var n = strlen(path); var tmp = xmalloc(n + 1); memcpy(tmp, path, n + 1); var i = 1;\n  while (i <= n) {\n    var c = ld8(tmp + i);\n    if (c == '/' || c == '\\\\' || c == 0) { st8(tmp + i, 0); if (!file_exists(tmp)) { os_mkdir1(tmp); } st8(tmp + i, c); }\n    i += 1;\n  }\n  free(tmp);\n  return file_exists(path);\n}\n// список имён в папке (без . и ..), неотсортированный; NUL при ошибке\nfn list_dir(path) {\n  var r = list_new(8);\n  if (WINDOWS) {\n    var n = strlen(path); var pat = xmalloc(n + 4); memcpy(pat, path, n); memcpy(pat + n, \"\\\\*\", 3);\n    var wp = wpath(pat); free(pat);\n    var fd[80];\n    var h = FindFirstFileW(wp, fd); free(wp);\n    if (h == -1) { return NUL; }\n    while (1) {\n      var name = fd + 44;\n      var out[64];\n      var len = WideCharToMultiByte(65001, 0, name, -1, out, 500, 0, 0);\n      if (len > 0 && strcmp(out, \".\") != 0 && strcmp(out, \"..\") != 0) { list_push(r, cstr(out)); }\n      if (FindNextFileW(h, fd) == 0) { break; }\n    }\n    FindClose(h);\n    return r;\n  }\n  var d = opendir(path); if (d == 0) { return NUL; }\n  while (1) {\n    var e = readdir(d); if (e == 0) { break; }\n    var nm = e + 19;\n    if (strcmp(nm, \".\") != 0 && strcmp(nm, \"..\") != 0) { list_push(r, cstr(nm)); }\n  }\n  closedir(d);\n  return r;\n}\nfn os_sleep_ms(ms) { out_flush(); if (WINDOWS) { Sleep(ms); return 0; } usleep(ms * 1000); return 0; }\nfn os_time() {\n  var t[2];\n  if (WINDOWS) { GetSystemTimeAsFileTime(t); var ft = t[0]; return fdiv(i2f(ft - 116444736000000000), 10000000.0); }\n  clock_gettime(0, t);\n  return fadd(i2f(t[0]), fdiv(i2f(t[1]), 1000000000.0));\n}\n\nglobal rt_args;\nglobal rt_argc;\nglobal rt_argv;\nglobal rt_stack;\nfn rt_entry(argc, argv) {\n  rt_argc = argc; rt_argv = argv;\n  if (WINDOWS) {\n    SetConsoleOutputCP(65001); SetConsoleCP(65001); _setmode(0, 0x8000); _setmode(1, 0x8000); _setmode(2, 0x8000);\n    var cnt[1];\n    var wargv = CommandLineToArgvW(GetCommandLineW(), cnt);\n    rt_argc = cnt[0]; rt_argv = xmalloc(8 * (rt_argc + 1));\n    var i = 0;\n    while (i < rt_argc) { var w = ld(wargv + 8 * i); var n = WideCharToMultiByte(65001, 0, w, -1, 0, 0, 0, 0); var s = xmalloc(n + 1); WideCharToMultiByte(65001, 0, w, -1, s, n, 0, 0); rt_argv[i] = s; i += 1; }\n    rt_entry2();\n    return 0;\n  }\n  var size = 536870912;\n  rt_stack = malloc(size);\n  if (rt_stack == 0) { rt_entry2(); return 0; }\n  run_on_stack((rt_stack + size - 64) & -16, rt_entry2);\n  return 0;\n}\nfn rt_entry2() {\n  gc_bottom = getbp() + 16;\n  obuf = xmalloc(65600); ibuf = xmalloc(65600);\n  rt_color = isatty(1) != 0;\n  rt_init();\n  prog_main();\n  g2_main_loop();\n  rt_exit(0);\n  return 0;\n}\nfn rt_exit(code) { out_flush(); exit(code); return 0; }\nfn rt_uncaught() {\n  var e = rt_exc;\n  if (rt_feature) { rt_feature_show(e); rt_exit(0); }\n  var b = sb_new();\n  sb_cs(b, \"Ошибка. \");\n  if (rt_L) { var nb[4]; snprintf(nb, 30, \"Строка %d: \", rt_L); sb_cs(b, nb); }\n  sb_v(b, rt_errtext(e));\n  err_cstr(b[0]);\n  rt_exit(1);\n  return 0;\n}\nfn rt_errtext(e) { if (is_t(e, T_STR)) { return e; } return rt_show(e); }\n","regex":"// Шаблоны (регулярные выражения): небольшой движок с возвратами на кодовых точках,\n// поддерживает . [] [^] \\d \\w \\s \\D \\W \\S \\b \\B ^ $ | () (?:) * + ? {m,n} и ленивые *? +? ??\nglobal rx_code; global rx_n; global rx_cap; global rx_p; global rx_pn; global rx_i; global rx_ng; global rx_pat;\nglobal rx_S; global rx_N; global rx_caps[20]; global rx_end; global rx_depth;\nfn rx_bad() { rt_failf(\"неправильный шаблон «%s»\", S(rx_pat), 0, 0); return 0; }\nfn rx_emit(op, x, y) {\n  if (rx_n >= rx_cap) { rx_cap = rx_cap * 2; rx_code = xrealloc(rx_code, rx_cap * 24); }\n  var c = rx_code + rx_n * 24; c[0] = op; c[1] = x; c[2] = y; rx_n += 1; return rx_n - 1;\n}\nfn rx_peek() { if (rx_i >= rx_pn) { return -1; } var o[1]; utf8_dec(rx_p, rx_pn, rx_i, o); return o[0]; }\nfn rx_next() { var o[1]; var k = utf8_dec(rx_p, rx_pn, rx_i, o); rx_i += k; return o[0]; }\nfn cls_new() { var c = xmalloc(8 * (2 + 2 * 300)); c[0] = 0; c[1] = 0; return c; }\nfn cls_add(c, lo, hi) { if (c[1] >= 300) { rx_bad(); } c[2 + 2 * c[1]] = lo; c[3 + 2 * c[1]] = hi; c[1] = c[1] + 1; return 0; }\nfn cls_esc(c, e) {\n  if (e == 'd') { cls_add(c, '0', '9'); return 1; }\n  if (e == 'w') { cls_add(c, 'a', 'z'); cls_add(c, 'A', 'Z'); cls_add(c, '0', '9'); cls_add(c, '_', '_'); return 1; }\n  if (e == 's') { cls_add(c, 9, 13); cls_add(c, 32, 32); cls_add(c, 0xA0, 0xA0); cls_add(c, 0x1680, 0x1680); cls_add(c, 0x2000, 0x200A); cls_add(c, 0x2028, 0x2029); cls_add(c, 0x202F, 0x202F); cls_add(c, 0x205F, 0x205F); cls_add(c, 0x3000, 0x3000); cls_add(c, 0xFEFF, 0xFEFF); return 1; }\n  return 0;\n}\nfn esc_char(e) {\n  if (e == 'n') { return 10; } if (e == 't') { return 9; } if (e == 'r') { return 13; } if (e == 'f') { return 12; } if (e == 'v') { return 11; } if (e == '0') { return 0; }\n  if ((e >= 'a' && e <= 'z') || (e >= 'A' && e <= 'Z') || (e >= '1' && e <= '9')) { if (e != 'u' && e != 'x' && e != 'c') { return -2; } return -3; }\n  return e;\n}\nfn rx_hex(k) { var r = 0; var i = 0; while (i < k) { var c = rx_next(); var d = 0; if (c >= '0' && c <= '9') { d = c - '0'; } else if (c >= 'a' && c <= 'f') { d = c - 'a' + 10; } else if (c >= 'A' && c <= 'F') { d = c - 'A' + 10; } else { rx_bad(); } r = r * 16 + d; i += 1; } return r; }\nfn rx_escval(e) {\n  var v = esc_char(e);\n  if (v == -3) {\n    if (e == 'u') { if (rx_peek() == '{') { rx_next(); var r = 0; while (rx_peek() != '}') { if (rx_peek() < 0) { rx_bad(); } rx_i -= 0; var c = rx_next(); var d = 0; if (c >= '0' && c <= '9') { d = c - '0'; } else if (c >= 'a' && c <= 'f') { d = c - 'a' + 10; } else if (c >= 'A' && c <= 'F') { d = c - 'A' + 10; } else { rx_bad(); } r = r * 16 + d; } rx_next(); return r; } return rx_hex(4); }\n    if (e == 'x') { return rx_hex(2); }\n    rx_bad();\n  }\n  if (v == -2) { rx_bad(); }\n  return v;\n}\nfn rx_class() {\n  var c = cls_new();\n  if (rx_peek() == '^') { rx_next(); c[0] = 1; }\n  var first = 1;\n  while (1) {\n    var ch = rx_peek();\n    if (ch < 0) { rx_bad(); }\n    if (ch == ']' && !first) { rx_next(); break; }\n    first = 0;\n    rx_next();\n    var lo = ch;\n    if (ch == '\\\\') {\n      var e = rx_next();\n      if (cls_esc(c, e)) { continue; }\n      if (e == 'D' || e == 'W' || e == 'S') { rx_bad(); }\n      if (e == 'b') { lo = 8; } else { lo = rx_escval(e); }\n    }\n    var hi = lo;\n    if (rx_peek() == '-' && rx_i + 1 < rx_pn && ld8(rx_p + rx_i + 1) != ']') {\n      rx_next(); var h = rx_next();\n      if (h == '\\\\') { var e2 = rx_next(); h = rx_escval(e2); }\n      hi = h; if (hi < lo) { rx_bad(); }\n    }\n    cls_add(c, lo, hi);\n  }\n  return rx_emit(3, c, 0);\n}\nfn rx_has_alt() {\n  var i = rx_i; var dep = 0; var inc = 0;\n  while (i < rx_pn) {\n    var c = ld8(rx_p + i);\n    if (c == '\\\\') { i += 2; continue; }\n    if (inc) { if (c == ']') { inc = 0; } i += 1; continue; }\n    if (c == '[') { inc = 1; } else if (c == '(') { dep += 1; } else if (c == ')') { if (dep == 0) { return 0; } dep -= 1; } else if (c == '|' && dep == 0) { return 1; }\n    i += 1;\n  }\n  return 0;\n}\nfn rx_atom() {\n  var c = rx_next();\n  if (c == '(') {\n    var g = -1;\n    if (rx_peek() == '?') { rx_next(); if (rx_peek() != ':') { rx_bad(); } rx_next(); }\n    else { rx_ng += 1; g = rx_ng; if (g < 10) { rx_emit(6, 2 * g, 0); } }\n    rx_alt();\n    if (rx_peek() != ')') { rx_bad(); }\n    rx_next();\n    if (g > 0 && g < 10) { rx_emit(6, 2 * g + 1, 0); }\n    return 0;\n  }\n  if (c == '[') { rx_class(); return 0; }\n  if (c == '.') { rx_emit(2, 0, 0); return 0; }\n  if (c == '^') { rx_emit(8, 0, 0); return 0; }\n  if (c == '$') { rx_emit(9, 0, 0); return 0; }\n  if (c == '*' || c == '+' || c == '?' || c == ')' || c == '{' || c == '}' || c == ']') { rx_bad(); }\n  if (c == '\\\\') {\n    if (rx_i >= rx_pn) { rx_bad(); }\n    var e = rx_next();\n    if (e == 'b') { rx_emit(10, 0, 0); return 0; }\n    if (e == 'B') { rx_emit(11, 0, 0); return 0; }\n    var k = cls_new();\n    if (cls_esc(k, e)) { rx_emit(3, k, 0); return 0; }\n    if (e == 'D' || e == 'W' || e == 'S') { cls_esc(k, e + 32); k[0] = 1; rx_emit(3, k, 0); return 0; }\n    free(k);\n    rx_emit(1, rx_escval(e), 0); return 0;\n  }\n  rx_emit(1, c, 0);\n  return 0;\n}\nfn rx_num() { var r = 0; var any = 0; while (rx_peek() >= '0' && rx_peek() <= '9') { r = r * 10 + rx_next() - '0'; any = 1; } if (!any) { return -1; } return r; }\nfn rx_piece() {\n  var as = rx_i; var cs = rx_n; var gs = rx_ng;\n  var ab = rx_peek() == '^' || rx_peek() == '$';\n  rx_atom();\n  var q = rx_peek(); var mn = 1; var mx = 1;\n  if (q == '*') { mn = 0; mx = -1; } else if (q == '+') { mn = 1; mx = -1; } else if (q == '?') { mn = 0; mx = 1; }\n  else if (q == '{') {\n    var save = rx_i; rx_next(); mn = rx_num();\n    if (mn < 0) { rx_i = save; return 0; }\n    mx = mn;\n    if (rx_peek() == ',') { rx_next(); mx = rx_num(); }\n    if (rx_peek() != '}') { rx_i = save; return 0; }\n    if (mx >= 0 && mx < mn) { rx_bad(); }\n    rx_i -= 0;\n  } else { return 0; }\n  rx_next();\n  var lazy = 0; if (rx_peek() == '?') { rx_next(); lazy = 1; }\n  if (ab) { rx_bad(); }\n  var after = rx_i; var gend = rx_ng;\n  rx_n = cs;\n  var k = 0;\n  while (k < mn) { rx_i = as; rx_ng = gs; rx_atom(); k += 1; }\n  if (mx < 0) {\n    var l1 = rx_emit(4, 0, 0);\n    rx_i = as; rx_ng = gs; rx_atom();\n    rx_emit(5, l1, 0);\n    var c1 = rx_code + l1 * 24; if (lazy) { c1[1] = rx_n; c1[2] = l1 + 1; } else { c1[1] = l1 + 1; c1[2] = rx_n; }\n  } else {\n    while (k < mx) {\n      var l2 = rx_emit(4, 0, 0);\n      rx_i = as; rx_ng = gs; rx_atom();\n      var c2 = rx_code + l2 * 24; if (lazy) { c2[1] = rx_n; c2[2] = l2 + 1; } else { c2[1] = l2 + 1; c2[2] = rx_n; }\n      k += 1;\n    }\n  }\n  rx_i = after; rx_ng = gend;\n  return 0;\n}\nfn rx_seq() { while (rx_i < rx_pn) { var c = rx_peek(); if (c == '|' || c == ')') { break; } rx_piece(); } return 0; }\nfn rx_alt() {\n  if (!rx_has_alt()) { rx_seq(); return 0; }\n  var fix[64]; var nf = 0;\n  while (1) {\n    var sp = rx_emit(4, 0, 0);\n    (rx_code + sp * 24)[1] = sp + 1;\n    rx_seq();\n    if (nf >= 64) { rx_bad(); }\n    fix[nf] = rx_emit(5, 0, 0); nf += 1;\n    (rx_code + sp * 24)[2] = rx_n;\n    if (rx_peek() != '|') { break; }\n    rx_next();\n    if (!rx_has_alt()) { rx_seq(); break; }\n  }\n  var i = 0; while (i < nf) { (rx_code + fix[i] * 24)[1] = rx_n; i += 1; }\n  return 0;\n}\nfn rx_compile(pat) {\n  need_str(pat, \"шаблон\");\n  rx_pat = pat; rx_p = (pat & LOW48)->sp; rx_pn = (pat & LOW48)->blen; rx_i = 0; rx_ng = 0;\n  rx_cap = 64; rx_n = 0; rx_code = xmalloc(rx_cap * 24);\n  rx_alt();\n  if (rx_i < rx_pn) { rx_bad(); }\n  rx_emit(7, 0, 0);\n  return 0;\n}\nfn rx_incls(c, ch) {\n  var n = c[1]; var i = 0; var in = 0;\n  while (i < n) { if (ch >= c[2 + 2 * i] && ch <= c[3 + 2 * i]) { in = 1; break; } i += 1; }\n  if (c[0]) { return !in; } return in;\n}\nfn rx_isw(sp) { if (sp < 0 || sp >= rx_N) { return 0; } var c = rx_S[sp]; return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9') || c == '_'; }\nfn rx_bt(pc, sp) {\n  rx_depth += 1;\n  if (rx_depth > 2000000) { rt_fail(\"шаблон слишком сложный для этой строки\"); }\n  while (1) {\n    var c = rx_code + pc * 24; var op = c[0];\n    if (op == 1) { if (sp < rx_N && rx_S[sp] == c[1]) { pc += 1; sp += 1; continue; } rx_depth -= 1; return 0; }\n    if (op == 2) { if (sp < rx_N) { var ch = rx_S[sp]; if (ch != 10 && ch != 13 && ch != 0x2028 && ch != 0x2029) { pc += 1; sp += 1; continue; } } rx_depth -= 1; return 0; }\n    if (op == 3) { if (sp < rx_N && rx_incls(c[1], rx_S[sp])) { pc += 1; sp += 1; continue; } rx_depth -= 1; return 0; }\n    if (op == 4) { if (rx_bt(c[1], sp)) { rx_depth -= 1; return 1; } pc = c[2]; continue; }\n    if (op == 5) { pc = c[1]; continue; }\n    if (op == 6) { var old = rx_caps[c[1]]; rx_caps[c[1]] = sp; if (rx_bt(pc + 1, sp)) { rx_depth -= 1; return 1; } rx_caps[c[1]] = old; rx_depth -= 1; return 0; }\n    if (op == 7) { rx_end = sp; rx_depth -= 1; return 1; }\n    if (op == 8) { if (sp == 0) { pc += 1; continue; } rx_depth -= 1; return 0; }\n    if (op == 9) { if (sp == rx_N) { pc += 1; continue; } rx_depth -= 1; return 0; }\n    if (op == 10 || op == 11) { var wb = rx_isw(sp - 1) != rx_isw(sp); if ((op == 10) == wb) { pc += 1; continue; } rx_depth -= 1; return 0; }\n    rx_depth -= 1; return 0;\n  }\n  return 0;\n}\n// подготовка строки: кодовые точки и байтовые смещения\nglobal rx_off;\nfn rx_subject(s) {\n  var p = s & LOW48; var n = p->blen; var sp = p->sp;\n  rx_S = xmalloc(8 * (n + 1)); rx_off = xmalloc(8 * (n + 2));\n  var i = 0; var k = 0; var o[1];\n  while (i < n) { rx_off[k] = i; i += utf8_dec(sp, n, i, o); rx_S[k] = o[0]; k += 1; }\n  rx_off[k] = n; rx_N = k;\n  return 0;\n}\nfn rx_search(from) {\n  var st = from;\n  while (st <= rx_N) {\n    var j = 0; while (j < 20) { rx_caps[j] = -1; j += 1; }\n    rx_depth = 0;\n    if (rx_bt(0, st)) { rx_caps[0] = st; rx_caps[1] = rx_end; return st; }\n    st += 1;\n  }\n  return -1;\n}\nfn rx_done() { free(rx_S); free(rx_off); free(rx_code); rx_code = 0; return 0; }\nfn rx_sub(s, a, b) { return strn((s & LOW48)->sp + rx_off[a], rx_off[b] - rx_off[a]); }\nfn m_s_match(F, self, argc, argv) {\n  rx_compile(ARG(argc, argv, 0)); rx_subject(self);\n  var r = rx_search(0); rx_done();\n  return BOOLV(r >= 0);\n}\nfn m_s_findall(F, self, argc, argv) {\n  rx_compile(ARG(argc, argv, 0)); rx_subject(self);\n  var l = list_new(4); var pos = 0;\n  while (pos <= rx_N) {\n    var st = rx_search(pos); if (st < 0) { break; }\n    var e = rx_end;\n    list_push(l, rx_sub(self, st, e));\n    if (e > st) { pos = e; } else { pos = e + 1; }\n  }\n  rx_done();\n  return l;\n}\nfn m_s_rxreplace(F, self, argc, argv) {\n  var pat = ARG(argc, argv, 0);\n  var rep = rt_show(ARG(argc, argv, 1));\n  rx_compile(pat); rx_subject(self);\n  var b = sb_new(); var pos = 0; var last = 0;\n  var rp = (rep & LOW48)->sp; var rn = (rep & LOW48)->blen; var sp = (self & LOW48)->sp;\n  while (pos <= rx_N) {\n    var st = rx_search(pos); if (st < 0) { break; }\n    var e = rx_end;\n    sb_add(b, sp + rx_off[last], rx_off[st] - rx_off[last]);\n    var i = 0;\n    while (i < rn) {\n      var c = ld8(rp + i);\n      if (c == '$' && i + 1 < rn) {\n        var d = ld8(rp + i + 1);\n        if (d == '$') { sb_byte(b, '$'); i += 2; continue; }\n        if (d == '&') { sb_add(b, sp + rx_off[st], rx_off[e] - rx_off[st]); i += 2; continue; }\n        if (d >= '1' && d <= '9' && d - '0' <= rx_ng) { var g = d - '0'; if (rx_caps[2 * g] >= 0 && rx_caps[2 * g + 1] >= 0) { sb_add(b, sp + rx_off[rx_caps[2 * g]], rx_off[rx_caps[2 * g + 1]] - rx_off[rx_caps[2 * g]]); } i += 2; continue; }\n      }\n      sb_byte(b, c); i += 1;\n    }\n    last = e;\n    if (e > st) { pos = e; } else { if (e < rx_N) { sb_add(b, sp + rx_off[e], rx_off[e + 1] - rx_off[e]); } pos = e + 1; last = pos; }\n  }\n  if (last <= rx_N) { sb_add(b, sp + rx_off[last], (self & LOW48)->blen - rx_off[last]); }\n  rx_done();\n  return sb_done(b);\n}\n","shrift":"// Битмап-шрифт 8×16 с кириллицей для окон нативной сборки: часть GNU Unifont 15.1.05\n// (© Roman Czyborra, Paul Hardy и др.; SIL Open Font License 1.1, см. licenses/unifont-OFL.txt).\n// Сгенерировано из unifont_all-15.1.05.hex: 335 знаков.\nfn font_ranges() { return \"20,7e;a0,ac;ae,ff;400,45f;2010,2027;2030,203a;20bd,20bd;2116,2116;2190,2193;2212,2212;25a0,25a1;25cf,25cf;2588,2588;2591,2593\"; }\nfn font_count() { return 335; }\nfn font_hex() { return \"000000000000000000000000000000000000000008080808080808000808000000002222222200000000000000000000000000001212127E24247E484848000000000000083E4948380E09493E08000000000000314A4A340808162929460000000000001C222214182945424639000000000808080800000000000000000000000000040808101010101010080804000000002010100808080808081010200000000000000008492A1C2A49080000000000000000000808087F080808000000000000000000000000000000180808100000000000000000003C000000000000000000000000000000000000181800000000000002020408081010204040000000000000182442464A52624224180000000000000818280808080808083E0000000000003C4242020C102040407E0000000000003C4242021C020242423C000000000000040C142444447E0404040000000000007E4040407C020202423C0000000000001C2040407C424242423C0000000000007E0202040404080808080000000000003C4242423C424242423C0000000000003C4242423E02020204380000000000000000181800000018180000000000000000001818000000180808100000000000000204081020100804020000000000000000007E0000007E0000000000000000004020100804081020400000000000003C4242020408080008080000000000001C224A565252524E201E00000000000018242442427E424242420000000000007C4242427C424242427C0000000000003C42424040404042423C000000000000784442424242424244780000000000007E4040407C404040407E0000000000007E4040407C40404040400000000000003C424240404E4242463A000000000000424242427E42424242420000000000003E08080808080808083E0000000000001F040404040404444438000000000000424448506060504844420000000000004040404040404040407E000000000000424266665A5A4242424200000000000042626252524A4A4646420000000000003C42424242424242423C0000000000007C4242427C40404040400000000000003C4242424242425A663C0300000000007C4242427C48444442420000000000003C424240300C0242423C0000000000007F0808080808080808080000000000004242424242424242423C00000000000041414122222214140808000000000000424242425A5A6666424200000000000042422424181824244242000000000000414122221408080808080000000000007E02020408102040407E00000000000E080808080808080808080E0000000000404020101008080402020000000000701010101010101010101070000000182442000000000000000000000000000000000000000000000000007F00002010080000000000000000000000000000000000003C42023E4242463A00000000004040405C6242424242625C00000000000000003C4240404040423C00000000000202023A4642424242463A00000000000000003C42427E4040423C00000000000C1010107C10101010101000000000000000023A44444438203C42423C0000004040405C624242424242420000000000080800180808080808083E00000000000404000C04040404040404483000000040404044485060504844420000000000180808080808080808083E0000000000000000764949494949494900000000000000005C6242424242424200000000000000003C4242424242423C00000000000000005C6242424242625C40400000000000003A4642424242463A02020000000000005C6242404040404000000000000000003C4240300C02423C0000000000001010107C10101010100C0000000000000000424242424242463A00000000000000004242422424241818000000000000000041494949494949360000000000000000424224181824424200000000000000004242424242261A02023C0000000000007E0204081020407E00000000000C10100808102010080810100C00000808080808080808080808080808000000300808101008040810100808300000003149460000000000000000000000000000000000000000000000000000000000000808000808080808080800000000000008083E494848493E08080000000000000E1010107C1010103E6100000000000000423C244242243C4200000000000000412214087F087F080808000000000000080808080000080808080000000000003C42403C42423C02423C000024240000000000000000000000000000000000003C4299A5A1A1A599423C000000001C021E221E003E0000000000000000000000001212242448242412120000000000000000000000007E0202020000000000003C42B9A5A5B9A9A5423C000000007E0000000000000000000000000000000000182424180000000000000000000000000808087F080808007F0000000000003844041820407C000000000000000000384404380444380000000000000004081000000000000000000000000000000000000042424242424266594080000000003F7A7A7A3A0A0A0A0A0A0A0000000000000000001818000000000000000000000000000000000000000008300000001030501010107C00000000000000001C2222221C003E000000000000000000000000484824241224244848000000000000226224282812162A4E420000000000002262242828141A22444E000000000000621224186812162A4E420000000000001010001010204042423C0000300C000018242442427E4242424200000C30000018242442427E4242424200001824000018242442427E424242420000324C000018242442427E4242424200002424000018242442427E4242424200001824180018242442427E424242420000000000001F2848487F484848484F0000000000003C42424040404042423C0830300C00007E4040407C404040407E00000C3000007E4040407C404040407E0000182400007E4040407C404040407E0000242400007E4040407C404040407E0000180600003E08080808080808083E00000C3000003E08080808080808083E0000182400003E08080808080808083E0000242400003E08080808080808083E00000000000078444242F242424244780000324C000042626252524A4A4646420000300C00003C42424242424242423C00000C3000003C42424242424242423C0000182400003C42424242424242423C0000324C00003C42424242424242423C0000242400003C42424242424242423C000000000000000000422418244200000000000000023A44464A4A525262225C4000300C00004242424242424242423C00000C3000004242424242424242423C0000182400004242424242424242423C0000242400004242424242424242423C00000C30000041412222140808080808000000000040407844424244784040400000000000003844444858444242524C00000000300C00003C42023E4242463A000000000C3000003C42023E4242463A00000000182400003C42023E4242463A00000000324C00003C42023E4242463A00000000242400003C42023E4242463A00000018241800003C42023E4242463A00000000000000003E49093F4848493E00000000000000003C4240404040423C08300000300C00003C42427E4040423C000000000C3000003C42427E4040423C00000000182400003C42427E4040423C00000000242400003C42427E4040423C00000000300C0000180808080808083E000000000C300000180808080808083E0000000018240000180808080808083E0000000024240000180808080808083E00000000320C1422023E42424242423C00000000324C00005C6242424242424200000000300C00003C4242424242423C000000000C3000003C4242424242423C00000000182400003C4242424242423C00000000324C00003C4242424242423C00000000242400003C4242424242423C00000000000000001800007E0000180000000000000000023C464A4A5252623C40000000300C0000424242424242463A000000000C300000424242424242463A0000000018240000424242424242463A0000000024240000424242424242463A000000000C3000004242424242261A02023C0000004040405C6242424242625C40400000242400004242424242261A02023C00300C007E4040407C404040407E0000242400007E4040407C404040407E0000000000007E1010101E111111111600000C3000007E4040404040404040400000000000001C2240407C404040221C0000000000003C424240300C0242423C0000000000003E08080808080808083E0000242400003E08080808080808083E0000000000000E040404040404444438000000000000784848484E494949498E000000000000484848487E494949494E0000000000007E1010101E111111111100000C30000046484850506050484442000000300C004246464A4A5252626242000042423C00414122221414080810300000000000004141414141414141417F08080000000018242442427E424242420000000000007C4040407C424242427C0000000000007C4242427C424242427C0000000000007E4040404040404040400000000000000E1212122222224242FF8181000000007E4040407C404040407E00000000000049492A2A1C1C2A2A49490000000000003C4202023C040202423C0000000000004246464A4A52526262420000002418004246464A4A5252626242000000000000464848505060504844420000000000001E121212121212222242000000000000424266665A5A42424242000000000000424242427E42424242420000000000003C42424242424242423C0000000000007E4242424242424242420000000000007C4242427C40404040400000000000003C42424040404042423C0000000000007F080808080808080808000000000000414122221414080810300000000000083E49494949493E080808000000000000424224241818242442420000000000004242424242424242427F0101000000004242424242463A0202020000000000004949494949494949497F000000000000929292929292929292FF010100000000701010101E111111111E00000000000042424242724A4A4A4A72000000000000404040407C424242427C000000000000384402023E02020244380000000000004C52525272525252524C0000000000003E4242423E122222424200000000000000003C42023E4242463A00000000021C20407C4242424242423C00000000000000007C42427C4242427C00000000000000007E4040404040404000000000000000001E1222224242427F41000000000000003C42427E4040423C000000000000000049492A1C1C2A494900000000000000003C42023C0402423C000000000000000046464A4A52526262000000002418000046464A4A525262620000000000000000464850605048444200000000000000001E1212121222224200000000000000004266665A5A42424200000000000000004242427E4242424200000000000000003C4242424242423C00000000000000007E4242424242424200000000000000005C6242424242625C40400000000000003C4240404040423C00000000000000007F080808080808080000000000000000424224241818101020600000000808083E4949494949493E080800000000000042422418182442420000000000000000424242424242427F010100000000000042424242463A02020000000000000000494949494949497F000000000000000092929292929292FF01010000000000007010101E1111111E0000000000000000424242724A4A4A7200000000000000004040407C4242427C00000000000000003844023E0202443800000000000000004C5252725252524C00000000000000003E4242423E12224200000000300C00003C42427E4040423C00000000242400003C42427E4040423C000000000040F0405C62424242424242020C00000C3000007E4040404040404000000000000000001C22407C4040221C00000000000000003C4240300C02423C0000000000080800180808080808083E0000000000242400180808080808083E00000000000404000C0404040404040448300000000000007848484E4949498E00000000000000004848487E4949494E000000000040F0405C62424242424242000000000C300000464850605048444200000000300C000046464A4A5252626200000042423C000042422424181810102060000000000000222222222222223E08080000000000000000003C0000000000000000000000000000003C0000000000000000000000000000007E0000000000000000000000000000007E000000000000000000000000000000FF000000000000000000000000000000FF0000000000000000001414141414141414141414140000000000000000000000000000FF00FF00000810101800000000000000000000000018080810000000000000000000000000000000000000000000001808081000001810100800000000000000000000000022444466000000000000000000000000662222440000000000000000000000000000000000000000000066222244000066444422000000000000000000000000081C082A7F2A081C08080808000000081C082A7F2A08082A7F2A081C080000000000000000387C7C7C38000000000000000000002030383C383020000000000000000000000000000000181800000000000000000000000000003636000000000000000000000000000049490000000000000000000000181800000000000000000042A4A44810102A55558A00000000000040A0A04C30C02A55552A0000000000000C181020000000000000000000000000336644880000000000000000000000003F7E54A800000000000000000000000030180804000000000000000000000000CC662211000000000000000000000000FC7E2A150000000000000000000000000000000000000000001028440000000000040408081008080404000000000000002020101008101020200000000000003C2222227C207C202020000000000000929595D2D0B7B090909000000000000000000010207F2010000000000000081C2A0808080808080808080808000000000000000804FE04080000000008080808080808080808082A1C0800000000000000000000007E000000000000000000000000007F7F7F7F7F7F7F00000000000000007F41414141417F00000000000000001C3E7F7F7F3E1C00000000FFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFF88228822882288228822882288228822AA55AA55AA55AA55AA55AA55AA55AA55EEBBEEBBEEBBEEBBEEBBEEBBEEBBEEBB\"; }\n"};
__f["asm"] = function (module, exports) {
"use strict";
// Ассемблер x86-64 для нативного бэкенда «Понятного»: кодирует нужные инструкции в байты.
// Регистры: 0 rax, 1 rcx, 2 rdx, 3 rbx, 4 rsp, 5 rbp, 6 rsi, 7 rdi, 8..15 r8..r15. XMM — 0..15.
const R = { rax: 0, rcx: 1, rdx: 2, rbx: 3, rsp: 4, rbp: 5, rsi: 6, rdi: 7, r8: 8, r9: 9, r10: 10, r11: 11, r12: 12, r13: 13, r14: 14, r15: 15 };
const CC = { o: 0, no: 1, b: 2, ae: 3, e: 4, ne: 5, be: 6, a: 7, s: 8, ns: 9, p: 10, np: 11, l: 12, ge: 13, le: 14, g: 15 };

class Asm {
  constructor() { this.b = []; this.fix = []; this.ext = []; }
  get pos() { return this.b.length; }
  label() { return { pos: null }; }
  bind(l) { l.pos = this.b.length; }
  byte(x) { this.b.push(x & 255); }
  bytes(a) { for (const x of a) this.b.push(x & 255); }
  d32(x) { x = x | 0; this.b.push(x & 255, (x >> 8) & 255, (x >> 16) & 255, (x >>> 24) & 255); }
  d64(big) { let v = BigInt.asUintN(64, BigInt(big)); for (let i = 0; i < 8; i++) { this.b.push(Number(v & 255n)); v >>= 8n; } }
  rex(w, r, x, b, force) { const v = 0x40 | (w ? 8 : 0) | (r & 8 ? 4 : 0) | (x & 8 ? 2 : 0) | (b & 8 ? 1 : 0); if (v !== 0x40 || force) this.byte(v); }
  // ModRM с памятью [base + disp]
  mem(reg, base, disp) {
    reg &= 7;
    const b = base & 7;
    if (disp === 0 && b !== 5) { this.byte((reg << 3) | b); if (b === 4) this.byte(0x24); }
    else if (disp >= -128 && disp <= 127) { this.byte(0x40 | (reg << 3) | b); if (b === 4) this.byte(0x24); this.byte(disp); }
    else { this.byte(0x80 | (reg << 3) | b); if (b === 4) this.byte(0x24); this.d32(disp); }
  }
  // [base + index*8 + disp]
  memIdx(reg, base, index, disp) {
    reg &= 7;
    const b = base & 7, x = index & 7;
    if (disp === 0 && b !== 5) { this.byte(0x04 | (reg << 3)); this.byte(0xC0 | (x << 3) | b); }
    else if (disp >= -128 && disp <= 127) { this.byte(0x44 | (reg << 3)); this.byte(0xC0 | (x << 3) | b); this.byte(disp); }
    else { this.byte(0x84 | (reg << 3)); this.byte(0xC0 | (x << 3) | b); this.d32(disp); }
  }
  rr(op, dst, src, w = 1) { this.rex(w, src, 0, dst); this.bytes(op); this.byte(0xC0 | ((src & 7) << 3) | (dst & 7)); }
  // mov dst, src
  mov(dst, src) { if (dst !== src) this.rr([0x89], dst, src); }
  movImm(dst, v) {
    v = BigInt.asIntN(64, BigInt(v));
    if (v === 0n) { this.rr([0x31], dst, dst, 0); return; }
    if (v > 0n && v < 0x100000000n) { this.rex(0, 0, 0, dst); this.byte(0xB8 + (dst & 7)); this.d32(Number(v)); return; }
    if (v >= -0x80000000n && v < 0n) { this.rex(1, 0, 0, dst); this.byte(0xC7); this.byte(0xC0 | (dst & 7)); this.d32(Number(v)); return; }
    this.rex(1, 0, 0, dst); this.byte(0xB8 + (dst & 7)); this.d64(v);
  }
  load(dst, base, disp = 0) { this.rex(1, dst, 0, base); this.byte(0x8B); this.mem(dst, base, disp); }
  store(base, disp, src) { this.rex(1, src, 0, base); this.byte(0x89); this.mem(src, base, disp); }
  loadIdx(dst, base, index, disp = 0) { this.rex(1, dst, index, base); this.byte(0x8B); this.memIdx(dst, base, index, disp); }
  storeIdx(base, index, disp, src) { this.rex(1, src, index, base); this.byte(0x89); this.memIdx(src, base, index, disp); }
  load8(dst, base, disp = 0) { this.rex(1, dst, 0, base); this.bytes([0x0F, 0xB6]); this.mem(dst, base, disp); }
  load16(dst, base, disp = 0) { this.rex(1, dst, 0, base); this.bytes([0x0F, 0xB7]); this.mem(dst, base, disp); }
  load32(dst, base, disp = 0) { this.rex(0, dst, 0, base); this.byte(0x8B); this.mem(dst, base, disp); }
  load32s(dst, base, disp = 0) { this.rex(1, dst, 0, base); this.byte(0x63); this.mem(dst, base, disp); }
  store8(base, disp, src) { this.rex(0, src, 0, base, src >= 4); this.byte(0x88); this.mem(src, base, disp); }
  store16(base, disp, src) { this.byte(0x66); this.rex(0, src, 0, base); this.byte(0x89); this.mem(src, base, disp); }
  store32(base, disp, src) { this.rex(0, src, 0, base); this.byte(0x89); this.mem(src, base, disp); }
  lea(dst, base, disp) { this.rex(1, dst, 0, base); this.byte(0x8D); this.mem(dst, base, disp); }
  // RIP-относительные: sym — {label} внутри кода или {sym, add} во внешних секциях
  ripOp(prefix, op, reg, target) {
    if (prefix) this.bytes(prefix);
    this.rex(1, reg, 0, 0); this.bytes(op); this.byte(((reg & 7) << 3) | 5);
    const at = this.pos; this.d32(0);
    this.fix.push({ at, target, end: this.pos });
  }
  leaRip(dst, target) { this.ripOp(null, [0x8D], dst, target); }
  loadRip(dst, target) { this.ripOp(null, [0x8B], dst, target); }
  storeRip(target, src) { this.ripOp(null, [0x89], src, target); }
  callRip(target) { this.byte(0xFF); this.byte(0x15); const at = this.pos; this.d32(0); this.fix.push({ at, target, end: this.pos }); }
  alu(kind, dst, src) { const op = { add: 0x01, or: 0x09, and: 0x21, sub: 0x29, xor: 0x31, cmp: 0x39, test: 0x85 }[kind]; this.rr([op], dst, src); }
  aluImm(kind, dst, imm) {
    const ext = { add: 0, or: 1, and: 4, sub: 5, xor: 6, cmp: 7 }[kind];
    this.rex(1, 0, 0, dst);
    if (imm >= -128 && imm <= 127) { this.byte(0x83); this.byte(0xC0 | (ext << 3) | (dst & 7)); this.byte(imm); }
    else { this.byte(0x81); this.byte(0xC0 | (ext << 3) | (dst & 7)); this.d32(imm); }
  }
  imul(dst, src) { this.rex(1, dst, 0, src); this.bytes([0x0F, 0xAF]); this.byte(0xC0 | ((dst & 7) << 3) | (src & 7)); }
  cqo() { this.bytes([0x48, 0x99]); }
  idiv(src) { this.rex(1, 0, 0, src); this.byte(0xF7); this.byte(0xF8 | (src & 7)); }
  neg(r) { this.rex(1, 0, 0, r); this.byte(0xF7); this.byte(0xD8 | (r & 7)); }
  not(r) { this.rex(1, 0, 0, r); this.byte(0xF7); this.byte(0xD0 | (r & 7)); }
  shiftCl(kind, r) { const ext = { shl: 4, shr: 5, sar: 7 }[kind]; this.rex(1, 0, 0, r); this.byte(0xD3); this.byte(0xC0 | (ext << 3) | (r & 7)); }
  shiftImm(kind, r, n) { const ext = { shl: 4, shr: 5, sar: 7 }[kind]; this.rex(1, 0, 0, r); this.byte(0xC1); this.byte(0xC0 | (ext << 3) | (r & 7)); this.byte(n); }
  setcc(cc, r) { this.rex(0, 0, 0, r, r >= 4); this.bytes([0x0F, 0x90 + CC[cc]]); this.byte(0xC0 | (r & 7)); this.rex(1, r, 0, r); this.bytes([0x0F, 0xB6]); this.byte(0xC0 | ((r & 7) << 3) | (r & 7)); }
  movsxd(dst, src) { this.rex(1, dst, 0, src); this.byte(0x63); this.byte(0xC0 | ((dst & 7) << 3) | (src & 7)); }
  mov32(dst, src) { this.rr([0x89], dst, src, 0); }
  push(r) { this.rex(0, 0, 0, r); this.byte(0x50 + (r & 7)); }
  pop(r) { this.rex(0, 0, 0, r); this.byte(0x58 + (r & 7)); }
  ret() { this.byte(0xC3); }
  jmp(l) { this.byte(0xE9); const at = this.pos; this.d32(0); this.fix.push({ at, target: { label: l }, end: this.pos }); }
  jcc(cc, l) { this.bytes([0x0F, 0x80 + CC[cc]]); const at = this.pos; this.d32(0); this.fix.push({ at, target: { label: l }, end: this.pos }); }
  call(l) { this.byte(0xE8); const at = this.pos; this.d32(0); this.fix.push({ at, target: { label: l }, end: this.pos }); }
  callR(r) { this.rex(0, 0, 0, r); this.byte(0xFF); this.byte(0xD0 | (r & 7)); }
  jmpR(r) { this.rex(0, 0, 0, r); this.byte(0xFF); this.byte(0xE0 | (r & 7)); }
  // SSE2
  movqXR(x, r) { this.byte(0x66); this.rex(1, x, 0, r); this.bytes([0x0F, 0x6E]); this.byte(0xC0 | ((x & 7) << 3) | (r & 7)); }
  movqRX(r, x) { this.byte(0x66); this.rex(1, x, 0, r); this.bytes([0x0F, 0x7E]); this.byte(0xC0 | ((x & 7) << 3) | (r & 7)); }
  sse(pfx, op, x, y) { this.byte(pfx); this.rex(0, x, 0, y); this.bytes([0x0F, op]); this.byte(0xC0 | ((x & 7) << 3) | (y & 7)); }
  addsd(x, y) { this.sse(0xF2, 0x58, x, y); }
  subsd(x, y) { this.sse(0xF2, 0x5C, x, y); }
  mulsd(x, y) { this.sse(0xF2, 0x59, x, y); }
  divsd(x, y) { this.sse(0xF2, 0x5E, x, y); }
  sqrtsd(x, y) { this.sse(0xF2, 0x51, x, y); }
  ucomisd(x, y) { this.sse(0x66, 0x2E, x, y); }
  cvtsd2ss(x, y) { this.sse(0xF2, 0x5A, x, y); }
  cvtss2sd(x, y) { this.sse(0xF3, 0x5A, x, y); }
  cvtsi2sd(x, r) { this.byte(0xF2); this.rex(1, x, 0, r); this.bytes([0x0F, 0x2A]); this.byte(0xC0 | ((x & 7) << 3) | (r & 7)); }
  cvttsd2si(r, x) { this.byte(0xF2); this.rex(1, r, 0, x); this.bytes([0x0F, 0x2C]); this.byte(0xC0 | ((r & 7) << 3) | (x & 7)); }
  roundsd(x, y, mode) { this.byte(0x66); this.rex(0, x, 0, y); this.bytes([0x0F, 0x3A, 0x0B]); this.byte(0xC0 | ((x & 7) << 3) | (y & 7)); this.byte(mode); }
  movdXR(x, r) { this.byte(0x66); this.rex(0, x, 0, r); this.bytes([0x0F, 0x6E]); this.byte(0xC0 | ((x & 7) << 3) | (r & 7)); }
  movdRX(r, x) { this.byte(0x66); this.rex(0, x, 0, r); this.bytes([0x0F, 0x7E]); this.byte(0xC0 | ((x & 7) << 3) | (r & 7)); }
  // разрешить переходы внутри кода; внешние цели оставить загрузчику образа
  resolve(external) {
    for (const f of this.fix) {
      let dest;
      if (f.target.label) { if (f.target.label.pos == null) throw new Error("метка не привязана"); dest = f.target.label.pos; }
      else { this.ext.push(f); continue; }
      const rel = dest - f.end;
      this.b[f.at] = rel & 255; this.b[f.at + 1] = (rel >> 8) & 255; this.b[f.at + 2] = (rel >> 16) & 255; this.b[f.at + 3] = (rel >>> 24) & 255;
    }
    return this.ext;
  }
}
module.exports = { Asm, R, CC };

};
__f["obraz"] = function (module, exports) {
const _utf8 = (s) => { const out = []; for (let i = 0; i < s.length; i++) { let c = s.charCodeAt(i); if (c >= 0xd800 && c <= 0xdbff && i + 1 < s.length) { const c2 = s.charCodeAt(i + 1); if (c2 >= 0xdc00 && c2 <= 0xdfff) { c = 0x10000 + ((c - 0xd800) << 10) + (c2 - 0xdc00); i++; } } if (c < 0x80) out.push(c); else if (c < 0x800) out.push(0xc0 | (c >> 6), 0x80 | (c & 63)); else if (c < 0x10000) out.push(0xe0 | (c >> 12), 0x80 | ((c >> 6) & 63), 0x80 | (c & 63)); else out.push(0xf0 | (c >> 18), 0x80 | ((c >> 12) & 63), 0x80 | ((c >> 6) & 63), 0x80 | (c & 63)); } return new Uint8Array(out); };
"use strict";
// Запись исполняемых файлов: ELF (Linux x86-64, динамический — только чтобы загрузить системную libc)
// и PE32+ (Windows x64). Вход: машинный код, данные, список импортов, точка входа.
const align = (x, a) => Math.ceil(x / a) * a;
class W {
  constructor() { this.b = []; }
  get pos() { return this.b.length; }
  u8(x) { this.b.push(x & 255); }
  u16(x) { this.u8(x); this.u8(x >> 8); }
  u32(x) { x >>>= 0; this.u8(x); this.u8(x >> 8); this.u8(x >> 16); this.u8(x >>> 24); }
  u64(x) { let v = BigInt.asUintN(64, BigInt(x)); for (let i = 0; i < 8; i++) { this.u8(Number(v & 255n)); v >>= 8n; } }
  bytes(a) { for (const x of a) this.b.push(x & 255); }
  str(s) { this.bytes(_utf8(s)); this.u8(0); }
  pad(to) { while (this.b.length < to) this.b.push(0); }
  set32(at, x) { x >>>= 0; this.b[at] = x & 255; this.b[at + 1] = (x >> 8) & 255; this.b[at + 2] = (x >> 16) & 255; this.b[at + 3] = (x >>> 24) & 255; }
  set64(at, x) { let v = BigInt.asUintN(64, BigInt(x)); for (let i = 0; i < 8; i++) { this.b[at + i] = Number(v & 255n); v >>= 8n; } }
}
function patch(text, ext, textAddr, symAddr) {
  for (const f of ext) {
    const dest = symAddr(f.target);
    const rel = dest - (textAddr + f.end);
    if (rel > 0x7fffffff || rel < -0x80000000) throw new Error("слишком далёкий переход");
    text[f.at] = rel & 255; text[f.at + 1] = (rel >> 8) & 255; text[f.at + 2] = (rel >> 16) & 255; text[f.at + 3] = (rel >>> 24) & 255;
  }
}

const ELF_LIBS = { c: "libc.so.6", m: "libm.so.6", dl: "libdl.so.2" };
function writeElf(img) {
  const BASE = 0x400000;
  const imports = img.imports; // [{lib, name}]
  const libs = [...new Set(imports.map((i) => ELF_LIBS[i.lib] || i.lib))];
  const w = new W();
  const NPH = 6;
  const ehdr = 0, phoff = 64;
  w.pad(64 + NPH * 56);
  const interpOff = w.pos; w.str("/lib64/ld-linux-x86-64.so.2");
  // dynstr
  const dynstrOff = w.pos; w.u8(0);
  const libName = libs.map((l) => { const p = w.pos - dynstrOff; w.str(l); return p; });
  const symName = imports.map((i) => { const p = w.pos - dynstrOff; w.str(i.name); return p; });
  const dynstrSize = w.pos - dynstrOff;
  w.pad(align(w.pos, 8));
  const dynsymOff = w.pos;
  w.pad(w.pos + 24);
  for (let i = 0; i < imports.length; i++) { w.u32(symName[i]); w.u8(0x12); w.u8(0); w.u16(0); w.u64(0); w.u64(0); }
  const hashOff = w.pos;
  const nsym = imports.length + 1;
  w.u32(1); w.u32(nsym); w.u32(0); for (let i = 0; i < nsym; i++) w.u32(0);
  w.pad(align(w.pos, 8));
  const relaOff = w.pos;
  const relaFix = [];
  for (let i = 0; i < imports.length; i++) { relaFix.push(w.pos); w.u64(0); w.u64((BigInt(i + 1) << 32n) | 6n); w.u64(0); }
  const relaSize = w.pos - relaOff;
  w.pad(align(w.pos, 16));
  const textOff = w.pos;
  w.bytes(img.text);
  const rxEnd = w.pos;
  w.pad(align(w.pos, 0x1000));
  const rwOff = w.pos;
  const dynOff = w.pos;
  const dyn = [];
  for (const p of libName) dyn.push([1, p]);
  dyn.push([4, BASE + hashOff], [5, BASE + dynstrOff], [6, BASE + dynsymOff], [7, BASE + relaOff], [8, relaSize], [9, 24], [10, dynstrSize], [11, 24], [30, 8], [21, 0], [0, 0]);
  for (const [t, v] of dyn) { w.u64(t); w.u64(v); }
  const gotOff = w.pos;
  for (let i = 0; i < imports.length; i++) w.u64(0);
  w.pad(align(w.pos, 16));
  const dataOff = w.pos;
  w.bytes(img.data);
  const fileEnd = w.pos;
  const memEnd = fileEnd + (img.bss || 0);
  for (let i = 0; i < imports.length; i++) w.set64(relaFix[i], BASE + gotOff + 8 * i);
  const symAddr = (t) => {
    if (t.data != null) return BASE + dataOff + t.data;
    if (t.imp != null) return BASE + gotOff + 8 * t.imp;
    throw new Error("неизвестная цель");
  };
  const t2 = img.text.slice();
  patch(t2, img.ext, BASE + textOff, symAddr);
  for (let i = 0; i < t2.length; i++) w.b[textOff + i] = t2[i];
  // заголовок ELF
  const h = new W();
  h.bytes([0x7f, 0x45, 0x4c, 0x46, 2, 1, 1, 0]); h.pad(16);
  h.u16(2); h.u16(0x3e); h.u32(1); h.u64(BASE + textOff + img.entry); h.u64(phoff); h.u64(0);
  h.u32(0); h.u16(64); h.u16(56); h.u16(NPH); h.u16(64); h.u16(0); h.u16(0);
  const ph = (type, flags, off, filesz, memsz, al) => { h.u32(type); h.u32(flags); h.u64(off); h.u64(BASE + off); h.u64(BASE + off); h.u64(filesz); h.u64(memsz); h.u64(al); };
  ph(6, 4, phoff, NPH * 56, NPH * 56, 8);
  ph(3, 4, interpOff, 28, 28, 1);
  ph(1, 5, 0, rxEnd, rxEnd, 0x1000);
  ph(1, 6, rwOff, fileEnd - rwOff, memEnd - rwOff, 0x1000);
  ph(2, 6, dynOff, dyn.length * 16, dyn.length * 16, 8);
  h.u32(0x6474e551); h.u32(6); h.pad(h.pos + 48);
  for (let i = 0; i < h.b.length; i++) w.b[i] = h.b[i];
  return new Uint8Array(w.b);
}

const PE_LIBS = { c: "msvcrt.dll", m: "msvcrt.dll", kernel32: "kernel32.dll", shell32: "shell32.dll" };
function writePe(img, opts) {
  opts = opts || {};
  const BASE = 0x140000000n;
  const SA = 0x1000, FA = 0x200;
  const NSEC = 3;
  const hdrSize = align(0x40 + 4 + 20 + 240 + NSEC * 40, FA);
  const textRva = SA, textRaw = align(img.text.length, FA);
  // .idata (импорты) в отдельной секции
  const byLib = new Map();
  img.imports.forEach((imp, i) => { const l = PE_LIBS[imp.lib] || imp.lib; if (!byLib.has(l)) byLib.set(l, []); byLib.get(l).push({ name: imp.name, i }); });
  const idataRva = align(textRva + img.text.length, SA);
  const iw = new W();
  const libsArr = [...byLib.keys()];
  const descOff = 0; iw.pad((libsArr.length + 1) * 20);
  const iatSlot = new Array(img.imports.length);
  const lookups = [];
  for (const l of libsArr) {
    const items = byLib.get(l);
    const ilt = iw.pos; iw.pad(iw.pos + (items.length + 1) * 8);
    const iat = iw.pos; iw.pad(iw.pos + (items.length + 1) * 8);
    items.forEach((it, k) => { iatSlot[it.i] = iat + 8 * k; });
    lookups.push({ l, items, ilt, iat });
  }
  for (const lk of lookups) {
    lk.nameOff = iw.pos; iw.str(lk.l); if (iw.pos & 1) iw.u8(0);
    lk.hn = lk.items.map((it) => { const p = iw.pos; iw.u16(0); iw.str(it.name); if (iw.pos & 1) iw.u8(0); return p; });
  }
  lookups.forEach((lk, j) => {
    const d = descOff + j * 20;
    iw.set32(d, idataRva + lk.ilt); iw.set32(d + 12, idataRva + lk.nameOff); iw.set32(d + 16, idataRva + lk.iat);
    lk.hn.forEach((p, k) => { iw.set64(lk.ilt + 8 * k, idataRva + p); iw.set64(lk.iat + 8 * k, idataRva + p); });
  });
  const iatStart = Math.min(...lookups.map((l) => l.iat)), iatEnd = Math.max(...lookups.map((l) => l.iat + (l.items.length + 1) * 8));
  const idataSize = iw.pos, idataRaw = align(idataSize, FA);
  const dataRva = align(idataRva + idataSize, SA);
  const dataSize = img.data.length, dataRaw = align(dataSize, FA), dataVSize = dataSize + (img.bss || 0);
  const imageSize = align(dataRva + Math.max(dataVSize, 1), SA);
  const text = img.text.slice();
  patch(text, img.ext, textRva, (t) => { if (t.data != null) return dataRva + t.data; if (t.imp != null) return idataRva + iatSlot[t.imp]; throw new Error("неизвестная цель"); });
  const w = new W();
  w.bytes([0x4d, 0x5a]); w.pad(0x3c); w.u32(0x40);
  w.bytes([0x50, 0x45, 0, 0]);
  w.u16(0x8664); w.u16(NSEC); w.u32(0); w.u32(0); w.u32(0); w.u16(240); w.u16(0x0023);
  w.u16(0x20b); w.u8(14); w.u8(0); w.u32(textRaw); w.u32(idataRaw + dataRaw); w.u32(0); w.u32(textRva + img.entry); w.u32(textRva);
  w.u64(BASE); w.u32(SA); w.u32(FA); w.u16(6); w.u16(0); w.u16(0); w.u16(0); w.u16(6); w.u16(0); w.u32(0);
  w.u32(imageSize); w.u32(hdrSize); w.u32(0); w.u16(opts.gui ? 2 : 3); w.u16(0x8100);
  w.u64(0x10000000); w.u64(0x100000); w.u64(0x100000); w.u64(0x1000); w.u32(0); w.u32(16);
  for (let i = 0; i < 16; i++) {
    if (i === 1) { w.u32(idataRva); w.u32((libsArr.length + 1) * 20); }
    else if (i === 12) { w.u32(idataRva + iatStart); w.u32(iatEnd - iatStart); }
    else { w.u32(0); w.u32(0); }
  }
  const sec = (name, vsize, rva, raw, rawPtr, ch) => { const n = new Uint8Array(8); const nb = _utf8(name); n.set(nb.subarray(0, 8)); w.bytes(n); w.u32(vsize); w.u32(rva); w.u32(raw); w.u32(rawPtr); w.u32(0); w.u32(0); w.u16(0); w.u16(0); w.u32(ch); };
  const textPtr = hdrSize, idataPtr = textPtr + textRaw, dataPtr = idataPtr + idataRaw;
  sec(".text", img.text.length, textRva, textRaw, textPtr, 0x60000020);
  sec(".idata", idataSize, idataRva, idataRaw, idataPtr, 0xC0000040);
  sec(".data", dataVSize, dataRva, dataRaw, dataPtr, 0xC0000040);
  w.pad(textPtr); w.bytes(text); w.pad(idataPtr); w.bytes(iw.b); w.pad(dataPtr); w.bytes(img.data); w.pad(dataPtr + dataRaw);
  return new Uint8Array(w.b);
}
module.exports = { writeElf, writePe };

};
__f["vstroennye"] = function (module, exports) {
"use strict";
// Встроенные функции Понятного → функции среды выполнения на «Низе».
const B = {
  "спроси": "b_sprosi", "число": "b_chislo", "строка": "b_stroka", "логическое": "b_logicheskoe", "длина": "b_dlina",
  "добавь": "b_dobav", "убери": "b_uberi", "случайное": "b_sluchajnoe", "округли": "b_okrugli", "корень": "b_koren",
  "модуль": "b_modul", "большими": "b_bolshimi", "маленькими": "b_malenkimi", "соедини": "b_soedini", "от": "b_ot",
  "тип": "b_tip", "сумма": "b_summa", "макс": "b_maks", "мин": "b_min", "целое": "b_celoe", "степень": "b_stepen",
  "время": "b_vremya", "дата_сейчас": "b_data_sejchas", "пауза": "b_pauza", "формат_числа": "b_format_chisla",
  "синус": "b_sinus", "косинус": "b_kosinus", "тангенс": "b_tangens", "арктангенс": "b_arktangens",
  "экспонента": "b_eksponenta", "логарифм": "b_logarifm", "вниз": "b_vniz", "вверх": "b_vverh",
  "прочитай_файл": "b_prochitaj_fajl", "запиши_файл": "b_zapishi_fajl", "допиши_файл": "b_dopishi_fajl",
  "файл_есть": "b_fajl_est", "список_файлов": "b_spisok_fajlov", "удали_файл": "b_udali_fajl", "создай_папку": "b_sozdaj_papku",
  "открой": "b_otkroj", "выход": "b_vyhod", "проверь": "b_prover", "множество": "b_mnozhestvo", "нацело": "b_nacelo",
  "экземпляр": "b_ekzemplyar", "символ": "b_simvol", "код": "b_kod",
  "бит_и": "b_bit_i", "бит_или": "b_bit_ili", "бит_искл": "b_bit_iskl", "бит_не": "b_bit_ne",
  "сдвиг_влево": "b_sdvig_vlevo", "сдвиг_вправо": "b_sdvig_vpravo", "сдвиг_вправо_без_знака": "b_sdvig_vpravo_bez_znaka",
  "нумеруй": "b_numeruj", "попарно": "b_poparno", "размер": "b_razmer", "sizeof": "b_razmer", "формат": "b_format", "printf": "b_format",
  "приложить_подорожник": "b_prilozhit_podorozhnik", "сделать_вид_что_так_и_задумано": "b_sdelat_vid", "интеграл": "b_integral",
  "короче_склифосовский": "b_koroche", "брюки_превращаются": "b_bryuki", "цигель_цигель": "b_cigel", "миелофон": "b_mielofon",
  "замуровали_демоны": "b_zamurovali", "смутные_сомнения": "b_smutnye", "крылатые_качели": "b_kachel", "электроник": "b_elektronik",
  "ну_погоди": "b_nu_pogodi", "в_json": "b_v_json", "окно": "b_okno", "залей": "b_zalej", "прямоугольник": "b_pryamougolnik", "круг": "b_krug", "линия": "b_liniya", "рисуй_текст": "b_risuj_tekst", "картинка": "b_kartinka", "каждый_кадр": "b_kazhdyj_kadr", "клавиша": "b_klavisha_2d", "мышь": "b_mysh_2d", "при_клике": "b_pri_klike", "при_клавише": "b_pri_klavishe", "стоп_игра": "b_stop_igra", "кнопка": "b_knopka", "надпись": "b_nadpis", "поле_ввода": "b_pole_vvoda", "значение_поля": "b_znachenie_polya", "задай_текст": "b_zadaj_tekst", "пищи": "b_pishchi", "ширина_экрана": "b_shirina_ekrana", "высота_экрана": "b_vysota_ekrana", "г3_окно": "b_g3_okno", "г3_шейдер": "b_g3_shejder", "г3_меш": "b_g3_mesh", "г3_рисовать": "b_g3_risuj", "г3_использовать": "b_g3_ispolzovat", "г3_униформа": "b_g3_uniforma", "г3_униформа_целое": "b_g3_uniforma_c", "г3_текстура": "b_g3_tekstura", "г3_текстура_файл": "b_g3_tekstura_fajl", "г3_текстура_слот": "b_g3_tekstura_slot", "г3_очистить": "b_g3_ochistit", "г3_режим": "b_g3_rezhim", "г3_цикл": "b_g3_cikl", "г3_стоп": "b_g3_stop", "г3_клавиша": "b_g3_klavisha", "г3_мышь": "b_g3_mysh", "г3_захват_мыши": "b_g3_zahvat", "г3_размер": "b_g3_razmer", "г3_время": "b_g3_vremya", "г3_снимок": "b_g3_snimok", "г3_текст": "b_g3_tekst", "г3_панель": "b_g3_panel", "г3_джойстик": "b_g3_dzhojstik", "г3_кнопка": "b_g3_knopka", "г3_тач": "b_g3_tach", "г3_звук": "b_g3_zvuk", "библиотека": "b_biblioteka", "внешняя_функция": "b_vneshnyaya", "функция_по_адресу": "b_funkciya_po_adresu", "по_адресу": "b_po_adresu", "обратный_вызов": "b_obratnyj_vyzov", "буфер": "b_bufer", "буфер_ф32": "b_bufer_f32", "буфер_ф64": "b_bufer_f64", "буфер_ц32": "b_bufer_i32", "буфер_ц16": "b_bufer_u16", "буфер_ц8": "b_bufer_u8", "из_json": "b_iz_json", "рэсси": "b_ressi", "пересекаются": "b_peresekayutsya",
};
// Чего нет в нативной сборке (понятная ошибка при сборке).
const NO = {
};
for (const g of ["уведомление", "вибрация", "открой_ссылку", "скопируй_в_буфер", "прочитай_буфер", "информация_устройства",
  "заряд_батареи", "сеть_доступна", "открой_настройки"]) NO[g] = "функции телефона доступны только в приложении для Android/iOS";
module.exports = { B, NO };

};
__f["kodogen"] = function (module, exports) {
"use strict";
// Перевод программы Понятного (дерево разбора из yadro.js) в текст на «Низе».
// Каждое значение — 64-битное слово (NaN-упаковка, см. rt/core.niz).
const { B: BUILTIN_FN, NO: BUILTIN_NO } = require("./vstroennye");

const TYPES = ["число", "строка", "логическое", "список", "словарь", "функция", "ничего", "любое", "целое", "множество"];
const OPS = { "+": "rt_plus", "-": "rt_minus", "*": "rt_mul", "/": "rt_div", "%": "rt_mod", "^": "rt_pow", "==": "rt_eq", "!=": "rt_ne", "<": "rt_lt", ">": "rt_gt", "<=": "rt_le", ">=": "rt_ge", "в": "rt_has" };
const ASSIGN_OPS = { "+=": "rt_plus", "-=": "rt_minus", "*=": "rt_mul", "/=": "rt_div", "%=": "rt_mod" };

class NativeError extends Error {
  constructor(msg, node) { super(msg); this.line = node && node.line; this.col = node && node.col; this.file = node && node.file; this.pureMessage = msg; }
}

const _utf8 = (s) => { const out = []; for (let i = 0; i < s.length; i++) { let c = s.charCodeAt(i); if (c >= 0xd800 && c <= 0xdbff && i + 1 < s.length) { const c2 = s.charCodeAt(i + 1); if (c2 >= 0xdc00 && c2 <= 0xdfff) { c = 0x10000 + ((c - 0xd800) << 10) + (c2 - 0xdc00); i++; } } if (c < 0x80) out.push(c); else if (c < 0x800) out.push(0xc0 | (c >> 6), 0x80 | (c & 63)); else if (c < 0x10000) out.push(0xe0 | (c >> 12), 0x80 | ((c >> 6) & 63), 0x80 | (c & 63)); else out.push(0xf0 | (c >> 18), 0x80 | ((c >> 12) & 63), 0x80 | ((c >> 6) & 63), 0x80 | (c & 63)); } return new Uint8Array(out); };
const _kdv = new DataView(new ArrayBuffer(8));
function numLit(v) {
  _kdv.setFloat64(0, v, true);
  return "0x" + _kdv.getBigUint64(0, true).toString(16);
}
function cStr(s) {
  return "\"" + s.replace(/\\/g, "\\\\").replace(/"/g, "\\\"").replace(/\n/g, "\\n").replace(/\r/g, "\\r").replace(/\t/g, "\\t").replace(/\0/g, "\\0") + "\"";
}

function translate(program, opts) {
  opts = opts || {};
  let uid = 0;
  const fail = (msg, n) => { throw new NativeError(msg, n); };
  const unsupported = (what, n) => fail(what + " — пока не поддерживается в нативной сборке (--нативно). Соберите без --нативно.", n);

  // ---------------- разбор областей видимости ----------------
  const globals = [];
  const ctxs = [];
  const newCtx = (kind, parent, name) => { const c = { id: ++uid, kind, parent, name, caps: [], capIdx: new Map(), thisCap: false, fins: [], loops: [] }; ctxs.push(c); return c; };
  const ownsThis = (c) => c.kind === "method" || c.kind === "init" || c.kind === "struct";
  const mkScope = (parent, ctx, global) => ({ vars: new Map(), parent, ctx, global: !!global });
  const declare = (sc, name, extra) => {
    const b = { id: ++uid, name, ctx: sc.ctx, global: sc.global, boxed: false, assigned: false, ...(extra || {}) };
    if (b.global) b.gi = globals.push(b) - 1;
    sc.vars.set(name, b);
    return b;
  };
  const addCap = (c, b) => { if (!c.capIdx.has(b)) { c.capIdx.set(b, c.caps.length); c.caps.push(b); } };
  const lookup = (sc, name) => { for (let s = sc; s; s = s.parent) if (s.vars.has(name)) return s.vars.get(name); return null; };
  const ref = (sc, name) => {
    const b = lookup(sc, name);
    if (!b) return null;
    if (!b.global && b.ctx !== sc.ctx) {
      b.boxed = true;
      for (let c = sc.ctx; c && c !== b.ctx; c = c.parent) addCap(c, b);
    }
    return b;
  };
  const refThis = (sc, n) => {
    let c = sc.ctx;
    while (c && !ownsThis(c)) { c.thisCap = true; c = c.parent; }
    if (!c) fail("«это» можно использовать только внутри класса", n);
  };
  const typeRef = (sc, t) => (t && !TYPES.includes(t) ? (ref(sc, t) || (t === "Ошибка" ? "builtinErr" : null)) : null);

  const shareSeen = new Set();
  const cloneAst = (x) => Array.isArray(x) ? x.map(cloneAst) : x && typeof x === "object" ? Object.fromEntries(Object.entries(x).filter(([k]) => !k.startsWith("__")).map(([k, v]) => [k, cloneAst(v)])) : x;
  const root = mkScope(null, newCtx("main", null, "программа"), true);
  for (const g of program.globals || []) declare(root, g);

  function hoist(list, sc) {
    for (const s of list) {
      if (s.k === "func") s.__b = declare(sc, s.name, { isFunc: true, node: s });
      if (s.k === "class" || s.k === "struct") s.__b = declare(sc, s.name, { isClass: true });
      if (s.k === "iface") s.__b = declare(sc, s.name);
    }
  }
  function rBody(list, sc) { hoist(list, sc); for (const s of list) rStmt(s, sc); }
  function rBlock(list, sc) { const s2 = mkScope(sc, sc.ctx); rBody(list || [], s2); }
  function rFunc(f, sc, kind, name) {
    const c = newCtx(kind, sc.ctx, name);
    f.__ctx = c;
    const fs = mkScope(sc, c);
    for (const q of f.params || []) {
      if (q.def) rExpr(q.def, fs);
      q.__b = declare(fs, q.name);
      if (q.type) q.__tb = typeRef(fs, q.type);
    }
    if (f.ret) f.__rb = typeRef(fs, f.ret);
    if (f.async) c.async = true;
    rBody(f.body || [], fs);
    return c;
  }
  function rStmt(s, sc) {
    switch (s.k) {
      case "let":
        if (s.kind === "lazy") {
          s.__lazyBody = [{ k: "return", value: s.value, line: s.line }];
          s.__lazyCtx = rFunc({ params: [], body: s.__lazyBody, ret: null }, sc, "lambda", s.name);
          if (s.type) s.__tb = typeRef(sc, s.type);
          s.__b = declare(sc, s.name);
          return;
        }
        rExpr(s.value, sc);
        if (s.type) s.__tb = typeRef(sc, s.type);
        if (s.kind === "global") { s.__b = lookup(root, s.name) || declare(root, s.name); s.__b.assigned = true; }
        else s.__b = declare(sc, s.name);
        return;
      case "multilet": rExpr(s.value, sc); s.__bs = s.names.map((n) => declare(sc, n)); return;
      case "multiassign": rExpr(s.value, sc); s.parts.forEach((p) => rAssignTarget(p, sc)); return;
      case "dowhile": rBlock(s.body, sc); rExpr(s.cond, sc); return;
      case "assert": rExpr(s.cond, sc); if (s.msg) rExpr(s.msg, sc); return;
      case "enum": s.items.forEach((it) => it.value && rExpr(it.value, sc)); s.__b = declare(sc, s.name); return;
      case "iface": return;
      case "assign": rExpr(s.value, sc); rAssignTarget(s, sc); return;
      case "print": s.items.forEach((e) => rExpr(e, sc)); return;
      case "expr": rExpr(s.expr, sc); return;
      case "pass": case "break": case "continue": return;
      case "avos": case "feature": case "quiet": rBlock(s.body, sc); return;
      case "integral":
        rExpr(s.fn, sc); rExpr(s.from, sc); rExpr(s.to, sc); if (s.steps) rExpr(s.steps, sc); if (s.step) rExpr(s.step, sc);
        if (s.declare) s.__b = declare(sc, s.target);
        else { s.__b = ref(sc, s.target); if (!s.__b) fail("неизвестное имя «" + s.target + "»", s); s.__b.assigned = true; }
        return;
      case "if": rExpr(s.cond, sc); rBlock(s.then, sc); if (s.otherwise) rBlock(s.otherwise, sc); return;
      case "while": rExpr(s.cond, sc); rBlock(s.body, sc); return;
      case "repeat": rExpr(s.count, sc); rBlock(s.body, sc); return;
      case "foreach": {
        rExpr(s.list, sc);
        const s2 = mkScope(sc, sc.ctx);
        s.__b = declare(s2, s.name); if (s.name2) s.__b2 = declare(s2, s.name2);
        rBody(s.body, s2);
        return;
      }
      case "forrange": {
        rExpr(s.from, sc); rExpr(s.to, sc); if (s.step) rExpr(s.step, sc);
        const s2 = mkScope(sc, sc.ctx);
        s.__b = declare(s2, s.name);
        rBody(s.body, s2);
        return;
      }
      case "func": rFunc(s, sc, "func", s.name); return;
      case "return": if (s.value) rExpr(s.value, sc); return;
      case "throw": rExpr(s.value, sc); return;
      case "try": {
        rBlock(s.body, sc);
        const hs = s.handlers || (s.handler ? [{ type: null, errName: s.errName, body: s.handler }] : []);
        s.__hs = hs;
        for (const h of hs) {
          const s2 = mkScope(sc, sc.ctx);
          if (h.type) h.__tb = typeRef(sc, h.type);
          if (h.errName) h.__b = declare(s2, h.errName);
          rBody(h.body, s2);
        }
        if (s.fin) rBlock(s.fin, sc);
        return;
      }
      case "switch": {
        rExpr(s.subject, sc);
        for (const c of s.cases) {
          const s2 = mkScope(sc, sc.ctx);
          if (c.bind) c.__b = declare(s2, c.bind);
          (c.values || []).forEach((v) => rExpr(v, s2));
          if (c.guard) rExpr(c.guard, s2);
          rBlock(c.body, s2);
        }
        if (s.def) rBlock(s.def, sc);
        return;
      }
      case "class": rClass(s, sc); return;
      case "struct": {
        const c = newCtx("struct", sc.ctx, s.name);
        s.__ctx = c;
        const fs = mkScope(sc, c);
        for (const q of s.params) { if (q.def) rExpr(q.def, fs); q.__b = declare(fs, q.name); if (q.type) q.__tb = typeRef(fs, q.type); }
        return;
      }
      case "with": {
        rExpr(s.value, sc);
        const s2 = mkScope(sc, sc.ctx);
        s.__b = declare(s2, s.name);
        rBody(s.body, s2);
        return;
      }
      case "module": {
        if (s.share && shareSeen.has(s.share)) {
          s.__dup = true;
          if (s.alias) s.__b = declare(sc, s.alias);
          if (s.names) s.__bs = s.names.map((n) => declare(sc, n.as));
          return;
        }
        if (s.share) shareSeen.add(s.share);
        s.body = cloneAst(s.body);
        const c = newCtx("module", sc.ctx, "модуль");
        s.__ctx = c;
        const ms = mkScope(sc, c);
        rBody(s.body, ms);
        s.__exp = (s.exports || []).map((n) => { const b = ref(ms, n); if (!b) fail("модуль не объявляет «" + n + "»", s); return [n, b]; });
        if (s.alias) s.__b = declare(sc, s.alias);
        if (s.names) s.__bs = s.names.map((n) => declare(sc, n.as));
        return;
      }
      case "label": case "goto": return;
      case "thread": rExpr(s, sc); return;
    }
    fail("не умею переводить конструкцию «" + s.k + "» в машинный код", s);
  }
  function rAssignTarget(s, sc) {
    const t = s.target;
    if (t.k === "name") {
      const b = ref(sc, t.name);
      if (!b) fail("неизвестное имя «" + t.name + "»", t);
      b.assigned = true; t.__b = b;
      if (s.checkType) s.__tb = typeRef(sc, s.checkType);
      return;
    }
    if (t.k === "deref") { rExpr(t.e, sc); return; }
    rExpr(t.obj, sc);
    if (t.k === "index") rExpr(t.index, sc);
  }
  function rClass(s, sc) {
    if (s.parent) s.__pb = ref(sc, s.parent) || (s.parent === "Ошибка" ? "builtinErr" : null);
    s.__ifb = (s.ifaces || []).map((n) => ref(sc, n));
    const cs = mkScope(sc, sc.ctx);
    // поля экземпляра вычисляются в функции-инициализаторе с «это»
    const inst = (s.fields || []).filter((f) => !f.static);
    if (inst.length) {
      const c = newCtx("init", sc.ctx, s.name);
      s.__initCtx = c;
      const fs = mkScope(sc, c);
      inst.forEach((f) => f.value && rExpr(f.value, fs));
    }
    (s.fields || []).filter((f) => f.static).forEach((f) => f.value && rExpr(f.value, cs));
    for (const m of s.methods || []) if (!m.abstract) rFunc(m, cs, "method", m.name);
  }
  function rExpr(e, sc) {
    if (!e) return;
    switch (e.k) {
      case "num": case "str": case "bool": case "null": return;
      case "tmpl": e.parts.forEach((p) => typeof p !== "string" && rExpr(p, sc)); return;
      case "this": refThis(sc, e); return;
      case "super": refThis(sc, e); e.args.forEach((a) => rExpr(a, sc)); e.__cls = ref(sc, curClass(sc, e)); return;
      case "name":
        if (e.ref === "builtin") { if (BUILTIN_NO[e.name]) fail("«" + e.name + "»: " + BUILTIN_NO[e.name], e); return; }
        e.__b = ref(sc, e.name);
        if (!e.__b && e.name === "Ошибка") { e.__b = "builtinErr"; return; }
        if (!e.__b) fail("неизвестное имя «" + e.name + "»", e);
        return;
      case "list": case "setlit": e.items.forEach((x) => rExpr(x, sc)); return;
      case "dict": e.entries.forEach((x) => { rExpr(x.key, sc); rExpr(x.value, sc); }); return;
      case "bin": rExpr(e.l, sc); rExpr(e.r, sc); return;
      case "un": rExpr(e.e, sc); return;
      case "cond": rExpr(e.cond, sc); rExpr(e.a, sc); rExpr(e.b, sc); return;
      case "index": rExpr(e.obj, sc); rExpr(e.index, sc); return;
      case "member": rExpr(e.obj, sc); return;
      case "mcall": rExpr(e.obj, sc); e.args.forEach((a) => rExpr(a, sc)); return;
      case "new": e.__b = ref(sc, e.name) || (e.name === "Ошибка" ? "builtinErr" : null); if (!e.__b) fail("неизвестный класс «" + e.name + "»", e); e.args.forEach((a) => rExpr(a, sc)); return;
      case "call":
        if (e.thisCtor || e.fn.k === "this") refThis(sc, e);
        else rExpr(e.fn, sc);
        e.args.forEach((a) => rExpr(a, sc));
        return;
      case "pipe":
        rExpr(e.left, sc);
        if (e.fn) rExpr(e.fn, sc);
        else if (e.mode === "class" || e.mode === "user") { e.__b = ref(sc, e.name) || (e.name === "Ошибка" ? "builtinErr" : null); if (!e.__b) fail("неизвестное имя «" + e.name + "»", e); }
        else if (e.mode === "builtin" && BUILTIN_NO[e.name]) fail("«" + e.name + "»: " + BUILTIN_NO[e.name], e);
        e.args.forEach((a) => rExpr(a, sc));
        return;
      case "lambda": e.__body = e.body || [{ k: "return", value: e.value, line: e.line }]; e.__ctx = rFunc({ params: e.params, body: e.__body, ret: null }, sc, "lambda", "безымянная"); return;
      case "walrus": rExpr(e.value, sc); e.__b = ref(sc, e.name); if (!e.__b) fail("неизвестное имя «" + e.name + "»", e); e.__b.assigned = true; return;
      case "methodref": rExpr(e.obj, sc); return;
      case "listcomp": case "setcomp": case "dictcomp": {
        rExpr(e.list, sc);
        const s2 = mkScope(sc, sc.ctx);
        e.__b = declare(s2, e.name); if (e.name2) e.__b2 = declare(s2, e.name2);
        if (e.cond) rExpr(e.cond, s2);
        if (e.key) rExpr(e.key, s2);
        rExpr(e.value, s2);
        return;
      }
      case "switchexpr": {
        rExpr(e.subject, sc);
        const c = newCtx("sx", sc.ctx, "выбор");
        e.__ctx = c;
        const fs = mkScope(sc, c);
        for (const cs of e.cases) {
          const s2 = mkScope(fs, c);
          if (cs.bind) cs.__b = declare(s2, cs.bind);
          (cs.values || []).forEach((v) => rExpr(v, s2));
          if (cs.guard) rExpr(cs.guard, s2);
          if (cs.value) rExpr(cs.value, s2); else rBlock(cs.body || [], s2);
        }
        if (e.def) { if (Array.isArray(e.def)) rBlock(e.def, fs); else rExpr(e.def, fs); }
        // значение выбора передаётся аргументом
        return;
      }
      case "refof": {
        const t = e.target;
        if (t.k === "name") { const b = ref(sc, t.name); if (!b) fail("неизвестное имя «" + t.name + "»", t); t.__b = b; b.assigned = true; if (!b.global) b.boxed = true; }
        else if (t.k === "deref") rExpr(t.e, sc);
        else if (t.k === "index") { rExpr(t.obj, sc); rExpr(t.index, sc); }
        else if (t.k === "member") rExpr(t.obj, sc);
        else fail("ссылку можно взять только на переменную, элемент списка или поле", e);
        return;
      }
      case "deref": case "await": rExpr(e.e, sc); return;
      case "thread": e.__ctx = rFunc({ params: [], body: e.body, ret: null }, sc, "lambda", "поток"); return;
      case "anonclass": e.args.forEach((a) => rExpr(a, sc)); rClass(e, sc); return;
      case "raw": return;
    }
    fail("не умею переводить выражение «" + e.k + "» в машинный код", e);
  }
  const classStack = [];
  function curClass(sc, n) { if (!classStack.length) fail("«родитель» можно использовать только в методе класса", n); return classStack[classStack.length - 1]; }
  // rClass должен знать класс для «родитель»: оборачиваем
  const rClass0 = rClass;
  rClass = function (s, sc) { s.__b = s.__b || lookup(sc, s.name); classStack.push(s.name); try { rClass0(s, sc); } finally { classStack.pop(); } };

  rBody(program.body, root);

  // ---------------- генерация ----------------
  const K = new Map(); // строка → индекс
  const kOf = (s) => { if (!K.has(s)) K.set(s, K.size); return "K[" + K.get(s) + "]"; };
  const fnTexts = [];
  let out = null; // текущий список строк
  let ind = 1;
  let cur = null; // текущий ctx
  const emit = (s) => out.push("  ".repeat(ind) + s);
  const tmp = () => "t" + (++uid);
  let usedBuiltins = new Set();
  let needAbstract = false;

  const boxVar = (b) => {
    if (b.ctx === cur) return "v" + b.id;
    if (!cur.capIdx.has(b)) throw new Error("внутренняя ошибка: «" + b.name + "» не захвачена");
    return "c" + b.id;
  };
  const thisAtom = () => (ownsThis(cur) ? "self" : "cthis");
  function readB(b) {
    if (b === "builtinErr") return "rt_err_class()";
    if (b.global) return "G[" + b.gi + "]";
    if (b.boxed) return "(" + boxVar(b) + " & LOW48)->bv";
    return "v" + b.id;
  }
  function writeB(b, atom) {
    if (b.global) emit("G[" + b.gi + "] = " + atom + ";");
    else if (b.boxed) emit("(" + boxVar(b) + " & LOW48)->bv = " + atom + ";");
    else emit("v" + b.id + " = " + atom + ";");
  }
  function declB(b, atom) {
    if (b.pre) { writeB(b, atom); return; }
    if (b.global) emit("G[" + b.gi + "] = " + atom + ";");
    else if (b.boxed) emit("var v" + b.id + " = rt_box(" + atom + ");");
    else emit("var v" + b.id + " = " + atom + ";");
  }
  function snap(code) { const t = tmp(); emit("var " + t + " = " + code + ";"); return t; }
  const L = (n) => { if (n && n.line) emit("rt_L = " + n.line + ";"); };

  function args(list) {
    if (!list.length) return ["0", "0"];
    const atoms = list.map(E);
    const a = tmp();
    emit("var " + a + "[" + atoms.length + "];");
    atoms.forEach((x, i) => emit(a + "[" + i + "] = " + x + ";"));
    return [String(atoms.length), a];
  }
  function argsAtoms(atoms) {
    if (!atoms.length) return ["0", "0"];
    const a = tmp();
    emit("var " + a + "[" + atoms.length + "];");
    atoms.forEach((x, i) => emit(a + "[" + i + "] = " + x + ";"));
    return [String(atoms.length), a];
  }
  const typeCls = (tb) => (tb ? readB(tb) : "NUL");
  function typed(atom, t, name, tb) { return snap("rt_tp(" + atom + ", " + cStr(t) + ", " + cStr(name) + ", " + typeCls(tb) + ")"); }

  // создание замыкания для ctx c (в текущем ctx)
  function closure(c, fname, name, min, max) {
    const n = c.caps.length + (c.thisCap ? 1 : 0);
    const t = snap("rt_fn(" + fname + ", " + n + ", " + cStr(name || "безымянная") + ", " + min + ", " + max + ")");
    if (n) {
      const e = snap("ENV(" + t + ")");
      c.caps.forEach((b, i) => emit(e + "[" + i + "] = " + boxVar(b) + ";"));
      if (c.thisCap) emit(e + "[" + c.caps.length + "] = " + thisAtom() + ";");
    }
    return t;
  }
  // текст функции для ctx c; body — функция, печатающая тело
  function emitFn(c, fname, bodyFn) {
    const savedOut = out, savedInd = ind, savedCur = cur;
    out = []; ind = 1; cur = c;
    try {
      emit("rt_enter();");
      if (c.caps.length || c.thisCap) {
        emit("var envp = ENV(F);");
        c.caps.forEach((b, i) => emit("var c" + b.id + " = envp[" + i + "];"));
        if (c.thisCap) emit("var cthis = envp[" + c.caps.length + "];");
      }
      bodyFn();
      emit("rt_depth -= 1;");
      emit("return NUL;");
      if (c.async) {
        fnTexts.push("fn " + fname + "_a(F, self, argc, argv) {\n" + out.join("\n") + "\n}\n");
        fnTexts.push("fn " + fname + "(F, self, argc, argv) { return rt_task_call(" + fname + "_a, F, self, argc, argv); }\n");
      } else fnTexts.push("fn " + fname + "(F, self, argc, argv) {\n" + out.join("\n") + "\n}\n");
    } finally { out = savedOut; ind = savedInd; cur = savedCur; }
  }
  function params(ps) {
    ps.forEach((q, i) => {
      const v = "v" + q.__b.id;
      emit("var " + v + " = UNDEF; if (argc > " + i + ") { " + v + " = argv[" + i + "]; }");
      emit("if (" + v + " == UNDEF) {");
      ind++;
      if (q.def) { const a = E(q.def); emit(v + " = " + a + ";"); } else emit("rt_missing(" + cStr(q.name) + ");");
      ind--;
      emit("}");
      if (q.type) emit(v + " = rt_tp(" + v + ", " + cStr(q.type) + ", " + cStr(q.name) + ", " + typeCls(q.__tb) + ");");
      if (q.__b.boxed) emit(v + " = rt_box(" + v + ");");
    });
  }
  const fnNames = new Map();
  function fnName(c) { if (!fnNames.has(c)) fnNames.set(c, "f" + c.id); return fnNames.get(c); }
  function arity(ps) { return [ps.filter((q) => !q.def).length, ps.length]; }
  function funcCtx(f, name) {
    const c = f.__ctx, fname = fnName(c);
    emitFn(c, fname, () => {
      params(f.params || []);
      c.ret = f.ret ? { t: f.ret, tb: f.__rb, name: "результат функции «" + (f.name || "") + "»" } : null;
      block(f.body || [], false);
    });
    const [mn, mx] = arity(f.params || []);
    return closure(c, fname, name, mn, mx);
  }

  // ---- блоки и операторы ----
  function block(list, scoped) {
    const hasLabels = list.some((s) => s.k === "label");
    // поднятые функции: сначала ячейки, потом замыкания
    const funcs = list.filter((s) => s.k === "func");
    for (const s of list) {
      const bs = [];
      if (["func", "class", "struct", "iface", "enum"].includes(s.k) || (s.k === "let" && s.kind !== "global") || (s.k === "integral" && s.declare) || (s.k === "module" && s.alias)) bs.push(s.__b);
      if (s.k === "multilet" || (s.k === "module" && s.names)) bs.push(...s.__bs);
      for (const b of bs) {
        if (b.global) continue;
        if (hasLabels || b.boxed || s.k === "func" || s.k === "class" || s.k === "struct" || s.k === "iface") { b.pre = false; declB(b, "NUL"); b.pre = true; }
      }
    }
    if (hasLabels) {
      for (const s of funcs) { const t = funcCtx(s, s.name); writeB(s.__b, t); }
      const pc = tmp(), labels = new Map();
      let n = 1;
      for (const s of list) if (s.k === "label") labels.set(s.name, n++);
      const saved = cur.gotoCtx;
      cur.gotoCtx = { pc, labels, loops: cur.loops.length, fins: cur.fins.length };
      emit("var " + pc + " = 0;");
      emit("while (1) {"); ind++;
      emit("if (" + pc + " <= 0) {"); ind++;
      try {
        for (const s of list) {
          if (s.k === "label") { ind--; emit("}"); emit("if (" + pc + " <= " + labels.get(s.name) + ") {"); ind++; continue; }
          S(s);
        }
      } finally { cur.gotoCtx = saved; }
      ind--; emit("}");
      emit("break;");
      ind--; emit("}");
      return;
    }
    for (const s of funcs) { const t = funcCtx(s, s.name); writeB(s.__b, t); }
    for (const s of list) S(s);
  }
  function sub(list) { emit("{"); ind++; block(list || []); ind--; emit("}"); }

  function runFins(downTo) {
    for (let i = cur.fins.length - 1; i >= downTo; i--) {
      const f = cur.fins[i];
      const saved = cur.fins; cur.fins = cur.fins.slice(0, i);
      try { f(); } finally { cur.fins = saved; }
    }
  }
  function emitReturn(atom) {
    if (cur.kind === "main" || cur.kind === "module" && false) { /* верни в главной программе */ }
    let v = atom;
    if (cur.ret) v = typed(v, cur.ret.t, cur.ret.name, cur.ret.tb);
    else if (cur.fins.length) v = snap(v);
    runFins(0);
    if (cur.kind === "main") { emit("g2_main_loop();"); emit("rt_exit(0);"); return; }
    emit("rt_depth -= 1;");
    emit("return " + v + ";");
  }
  function withFinally(bodyFn, finFn) {
    const p = tmp(), h = tmp(), d = tmp();
    emit("var " + p + " = UNDEF; var " + h + " = 0; var " + d + " = rt_depth;");
    cur.fins.push(finFn);
    emit("try {"); ind++;
    try { bodyFn(); } finally { cur.fins.pop(); }
    ind--;
    emit("} catch { rt_depth = " + d + "; " + p + " = rt_exc; " + h + " = 1; }");
    finFn();
    emit("if (" + h + ") { rt_throw(" + p + "); }");
  }
  function loop(kind, bodyFn) {
    const rec = { fins: cur.fins.length, kind };
    cur.loops.push(rec);
    try { bodyFn(rec); } finally { cur.loops.pop(); }
  }

  function assignTo(s, valueAtomFn) {
    const t = s.target;
    if (t.k === "name") {
      const b = t.__b;
      let v;
      if (s.op === "=") v = valueAtomFn();
      else { const old = snap(readB(b)); const r = valueAtomFn(); v = arith(s.op[0], old, r); }
      if (s.checkType) v = typed(v, s.checkType, t.name, s.__tb);
      writeB(b, v);
      return;
    }
    if (t.k === "deref") {
      const r = E(t.e);
      let v;
      if (s.op === "=") v = valueAtomFn();
      else { const old = snap("rt_deref(" + r + ")"); v = arith(s.op[0], old, valueAtomFn()); }
      emit("rt_deref_set(" + r + ", " + v + ");");
      return;
    }
    const o = E(t.obj);
    const k = t.k === "index" ? E(t.index) : kOf(t.name);
    const doSet = () => {
      let v;
      if (s.op === "=") v = valueAtomFn();
      else {
        const old = snap((t.k === "index" ? "rt_idx(" : "rt_get(") + o + ", " + k + ")");
        const r = valueAtomFn();
        v = arith(s.op[0], old, r);
      }
      emit((t.k === "index" ? "rt_setidx(" : "rt_set(") + o + ", " + k + ", " + v + ");");
    };
    if (t.safe) { emit("if (!ISNIL(" + o + ")) {"); ind++; doSet(); ind--; emit("}"); } else doSet();
  }

  function S(s) {
    switch (s.k === "let" && s.kind === "lazy" ? "letlazy" : s.k) {
      case "let": {
        L(s);
        let v = E(s.value);
        if (s.type) v = typed(v, s.type, s.name, s.__tb);
        if (s.kind === "forever") v = snap("rt_forever(" + v + ")");
        if (s.kind === "global") { writeB(s.__b, v); return; }
        declB(s.__b, v);
        return;
      }
      case "letlazy": {
        L(s);
        const c = s.__lazyCtx, fname = fnName(c);
        emitFn(c, fname, () => { c.ret = s.type ? { t: s.type, tb: s.__tb, name: s.name } : null; block(s.__lazyBody); });
        declB(s.__b, snap("rt_lazy(" + closure(c, fname, s.name, 0, 0) + ")"));
        return;
      }
      case "multilet": {
        L(s);
        const t = snap("rt_unpack(" + E(s.value) + ", " + s.names.length + ")");
        s.__bs.forEach((b, i) => { let v = snap("ITEMS(" + t + ")[" + i + "]"); if (s.kind === "forever") v = snap("rt_forever(" + v + ")"); declB(b, v); });
        return;
      }
      case "multiassign": {
        L(s);
        const t = snap("rt_unpack(" + E(s.value) + ", " + s.parts.length + ")");
        s.parts.forEach((pt, i) => assignTo(pt, () => snap("ITEMS(" + t + ")[" + i + "]")));
        return;
      }
      case "dowhile": {
        L(s);
        const brk = tmp();
        emit("var " + brk + " = 0;");
        emit("while (1) {"); ind++;
        loop("dowhile", (rec) => {
          rec.brk = brk;
          emit("while (1) {"); ind++;
          block(s.body);
          emit("break;");
          ind--; emit("}");
        });
        emit("if (" + brk + ") { break; }");
        const c = condOf(s.cond);
        emit("if (!(" + c + ")) { break; }");
        ind--; emit("}");
        return;
      }
      case "assert": {
        L(s);
        const c = E(s.cond);
        emit("if (!rt_truth(" + c + ")) {"); ind++;
        const m = s.msg ? E(s.msg) : kOf("проверка не прошла" + (s.line ? " (строка " + s.line + ")" : ""));
        emit("rt_throw(" + m + ");");
        ind--; emit("}");
        return;
      }
      case "enum": {
        L(s);
        const names = argsAtoms(s.items.map((it) => kOf(it.name)));
        const vals = argsAtoms(s.items.map((it) => (it.value ? E(it.value) : "UNDEF")));
        declB(s.__b, snap("rt_enum(" + names[0] + ", " + names[1] + ", " + vals[1] + ")"));
        return;
      }
      case "iface": {
        L(s);
        const ms = argsAtoms(s.methods.map((m) => kOf(m.name)));
        writeB(s.__b, snap("rt_iface(" + kOf(s.name) + ", " + ms[0] + ", " + ms[1] + ")"));
        return;
      }
      case "assign": L(s); assignTo(s, () => E(s.value)); return;
      case "print": {
        L(s);
        const [n, a] = args(s.items);
        if (s.err) emit("rt_eprint(" + n + ", " + a + ", " + (s.err === "debug" || s.err === "отладка" ? 1 : 0) + ");");
        else emit("rt_print(" + n + ", " + a + ");");
        return;
      }
      case "expr": L(s); E(s.expr, true); return;
      case "pass": return;
      case "avos": {
        L(s);
        const d = tmp(); emit("var " + d + " = rt_depth;");
        emit("try {"); ind++; block(s.body); ind--;
        emit("} catch {"); ind++;
        emit("rt_depth = " + d + "; rt_avos_msg();");
        if (s.inFn && cur.kind !== "main") emitReturn(numLit(42));
        ind--; emit("}");
        return;
      }
      case "feature": {
        L(s);
        const d = tmp(); emit("var " + d + " = rt_depth;");
        emit("try {"); ind++; block(s.body); ind--;
        emit("} catch { rt_depth = " + d + "; rt_feature_show(rt_exc); }");
        return;
      }
      case "quiet": {
        L(s);
        emit("rt_mute += 1;");
        withFinally(() => block(s.body), () => emit("rt_mute -= 1;"));
        return;
      }
      case "integral": {
        L(s);
        const f = E(s.fn), a = E(s.from), b = E(s.to);
        const n = s.steps ? E(s.steps) : "NUL", h = s.step ? E(s.step) : "NUL";
        const r = snap("rt_integral(" + f + ", " + a + ", " + b + ", " + n + ", " + h + ")");
        if (s.declare) declB(s.__b, r); else writeB(s.__b, r);
        return;
      }
      case "if": {
        L(s);
        const c = condOf(s.cond);
        emit("if (" + c + ") {"); ind++; block(s.then); ind--;
        if (s.otherwise) { emit("} else {"); ind++; block(s.otherwise); ind--; }
        emit("}");
        return;
      }
      case "while": {
        L(s);
        emit("while (1) {"); ind++;
        const c = condOf(s.cond);
        emit("if (!(" + c + ")) { break; }");
        loop("while", () => block(s.body));
        ind--; emit("}");
        return;
      }
      case "repeat": {
        L(s);
        const n = snap("rt_count(" + E(s.count) + ")");
        const i = tmp(), m = tmp();
        emit("var " + m + " = 0; if (flt(" + n + ", 9.0e18)) { " + m + " = f2i(" + n + "); } else { " + m + " = 0x7FFFFFFFFFFFFFFF; }");
        emit("if (!fge(" + n + ", 0.0)) { " + m + " = 0; }");
        emit("var " + i + " = 0;");
        emit("for (; " + i + " < " + m + "; " + i + " += 1) {"); ind++;
        loop("repeat", () => block(s.body));
        ind--; emit("}");
        return;
      }
      case "foreach": {
        L(s);
        const it = snap((s.name2 ? "rt_pairs(" : "rt_iter(") + E(s.list) + ")");
        const i = tmp();
        emit("var " + i + " = 0;");
        emit("while (" + i + " < LEN(" + it + ")) {"); ind++;
        const x = snap("ITEMS(" + it + ")[" + i + "]");
        emit(i + " += 1;");
        if (s.name2) { declB(s.__b, snap("ITEMS(" + x + ")[0]")); declB(s.__b2, snap("ITEMS(" + x + ")[1]")); }
        else declB(s.__b, x);
        loop("foreach", () => block(s.body));
        ind--; emit("}");
        return;
      }
      case "forrange": {
        L(s);
        const a = snap("rt_num(" + E(s.from) + ", \"начало цикла\")");
        const b = snap("rt_num(" + E(s.to) + ", \"конец цикла\")");
        const st = tmp();
        if (s.step) emit("var " + st + " = rt_step(" + E(s.step) + ");");
        else emit("var " + st + " = 1.0; if (!fle(" + a + ", " + b + ")) { " + st + " = -1.0; }");
        const i = tmp();
        emit("var " + i + " = " + a + ";");
        emit("for (; (fgt(" + st + ", 0.0) && fle(" + i + ", " + b + ")) || (!fgt(" + st + ", 0.0) && fge(" + i + ", " + b + ")); " + i + " = fadd(" + i + ", " + st + ")) {"); ind++;
        declB(s.__b, i);
        loop("forrange", () => block(s.body));
        ind--; emit("}");
        return;
      }
      case "func": return; // создана в начале блока
      case "thread": L(s); E(s); return;
      case "label": return;
      case "goto": {
        L(s);
        const g = cur.gotoCtx;
        if (!g || !g.labels.has(s.name)) { emit("rt_throw(" + kOf("нет метки «" + s.name + "»") + ");"); return; }
        if (cur.loops.length !== g.loops) fail("«перейди к» изнутри цикла в нативной сборке пока не поддерживается", s);
        runFins(g.fins);
        emit(g.pc + " = " + g.labels.get(s.name) + "; continue;");
        return;
      }
      case "return": { L(s); const v = s.value ? E(s.value) : "NUL"; emitReturn(v); return; }
      case "break": case "continue": {
        L(s);
        const rec = cur.loops[cur.loops.length - 1];
        if (!rec) fail("«" + (s.k === "break" ? "стоп" : "дальше") + "» вне цикла", s);
        runFins(rec.fins);
        if (rec.kind === "dowhile") { if (s.k === "break") emit(rec.brk + " = 1;"); emit("break;"); }
        else emit(s.k + ";");
        return;
      }
      case "throw": { L(s); const v = E(s.value); emit("rt_throw(" + v + ");"); return; }
      case "try": { L(s); emitTry(s); return; }
      case "switch": {
        L(s);
        const sv = snap(E(s.subject));
        const done = tmp();
        emit("var " + done + " = 0;");
        for (const c of s.cases) {
          emit("if (!" + done + ") {"); ind++;
          if (c.bind) declB(c.__b, sv);
          const ok = tmp();
          emit("var " + ok + " = 0;");
          if (c.bind) emit(ok + " = 1;");
          else for (const v of c.values) { emit("if (!" + ok + ") {"); ind++; const a = E(v); emit(ok + " = rt_eqb(" + sv + ", " + a + ");"); ind--; emit("}"); }
          if (c.guard) { emit("if (" + ok + ") {"); ind++; const g = E(c.guard); emit(ok + " = rt_truth(" + g + ");"); ind--; emit("}"); }
          emit("if (" + ok + ") {"); ind++;
          emit(done + " = 1;");
          block(c.body);
          ind--; emit("}");
          ind--; emit("}");
        }
        if (s.def) { emit("if (!" + done + ") {"); ind++; block(s.def); ind--; emit("}"); }
        return;
      }
      case "class": L(s); emitClass(s); return;
      case "struct": {
        L(s);
        const cls = snap("rt_class_new(" + kOf(s.name) + ", NUL)");
        writeB(s.__b, cls);
        const c = s.__ctx, fname = fnName(c);
        emitFn(c, fname, () => {
          params(s.params);
          for (const q of s.params) emit("rt_set(self, " + kOf(q.name) + ", " + readB(q.__b) + ");");
        });
        const [mn, mx] = arity(s.params);
        const f = closure(c, fname, s.name, mn, mx);
        emit("rt_class_struct(" + cls + ", " + f + ");");
        return;
      }
      case "with": {
        L(s);
        const m = snap(E(s.value));
        withFinally(() => {
          declB(s.__b, snap("rt_with_enter(" + m + ")"));
          block(s.body);
        }, () => emit("rt_with_exit(" + m + ");"));
        return;
      }
      case "module": { L(s); emitModule(s); return; }
    }
    fail("не умею переводить конструкцию «" + s.k + "» в машинный код", s);
  }

  function emitTry(s) {
    const hs = s.__hs;
    const inner = () => {
      if (!hs.length) { block(s.body); return; }
      const d = tmp();
      emit("var " + d + " = rt_depth;");
      emit("try {"); ind++; block(s.body); ind--;
      emit("} catch {"); ind++;
      emit("rt_depth = " + d + ";");
      const ev = snap("rt_exc");
      hs.forEach((h, i) => {
        const cond = h.type ? "rt_isa(" + ev + ", " + cStr(h.type) + ", " + typeCls(h.__tb) + ")" : "1";
        emit((i ? "} else " : "") + "if (" + cond + ") {"); ind++;
        if (h.errName) declB(h.__b, ev);
        block(h.body);
        ind--;
      });
      emit("} else { rt_throw(" + ev + "); }");
      ind--; emit("}");
    };
    if (s.fin) withFinally(inner, () => { emit("{"); ind++; block(s.fin); ind--; emit("}"); });
    else inner();
  }

  function emitClass(s) {
    const parent = s.parent && s.parentKind !== "iface" ? readB(s.__pb) : "NUL";
    const pa = parent === "NUL" ? "NUL" : snap(parent);
    const cls = snap("rt_class_new(" + kOf(s.name || "безымянный") + ", " + pa + ")");
    if (s.__b) writeB(s.__b, cls);
    if (s.__initCtx) {
      const c = s.__initCtx, fname = fnName(c);
      emitFn(c, fname, () => {
        for (const f of s.fields.filter((f) => !f.static)) { const v = f.value ? E(f.value) : "NUL"; emit("rt_set(self, " + kOf(f.name) + ", " + v + ");"); }
      });
      emit("rt_class_init(" + cls + ", " + closure(c, fname, "__init", 0, 0) + ");");
    }
    for (const f of (s.fields || []).filter((f) => f.static)) { const v = f.value ? E(f.value) : "NUL"; emit("rt_class_add(" + cls + ", 3, " + kOf(f.name) + ", " + v + ");"); }
    const ctors = (s.methods || []).filter((m) => m.name === "создать" && !m.static && !m.getter && !m.setter && !m.abstract);
    for (const m of s.methods || []) {
      let f;
      if (m.abstract) {
        needAbstract = true;
        f = snap("rt_fn(f_abstract, 1, " + cStr(m.name) + ", 0, 99)");
        emit("ENV(" + f + ")[0] = " + kOf("функция «" + m.name + "» класса «" + (s.name || "безымянный") + "» абстрактная: её нужно написать в классе-наследнике") + ";");
      } else f = funcCtx(m, m.name);
      const kind = m.static ? 3 : m.getter ? 1 : m.setter ? 2 : 0;
      if (ctors.length > 1 && ctors.includes(m)) emit("rt_class_ctor(" + cls + ", " + f + ");");
      else emit("rt_class_add(" + cls + ", " + kind + ", " + kOf(m.name) + ", " + f + ");");
    }
    const ifs = (s.__ifb || []).slice();
    if (s.parent && s.parentKind === "iface") ifs.push(s.__pb);
    if (ifs.length) {
      const a = argsAtoms(ifs.map((b) => snap(readB(b))));
      emit("rt_implements(" + cls + ", " + a[0] + ", " + a[1] + ");");
    }
    return cls;
  }

  const moduleShares = new Map();
  function emitModule(s) {
    let modAtom;
    if (s.__dup && !moduleShares.has(s.share)) fail("внутренняя ошибка: повторный модуль раньше первого", s);
    if (s.__dup) modAtom = snap("G[" + moduleShares.get(s.share) + "]");
    else {
      const c = s.__ctx, fname = fnName(c);
      emitFn(c, fname, () => {
        block(s.body);
        const kv = [];
        for (const [n, b] of s.__exp) { kv.push(kOf(n)); kv.push(snap(readB(b))); }
        const a = argsAtoms(kv);
        emit("rt_depth -= 1;");
        emit("return rt_dict(" + (kv.length / 2) + ", " + a[1] + ");");
      });
      const f = closure(c, fname, "модуль", 0, 0);
      modAtom = snap(fname + "(" + f + ", UNDEF, 0, 0)");
      if (s.share) {
        const hb = { id: ++uid, name: "#mod", global: true };
        hb.gi = globals.push(hb) - 1;
        moduleShares.set(s.share, hb.gi);
        emit("G[" + hb.gi + "] = " + modAtom + ";");
      }
    }
    if (s.alias) declB(s.__b, modAtom);
    if (s.names) s.names.forEach((n, i) => declB(s.__bs[i], snap("rt_get(" + modAtom + ", " + kOf(n.name) + ")")));
  }

  // ---- выражения: возвращают «атом» (временную, константу) ----
  function builtinCall(name, atoms, n) {
    if (BUILTIN_NO[name]) fail("«" + name + "»: " + BUILTIN_NO[name], n);
    const fn = BUILTIN_FN[name];
    if (!fn) fail("встроенная функция «" + name + "» недоступна в нативной сборке", n);
    usedBuiltins.add(name);
    const [c, a] = argsAtoms(atoms);
    return snap(fn + "(0, UNDEF, " + c + ", " + a + ")");
  }
  function directFn(b) {
    return b && b !== "builtinErr" && b.isFunc && !b.assigned && b.node && b.node.__ctx ? b.node.__ctx : null;
  }
  const CMP = { "<": "flt", ">": "fgt", "<=": "fle", ">=": "fge", "==": "feq", "!=": "fne" };
  const FAST = { "+": "fadd", "-": "fsub", "*": "fmul", "/": "fdiv" };
  // условие как целое 0/1 (для if/while), с быстрым путём для чисел
  function arith(op, l, r) {
    if (FAST[op]) {
      const t = tmp();
      const guard = "isnum(" + l + ") && isnum(" + r + ")" + (op === "/" ? " && " + r + " != 0 && " + r + " != 0x8000000000000000" : "");
      emit("var " + t + " = 0; if (" + guard + ") { " + t + " = " + FAST[op] + "(" + l + ", " + r + "); } else { " + t + " = " + OPS[op] + "(" + l + ", " + r + "); }");
      return t;
    }
    return snap(OPS[op] + "(" + l + ", " + r + ")");
  }
  function condOf(e) {
    if (e.k === "bin" && CMP[e.op]) {
      const l = E(e.l), r = E(e.r);
      const t = tmp();
      const slow = e.op === "==" ? "rt_eqb(" + l + ", " + r + ")" : e.op === "!=" ? "!rt_eqb(" + l + ", " + r + ")" : "rt_truth(" + OPS[e.op] + "(" + l + ", " + r + "))";
      emit("var " + t + " = 0; if (isnum(" + l + ") && isnum(" + r + ")) { " + t + " = " + CMP[e.op] + "(" + l + ", " + r + "); } else { " + t + " = " + slow + "; }");
      return t;
    }
    if (e.k === "un" && e.op === "не") return "!" + condOf(e.e);
    if (e.k === "bool") return e.v ? "1" : "0";
    const v = E(e);
    return "rt_truth(" + v + ")";
  }
  function E(e, discard) {
    switch (e.k) {
      case "num": return numLit(e.v);
      case "str": return kOf(e.v);
      case "bool": return e.v ? "TRUEV" : "FALSEV";
      case "null": return "NUL";
      case "this": return thisAtom();
      case "tmpl": {
        const atoms = e.parts.map((p) => (typeof p === "string" ? kOf(p) : E(p)));
        const [n, a] = argsAtoms(atoms);
        return snap("rt_tmpl(" + n + ", " + a + ")");
      }
      case "super": {
        const [n, a] = args(e.args);
        return snap("rt_super_call(" + snap(readB(e.__cls)) + ", " + thisAtom() + ", " + kOf(e.name) + ", " + n + ", " + a + ")");
      }
      case "name":
        if (e.ref === "builtin") {
          if (e.name === "ПИ") return numLit(Math.PI);
          if (e.name === "бесконечность") return numLit(Infinity);
          if (e.name === "аргументы" || e.name === "argv") return snap("rt_args_list()");
          if (!BUILTIN_FN[e.name]) fail("встроенная функция «" + e.name + "» недоступна в нативной сборке", e);
          usedBuiltins.add(e.name);
          return snap("dict_get(rt_B, " + kOf(e.name) + ")");
        }
        if (e.lazy) return snap("rt_force(" + readB(e.__b) + ")");
        return snap(readB(e.__b));
      case "raw": fail("внутренняя ошибка: raw", e); break;
      case "list": { const [n, a] = args(e.items); return snap("rt_list(" + n + ", " + a + ")"); }
      case "setlit": { const [n, a] = args(e.items); return snap("rt_setlit(" + n + ", " + a + ")"); }
      case "dict": {
        const atoms = [];
        for (const x of e.entries) { atoms.push(E(x.key)); atoms.push(E(x.value)); }
        const [, a] = argsAtoms(atoms);
        return snap("rt_dict(" + e.entries.length + ", " + a + ")");
      }
      case "bin": {
        if (e.op === "и" || e.op === "или") {
          const l = E(e.l);
          const r = tmp();
          if (e.op === "и") {
            emit("var " + r + " = FALSEV;");
            emit("if (rt_truth(" + l + ")) {"); ind++; const b = E(e.r); emit(r + " = BOOLV(rt_truth(" + b + "));"); ind--; emit("}");
          } else {
            emit("var " + r + " = " + l + ";");
            emit("if (!rt_truth(" + l + ")) {"); ind++; const b = E(e.r); emit(r + " = " + b + ";"); ind--; emit("}");
          }
          return r;
        }
        if (CMP[e.op]) return snap("BOOLV(" + condOf(e) + ")");
        const l = E(e.l), r = E(e.r);
        return arith(e.op, l, r);
      }
      case "un": {
        const v = E(e.e);
        if (e.op === "не") return snap("BOOLV(!rt_truth(" + v + "))");
        return snap("rt_neg(" + v + ")");
      }
      case "cond": {
        const c = condOf(e.cond);
        const r = tmp();
        emit("var " + r + " = NUL;");
        emit("if (" + c + ") {"); ind++; emit(r + " = " + E(e.a) + ";"); ind--;
        emit("} else {"); ind++; emit(r + " = " + E(e.b) + ";"); ind--; emit("}");
        return r;
      }
      case "index": { const o = E(e.obj), i = E(e.index); return snap((e.safe ? "rt_sidx(" : "rt_idx(") + o + ", " + i + ")"); }
      case "member": { const o = E(e.obj); return snap((e.safe ? "rt_sget(" : "rt_get(") + o + ", " + kOf(e.name) + ")"); }
      case "mcall": {
        const o = E(e.obj);
        const [n, a] = args(e.args);
        return snap((e.safe ? "rt_scall(" : "rt_call(") + o + ", " + kOf(e.name) + ", " + n + ", " + a + ")");
      }
      case "new": { const c = snap(readB(e.__b)); const [n, a] = args(e.args); return snap("rt_new(" + c + ", " + n + ", " + a + ")"); }
      case "call": return emitCall(e);
      case "pipe": {
        const left = E(e.left);
        const atoms = [left].concat(e.args.map(E));
        if (e.fn) { const f = E(e.fn); const [n, a] = argsAtoms(atoms); return snap("rt_apply(" + f + ", \"значение\", " + n + ", " + a + ")"); }
        if (e.mode === "builtin") return builtinCall(e.name, atoms, e);
        if (e.mode === "class") { const c = snap(readB(e.__b)); const [n, a] = argsAtoms(atoms); return snap("rt_new(" + c + ", " + n + ", " + a + ")"); }
        if (e.mode === "user") { const f = snap(readB(e.__b)); const [n, a] = argsAtoms(atoms); return snap("rt_apply(" + f + ", " + cStr(e.name) + ", " + n + ", " + a + ")"); }
        const [n, a] = argsAtoms(atoms.slice(1));
        return snap("rt_call(" + left + ", " + kOf(e.name) + ", " + n + ", " + a + ")");
      }
      case "lambda": {
        const c = e.__ctx, fname = fnName(c);
        emitFn(c, fname, () => {
          params(e.params);
          c.ret = null;
          block(e.__body);
        });
        const [mn, mx] = arity(e.params);
        return closure(c, fname, "безымянная", mn, mx);
      }
      case "refof": {
        const t = e.target;
        if (t.k === "name") { const b = t.__b; if (b.global) return snap("rt_ref(1, i2f(&G + " + 8 * b.gi + "), NUL)"); return snap("rt_ref(0, " + boxVar(b) + ", NUL)"); }
        if (t.k === "deref") return E(t.e);
        const o = E(t.obj);
        if (t.k === "index") { const k = E(t.index); return snap("rt_ref(2, " + o + ", " + k + ")"); }
        return snap("rt_ref(3, " + o + ", " + kOf(t.name) + ")");
      }
      case "deref": return snap("rt_deref(" + E(e.e) + ")");
      case "await": return snap("rt_await(" + E(e.e) + ")");
      case "thread": {
        const c = e.__ctx, fname = fnName(c);
        emitFn(c, fname, () => { c.ret = null; block(e.body); });
        const f = closure(c, fname, "поток", 0, 0);
        return snap("rt_task_call(" + fname + ", " + f + ", UNDEF, 0, 0)");
      }
      case "anonclass": { const c = emitClass(e); const [n, a] = args(e.args); return snap("rt_new(" + c + ", " + n + ", " + a + ")"); }
      case "walrus": { const v = E(e.value); writeB(e.__b, v); return v; }
      case "methodref": { const o = E(e.obj); return snap("rt_methodref(" + o + ", " + kOf(e.name) + ")"); }
      case "listcomp": case "setcomp": case "dictcomp": {
        const res = snap(e.k === "listcomp" ? "list_new(4)" : e.k === "setcomp" ? "dict_new(1)" : "dict_new(0)");
        const it = snap((e.name2 ? "rt_pairs(" : "rt_iter(") + E(e.list) + ")");
        const i = tmp();
        emit("var " + i + " = 0;");
        emit("while (" + i + " < LEN(" + it + ")) {"); ind++;
        const x = snap("ITEMS(" + it + ")[" + i + "]");
        emit(i + " += 1;");
        if (e.name2) { declB(e.__b, snap("ITEMS(" + x + ")[0]")); declB(e.__b2, snap("ITEMS(" + x + ")[1]")); }
        else declB(e.__b, x);
        const body = () => {
          if (e.k === "dictcomp") { const k = E(e.key); const v = E(e.value); emit("dict_set(" + res + ", check_key(" + k + "), " + v + ");"); }
          else if (e.k === "setcomp") { const v = E(e.value); emit("dict_set(" + res + ", " + v + ", TRUEV);"); }
          else { const v = E(e.value); emit("list_push(" + res + ", " + v + ");"); }
        };
        if (e.cond) { const c = E(e.cond); emit("if (rt_truth(" + c + ")) {"); ind++; body(); ind--; emit("}"); }
        else body();
        ind--; emit("}");
        return res;
      }
      case "switchexpr": {
        const subj = E(e.subject);
        const c = e.__ctx, fname = fnName(c);
        emitFn(c, fname, () => {
          c.ret = null;
          const sv = "argv[0]";
          const svv = snap(sv);
          for (const cs of e.cases) {
            emit("{"); ind++;
            if (cs.bind) declB(cs.__b, svv);
            const ok = tmp();
            emit("var " + ok + " = 0;");
            if (cs.bind) emit(ok + " = 1;");
            else for (const v of cs.values || []) { emit("if (!" + ok + ") {"); ind++; const a = E(v); emit(ok + " = rt_eqb(" + svv + ", " + a + ");"); ind--; emit("}"); }
            if (cs.guard) { emit("if (" + ok + ") {"); ind++; const g = E(cs.guard); emit(ok + " = rt_truth(" + g + ");"); ind--; emit("}"); }
            emit("if (" + ok + ") {"); ind++;
            if (cs.value) emitReturn(E(cs.value)); else { block(cs.body || []); emitReturn("NUL"); }
            ind--; emit("}");
            ind--; emit("}");
          }
          if (e.def) { if (Array.isArray(e.def)) { block(e.def); emitReturn("NUL"); } else emitReturn(E(e.def)); }
        });
        const f = closure(c, fname, "выбор", 1, 1);
        const [, a] = argsAtoms([subj]);
        return snap(fname + "(" + f + ", UNDEF, 1, " + a + ")");
      }
    }
    fail("не умею переводить выражение «" + e.k + "» в машинный код", e);
  }
  function emitCall(e) {
    if (e.thisCtor || e.fn.k === "this") { const [n, a] = args(e.args); return snap("rt_this_ctor(" + thisAtom() + ", " + n + ", " + a + ")"); }
    if (e.fn.k === "name" && e.fn.ref === "class") { const c = snap(readB(e.fn.__b)); const [n, a] = args(e.args); return snap("rt_new(" + c + ", " + n + ", " + a + ")"); }
    if (e.fn.k === "name" && e.fn.ref === "builtin") {
      if (e.fn.name === "приложить_подорожник" && e.args.length === 1) {
        const r = tmp(), d = tmp();
        emit("var " + r + " = UNDEF; var " + d + " = rt_depth;");
        emit("try {"); ind++; const v = E(e.args[0]); emit(r + " = " + v + ";"); ind--;
        emit("} catch { rt_depth = " + d + "; " + r + " = UNDEF; }");
        usedBuiltins.add("приложить_подорожник");
        emit("if (" + r + " == UNDEF || plantain_ok(" + r + ")) { " + r + " = " + kOf("Да вроде работает") + "; }");
        return r;
      }
      const atoms = e.args.map(E);
      return builtinCall(e.fn.name, atoms, e);
    }
    if (e.fn.k === "name") {
      const b = e.fn.__b;
      const dc = directFn(b);
      if (dc) {
        const f = snap(readB(b));
        const [n, a] = args(e.args);
        return snap(fnName(dc) + "(" + f + ", UNDEF, " + n + ", " + a + ")");
      }
      const f = E(e.fn);
      const [n, a] = args(e.args);
      return snap("rt_apply(" + f + ", " + cStr(e.fn.name) + ", " + n + ", " + a + ")");
    }
    const f = E(e.fn);
    const [n, a] = args(e.args);
    if (e.safe) return snap("rt_sapply(" + f + ", " + n + ", " + a + ")");
    return snap("rt_apply(" + f + ", \"значение\", " + n + ", " + a + ")");
  }

  // ---- главная программа ----
  const mainCtx = root.ctx;
  out = []; ind = 1; cur = mainCtx;
  block(program.body);
  const mainBody = out;

  const kInit = [];
  for (const [s, i] of K) kInit.push("  K[" + i + "] = strn(" + cStr(s) + ", " + _utf8(s).length + ");");
  const ng = Math.max(globals.length, 1), nk = Math.max(K.size, 1);
  let text = "global G[" + ng + "];\nglobal K[" + nk + "];\n";
  if (needAbstract) text += "fn f_abstract(F, self, argc, argv) { rt_throw(ENV(F)[0]); return 0; }\n";
  text += "fn prog_main() {\n  var i = 0; while (i < " + ng + ") { G[i] = NUL; i += 1; }\n  i = 0; while (i < " + nk + ") { K[i] = NUL; i += 1; }\n  gc_root(G, " + ng + "); gc_root(K, " + nk + ");\n" + kInit.join("\n") + "\n" + mainBody.join("\n") + "\n  return 0;\n}\n";
  text += fnTexts.join("\n");
  // регистрация встроенных функций, которые используются как значения
  const regs = [...usedBuiltins].filter((n) => BUILTIN_FN[n]).map((n) => "  regb(" + cStr(n) + ", " + BUILTIN_FN[n] + ");");
  text += "fn rt_init_builtins() {\n" + regs.join("\n") + "\n  return 0;\n}\n";
  return text;
}

module.exports = { translate, NativeError };

};
__f["niz"] = function (module, exports) {
"use strict";
// «Низ» — внутренний низкоуровневый язык нативного бэкенда «Понятного».
// Одно значение = 64-битное слово. На нём написана среда выполнения (src/nativ/rt/*.niz),
// в него же переводится программа на «Понятном». Компилятор «Низа» сам выдаёт машинный код x86-64.
const { Asm, R } = require("./asm");

class NizError extends Error {}
const _utf8 = (s) => { const out = []; for (let i = 0; i < s.length; i++) { let c = s.charCodeAt(i); if (c >= 0xd800 && c <= 0xdbff && i + 1 < s.length) { const c2 = s.charCodeAt(i + 1); if (c2 >= 0xdc00 && c2 <= 0xdfff) { c = 0x10000 + ((c - 0xd800) << 10) + (c2 - 0xdc00); i++; } } if (c < 0x80) out.push(c); else if (c < 0x800) out.push(0xc0 | (c >> 6), 0x80 | (c & 63)); else if (c < 0x10000) out.push(0xe0 | (c >> 12), 0x80 | ((c >> 6) & 63), 0x80 | (c & 63)); else out.push(0xf0 | (c >> 18), 0x80 | ((c >> 12) & 63), 0x80 | ((c >> 6) & 63), 0x80 | (c & 63)); } return new Uint8Array(out); };
const _dv8 = new DataView(new ArrayBuffer(8));
const f64bits = (x) => { _dv8.setFloat64(0, x, true); return _dv8.getBigInt64(0, true); };

// ---------- лексер ----------
function lex(src, file) {
  const toks = [];
  let i = 0, line = 1;
  const err = (m) => { throw new NizError((file || "низ") + ":" + line + ": " + m); };
  while (i < src.length) {
    const c = src[i];
    if (c === "\n") { line++; i++; continue; }
    if (/\s/.test(c)) { i++; continue; }
    if (c === "/" && src[i + 1] === "/") { while (i < src.length && src[i] !== "\n") i++; continue; }
    if (c === "/" && src[i + 1] === "*") { i += 2; while (i < src.length && !(src[i] === "*" && src[i + 1] === "/")) { if (src[i] === "\n") line++; i++; } i += 2; continue; }
    if (/[A-Za-z_@]/.test(c)) { let j = i + 1; while (j < src.length && /[A-Za-z0-9_]/.test(src[j])) j++; toks.push({ t: "id", v: src.slice(i, j), line }); i = j; continue; }
    if (/[0-9]/.test(c)) {
      let j = i;
      if (c === "0" && /[xX]/.test(src[i + 1])) { j = i + 2; while (/[0-9a-fA-F_]/.test(src[j])) j++; toks.push({ t: "num", v: BigInt(src.slice(i, j).replace(/_/g, "")), line }); i = j; continue; }
      while (/[0-9_]/.test(src[j])) j++;
      let isF = false;
      if (src[j] === "." && /[0-9]/.test(src[j + 1])) { isF = true; j++; while (/[0-9]/.test(src[j])) j++; }
      if (/[eE]/.test(src[j]) && /[-+0-9]/.test(src[j + 1])) { isF = true; j++; if (/[-+]/.test(src[j])) j++; while (/[0-9]/.test(src[j])) j++; }
      const text = src.slice(i, j).replace(/_/g, "");
      toks.push({ t: "num", v: isF ? f64bits(Number(text)) : BigInt(text), f: isF, line }); i = j; continue;
    }
    if (c === '"' || c === "'") {
      let j = i + 1, s = "";
      while (j < src.length && src[j] !== c) {
        if (src[j] === "\\") { const n = src[j + 1]; s += n === "n" ? "\n" : n === "t" ? "\t" : n === "r" ? "\r" : n === "0" ? "\0" : n === "e" ? "\x1b" : n; j += 2; }
        else { if (src[j] === "\n") line++; s += src[j]; j++; }
      }
      if (c === "'") { const b = _utf8(s); toks.push({ t: "num", v: BigInt(b[0] || 0), line }); }
      else toks.push({ t: "str", v: s, line });
      i = j + 1; continue;
    }
    const three = src.slice(i, i + 3), two = src.slice(i, i + 2);
    if ([">>>", "..."].includes(three)) { toks.push({ t: "op", v: three, line }); i += 3; continue; }
    if (["->", "==", "!=", "<=", ">=", "&&", "||", "<<", ">>", "+=", "-=", "*=", "|=", "&=", "^="].includes(two)) { toks.push({ t: "op", v: two, line }); i += 2; continue; }
    if ("+-*/%<>=!~&|^(){}[];,.:".includes(c)) { toks.push({ t: "op", v: c, line }); i++; continue; }
    err("непонятный символ «" + c + "»");
  }
  toks.push({ t: "eof", v: "", line });
  for (const t of toks) t.line = (file || "низ") + ":" + t.line;
  return toks;
}

// ---------- парсер ----------
function parseNiz(src, file, plat) {
  const toks = lex(src, file);
  let p = 0;
  const peek = (k = 0) => toks[p + k];
  const err = (m, t) => { throw new NizError((file || "низ") + ":" + (t || peek()).line + ": " + m); };
  const is = (v, k = 0) => (peek(k).t === "op" || peek(k).t === "id") && peek(k).v === v;
  const accept = (v) => { if (is(v)) { p++; return true; } return false; };
  const expect = (v) => { if (!accept(v)) err("ожидалось «" + v + "», а встретилось «" + peek().v + "»"); };
  const ident = () => { if (peek().t !== "id") err("ожидалось имя"); return toks[p++].v; };
  const items = [];
  const PREC = { "||": 1, "&&": 2, "|": 3, "^": 4, "&": 5, "==": 6, "!=": 6, "<": 7, "<=": 7, ">": 7, ">=": 7, "<<": 8, ">>": 8, ">>>": 8, "+": 9, "-": 9, "*": 10, "/": 10, "%": 10 };
  function primary() {
    const t = peek();
    if (t.t === "num") { p++; return { k: "num", v: t.v, f: t.f, line: t.line }; }
    if (t.t === "str") { p++; return { k: "str", v: t.v, line: t.line }; }
    if (accept("(")) { const e = expr(); expect(")"); return e; }
    if (t.t === "id") {
      p++;
      if (is("(")) { p++; const args = []; if (!is(")")) { do { args.push(expr()); } while (accept(",")); } expect(")"); return { k: "call", name: t.v, args, line: t.line }; }
      return { k: "name", name: t.v, line: t.line };
    }
    err("ожидалось выражение, а встретилось «" + t.v + "»");
  }
  function postfix() {
    let e = primary();
    for (;;) {
      if (accept("->")) { const f = ident(); e = { k: "field", obj: e, name: f, line: e.line }; continue; }
      if (accept("[")) { const i = expr(); expect("]"); e = { k: "index", obj: e, index: i, line: e.line }; continue; }
      return e;
    }
  }
  function unary() {
    const t = peek();
    if (t.t === "op" && ["-", "!", "~"].includes(t.v)) { p++; return { k: "un", op: t.v, e: unary(), line: t.line }; }
    if (t.t === "op" && t.v === "&") { p++; return { k: "addr", name: ident(), line: t.line }; }
    return postfix();
  }
  function binary(minP) {
    let l = unary();
    for (;;) {
      const t = peek();
      const pr = t.t === "op" ? PREC[t.v] : undefined;
      if (!pr || pr < minP) return l;
      p++;
      const r = binary(pr + 1);
      l = { k: "bin", op: t.v, l, r, line: t.line };
    }
  }
  function expr() { return binary(1); }
  function block() { expect("{"); const b = []; while (!accept("}")) b.push(stmt()); return b; }
  function stmt() {
    const t = peek();
    if (accept("var")) {
      const name = ident();
      if (accept("[")) { const n = expr(); expect("]"); expect(";"); return { k: "vararr", name, n, line: t.line }; }
      const v = accept("=") ? expr() : null; expect(";"); return { k: "var", name, value: v, line: t.line };
    }
    if (accept("if")) {
      expect("("); const c = expr(); expect(")");
      const then = block(); let other = null;
      if (accept("else")) other = is("if") ? [stmt()] : block();
      return { k: "if", cond: c, then, other, line: t.line };
    }
    if (accept("while")) { expect("("); const c = expr(); expect(")"); return { k: "while", cond: c, body: block(), line: t.line }; }
    if (accept("for")) {
      expect("("); const init = is(";") ? null : simple(); expect(";"); const c = is(";") ? null : expr(); expect(";"); const step = is(")") ? null : simple(); expect(")");
      return { k: "for", init, cond: c, step, body: block(), line: t.line };
    }
    if (accept("return")) { const v = is(";") ? null : expr(); expect(";"); return { k: "return", value: v, line: t.line }; }
    if (accept("break")) { expect(";"); return { k: "break", line: t.line }; }
    if (accept("continue")) { expect(";"); return { k: "continue", line: t.line }; }
    if (accept("try")) { const body = block(); expect("catch"); return { k: "try", body, handler: block(), line: t.line }; }
    if (is("{")) return { k: "block", body: block(), line: t.line };
    const s = simple(); expect(";"); return s;
  }
  function simple() {
    const t = peek();
    if (accept("var")) { const name = ident(); expect("="); return { k: "var", name, value: expr(), line: t.line }; }
    const e = expr();
    const op = peek();
    if (op.t === "op" && ["=", "+=", "-=", "*=", "|=", "&=", "^="].includes(op.v)) {
      p++;
      let v = expr();
      if (op.v !== "=") v = { k: "bin", op: op.v[0], l: e, r: v, line: op.line };
      if (!["name", "field", "index"].includes(e.k)) err("слева от «=» должно быть имя, поле или элемент");
      return { k: "assign", target: e, value: v, line: t.line };
    }
    return { k: "expr", e, line: t.line };
  }
  while (peek().t !== "eof") {
    let only = null;
    if (peek().t === "id" && peek().v[0] === "@") { only = toks[p++].v.slice(1); }
    const t = peek();
    let item;
    if (accept("const")) { const name = ident(); expect("="); item = { k: "const", name, value: expr(), line: t.line }; expect(";"); }
    else if (accept("global")) {
      const name = ident();
      if (accept("[")) { const n = expr(); expect("]"); expect(";"); item = { k: "global", name, n, line: t.line }; }
      else { const v = accept("=") ? expr() : null; expect(";"); item = { k: "global", name, value: v, line: t.line }; }
    } else if (accept("struct")) {
      const name = ident(); let base = null; if (accept(":")) base = ident();
      expect("{"); const fields = []; if (!is("}")) { do { fields.push(ident()); } while (accept(",")); } expect("}");
      item = { k: "struct", name, base, fields, line: t.line };
    } else if (is("fn") || ((is("inline") || is("cabi")) && is("fn", 1))) {
      const cabi = accept("cabi"); const inl = cabi ? false : accept("inline"); expect("fn");
      const name = ident(); expect("("); const params = []; if (!is(")")) { do { params.push(ident()); } while (accept(",")); } expect(")");
      item = { k: "fn", name, params, body: block(), line: t.line, inline: inl, cabi };
    } else if (accept("extern")) {
      const name = ident(); expect("("); const kinds = []; let vararg = false;
      if (!is(")")) { do { if (accept("...")) { vararg = true; break; } kinds.push(ident()); } while (accept(",")); }
      expect(")"); let ret = "i"; if (accept("->")) ret = ident();
      let lib = "c", cname = name; if (accept("from")) { lib = peek().v; p++; } if (accept("as")) { cname = peek().v; p++; }
      expect(";");
      item = { k: "extern", name, cname, kinds, vararg, ret, lib, line: t.line };
    } else err("ожидалось const, global, struct, fn или extern");
    if (!only || only === plat) items.push(item);
  }
  return items;
}

// ---------- генерация кода ----------
const SYSV_INT = [R.rdi, R.rsi, R.rdx, R.rcx, R.r8, R.r9];
const WIN_INT = [R.rcx, R.rdx, R.r8, R.r9];

function compileNiz(sources, opts) {
  const plat = opts.platform; // "linux" | "windows"
  const items = [];
  for (const s of sources) items.push(...parseNiz(s.src, s.file, plat));
  const consts = new Map([["WINDOWS", plat === "windows" ? 1n : 0n], ["LINUX", plat === "linux" ? 1n : 0n]]);
  const fields = new Map(), structs = new Map();
  const globals = new Map(); // name -> {off, arr}
  const fns = new Map(), externs = new Map();
  const data = [];
  const strs = new Map();
  const dataAlloc = (n, al = 8) => { while (data.length % al) data.push(0); const off = data.length; for (let i = 0; i < n; i++) data.push(0); return off; };
  const strData = (s) => { if (strs.has(s)) return strs.get(s); const b = _utf8(s); const off = data.length; for (const x of b) data.push(x); data.push(0); strs.set(s, off); return off; };
  const err = (m, n) => { throw new NizError((n && n.line ? n.line : "низ") + ": " + m); };
  function cfold(e) {
    switch (e.k) {
      case "num": return BigInt.asIntN(64, e.v);
      case "name": if (consts.has(e.name)) return consts.get(e.name); return null;
      case "un": { if (e.op === "-" && e.e.k === "num" && e.e.f) return BigInt.asIntN(64, e.e.v ^ (1n << 63n)); const v = cfold(e.e); if (v == null) return null; return BigInt.asIntN(64, e.op === "-" ? -v : e.op === "~" ? ~v : v ? 0n : 1n); }
      case "bin": {
        const a = cfold(e.l), b = cfold(e.r); if (a == null || b == null) return null;
        switch (e.op) {
          case "+": return BigInt.asIntN(64, a + b); case "-": return BigInt.asIntN(64, a - b); case "*": return BigInt.asIntN(64, a * b);
          case "/": return b ? a / b : null; case "%": return b ? a % b : null;
          case "<<": return BigInt.asIntN(64, a << b); case ">>": return a >> b; case ">>>": return BigInt.asIntN(64, BigInt.asUintN(64, a) >> b);
          case "&": return a & b; case "|": return a | b; case "^": return a ^ b;
          case "==": return a === b ? 1n : 0n; case "!=": return a !== b ? 1n : 0n; case "<": return a < b ? 1n : 0n; case "<=": return a <= b ? 1n : 0n; case ">": return a > b ? 1n : 0n; case ">=": return a >= b ? 1n : 0n;
          case "&&": return a && b ? 1n : 0n; case "||": return a || b ? 1n : 0n;
        }
        return null;
      }
      case "field": return null;
      case "call": if (e.name === "sizeof" && e.args[0] && e.args[0].k === "name" && structs.has(e.args[0].name)) return BigInt(structs.get(e.args[0].name).length * 8); return null;
    }
    return null;
  }
  for (const it of items) {
    if (it.k === "const") { const v = cfold(it.value); if (v == null) err("константа «" + it.name + "» должна вычисляться при компиляции", it); consts.set(it.name, v); }
    else if (it.k === "struct") {
      const fl = (it.base ? (structs.get(it.base) || err("нет структуры " + it.base, it)) : []).concat(it.fields);
      structs.set(it.name, fl);
      fl.forEach((f, i) => { if (fields.has(f) && fields.get(f) !== i * 8) err("поле «" + f + "» уже есть с другим смещением", it); fields.set(f, i * 8); });
      consts.set(it.name + "_size", BigInt(fl.length * 8));
    }
  }
  const imports = [];
  for (const it of items) {
    if (it.k === "global") {
      if (it.n) { const n = Number(cfold(it.n)); globals.set(it.name, { off: dataAlloc(8 * n), arr: true }); }
      else { const off = dataAlloc(8); globals.set(it.name, { off, arr: false }); if (it.value) { const v = cfold(it.value); if (v == null) err("начальное значение глобальной должно быть константой", it); let x = BigInt.asUintN(64, v); for (let i = 0; i < 8; i++) { data[off + i] = Number(x & 255n); x >>= 8n; } } }
    } else if (it.k === "fn") { if (fns.has(it.name)) err("функция «" + it.name + "» уже есть", it); fns.set(it.name, { node: it, label: null }); }
    else if (it.k === "extern") { it.imp = null; externs.set(it.name, it); }
  }
  const a = new Asm();
  const impOf = (x) => { if (x.imp == null) { x.imp = imports.length; imports.push({ lib: x.lib, name: x.cname }); } return x.imp; };
  for (const f of fns.values()) f.label = a.label();
  const used = new Set();

  // ----- функция -----
  let F = null; // текущая функция: {locals: Map, frame, params}
  // «cabi fn»: точка входа по соглашению C (для обратных вызовов из библиотек).
  // Целые аргументы приходят в регистрах, xmm0–7 сохраняются в rt_cb_x, результат-дробь берётся из rt_cb_xret.
  function cabiEntry(node, inner) {
    const np = node.params.length;
    const regs = plat === "windows" ? [R.rcx, R.rdx, R.r8, R.r9] : [R.rdi, R.rsi, R.rdx, R.rcx, R.r8, R.r9];
    if (np > 6) err("cabi fn: не больше 6 значений", node);
    if (!globals.has("rt_cb_x") || !globals.has("rt_cb_xret")) err("cabi fn: нужны global rt_cb_x[8] и rt_cb_xret", node);
    a.push(R.rbp); a.mov(R.rbp, R.rsp);
    for (const r of [R.rbx, R.r12, R.r13, R.r14, R.r15, R.rdi, R.rsi]) a.push(r);
    const X = globals.get("rt_cb_x").off;
    for (let i = 0; i < 8; i++) { a.movqRX(R.rax, i); a.storeRip({ data: X + 8 * i }, R.rax); }
    for (let i = 0; i < np; i++) {
      if (i < regs.length) a.push(regs[i]);
      else { a.load(R.rax, R.rbp, 48 + 8 * (i - 4)); a.push(R.rax); }
    }
    a.call(inner);
    if (np) a.aluImm("add", R.rsp, 8 * np);
    a.mov(R.rbx, R.rax); a.loadRip(R.rax, G("rt_cb_xret")); a.movqXR(0, R.rax); a.mov(R.rax, R.rbx);
    for (const r of [R.rsi, R.rdi, R.r15, R.r14, R.r13, R.r12, R.rbx]) a.pop(r);
    a.pop(R.rbp); a.ret();
  }
  function fnCode(node) {
    F = { scopes: [new Map()], frame: 0, loops: [], tries: 0, node };
    node.params.forEach((pn, i) => F.scopes[0].set(pn, { off: 16 + 8 * (node.params.length - 1 - i) }));
    if (node.cabi) { a.bind(fns.get(node.name).label); const inner = a.label(); cabiEntry(node, inner); a.bind(inner); }
    else a.bind(fns.get(node.name).label);
    a.push(R.rbp); a.mov(R.rbp, R.rsp);
    // sub rsp, imm32 (заполним позже)
    a.rex(1, 0, 0, R.rsp); a.byte(0x81); a.byte(0xEC); const frameAt = a.pos; a.d32(0);
    stmts(node.body);
    a.movImm(R.rax, 0);
    epilogue();
    let fr = (F.frame + 15) & ~15;
    a.b[frameAt] = fr & 255; a.b[frameAt + 1] = (fr >> 8) & 255; a.b[frameAt + 2] = (fr >> 16) & 255; a.b[frameAt + 3] = (fr >>> 24) & 255;
  }
  function epilogue() { a.mov(R.rsp, R.rbp); a.pop(R.rbp); a.ret(); }
  function allocSlot(n = 1) { F.frame += 8 * n; return -F.frame; }
  function lookup(name) { for (let i = F.scopes.length - 1; i >= 0; i--) if (F.scopes[i].has(name)) return F.scopes[i].get(name); return null; }
  // оператор, после которого код в этом блоке недостижим (return или «if» с константой, где выбранная ветка кончается return)
  function ends(s) {
    if (!s) return false;
    if (s.k === "return") return true;
    if (s.k === "if") { const c = cfold(s.cond); if (c != null) { const br = c ? s.then : s.other; return !!br && br.length > 0 && ends(br[br.length - 1]); } }
    return false;
  }
  function stmts(list) { F.scopes.push(new Map()); for (const s of list) { stmt(s); if (ends(s)) break; } F.scopes.pop(); }
  const G = (name) => ({ data: globals.get(name).off });
  // снятие обработчиков исключений при выходе из try через return/break
  function unwindTries(toDepth) {
    for (let d = F.tries; d > toDepth; d--) { const rec = F.tryRecs[d - 1]; a.load(R.rcx, R.rbp, rec); a.storeRip({ data: globals.get("rt_handler").off }, R.rcx); }
  }
  function stmt(s) {
    switch (s.k) {
      case "var": {
        const off = allocSlot();
        if (s.value) { expr(s.value); a.store(R.rbp, off, R.rax); } else { a.movImm(R.rax, 0); a.store(R.rbp, off, R.rax); }
        F.scopes[F.scopes.length - 1].set(s.name, { off });
        return;
      }
      case "vararr": {
        const n = Number(cfold(s.n));
        const base = allocSlot(n); const off = allocSlot();
        a.lea(R.rax, R.rbp, base); a.store(R.rbp, off, R.rax);
        F.scopes[F.scopes.length - 1].set(s.name, { off });
        return;
      }
      case "assign": {
        const t = s.target;
        if (t.k === "name") {
          const l = lookup(t.name);
          expr(s.value);
          if (l) a.store(R.rbp, l.off, R.rax);
          else if (globals.has(t.name) && !globals.get(t.name).arr) a.storeRip(G(t.name), R.rax);
          else err("нельзя присвоить «" + t.name + "»", s);
          return;
        }
        if (t.k === "field") {
          const off = fields.get(t.name); if (off == null) err("нет поля «" + t.name + "»", s);
          expr(t.obj); a.push(R.rax); expr(s.value); a.pop(R.rcx); a.store(R.rcx, off, R.rax); return;
        }
        if (t.k === "index") {
          expr(t.obj); a.push(R.rax); expr(t.index); a.push(R.rax); expr(s.value); a.pop(R.rdx); a.pop(R.rcx); a.storeIdx(R.rcx, R.rdx, 0, R.rax); return;
        }
        return;
      }
      case "expr": expr(s.e); return;
      case "block": stmts(s.body); return;
      case "if": {
        const c = cfold(s.cond);
        if (c != null) { if (c) stmts(s.then); else if (s.other) stmts(s.other); return; }
        const Lelse = a.label(), Lend = a.label();
        condJump(s.cond, Lelse);
        stmts(s.then);
        if (s.other) { a.jmp(Lend); a.bind(Lelse); stmts(s.other); a.bind(Lend); } else a.bind(Lelse);
        return;
      }
      case "while": case "for": {
        F.scopes.push(new Map());
        if (s.k === "for" && s.init) stmt(s.init);
        const Ltop = a.label(), Lcont = a.label(), Lend = a.label();
        a.bind(Ltop);
        if (s.cond) { const c = cfold(s.cond); if (c == null) condJump(s.cond, Lend); else if (!c) a.jmp(Lend); }
        F.loops.push({ cont: Lcont, brk: Lend, tries: F.tries });
        stmts(s.body);
        F.loops.pop();
        a.bind(Lcont);
        if (s.k === "for" && s.step) stmt(s.step);
        a.jmp(Ltop);
        a.bind(Lend);
        F.scopes.pop();
        return;
      }
      case "break": case "continue": {
        const l = F.loops[F.loops.length - 1]; if (!l) err("break/continue вне цикла", s);
        unwindTries(l.tries);
        a.jmp(s.k === "break" ? l.brk : l.cont); return;
      }
      case "return":
        if (s.value) expr(s.value); else a.movImm(R.rax, 0);
        if (F.tries) { a.push(R.rax); unwindTries(0); a.pop(R.rax); }
        epilogue(); return;
      case "try": {
        // запись: [prev, rsp, rbp, resume]
        const rec = allocSlot(4);
        const Lcatch = a.label(), Lend = a.label();
        const H = { data: globals.get("rt_handler").off };
        a.leaRip(R.rax, { label: Lcatch }); a.store(R.rbp, rec + 24, R.rax);
        a.store(R.rbp, rec + 16, R.rbp); a.store(R.rbp, rec + 8, R.rsp);
        a.loadRip(R.rax, H); a.store(R.rbp, rec, R.rax);
        a.lea(R.rax, R.rbp, rec); a.storeRip(H, R.rax);
        F.tryRecs = F.tryRecs || []; F.tryRecs[F.tries] = rec; F.tries++;
        stmts(s.body);
        F.tries--;
        a.load(R.rax, R.rbp, rec); a.storeRip(H, R.rax);
        a.jmp(Lend);
        a.bind(Lcatch);
        stmts(s.handler);
        a.bind(Lend);
        return;
      }
    }
    err("неизвестная команда " + s.k, s);
  }
  const CMP = { "==": ["e", "ne"], "!=": ["ne", "e"], "<": ["l", "ge"], "<=": ["le", "g"], ">": ["g", "le"], ">=": ["ge", "l"] };
  function isSimple(e) { if (e.k === "num" && e.v >= -0x80000000n && e.v < 0x80000000n) return true; if (e.k === "name" && lookup(e.name)) return true; const c = cfold(e); return c != null && c >= -0x80000000n && c < 0x80000000n; }
  function loadSimple(reg, e) { const c = cfold(e); if (c != null) { a.movImm(reg, c); return; } a.load(reg, R.rbp, lookup(e.name).off); }
  // вычислить l в rax, r в rcx
  function pairEval(l, r) { if (isSimple(r)) { expr(l); loadSimple(R.rcx, r); } else { expr(l); a.push(R.rax); expr(r); a.mov(R.rcx, R.rax); a.pop(R.rax); } }
  function condJump(e, Lfalse) {
    if (e.k === "bin" && CMP[e.op]) { pairEval(e.l, e.r); a.alu("cmp", R.rax, R.rcx); a.jcc(CMP[e.op][1], Lfalse); return; }
    if (e.k === "bin" && e.op === "&&") { condJump(e.l, Lfalse); condJump(e.r, Lfalse); return; }
    if (e.k === "bin" && e.op === "||") { const Ltrue = a.label(), Lnext = a.label(); condJump(e.l, Lnext); a.jmp(Ltrue); a.bind(Lnext); condJump(e.r, Lfalse); a.bind(Ltrue); return; }
    if (e.k === "un" && e.op === "!") { const Lt = a.label(); condJump(e.e, Lt); a.jmp(Lfalse); a.bind(Lt); return; }
    expr(e); a.alu("test", R.rax, R.rax); a.jcc("e", Lfalse);
  }
  function args2(e) { pairEval(e.args[0], e.args[1]); }
  const FCMP = { flt: ["b", 0], fle: ["be", 0], fgt: ["a", 1], fge: ["ae", 1], feq: ["e", 2], fne: ["ne", 3] };
  function intrinsic(e) {
    const n = e.name, A = e.args;
    const need = (k) => { if (A.length !== k) err("«" + n + "» ждёт " + k + " значений", e); };
    switch (n) {
      case "ld": need(1); expr(A[0]); a.load(R.rax, R.rax, 0); return true;
      case "ld8": need(1); expr(A[0]); a.load8(R.rax, R.rax, 0); return true;
      case "ld16": need(1); expr(A[0]); a.load16(R.rax, R.rax, 0); return true;
      case "ld32": need(1); expr(A[0]); a.load32(R.rax, R.rax, 0); return true;
      case "lds32": need(1); expr(A[0]); a.load32s(R.rax, R.rax, 0); return true;
      case "st": case "st8": case "st16": case "st32": need(2); args2(e); if (n === "st") a.store(R.rax, 0, R.rcx); else if (n === "st8") a.store8(R.rax, 0, R.rcx); else if (n === "st16") a.store16(R.rax, 0, R.rcx); else a.store32(R.rax, 0, R.rcx); return true;
      case "fadd": case "fsub": case "fmul": case "fdiv": need(2); args2(e); a.movqXR(0, R.rax); a.movqXR(1, R.rcx); a[n.slice(1) + "sd"](0, 1); a.movqRX(R.rax, 0); return true;
      case "fsqrt": need(1); expr(A[0]); a.movqXR(0, R.rax); a.sqrtsd(0, 0); a.movqRX(R.rax, 0); return true;
      case "ffloor": case "fceil": case "ftrunc": need(1); expr(A[0]); a.movqXR(0, R.rax); a.roundsd(0, 0, n === "ffloor" ? 9 : n === "fceil" ? 10 : 11); a.movqRX(R.rax, 0); return true;
      case "i2f": need(1); expr(A[0]); a.cvtsi2sd(0, R.rax); a.movqRX(R.rax, 0); return true;
      case "f2i": need(1); expr(A[0]); a.movqXR(0, R.rax); a.cvttsd2si(R.rax, 0); return true;
      case "f2f32": need(1); expr(A[0]); a.movqXR(0, R.rax); a.cvtsd2ss(0, 0); a.movdRX(R.rax, 0); return true;
      case "f32tof": need(1); expr(A[0]); a.movdXR(0, R.rax); a.cvtss2sd(0, 0); a.movqRX(R.rax, 0); return true;
      case "flt": case "fle": case "fgt": case "fge": case "feq": case "fne": {
        need(2); args2(e);
        const [cc, mode] = FCMP[n];
        if (mode === 0) { a.movqXR(0, R.rcx); a.movqXR(1, R.rax); a.ucomisd(0, 1); a.setcc(cc === "b" ? "a" : "ae", R.rax); return true; }
        a.movqXR(0, R.rax); a.movqXR(1, R.rcx); a.ucomisd(0, 1);
        if (mode === 1) { a.setcc(cc, R.rax); return true; }
        // feq: ZF=1 и PF=0; fne: ZF=0 или PF=1
        a.setcc(mode === 2 ? "e" : "ne", R.rax); a.setcc(mode === 2 ? "np" : "p", R.rcx);
        a.alu(mode === 2 ? "and" : "or", R.rax, R.rcx); return true;
      }
      case "getsp": a.mov(R.rax, R.rsp); return true;
      case "getbp": a.mov(R.rax, R.rbp); return true;
      case "sizeof": return false;
      case "throw_unwind": {
        const H = { data: globals.get("rt_handler").off };
        a.loadRip(R.rax, H); a.load(R.rcx, R.rax, 0); a.storeRip(H, R.rcx);
        a.load(R.rsp, R.rax, 8); a.load(R.rbp, R.rax, 16); a.load(R.rax, R.rax, 24); a.jmpR(R.rax); return true;
      }
      case "run_on_stack": need(2); args2(e); a.mov(R.rsp, R.rax); a.callR(R.rcx); return true;
      case "callptr": {
        for (let i = 1; i < A.length; i++) { expr(A[i]); a.push(R.rax); }
        expr(A[0]); a.callR(R.rax); if (A.length > 1) a.aluImm("add", R.rsp, 8 * (A.length - 1)); return true;
      }
      case "ffi_raw": {
        // ffi_raw(fp, ir, xr, stk, xout): вызов C-функции с готовыми регистрами;
        // ir — 6 (SysV) / 4 (Win64) целых, xr — 8 / 4 вещественных (сырые биты), stk — 12 слов стека, xout ← xmm0
        need(5);
        for (const x of A) { expr(x); a.push(R.rax); }
        const at = (i) => 8 * (4 - i);
        a.mov(R.rbx, R.rsp);
        a.aluImm("and", R.rsp, -16);
        a.load(R.r10, R.rbx, at(3));
        if (plat === "windows") {
          a.aluImm("sub", R.rsp, 32 + 8 * 12);
          for (let j = 0; j < 12; j++) { a.load(R.rax, R.r10, 8 * j); a.store(R.rsp, 32 + 8 * j, R.rax); }
        } else {
          for (let j = 11; j >= 0; j--) { a.load(R.rax, R.r10, 8 * j); a.push(R.rax); }
        }
        a.load(R.r10, R.rbx, at(2));
        const nx = plat === "windows" ? 4 : 8;
        for (let i = 0; i < nx; i++) { a.load(R.rax, R.r10, 8 * i); a.movqXR(i, R.rax); }
        a.load(R.r10, R.rbx, at(1));
        const regs = plat === "windows" ? WIN_INT : SYSV_INT;
        regs.forEach((r, i) => a.load(r, R.r10, 8 * i));
        a.load(R.r11, R.rbx, at(0));
        if (plat !== "windows") a.movImm(R.rax, 8);
        a.callR(R.r11);
        a.mov(R.r10, R.rax);
        a.movqRX(R.rax, 0);
        a.load(R.rcx, R.rbx, at(4));
        a.store(R.rcx, 0, R.rax);
        a.mov(R.rax, R.r10);
        a.mov(R.rsp, R.rbx);
        a.aluImm("add", R.rsp, 8 * 5);
        return true;
      }
      case "ccall": {
        // ccall(указатель, "i,f->i", аргументы...)
        if (A.length < 2 || A[1].k !== "str") err("ccall(указатель, \"сигнатура\", ...)", e);
        const [ps, ret] = A[1].v.split("->");
        const kinds = ps.trim() ? ps.split(",").map((x) => x.trim()) : [];
        if (kinds.length !== A.length - 2) err("ccall: число значений не совпадает с сигнатурой", e);
        cCall({ kinds, ret: (ret || "i").trim(), vararg: false }, A.slice(2), () => { expr(A[0]); a.mov(R.r11, R.rax); }, () => a.callR(R.r11));
        return true;
      }
    }
    return false;
  }
  // вызов функции по соглашению C (SysV или Win64)
  function cCall(sig, args, pre, doCall) {
    const n = args.length;
    sig = { kinds: sig.kinds.slice(), ret: sig.ret, vararg: sig.vararg };
    args = args.map((x, i) => { if (x.k === "call" && x.name === "F" && x.args.length === 1) { sig.kinds[i] = "f"; return x.args[0]; } return x; });
    for (let i = 0; i < n; i++) if (!sig.kinds[i]) sig.kinds[i] = "i";
    for (const x of args) { expr(x); a.push(R.rax); }
    if (pre) pre();
    const at = (i) => 8 * (n - 1 - i);
    a.mov(R.rbx, R.rsp);
    a.aluImm("and", R.rsp, -16);
    const kind = (i) => sig.kinds[i] || "i";
    const isF = (k) => k === "f" || k === "f32";
    if (plat === "windows") {
      const S = Math.max(0, n - 4);
      const space = (32 + 8 * S + 15) & ~15;
      a.aluImm("sub", R.rsp, space);
      for (let i = 4; i < n; i++) { a.load(R.rax, R.rbx, at(i)); if (kind(i) === "f32") { a.movqXR(0, R.rax); a.cvtsd2ss(0, 0); a.movdRX(R.rax, 0); } a.store(R.rsp, 32 + 8 * (i - 4), R.rax); }
      for (let i = 0; i < Math.min(4, n); i++) {
        const k = kind(i);
        if (isF(k)) { a.load(R.rax, R.rbx, at(i)); a.movqXR(i, R.rax); if (k === "f32") a.cvtsd2ss(i, i); if (sig.vararg) a.load(WIN_INT[i], R.rbx, at(i)); }
        else a.load(WIN_INT[i], R.rbx, at(i));
      }
    } else {
      let ni = 0, nf = 0; const stack = [], regs = [];
      for (let i = 0; i < n; i++) { const k = kind(i); if (isF(k)) { if (nf < 8) regs.push({ i, x: nf++, k }); else stack.push(i); } else { if (ni < 6) regs.push({ i, r: SYSV_INT[ni++] }); else stack.push(i); } }
      if (stack.length & 1) a.aluImm("sub", R.rsp, 8);
      for (let j = stack.length - 1; j >= 0; j--) { const i = stack[j]; a.load(R.rax, R.rbx, at(i)); if (kind(i) === "f32") { a.movqXR(0, R.rax); a.cvtsd2ss(0, 0); a.movdRX(R.rax, 0); } a.push(R.rax); }
      for (const g of regs) if (g.x != null) { a.load(R.rax, R.rbx, at(g.i)); a.movqXR(g.x, R.rax); if (g.k === "f32") a.cvtsd2ss(g.x, g.x); }
      for (const g of regs) if (g.r != null) a.load(g.r, R.rbx, at(g.i));
      a.movImm(R.rax, nf);
    }
    doCall();
    a.mov(R.rsp, R.rbx);
    if (n) a.aluImm("add", R.rsp, 8 * n);
    switch (sig.ret) {
      case "f": a.movqRX(R.rax, 0); break;
      case "f32": a.cvtss2sd(0, 0); a.movqRX(R.rax, 0); break;
      case "i32": a.movsxd(R.rax, R.rax); break;
      case "u32": a.mov32(R.rax, R.rax); break;
      case "u8": a.rex(1, 0, 0, 0); a.bytes([0x0F, 0xB6, 0xC0]); break;
      case "u16": a.rex(1, 0, 0, 0); a.bytes([0x0F, 0xB7, 0xC0]); break;
      case "v": a.movImm(R.rax, 0); break;
    }
  }
  function expr(e) {
    const c = cfold(e);
    if (c != null) { a.movImm(R.rax, c); return; }
    switch (e.k) {
      case "str": a.leaRip(R.rax, { data: strData(e.v) }); return;
      case "name": {
        const l = lookup(e.name);
        if (l) { a.load(R.rax, R.rbp, l.off); return; }
        if (globals.has(e.name)) { const g = globals.get(e.name); if (g.arr) a.leaRip(R.rax, G(e.name)); else a.loadRip(R.rax, G(e.name)); return; }
        if (fns.has(e.name)) { used.add(e.name); a.leaRip(R.rax, { label: fns.get(e.name).label }); return; }
        if (externs.has(e.name)) { a.loadRip(R.rax, { imp: impOf(externs.get(e.name)) }); return; }
        err("неизвестное имя «" + e.name + "»", e);
      }
      case "addr": {
        if (globals.has(e.name)) { a.leaRip(R.rax, G(e.name)); return; }
        if (fns.has(e.name)) { used.add(e.name); a.leaRip(R.rax, { label: fns.get(e.name).label }); return; }
        err("адрес можно взять только у глобальной или функции", e);
      }
      case "field": { const off = fields.get(e.name); if (off == null) err("нет поля «" + e.name + "»", e); expr(e.obj); a.load(R.rax, R.rax, off); return; }
      case "index": {
        const ci = cfold(e.index);
        if (ci != null && ci * 8n < 0x7fffffffn && ci >= 0n) { expr(e.obj); a.load(R.rax, R.rax, Number(ci) * 8); return; }
        pairEval(e.obj, e.index); a.loadIdx(R.rax, R.rax, R.rcx, 0); return;
      }
      case "un":
        expr(e.e);
        if (e.op === "-") a.neg(R.rax); else if (e.op === "~") a.not(R.rax); else { a.alu("test", R.rax, R.rax); a.setcc("e", R.rax); }
        return;
      case "bin": {
        const op = e.op;
        if (op === "&&" || op === "||") { const Lf = a.label(), Le = a.label(); condJump(e, Lf); a.movImm(R.rax, 1); a.jmp(Le); a.bind(Lf); a.movImm(R.rax, 0); a.bind(Le); return; }
        pairEval(e.l, e.r);
        switch (op) {
          case "+": a.alu("add", R.rax, R.rcx); return;
          case "-": a.alu("sub", R.rax, R.rcx); return;
          case "*": a.imul(R.rax, R.rcx); return;
          case "&": a.alu("and", R.rax, R.rcx); return;
          case "|": a.alu("or", R.rax, R.rcx); return;
          case "^": a.alu("xor", R.rax, R.rcx); return;
          case "/": case "%": a.cqo(); a.idiv(R.rcx); if (op === "%") a.mov(R.rax, R.rdx); return;
          case "<<": a.shiftCl("shl", R.rax); return;
          case ">>": a.shiftCl("sar", R.rax); return;
          case ">>>": a.shiftCl("shr", R.rax); return;
        }
        if (CMP[op]) { a.alu("cmp", R.rax, R.rcx); a.setcc(CMP[op][0], R.rax); return; }
        err("неизвестная операция " + op, e);
      }
      case "call": {
        if (intrinsic(e)) return;
        if (fns.has(e.name)) {
          const f = fns.get(e.name);
          if (f.node.params.length !== e.args.length) err("«" + e.name + "» ждёт " + f.node.params.length + " значений, а передано " + e.args.length, e);
          if (f.node.inline && f.node.body.length === 1 && f.node.body[0].k === "return" && f.node.body[0].value) {
            const sc = new Map();
            f.node.params.forEach((pn, i) => {
              const arg = e.args[i];
              if (arg.k === "name" && lookup(arg.name)) { sc.set(pn, lookup(arg.name)); return; }
              const off = allocSlot(); expr(arg); a.store(R.rbp, off, R.rax); sc.set(pn, { off });
            });
            const saved = F.scopes; F.scopes = [sc];
            try { expr(f.node.body[0].value); } finally { F.scopes = saved; }
            return;
          }
          used.add(e.name);
          for (const x of e.args) { expr(x); a.push(R.rax); }
          a.call(f.label);
          if (e.args.length) a.aluImm("add", R.rsp, 8 * e.args.length);
          return;
        }
        if (externs.has(e.name)) {
          const x = externs.get(e.name);
          if (!x.vararg && x.kinds.length !== e.args.length) err("«" + e.name + "» ждёт " + x.kinds.length + " значений", e);
          cCall(x, e.args, null, () => a.callRip({ imp: impOf(x) }));
          return;
        }
        err("неизвестная функция «" + e.name + "»", e);
      }
    }
    err("неизвестное выражение " + e.k, e);
  }
  // ---- точка входа ----
  const entry = a.pos;
  if (plat === "linux") {
    // _start → __libc_start_main(main_c, argc, argv, 0, 0, rdx, rsp)
    const lsm = imports.length; imports.push({ lib: "c", name: "__libc_start_main" });
    const Lmain = a.label();
    a.bytes([0x31, 0xED]); // xor ebp, ebp
    a.mov(R.r9, R.rdx); a.pop(R.rsi); a.mov(R.rdx, R.rsp); a.aluImm("and", R.rsp, -16); a.push(R.rax); a.push(R.rsp);
    a.bytes([0x45, 0x31, 0xC0]); a.bytes([0x31, 0xC9]); // xor r8d,r8d ; xor ecx,ecx
    a.leaRip(R.rdi, { label: Lmain });
    a.callRip({ imp: lsm });
    a.byte(0xF4);
    a.bind(Lmain);
    a.push(R.rbx); a.push(R.rbp); a.push(R.r12);
    a.push(R.rdi); a.push(R.rsi);
    if (!fns.has("rt_entry")) err("нет функции rt_entry");
    a.call(fns.get("rt_entry").label); a.aluImm("add", R.rsp, 16);
    a.pop(R.r12); a.pop(R.rbp); a.pop(R.rbx); a.ret();
  } else {
    a.aluImm("sub", R.rsp, 40); a.movImm(R.rax, 0); a.push(R.rax); a.push(R.rax);
    a.call(fns.get("rt_entry").label); a.aluImm("add", R.rsp, 56); a.ret();
  }
  used.add("rt_entry");
  // компилируем только достижимые функции
  const done = new Set();
  let progress = true;
  while (progress) {
    progress = false;
    for (const name of [...used]) if (!done.has(name)) { done.add(name); fnCode(fns.get(name).node); progress = true; }
  }
  const ext = a.resolve();
  // убрать неиспользуемые импорты нельзя без перенумерации — оставляем все
  return { text: a.b, data: new Uint8Array(data), ext, imports, entry, bss: 0 };
}
module.exports = { compileNiz, parseNiz, NizError };

};
__f["index"] = function (module, exports) {
"use strict";
// Нативная сборка: Понятный → «Низ» → машинный код x86-64 → ELF (Linux) или PE (Windows).
// Ни C, ни gcc не нужны: кодогенератор и сборщики файлов написаны здесь же, на JS.
const { translate, NativeError } = require("./kodogen");
const { compileNiz, NizError } = require("./niz");
const { writeElf, writePe } = require("./obraz");

const RT_FILES = ["core", "ops", "obj", "methods", "builtins", "extras", "json", "regex", "ffi", "g3", "shrift", "g2", "os"];
let RT = null;
function runtimeSources() {
  if (RT) return RT;
  if (typeof globalThis !== "undefined" && globalThis.__PON_RT) { RT = globalThis.__PON_RT; return RT; }
  try {
    const fs = require("fs"), path = require("path");
    const dir = path.join(__dirname, "rt");
    if (fs.existsSync(path.join(dir, "core.niz"))) {
      RT = {};
      for (const f of RT_FILES) RT[f] = fs.readFileSync(path.join(dir, f + ".niz"), "utf8");
      return RT;
    }
  } catch (e) {}
  RT = require("./rt-sborka.js");
  return RT;
}

function buildNative(program, opts) {
  opts = opts || {};
  const plat = (typeof globalThis !== "undefined" && globalThis._pon_host && globalThis._pon_host.platform) || (typeof process !== "undefined" && process.platform) || "linux";
  const target = opts.target || (plat === "win32" ? "windows" : "linux");
  if (target !== "linux" && target !== "windows") throw new NativeError("неизвестная цель «" + target + "»: можно windows или linux");
  const niz = translate(program, opts);
  if (opts.dumpNiz) opts.dumpNiz(niz);
  const rt = runtimeSources();
  const sources = RT_FILES.map((f) => ({ src: rt[f], file: "rt/" + f + ".niz" })).concat([{ src: niz, file: "программа.niz" }]);
  const img = compileNiz(sources, { platform: target });
  return target === "windows" ? writePe(img, { gui: !!opts.gui }) : writeElf(img);
}

const WINDOW_FNS = new Set(["окно", "залей", "прямоугольник", "круг", "линия", "рисуй_текст", "картинка", "каждый_кадр", "клавиша", "мышь", "при_клике", "при_клавише", "стоп_игра", "кнопка", "надпись", "поле_ввода", "значение_поля", "задай_текст", "пищи", "ширина_экрана", "высота_экрана"]);
function usesWindows(program) {
  const seen = new Set();
  const walk = (n) => {
    if (!n || typeof n !== "object" || seen.has(n)) return false;
    seen.add(n);
    if (n.k === "name" && n.ref === "builtin" && typeof n.name === "string" && (WINDOW_FNS.has(n.name) || n.name.startsWith("г3_"))) return true;
    for (const k in n) { const v = n[k]; if (v && typeof v === "object" && walk(v)) return true; }
    return false;
  };
  return walk(program);
}
module.exports = { usesWindows, buildNative, translate, NativeError, NizError, RT_FILES };

};
root.PonyatnyNativ = require("./index");
})(typeof window !== "undefined" ? window : globalThis);
