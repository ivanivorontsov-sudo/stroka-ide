/* Запускалка JAR для установщика Строки. Ищет java.exe и запускает app.jar рядом с собой. Лицензия MIT. */
#define WIN32_LEAN_AND_MEAN
#include <windows.h>
#include <stdio.h>
#include <shellapi.h>
#include <stdio.h>

static int exists(const wchar_t *p) {
    DWORD a = GetFileAttributesW(p);
    return a != INVALID_FILE_ATTRIBUTES && !(a & FILE_ATTRIBUTE_DIRECTORY);
}

static int find_java(wchar_t *out, int cap) {
    wchar_t buf[MAX_PATH * 2];
    if (GetEnvironmentVariableW(L"JAVA_HOME", buf, MAX_PATH * 2) > 0) {
        swprintf(out, cap, L"%ls\\bin\\java.exe", buf);
        if (exists(out)) return 1;
        swprintf(out, cap, L"%ls\\bin\\javaw.exe", buf);
        if (exists(out)) return 1;
    }
    if (SearchPathW(NULL, L"javaw.exe", NULL, cap, out, NULL)) return 1;
    if (SearchPathW(NULL, L"java.exe", NULL, cap, out, NULL)) return 1;
    /* Типичные папки Oracle / Microsoft / Temurin / Liberica */
    const wchar_t *roots[] = {
        L"C:\\Program Files\\Java", L"C:\\Program Files\\Eclipse Adoptium",
        L"C:\\Program Files\\Microsoft", L"C:\\Program Files\\BellSoft",
        L"C:\\Program Files\\Amazon Corretto", NULL
    };
    for (int r = 0; roots[r]; r++) {
        WIN32_FIND_DATAW fd; wchar_t pat[MAX_PATH * 2];
        swprintf(pat, MAX_PATH * 2, L"%ls\\*\\bin\\javaw.exe", roots[r]);
        HANDLE h = FindFirstFileW(pat, &fd);
        /* FindFirstFile doesn't expand middle *; walk one level */
        swprintf(pat, MAX_PATH * 2, L"%ls\\*", roots[r]);
        h = FindFirstFileW(pat, &fd);
        if (h == INVALID_HANDLE_VALUE) continue;
        do {
            if (!(fd.dwFileAttributes & FILE_ATTRIBUTE_DIRECTORY)) continue;
            if (fd.cFileName[0] == L'.') continue;
            swprintf(out, cap, L"%ls\\%ls\\bin\\javaw.exe", roots[r], fd.cFileName);
            if (exists(out)) { FindClose(h); return 1; }
            swprintf(out, cap, L"%ls\\%ls\\bin\\java.exe", roots[r], fd.cFileName);
            if (exists(out)) { FindClose(h); return 1; }
        } while (FindNextFileW(h, &fd));
        FindClose(h);
    }
    return 0;
}

int WINAPI wWinMain(HINSTANCE i, HINSTANCE p, PWSTR c, int s) {
    (void)i; (void)p; (void)c; (void)s;
    wchar_t me[MAX_PATH * 2], dir[MAX_PATH * 2], jar[MAX_PATH * 2], java[MAX_PATH * 2], cmd[MAX_PATH * 4];
    GetModuleFileNameW(NULL, me, MAX_PATH * 2);
    wcscpy(dir, me);
    wchar_t *sl = wcsrchr(dir, L'\\'); if (sl) *sl = 0;
    swprintf(jar, MAX_PATH * 2, L"%ls\\app.jar", dir);
    if (!exists(jar)) {
        MessageBoxW(NULL, L"Рядом с программой нет файла app.jar.", L"Запуск", MB_ICONERROR);
        return 1;
    }
    if (!find_java(java, MAX_PATH * 2)) {
        MessageBoxW(NULL,
            L"Не найдена Java (JRE или JDK 17 или новее).\n\nУстановите её с https://adoptium.net/ и запустите программу снова.",
            L"Нужна Java", MB_ICONERROR);
        return 2;
    }
    swprintf(cmd, MAX_PATH * 4, L"\"%ls\" -jar \"%ls\"", java, jar);
    STARTUPINFOW si; PROCESS_INFORMATION pi;
    ZeroMemory(&si, sizeof(si)); si.cb = sizeof(si);
    ZeroMemory(&pi, sizeof(pi));
    if (!CreateProcessW(NULL, cmd, NULL, NULL, FALSE, 0, NULL, dir, &si, &pi)) {
        MessageBoxW(NULL, L"Не удалось запустить Java.", L"Запуск", MB_ICONERROR);
        return 3;
    }
    CloseHandle(pi.hThread); CloseHandle(pi.hProcess);
    return 0;
}
