; Instalador para el usuario actual, sin permisos de administrador. Los datos (listas, ajustes) están en otra carpeta y no se tocan nunca.
; Actualización desde la app: VINIPTV-X.Y.Z-windows.exe /S /ABRIR
Unicode true
!include "MUI2.nsh"
!include "FileFunc.nsh"
Name "VINIPTV"
OutFile "${SALIDA}"
InstallDir "$LOCALAPPDATA\Programs\VINIPTV"
InstallDirRegKey HKCU "Software\VINIPTV" "Carpeta"
RequestExecutionLevel user
SetCompressor /SOLID lzma
SetCompressorDictSize 64
BrandingText "VINIPTV ${VERSION}"
VIProductVersion "${VERSION}.0"
VIAddVersionKey /LANG=3082 "ProductName" "VINIPTV"
VIAddVersionKey /LANG=3082 "FileDescription" "Instalador de VINIPTV"
VIAddVersionKey /LANG=3082 "FileVersion" "${VERSION}"
VIAddVersionKey /LANG=3082 "ProductVersion" "${VERSION}"
VIAddVersionKey /LANG=3082 "LegalCopyright" "GPL-3.0"
!define MUI_ICON "../build/icono.ico"
!define MUI_UNICON "../build/icono.ico"
!define MUI_ABORTWARNING
!define MUI_FINISHPAGE_RUN "$INSTDIR\VINIPTV.exe"
!define MUI_FINISHPAGE_RUN_TEXT "Abrir VINIPTV"
!insertmacro MUI_PAGE_DIRECTORY
!insertmacro MUI_PAGE_INSTFILES
!insertmacro MUI_PAGE_FINISH
!insertmacro MUI_UNPAGE_CONFIRM
!insertmacro MUI_UNPAGE_INSTFILES
!insertmacro MUI_LANGUAGE "SpanishInternational"
!define UN "Software\Microsoft\Windows\CurrentVersion\Uninstall\VINIPTV"

; Espera a que la app se cierre (hasta 20 s): al actualizarse, lanza el instalador y sale.
!macro Libre UNP
Function ${UNP}Libre
  IfFileExists "$INSTDIR\VINIPTV.exe" 0 fin
  StrCpy $0 0
  prueba:
    ClearErrors
    FileOpen $1 "$INSTDIR\VINIPTV.exe" a
    IfErrors ocupado
    FileClose $1
    Goto fin
  ocupado:
    IntOp $0 $0 + 1
    IntCmp $0 40 avisa 0 avisa
    Sleep 500
    Goto prueba
  avisa:
    IfSilent 0 +2
    Abort
    MessageBox MB_RETRYCANCEL|MB_ICONEXCLAMATION "VINIPTV está abierto. Ciérralo para continuar." IDRETRY otra
    Abort
  otra:
    StrCpy $0 0
    Goto prueba
  fin:
FunctionEnd
!macroend
!insertmacro Libre ""
!insertmacro Libre "un."

Section
  Call Libre
  ; La versión anterior se quita entera: no quedan piezas viejas mezcladas.
  RMDir /r "$INSTDIR\app"
  RMDir /r "$INSTDIR\runtime"
  SetOutPath "$INSTDIR"
  File /r "${ORIGEN}/*"
  WriteUninstaller "$INSTDIR\Desinstalar.exe"
  CreateShortcut "$SMPROGRAMS\VINIPTV.lnk" "$INSTDIR\VINIPTV.exe"
  IfSilent +2
  CreateShortcut "$DESKTOP\VINIPTV.lnk" "$INSTDIR\VINIPTV.exe"
  WriteRegStr HKCU "Software\VINIPTV" "Carpeta" "$INSTDIR"
  WriteRegStr HKCU "${UN}" "DisplayName" "VINIPTV"
  WriteRegStr HKCU "${UN}" "DisplayVersion" "${VERSION}"
  WriteRegStr HKCU "${UN}" "Publisher" "VINIPTV"
  WriteRegStr HKCU "${UN}" "DisplayIcon" "$INSTDIR\VINIPTV.exe"
  WriteRegStr HKCU "${UN}" "InstallLocation" "$INSTDIR"
  WriteRegStr HKCU "${UN}" "UninstallString" '"$INSTDIR\Desinstalar.exe"'
  WriteRegStr HKCU "${UN}" "QuietUninstallString" '"$INSTDIR\Desinstalar.exe" /S'
  WriteRegDWORD HKCU "${UN}" "NoModify" 1
  WriteRegDWORD HKCU "${UN}" "NoRepair" 1
  ${GetSize} "$INSTDIR" "/S=0K" $0 $1 $2
  WriteRegDWORD HKCU "${UN}" "EstimatedSize" $0
  ${GetParameters} $R0
  ClearErrors
  ${GetOptions} $R0 "/ABRIR" $R1
  IfErrors +2
  Exec '"$INSTDIR\VINIPTV.exe"'
SectionEnd

Section "Uninstall"
  Call un.Libre
  RMDir /r "$INSTDIR\app"
  RMDir /r "$INSTDIR\runtime"
  Delete "$INSTDIR\VINIPTV.exe"
  Delete "$INSTDIR\Desinstalar.exe"
  RMDir "$INSTDIR"
  Delete "$SMPROGRAMS\VINIPTV.lnk"
  Delete "$DESKTOP\VINIPTV.lnk"
  DeleteRegKey HKCU "${UN}"
  DeleteRegKey HKCU "Software\VINIPTV"
  ; Las listas y los ajustes solo se borran si se pide.
  IfSilent fin
  MessageBox MB_YESNO|MB_ICONQUESTION|MB_DEFBUTTON2 "¿Eliminar también las listas, los favoritos y los ajustes guardados en este ordenador?" IDNO fin
  RMDir /r "$LOCALAPPDATA\VINIPTV"
  fin:
SectionEnd
