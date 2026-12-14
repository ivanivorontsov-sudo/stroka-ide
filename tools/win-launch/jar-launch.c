/* Запускалка JAR для Строки. Лицензия MIT.
   Рядом с собой ищет app.jar (так устроен установщик) или читает файлы,
   дописанные в конец EXE (переносной файл, метка STRJAR01).
   Консольная программа получает окно консоли и ждёт Enter, иначе окно
   сразу закрывается и кажется, что EXE «не запускается». */
#define WIN32_LEAN_AND_MEAN
#include <windows.h>
#include <shellapi.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <wchar.h>

static const unsigned char MAGIC[8] = {'S','T','R','J','A','R','0','1'};

static int exists(const wchar_t *p) {
    DWORD a = GetFileAttributesW(p);
    return a != INVALID_FILE_ATTRIBUTES && !(a & FILE_ATTRIBUTE_DIRECTORY);
}

static unsigned int ru32(const unsigned char *p) {
    return (unsigned)p[0] | ((unsigned)p[1] << 8) | ((unsigned)p[2] << 16) | ((unsigned)p[3] << 24);
}
static unsigned int ru16(const unsigned char *p) {
    return (unsigned)p[0] | ((unsigned)p[1] << 8);
}

static int find_java(wchar_t *out, int cap, int console) {
    const wchar_t *first = console ? L"java.exe" : L"javaw.exe";
    const wchar_t *second = console ? L"javaw.exe" : L"java.exe";
    wchar_t buf[MAX_PATH * 2];
    if (GetEnvironmentVariableW(L"JAVA_HOME", buf, MAX_PATH * 2) > 0) {
        swprintf(out, cap, L"%ls\\bin\\%ls", buf, first);
        if (exists(out)) return 1;
        swprintf(out, cap, L"%ls\\bin\\%ls", buf, second);
        if (exists(out)) return 1;
    }
    if (SearchPathW(NULL, first, NULL, cap, out, NULL)) return 1;
    if (SearchPathW(NULL, second, NULL, cap, out, NULL)) return 1;
    const wchar_t *roots[] = {
        L"C:\\Program Files\\Java", L"C:\\Program Files\\Eclipse Adoptium",
        L"C:\\Program Files\\Microsoft", L"C:\\Program Files\\BellSoft",
        L"C:\\Program Files\\Amazon Corretto", L"C:\\Program Files\\Zulu", NULL
    };
    for (int r = 0; roots[r]; r++) {
        wchar_t pat[MAX_PATH * 2];
        WIN32_FIND_DATAW fd;
        swprintf(pat, MAX_PATH * 2, L"%ls\\*", roots[r]);
        HANDLE h = FindFirstFileW(pat, &fd);
        if (h == INVALID_HANDLE_VALUE) continue;
        do {
            if (!(fd.dwFileAttributes & FILE_ATTRIBUTE_DIRECTORY) || fd.cFileName[0] == L'.') continue;
            swprintf(out, cap, L"%ls\\%ls\\bin\\%ls", roots[r], fd.cFileName, first);
            if (exists(out)) { FindClose(h); return 1; }
            swprintf(out, cap, L"%ls\\%ls\\bin\\%ls", roots[r], fd.cFileName, second);
            if (exists(out)) { FindClose(h); return 1; }
        } while (FindNextFileW(h, &fd));
        FindClose(h);
    }
    return 0;
}

static void open_console(void) {
    if (!AttachConsole(ATTACH_PARENT_PROCESS)) AllocConsole();
    SetConsoleOutputCP(65001);
    SetConsoleCP(65001);
    freopen("CONOUT$", "w", stdout);
    freopen("CONOUT$", "w", stderr);
    freopen("CONIN$", "r", stdin);
}

static int mkdir_p(const wchar_t *path) {
    wchar_t buf[MAX_PATH * 2];
    wcsncpy(buf, path, MAX_PATH * 2 - 1);
    buf[MAX_PATH * 2 - 1] = 0;
    for (wchar_t *p = buf; *p; p++) {
        if (*p == L'\\' || *p == L'/') {
            wchar_t c = *p;
            *p = 0;
            if (buf[0]) CreateDirectoryW(buf, NULL);
            *p = c;
        }
    }
    return CreateDirectoryW(buf, NULL) || GetLastError() == ERROR_ALREADY_EXISTS;
}

static int write_all(const wchar_t *path, const unsigned char *data, DWORD n) {
    HANDLE h = CreateFileW(path, GENERIC_WRITE, 0, NULL, CREATE_ALWAYS, FILE_ATTRIBUTE_NORMAL, NULL);
    if (h == INVALID_HANDLE_VALUE) return 0;
    DWORD w = 0;
    BOOL ok = WriteFile(h, data, n, &w, NULL);
    CloseHandle(h);
    return ok && w == n;
}

/* 1 — файлы вынуты во временную папку, jar указывает на app.jar. 0 — вшитого архива нет. -1 — архив повреждён. */
static int extract_embedded(wchar_t *dir, int dirCap, wchar_t *jar, int jarCap) {
    wchar_t me[MAX_PATH * 2];
    DWORD n = GetModuleFileNameW(NULL, me, MAX_PATH * 2);
    if (n == 0 || n >= MAX_PATH * 2) return 0;
    HANDLE h = CreateFileW(me, GENERIC_READ, FILE_SHARE_READ, NULL, OPEN_EXISTING, FILE_ATTRIBUTE_NORMAL, NULL);
    if (h == INVALID_HANDLE_VALUE) return 0;
    LARGE_INTEGER sz;
    if (!GetFileSizeEx(h, &sz) || sz.QuadPart < 16 || sz.QuadPart > 400LL * 1024 * 1024) { CloseHandle(h); return 0; }
    DWORD size = (DWORD)sz.QuadPart;
    unsigned char *buf = (unsigned char *)malloc(size);
    if (!buf) { CloseHandle(h); return -1; }
    DWORD got = 0;
    if (!ReadFile(h, buf, size, &got, NULL) || got != size) { free(buf); CloseHandle(h); return -1; }
    CloseHandle(h);
    if (memcmp(buf + size - 16, MAGIC, 8) != 0) { free(buf); return 0; }
    unsigned int base = ru32(buf + size - 8);
    if (base >= size - 16) { free(buf); return -1; }
    unsigned int off = base;
    if (off + 4 > size - 16) { free(buf); return -1; }
    unsigned int count = ru32(buf + off); off += 4;
    if (count > 64) { free(buf); return -1; }
    wchar_t temp[MAX_PATH];
    GetTempPathW(MAX_PATH, temp);
    swprintf(dir, dirCap, L"%lsStrokaPortable\\%08lx", temp, (unsigned long)(size ^ base));
    if (!mkdir_p(dir)) { free(buf); return -1; }
    int sawJar = 0;
    for (unsigned int i = 0; i < count; i++) {
        if (off + 2 > size - 16) { free(buf); return -1; }
        unsigned int nl = ru16(buf + off); off += 2;
        if (nl > 180 || off + nl + 4 > size - 16) { free(buf); return -1; }
        char name[200];
        memcpy(name, buf + off, nl); name[nl] = 0; off += nl;
        unsigned int dl = ru32(buf + off); off += 4;
        if (off + dl > size - 16) { free(buf); return -1; }
        if (strstr(name, "..") || strchr(name, '/') || strchr(name, '\\') || strchr(name, ':')) { off += dl; continue; }
        wchar_t wname[240], path[MAX_PATH * 2];
        MultiByteToWideChar(CP_UTF8, 0, name, -1, wname, 240);
        swprintf(path, MAX_PATH * 2, L"%ls\\%ls", dir, wname);
        if (!write_all(path, buf + off, dl)) { free(buf); return -1; }
        if (strcmp(name, "app.jar") == 0) { wcsncpy(jar, path, jarCap - 1); jar[jarCap - 1] = 0; sawJar = 1; }
        off += dl;
    }
    free(buf);
    return sawJar ? 1 : -1;
}

static int read_mode_console(const wchar_t *dirBesideJar) {
    wchar_t path[MAX_PATH * 2];
    swprintf(path, MAX_PATH * 2, L"%ls\\meta.txt", dirBesideJar);
    HANDLE h = CreateFileW(path, GENERIC_READ, FILE_SHARE_READ, NULL, OPEN_EXISTING, 0, NULL);
    if (h == INVALID_HANDLE_VALUE) return 1;
    char buf[512];
    DWORD n = 0;
    ReadFile(h, buf, sizeof(buf) - 1, &n, NULL);
    CloseHandle(h);
    buf[n] = 0;
    return strstr(buf, "mode=window") == NULL;
}

static void fail(int batch, const wchar_t *msg, int code) {
    if (batch) {
        open_console();
        fwprintf(stderr, L"%ls\n", msg);
        fflush(stderr);
    } else {
        MessageBoxW(NULL, msg, L"Запуск", MB_ICONERROR);
    }
    ExitProcess(code);
}

int WINAPI wWinMain(HINSTANCE i, HINSTANCE p, PWSTR c, int s) {
    (void)i; (void)p; (void)c; (void)s;
    int argc = 0, batch = 0;
    wchar_t **argv = CommandLineToArgvW(GetCommandLineW(), &argc);
    wchar_t extra[4096];
    extra[0] = 0;
    size_t elen = 0;
    for (int a = 1; argv && a < argc; a++) {
        if (!_wcsicmp(argv[a], L"--stroka-batch")) { batch = 1; continue; }
        size_t n = wcslen(argv[a]);
        if (elen + n + 4 >= sizeof(extra) / sizeof(wchar_t)) continue;
        extra[elen++] = L' ';
        extra[elen++] = L'"';
        for (size_t k = 0; k < n && elen + 3 < sizeof(extra) / sizeof(wchar_t); k++) {
            if (argv[a][k] == L'"') extra[elen++] = L'\'';
            else extra[elen++] = argv[a][k];
        }
        extra[elen++] = L'"';
        extra[elen] = 0;
    }
    if (argv) LocalFree(argv);

    wchar_t me[MAX_PATH * 2], beside[MAX_PATH * 2], jar[MAX_PATH * 2], work[MAX_PATH * 2];
    GetModuleFileNameW(NULL, me, MAX_PATH * 2);
    wcscpy(beside, me);
    wchar_t *sl = wcsrchr(beside, L'\\'); if (sl) *sl = 0;
    int embedded = extract_embedded(work, MAX_PATH * 2, jar, MAX_PATH * 2);
    if (embedded < 0) fail(batch, L"Вшитый архив программы повреждён.", 1);
    if (embedded == 0) {
        wcscpy(work, beside);
        swprintf(jar, MAX_PATH * 2, L"%ls\\app.jar", beside);
        if (!exists(jar)) fail(batch, L"Рядом с программой нет файла app.jar.", 1);
    }
    int console = read_mode_console(work);
    wchar_t java[MAX_PATH * 2];
    if (!find_java(java, MAX_PATH * 2, console)) {
        fail(batch,
            L"Не найдена Java (JRE или JDK 17 или новее).\n\nУстановите её с https://adoptium.net/ и запустите программу снова.",
            2);
    }
    if (console || batch) open_console();
    wchar_t *cmd = (wchar_t *)malloc(65536 * sizeof(wchar_t));
    if (!cmd) return 3;
    swprintf(cmd, 65536, L"\"%ls\" -jar \"%ls\"%ls", java, jar, extra);
    STARTUPINFOW si; PROCESS_INFORMATION pi;
    ZeroMemory(&si, sizeof(si)); si.cb = sizeof(si);
    ZeroMemory(&pi, sizeof(pi));
    if (!CreateProcessW(NULL, cmd, NULL, NULL, TRUE, 0, NULL, work, &si, &pi)) {
        free(cmd);
        fail(batch, L"Не удалось запустить Java.", 3);
    }
    free(cmd);
    DWORD code = 0;
    if (console || batch) {
        WaitForSingleObject(pi.hProcess, INFINITE);
        GetExitCodeProcess(pi.hProcess, &code);
    }
    CloseHandle(pi.hThread); CloseHandle(pi.hProcess);
    if (console && !batch) {
        wprintf(L"\nНажмите Enter, чтобы закрыть окно.\n");
        fflush(stdout);
        char line[8];
        if (fgets(line, sizeof(line), stdin) == NULL) line[0] = 0;
    }
    return (int)code;
}
