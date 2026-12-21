@echo off
setlocal

rem ============================================================
rem  Gesamtquellcode-Export fuer KI-Code-Review (universell)
rem ============================================================
rem  Verwendung:
rem    1) Diese Batch UND die zugehoerige .ps1-Datei in den
rem       Projektstamm kopieren (direkt neben den Ordner "app"),
rem       dann doppelt klicken.
rem       Beispiel:
rem         D:\Android-Studio\AndroidStudioProjects\MeinProjekt\
rem             Export_Quellcode_fuer_KI_Review.bat
rem             Export_Quellcode_fuer_KI_Review.ps1
rem             app\
rem             build.gradle.kts
rem             ...
rem       Die TXT-Datei wird automatisch im uebergeordneten
rem       Ordner abgelegt, also z. B.:
rem         D:\Android-Studio\AndroidStudioProjects\MeinProjekt_Gesamtquellcode_20261220_123456.txt
rem
rem    2) Optional: Projektpfad und/oder TXT-Ziel als Parameter:
rem         Export_Quellcode_fuer_KI_Review.bat "D:\Pfad\Zum\Projekt" "D:\Ziel\Export.txt"
rem       Nur Projektpfad uebergeben (TXT-Ziel wird automatisch
rem       in den uebergeordneten Ordner des Projekts gelegt):
rem         Export_Quellcode_fuer_KI_Review.bat "D:\Pfad\Zum\Projekt"
rem
rem    3) Optional: Projektordner per Drag & Drop auf diese
rem       Batch ziehen - das uebergibt den Pfad als 1. Parameter.
rem ============================================================

rem Der Ordner, in dem diese Batch liegt, IST der Projektstamm.
rem Kein fester Projektname mehr noetig.
set "SCRIPT_DIR=%~dp0"
set "PROJECT_ROOT=%~1"
set "OUTPUT_TXT=%~2"

if not defined PROJECT_ROOT set "PROJECT_ROOT=%SCRIPT_DIR%"

rem Pruefen, ob es sich um einen Android-Projektstamm handelt.
if not exist "%PROJECT_ROOT%\app" (
  echo FEHLER: Android-Projektordner nicht gefunden:
  echo   "%PROJECT_ROOT%"
  echo.
  echo Erwartet wird: Diese Batch liegt direkt im Projektstamm,
  echo also genau dort, wo auch der Ordner "app" liegt.
  echo.
  echo Entweder:
  echo   - Batch + PS1 in den Projektstamm kopieren und doppelt klicken, oder
  echo   - den Projektpfad als 1. Parameter uebergeben:
  echo       %~nx0 "D:\Pfad\Zum\Projekt"
  echo.
  pause
  exit /b 2
)

if defined OUTPUT_TXT (
  powershell.exe -NoLogo -NoProfile -ExecutionPolicy Bypass -File "%~dp0Export_Quellcode_fuer_KI_Review.ps1" -ProjectRoot "%PROJECT_ROOT%" -OutputTxt "%OUTPUT_TXT%"
) else (
  powershell.exe -NoLogo -NoProfile -ExecutionPolicy Bypass -File "%~dp0Export_Quellcode_fuer_KI_Review.ps1" -ProjectRoot "%PROJECT_ROOT%"
)

set "RESULT=%ERRORLEVEL%"

if not "%RESULT%"=="0" (
  echo.
  echo FEHLER: Der Export konnte nicht erstellt werden. Fehlercode: %RESULT%
) else (
  echo.
  echo Export erfolgreich erstellt.
)

echo.
pause
exit /b %RESULT%
