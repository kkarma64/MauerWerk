@echo off
setlocal enabledelayedexpansion

REM ============================================================
REM  Zielumgebung: Windows CMD (Projektwurzelverzeichnis)
REM  Abhängigkeiten: Standard-Windows-Befehle, PowerShell
REM  Ausführungsbefehl: pruef_zip_erstellen.bat
REM ============================================================

set "PROJEKT=%~dp0"
if "%PROJEKT:~-1%"=="\" set "PROJEKT=%PROJEKT:~0,-1%"

set "ZIEL=%PROJEKT%\Pruefung_Quellcode"
set "ZIPNAME=Quellcode_Pruefung.zip"
set "ZIPPATH=%PROJEKT%\%ZIPNAME%"

set "TXT_STAGE=%PROJEKT%\Pruefung_Gesamttext"
set "TXT_DATEI=%TXT_STAGE%\Quellcode_Komplett_KT_XML_KTS.txt"
set "TXT_ZIPNAME=Quellcode_Gesamttext_KI.zip"
set "TXT_ZIPPATH=%PROJEKT%\%TXT_ZIPNAME%"

echo Projektverzeichnis: %PROJEKT%
echo.

REM ---------- Plausibilitaetspruefung ----------
if not exist "%PROJEKT%\app\src" (
    echo FEHLER: "%PROJEKT%\app\src" existiert nicht.
    pause
    exit /b 1
)
if not exist "%PROJEKT%\app\src\main\AndroidManifest.xml" (
    echo FEHLER: AndroidManifest.xml nicht gefunden unter app\src\main\.
    pause
    exit /b 1
)

REM ---------- Alte Reste entfernen ----------
if exist "%ZIEL%" rmdir /s /q "%ZIEL%"
if exist "%ZIPPATH%" del /q "%ZIPPATH%"
if exist "%TXT_STAGE%" rmdir /s /q "%TXT_STAGE%"
if exist "%TXT_ZIPPATH%" del /q "%TXT_ZIPPATH%"
mkdir "%ZIEL%"
mkdir "%TXT_STAGE%"

REM ---------- Projekt- & Build-Konfiguration ----------
echo Kopiere Projektkonfiguration...
if exist "%PROJEKT%\build.gradle.kts"    copy "%PROJEKT%\build.gradle.kts"    "%ZIEL%\" >nul
if exist "%PROJEKT%\settings.gradle.kts" copy "%PROJEKT%\settings.gradle.kts" "%ZIEL%\" >nul
if exist "%PROJEKT%\gradle.properties"   copy "%PROJEKT%\gradle.properties"   "%ZIEL%\" >nul
if exist "%PROJEKT%\gradlew"             copy "%PROJEKT%\gradlew"             "%ZIEL%\" >nul
if exist "%PROJEKT%\gradlew.bat"         copy "%PROJEKT%\gradlew.bat"         "%ZIEL%\" >nul
if exist "%PROJEKT%\.gitignore"          copy "%PROJEKT%\.gitignore"          "%ZIEL%\" >nul
if exist "%PROJEKT%\CHANGELOG.md"        copy "%PROJEKT%\CHANGELOG.md"        "%ZIEL%\" >nul

if exist "%PROJEKT%\gradle\libs.versions.toml" (
    mkdir "%ZIEL%\gradle" 2>nul
    copy "%PROJEKT%\gradle\libs.versions.toml" "%ZIEL%\gradle\" >nul
)

echo Kopiere Gradle-Wrapper...
mkdir "%ZIEL%\gradle\wrapper" 2>nul
if exist "%PROJEKT%\gradle\wrapper\gradle-wrapper.properties" copy "%PROJEKT%\gradle\wrapper\gradle-wrapper.properties" "%ZIEL%\gradle\wrapper\" >nul
if exist "%PROJEKT%\gradle\wrapper\gradle-wrapper.jar"        copy "%PROJEKT%\gradle\wrapper\gradle-wrapper.jar"        "%ZIEL%\gradle\wrapper\" >nul

echo Kopiere App-Modul-Konfiguration...
mkdir "%ZIEL%\app" 2>nul
if exist "%PROJEKT%\app\build.gradle.kts" copy "%PROJEKT%\app\build.gradle.kts" "%ZIEL%\app\" >nul
if exist "%PROJEKT%\app\.gitignore"       copy "%PROJEKT%\app\.gitignore"       "%ZIEL%\app\" >nul

REM ---------- Quellcode: app\src komplett ----------
echo Kopiere Quellcode app\src ...
xcopy "%PROJEKT%\app\src" "%ZIEL%\app\src\" /E /I /Y >nul
if errorlevel 1 (
    echo FEHLER: xcopy konnte app\src nicht vollstaendig kopieren.
    pause
    exit /b 1
)

REM ---------- Build-/IDE-Reste und potenzielle Secrets entfernen ----------
if exist "%ZIEL%\app\build" rmdir /s /q "%ZIEL%\app\build"
if exist "%ZIEL%\.gradle"    rmdir /s /q "%ZIEL%\.gradle"
if exist "%ZIEL%\.idea"      rmdir /s /q "%ZIEL%\.idea"
if exist "%ZIEL%\.kotlin"    rmdir /s /q "%ZIEL%\.kotlin"
if exist "%ZIEL%\local.properties" del /q "%ZIEL%\local.properties"

for /r "%ZIEL%" %%S in (*.keystore *.jks *.p12 *.pfx *.pem *.key *.env) do (
    if exist "%%S" del /f /q "%%S" >nul 2>&1
)

REM ---------- Abschlusskontrolle ----------
set "KTCOUNT=0"
for /r "%ZIEL%\app\src" %%F in (*.kt) do set /a KTCOUNT+=1
if %KTCOUNT%==0 (
    echo FEHLER: Keine Kotlin-Quelldateien ^(.kt^) im Ziel gefunden.
    pause
    exit /b 1
)
echo   AndroidManifest.xml vorhanden.
echo   %KTCOUNT% Kotlin-Quelldateien kopiert.

if exist "%ZIEL%\app\src\main\androidTest" (
    echo   HINWEIS: Doppelter Pfad app\src\main\androidTest gefunden ^(bitte pruefen^).
)

REM ---------- Pruef-README erzeugen ----------
echo Erzeuge README_PRUEFUNG.md ...
(
echo # Pruefung: UI/Code-Struktur, Sicherheit/Datenschutz und Bugs/Abstuerze
echo.
echo ## 1. UI / Code-Struktur
echo - app/build.gradle.kts, gradle/libs.versions.toml, settings.gradle.kts
echo - app/src/main/java/de/bauhaupt/urlaubsschein/ui/ ^(Screens, Wizard, Navigation, Theme, Components^)
echo - app/src/test/ und app/src/androidTest/ ^(sowie ggf. app/src/main/androidTest/ auf Redundanz pruefen^)
echo.
echo ## 2. Sicherheit / Datenschutz
echo - app/src/main/AndroidManifest.xml ^(Berechtigungen, exported-Flags, cleartextTraffic^)
echo - app/src/main/java/de/bauhaupt/urlaubsschein/data/security/ ^(DatabaseKeyManager.kt, SecurePreferences.kt^)
echo - app/src/main/java/de/bauhaupt/urlaubsschein/data/db/ ^(DatabaseProvider.kt, AppDatabase.kt, migrations/^)
echo - app/src/main/java/de/bauhaupt/urlaubsschein/logic/ ^(BackupManager.kt, PasswordHasher.kt^)
echo - app/src/main/res/xml/ ^(backup_rules.xml, data_extraction_rules.xml, file_paths.xml^) und app/src/main/keepRules/rules.keep
echo.
echo ## 3. Bugs / Abstuerze
echo - app/src/main/java/de/bauhaupt/urlaubsschein/MainActivity.kt
echo - app/src/main/java/de/bauhaupt/urlaubsschein/logic/ ^(CalendarSyncService.kt, FeiertagsEngine.kt, PdfGenerator.kt, Bundesland.kt^)
echo - app/src/main/java/de/bauhaupt/urlaubsschein/data/repository/
echo - app/src/main/java/com/github/javiersantos/appupdater/
echo.
) > "%ZIEL%\README_PRUEFUNG.md"

REM ---------- ZIP 1: Vollstaendige Projektstruktur erstellen ----------
echo Erstelle ZIP 1 ^(Projektstruktur^): %ZIPNAME% ...
powershell -NoProfile -Command "Compress-Archive -Path '%ZIEL%\*' -DestinationPath '%ZIPPATH%' -Force"
if not exist "%ZIPPATH%" (
    echo FEHLER: %ZIPNAME% wurde nicht erstellt.
    pause
    exit /b 1
)

REM ---------- Gesamt-Textdatei fuer KI-Pruefung erzeugen ----------
echo Erzeuge Gesamt-Textdatei ^(.kt, .xml, .kts, .toml, .keep^)...
powershell -NoProfile -Command ^
    "$root = '%ZIEL%';" ^
    "$outFile = '%TXT_DATEI%';" ^
    "$utf8NoBom = New-Object System.Text.UTF8Encoding($false);" ^
    "$writer = New-Object System.IO.StreamWriter($outFile, $false, $utf8NoBom);" ^
    "$extensions = @('.kt', '.xml', '.kts', '.toml', '.keep', '.properties');" ^
    "$files = Get-ChildItem -Path $root -Recurse -File | Where-Object { ($extensions -contains $_.Extension.ToLower()) -or ($_.Name -eq 'README_PRUEFUNG.md') } | Sort-Object FullName;" ^
    "$writer.WriteLine('================================================================================');" ^
    "$writer.WriteLine('GESAMT-QUELLCODE FUER KI-CODE-REVIEW (UTF-8)');" ^
    "$writer.WriteLine('Anzahl enthaltener Dateien: ' + $files.Count);" ^
    "$writer.WriteLine('================================================================================');" ^
    "$writer.WriteLine('');" ^
    "foreach ($f in $files) {" ^
    "    $relPath = $f.FullName.Substring($root.Length + 1).Replace('\', '/');" ^
    "    $writer.WriteLine('================================================================================');" ^
    "    $writer.WriteLine('DATEI: ' + $relPath);" ^
    "    $writer.WriteLine('================================================================================');" ^
    "    $content = [System.IO.File]::ReadAllText($f.FullName, [System.Text.Encoding]::UTF8);" ^
    "    $writer.WriteLine($content);" ^
    "    $writer.WriteLine('');" ^
    "}" ^
    "$writer.Close();"

if not exist "%TXT_DATEI%" (
    echo FEHLER: Gesamt-Textdatei konnte nicht erzeugt werden.
    pause
    exit /b 1
)

REM ---------- ZIP 2: Separates Archiv nur fuer die Gesamt-Textdatei ----------
echo Erstelle ZIP 2 ^(Gesamttext^): %TXT_ZIPNAME% ...
powershell -NoProfile -Command "Compress-Archive -Path '%TXT_DATEI%' -DestinationPath '%TXT_ZIPPATH%' -Force"
if not exist "%TXT_ZIPPATH%" (
    echo FEHLER: %TXT_ZIPNAME% wurde nicht erstellt.
    pause
    exit /b 1
)

REM ---------- Temporaeren Text-Staging-Ordner aufraeumen ----------
if exist "%TXT_STAGE%" rmdir /s /q "%TXT_STAGE%"

echo.
echo ============================================================
echo Fertig! Es wurden zwei getrennte ZIP-Archive erstellt:
echo   1. Projektstruktur: %ZIPPATH%
echo   2. Gesamttext-Datei: %TXT_ZIPPATH%
echo      ^(enthaelt Quellcode_Komplett_KT_XML_KTS.txt mit %KTCOUNT% .kt-Dateien + XML/KTS^)
echo ============================================================
pause
endlocal