/* Запускалка скрипта Python из встроенного дистрибутива (python\\python.exe + app.py). Лицензия MIT. */
#define WIN32_LEAN_AND_MEAN
#include <windows.h>
#include <stdio.h>

static int exists(const wchar_t *p) {
    DWORD a = GetFileAttributesW(p);
    return a != INVALID_FILE_ATTRIBUTES && !(a & FILE_ATTRIBUTE_DIRECTORY);
}

static void open_console(void) {
    if (!AttachConsole(ATTACH_PARENT_PROCESS)) AllocConsole();
    SetConsoleOutputCP(65001);
    SetConsoleCP(65001);
    freopen("CONOUT$", "w", stdout);
    freopen("CONOUT$", "w", stderr);
    freopen("CONIN$", "r", stdin);
}

int WINAPI wWinMain(HINSTANCE i, HINSTANCE p, PWSTR c, int s) {
    (void)i; (void)p; (void)c; (void)s;
    wchar_t me[MAX_PATH * 2], dir[MAX_PATH * 2], py[MAX_PATH * 2], script[MAX_PATH * 2], cmd[MAX_PATH * 4];
    GetModuleFileNameW(NULL, me, MAX_PATH * 2);
    wcscpy(dir, me);
    wchar_t *sl = wcsrchr(dir, L'\\'); if (sl) *sl = 0;
    swprintf(py, MAX_PATH * 2, L"%ls\\python\\python.exe", dir);
    swprintf(script, MAX_PATH * 2, L"%ls\\app.py", dir);
    if (!exists(py)) { MessageBoxW(NULL, L"Рядом с программой нет python\\python.exe (встроенный Python).", L"Запуск", MB_ICONERROR); return 1; }
    if (!exists(script)) { MessageBoxW(NULL, L"Рядом с программой нет app.py.", L"Запуск", MB_ICONERROR); return 1; }
    /* Иначе окно консоли принадлежит дочернему python.exe и закрывается вместе с ним:
       двойной щелчок выглядит так, будто программа не запустилась. */
    open_console();
    swprintf(cmd, MAX_PATH * 4, L"\"%ls\" \"%ls\"", py, script);
    STARTUPINFOW si; PROCESS_INFORMATION pi;
    ZeroMemory(&si, sizeof(si)); si.cb = sizeof(si);
    ZeroMemory(&pi, sizeof(pi));
    if (!CreateProcessW(NULL, cmd, NULL, NULL, FALSE, 0, NULL, dir, &si, &pi)) {
        MessageBoxW(NULL, L"Не удалось запустить Python.", L"Запуск", MB_ICONERROR);
        return 3;
    }
    WaitForSingleObject(pi.hProcess, INFINITE);
    DWORD code = 0; GetExitCodeProcess(pi.hProcess, &code);
    CloseHandle(pi.hThread); CloseHandle(pi.hProcess);
    wprintf(L"\nНажмите Enter, чтобы закрыть окно.\n");
    fflush(stdout);
    {
        char line[8];
        if (fgets(line, sizeof(line), stdin) == NULL) line[0] = 0;
    }
    return (int)code;
}
