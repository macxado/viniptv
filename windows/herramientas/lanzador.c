/* VINIPTV.exe: arranca el Java que va en la carpeta runtime con los .jar de la carpeta app. Así el programa se llama VINIPTV en Windows y no «java».
   Rutas relativas a propósito: una carpeta de usuario con eñes o acentos no da problemas. */
#include <windows.h>
typedef int (*Launch)(int, char **, int, const char **, int, const char **, const char *, const char *, const char *, const char *, unsigned char, unsigned char, unsigned char, int);
static int fail(const wchar_t *t) { MessageBoxW(NULL, t, L"VINIPTV", MB_ICONERROR); return 1; }
int WINAPI wWinMain(HINSTANCE a, HINSTANCE b, PWSTR line, int show) {
    static wchar_t dir[32768]; DWORD n = GetModuleFileNameW(NULL, dir, 32768); (void)a; (void)b; (void)line; (void)show;
    while (n && dir[n - 1] != L'\\') n--; dir[n] = 0; SetCurrentDirectoryW(dir);
    lstrcatW(dir, L"runtime\\bin"); SetDllDirectoryW(dir); lstrcatW(dir, L"\\jli.dll");
    HMODULE jli = LoadLibraryExW(dir, NULL, LOAD_WITH_ALTERED_SEARCH_PATH);
    if (!jli) return fail(L"Faltan archivos del programa. Vuelve a instalar VINIPTV.");
    Launch go = (Launch)(void *)GetProcAddress(jli, "JLI_Launch"); if (!go) return fail(L"Faltan archivos del programa. Vuelve a instalar VINIPTV.");
    char *v[] = { "VINIPTV.exe", "-Xms96m", "-Xmx1200m", "-XX:+UseG1GC", "-XX:MaxGCPauseMillis=8", "-Xshare:auto", "-Dfile.encoding=UTF-8", "-Dviniptv.mpv=app", "--enable-native-access=ALL-UNNAMED", "-cp", "app\\*", "es.macxado.viniptv.MainKt", NULL };
    return go(sizeof v / sizeof *v - 1, v, 0, NULL, 0, NULL, "21", "21", "VINIPTV", "VINIPTV", 0, 1, 1, 0);
}
