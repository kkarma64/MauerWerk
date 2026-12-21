#Requires -Version 5.1
<#
.SYNOPSIS
  MauerWerk: Beantwortet die Prueffragen aus dem Audit automatisiert
  (Fragen 2, 3, 4, 5, 6 und 14) - rein lesend, keine Aenderungen am Projekt.

.DESCRIPTION
  Erstellt die Textdatei "MauerWerk-Pruefung-automatisch.txt" im Projektroot
  und gibt die Zusammenfassung auch auf der Konsole aus.

  Geprueft wird:
    Frage 2 : Signing (Keystore-Dateien nur Namen/Groesse, signingConfig),
              versionCode/versionName (Projekt- und Nutzer-gradle.properties,
              Workflow-Parameter). Passwoerter werden NIE ausgegeben.
    Frage 3 : assets\KS-Formate.svg vorhanden? (Groesse, Datum, viewBox)
    Frage 4 : tools\check_resources.py vorhanden? Workflow-Verweis?
    Frage 5 : Baseline-Profile-Modul vorhanden? settings.gradle.kts-Includes,
              Suche nach BaselineProfileRule, vorhandene .dm-Artefakte.
    Frage 6 : PRIVACY/Datenschutz/fastlane-Artefakte vorhanden?
    Frage 14: Lint-Report vorhanden (Alter/Groesse)? Workflow fuehrt lint aus?
              Mit -RunLint wird zusaetzlich frisch :app:lint ausgefuehrt.
  Zusaetzlich: SDK-Versionen (min/compile/target) aus app\build.gradle.kts,
               Dependencies-Uebersicht, Git-Zweig/Status (nur Namen),
               Warnung, falls sensible Dateien im Git getrackt sind.

.PARAMETER ProjectRoot
  Projektordner. Standard: Ordner dieses Scripts.

.PARAMETER RunLint
  Fuehrt optional .\gradlew.bat :app:lint aus (kann einige Minuten dauern).

.EXAMPLE
  .\02_Fragen-automatisch-pruefen.ps1
.EXAMPLE
  .\02_Fragen-automatisch-pruefen.ps1 -RunLint

.NOTES
  Windows PowerShell 5.1+. Rein lesend, ausser der optionalen Ergebnisdatei
  und (nur mit -RunLint) den ueblichen Build-Artefakten von Gradle.
#>
[CmdletBinding()]
param(
    [string]$ProjectRoot = "",
    [switch]$RunLint
)

$ErrorActionPreference = "Continue"

function Get-ScriptFolder {
    if ($PSScriptRoot) { return $PSScriptRoot }
    return (Get-Location).Path
}

function Resolve-ProjectRoot {
    param([string]$Wunsch)
    $kandidaten = @()
    if ($Wunsch) { $kandidaten += $Wunsch }
    $kandidaten += (Get-ScriptFolder)
    $kandidaten += "D:\Android-Studio\AndroidStudioProjects\MauerWerk"
    foreach ($p in $kandidaten) {
        if (-not $p) { continue }
        if ((Test-Path -LiteralPath (Join-Path $p "app\build.gradle.kts")) -and
            (Test-Path -LiteralPath (Join-Path $p "settings.gradle.kts"))) {
            return (Resolve-Path -LiteralPath $p).Path
        }
    }
    return $null
}
$Root = Resolve-ProjectRoot -Wunsch $ProjectRoot
if (-not $Root) {
    Write-Host "FEHLER: Kein MauerWerk-Projektroot gefunden. Script bitte in den Projektordner legen oder -ProjectRoot nutzen." -ForegroundColor Red
    exit 2
}

$Bericht = @()
function Zeile([string]$Text = "") {
    $script:Bericht += $Text
    Write-Host $Text
}
function Kopf([string]$Text) {
    Zeile ""
    Zeile ("=" * 78)
    Zeile $Text
    Zeile ("=" * 78)
}
function JaNein([bool]$Bedingung) { if ($Bedingung) { return "JA" } else { return "NEIN" } }

$utf8Bom = New-Object System.Text.UTF8Encoding($true)
function LeseText([string]$Pfad) {
    try { return [System.IO.File]::ReadAllText($Pfad, [System.Text.Encoding]::UTF8) }
    catch { return $null }
}
function FindeZeilen([string]$Pfad, [string]$Muster, [int]$Max = 25) {
    $treffer = @()
    if (-not (Test-Path -LiteralPath $Pfad)) { return $treffer }
    $nr = 0
    foreach ($z in (Get-Content -LiteralPath $Pfad -Encoding UTF8 -ErrorAction SilentlyContinue)) {
        $nr++
        if ($z -match $Muster) {
            $treffer += ("  Zeile {0}: {1}" -f $nr, $z.Trim())
            if ($treffer.Count -ge $Max) { break }
        }
    }
    return $treffer
}

Zeile "MauerWerk - automatische Pruefung (Audit-Fragen 2, 3, 4, 5, 6, 14)"
Zeile ("Datum       : " + (Get-Date -Format "yyyy-MM-dd HH:mm:ss"))
Zeile ("Projektroot : " + $Root)
Zeile ("Rechner     : " + $env:COMPUTERNAME + " / Benutzer: " + $env:USERNAME)

# --- Git (nur lesend) ----------------------------------------------------------
Kopf "GIT (nur Status, keine Aenderungen)"
$gitExe = Get-Command git -ErrorAction SilentlyContinue
if ($gitExe) {
    Push-Location $Root
    try {
        $zweig = (& git rev-parse --abbrev-ref HEAD 2>$null | Select-Object -First 1)
        Zeile ("Zweig: " + $zweig)
        $status = @(& git status --short 2>$null)
        Zeile ("Geaenderte/neue Dateien (git status --short): " + @($status).Count)
        foreach ($s in ($status | Select-Object -First 30)) { Zeile ("  " + $s) }
        if (@($status).Count -gt 30) { Zeile ("  ... (" + (@($status).Count - 30) + " weitere)") }
        $tracked = @(& git ls-files 2>$null)
        $sensibel = @($tracked | Where-Object { $_ -match '(?i)(\.jks$|\.keystore$|key\.properties$|local\.properties$)' })
        Zeile ("Sensible Dateien im Git getrackt (jks/keystore/key.properties/local.properties): " + @($sensibel).Count)
        foreach ($s in $sensibel) { Zeile ("  ACHTUNG GETRACKT: " + $s) }
    } finally { Pop-Location }
} else {
    Zeile "git nicht gefunden (kein Git im PATH) - Abschnitt uebersprungen."
}

# --- SDK / Build-Grunddaten -----------------------------------------------------
Kopf "BUILD-GRUNDLAGEN (app\build.gradle.kts)"
$buildGradle = Join-Path $Root "app\build.gradle.kts"
foreach ($t in (FindeZeilen $buildGradle 'minSdk|targetSdk|compileSdk|versionCode|versionName|namespace|JavaVersion' 20)) { Zeile $t }
Zeile "Dependencies (implementation/testImplementation-Zeilen):"
foreach ($t in (FindeZeilen $buildGradle 'implementation\(|testImplementation\(|androidTestImplementation\(|debugImplementation\(' 40)) { Zeile $t }

# --- Frage 2: Signing & Versionierung ----------------------------------------
Kopf "FRAGE 2 - Signing & Versionierung"
Zeile "a) Keystore-Dateien im Projekt gesucht (nur Name/Groesse, keine Inhalte):"
$keystores = @(Get-ChildItem -LiteralPath $Root -Recurse -File -Force -ErrorAction SilentlyContinue |
    Where-Object { $_.Extension -in @('.jks', '.keystore') -and $_.FullName -notmatch '\\\.git\\' -and $_.FullName -notmatch '\\build\\' })
if ($keystores.Count -eq 0) {
    Zeile "  Keine .jks/.keystore gefunden."
} else {
    foreach ($k in $keystores) { Zeile ("  GEFUNDEN: " + $k.FullName + "  (" + $k.Length + " Byte, " + $k.LastWriteTime.ToString("yyyy-MM-dd") + ")") }
}
$keyProps = Join-Path $Root "key.properties"
Zeile ("key.properties im Root vorhanden: " + (JaNein (Test-Path -LiteralPath $keyProps)) + "  (Inhalte werden zur Sicherheit NICHT ausgegeben)")

Zeile ""
Zeile "b) signingConfig in app\build.gradle.kts:"
$sc = FindeZeilen $buildGradle 'signingConfig|storeFile|keyAlias' 10
if (@($sc).Count -eq 0) { Zeile "  Keine gefunden -> Signing laeuft nicht ueber diese Datei (ggf. nur lokal in Android Studio)." }
else { foreach ($t in $sc) { Zeile $t } }

Zeile ""
Zeile "c) mauerwerkVersionCode / mauerwerkVersionName:"
$gradlePropsProjekt = Join-Path $Root "gradle.properties"
$gradlePropsUser = Join-Path $env:USERPROFILE ".gradle\gradle.properties"
$gefundenVersion = $false
foreach ($gp in @($gradlePropsProjekt, $gradlePropsUser)) {
    Zeile ("  Datei: " + $gp + "  vorhanden: " + (JaNein (Test-Path -LiteralPath $gp)))
    foreach ($t in (FindeZeilen $gp '^\s*mauerwerkVersion(Code|Name)\s*=' 5)) {
        Zeile ("    " + $t.Trim()); $gefundenVersion = $true
    }
}
$wfDir = Join-Path $Root ".github\workflows"
$wfDateien = @()
if (Test-Path -LiteralPath $wfDir) { $wfDateien = Get-ChildItem -LiteralPath $wfDir -File }
foreach ($wf in $wfDateien) {
    $treffer = FindeZeilen $wf.FullName 'mauerwerkVersion|signing|keystore|keyAlias|secrets\.' 15
    if (@($treffer).Count -gt 0) {
        Zeile ("  Workflow " + $wf.Name + ":")
        foreach ($t in $treffer) { Zeile ("   " + $t.Trim()) }
    }
}
if (-not $gefundenVersion) {
    Zeile "  => In keiner der beiden gradle.properties gesetzt. Ohne Uebergabe per Kommandozeile/CI"
    Zeile "     faellt versionCode auf 1 zurueck (Logik in app\build.gradle.kts)."
}
Zeile ""
Zeile "d) GitHub-Secret-NAMEN, die der Workflow referenziert (Werte nie sichtbar):"
$secretNamen = @()
foreach ($wf in $wfDateien) {
    $txt = LeseText $wf.FullName
    if ($txt) {
        foreach ($m in [regex]::Matches($txt, 'secrets\.([A-Za-z0-9_\-]+)')) { $secretNamen += $m.Groups[1].Value }
    }
}
$secretNamen = @($secretNamen | Sort-Object -Unique)
if ($secretNamen.Count -eq 0) { Zeile "  Keine secrets.*-Verweise im Workflow gefunden." }
else { foreach ($n in $secretNamen) { Zeile ("  secrets." + $n) } }
Zeile "  (Ob diese Secrets in GitHub auch angelegt sind, sieht man nur unter:"
Zeile "   Repo > Settings > Secrets and variables > Actions - dort nur die Namen pruefen.)"

# --- Frage 3: Asset ------------------------------------------------------------
Kopf "FRAGE 3 - assets\KS-Formate.svg"
$assetPfad = Join-Path $Root "app\src\main\assets\KS-Formate.svg"
Zeile ("Datei vorhanden: " + (JaNein (Test-Path -LiteralPath $assetPfad)))
if (Test-Path -LiteralPath $assetPfad) {
    $asset = Get-Item -LiteralPath $assetPfad
    Zeile ("Groesse: " + $asset.Length + " Byte, zuletzt geaendert: " + $asset.LastWriteTime.ToString("yyyy-MM-dd HH:mm"))
    $assetText = LeseText $assetPfad
    if ($assetText) {
        $vb = [regex]::Match($assetText, 'viewBox\s*=\s*"([^"]+)"')
        if ($vb.Success) { Zeile ("viewBox: " + $vb.Groups[1].Value) }
        $gruppen = [regex]::Matches($assetText, 'id\s*=\s*"(brick-[^"]+)"')
        if ($gruppen.Count -gt 0) {
            Zeile "Steinformate in der SVG (id brick-*):"
            foreach ($g in $gruppen) { Zeile ("  " + $g.Groups[1].Value) }
        }
        # Zahlen-Texte der SVG als erkennbare Texte (z. B. >240<)
        $zahlen = @()
        foreach ($m in [regex]::Matches($assetText, '>\s*(\d{2,3})\s*<')) { $zahlen += $m.Groups[1].Value }
        $zahlen = @($zahlen | Select-Object -Unique)
        if ($zahlen.Count -gt 0) { Zeile ("Zahlen-Texte in der SVG: " + ($zahlen -join ", ")) }
    }
}
$assetsOrdner = Join-Path $Root "app\src\main\assets"
if (Test-Path -LiteralPath $assetsOrdner) {
    Zeile "Inhalte von app\src\main\assets:"
    foreach ($f in (Get-ChildItem -LiteralPath $assetsOrdner -File)) {
        Zeile ("  " + $f.Name + "  (" + $f.Length + " Byte)")
    }
} else {
    Zeile "Ordner app\src\main\assets existiert nicht."
}

# --- Frage 4: check_resources ---------------------------------------------------
Kopf "FRAGE 4 - tools\check_resources.py (CI-Stringpruefung)"
$checkPfad = Join-Path $Root "tools\check_resources.py"
Zeile ("tools\check_resources.py vorhanden: " + (JaNein (Test-Path -LiteralPath $checkPfad)))
if (Test-Path -LiteralPath $checkPfad) {
    $cf = Get-Item -LiteralPath $checkPfad
    Zeile ("Groesse: " + $cf.Length + " Byte, zuletzt geaendert: " + $cf.LastWriteTime.ToString("yyyy-MM-dd HH:mm"))
}
foreach ($wf in $wfDateien) {
    foreach ($t in (FindeZeilen $wf.FullName 'check_resources' 5)) {
        Zeile ("Workflow " + $wf.Name + ": " + $t.Trim())
    }
}
Zeile "Hinweis: Ob der CI-Schritt laeuft, sieht man zusaetzlich in GitHub > Actions (Schritt 'Check string placeholders')."

# --- Frage 5: Baseline Profiles ---------------------------------------------------
Kopf "FRAGE 5 - Baseline Profiles"
$settingsPfad = Join-Path $Root "settings.gradle.kts"
Zeile "settings.gradle.kts (include-Zeilen):"
foreach ($t in (FindeZeilen $settingsPfad 'include\(' 10)) { Zeile $t }
$baselineModule = @(Get-ChildItem -LiteralPath $Root -Directory -Recurse -Force -ErrorAction SilentlyContinue |
    Where-Object { $_.Name -match 'baseline' -and $_.FullName -notmatch '\\\.git\\' -and $_.FullName -notmatch '\\build\\' })
Zeile ("Ordner mit 'baseline' im Namen: " + @($baselineModule).Count)
foreach ($b in $baselineModule) { Zeile ("  " + $b.FullName) }
$dmDateien = @(Get-ChildItem -LiteralPath $Root -Recurse -File -Filter *.dm -ErrorAction SilentlyContinue)
Zeile (".dm-Dateien (generierte Baseline-Profile, Build-Artefakte): " + @($dmDateien).Count)
foreach ($d in ($dmDateien | Select-Object -First 10)) { Zeile ("  " + $d.FullName + " (" + $d.Length + " Byte)") }
Zeile "Suche nach BaselineProfileRule in app/src und settings (ohne Build-/Duplikat-Ordner):"
$suchpfade = @((Join-Path $Root "app\src"), $settingsPfad)
$bpTreffer = 0
foreach ($sp in $suchpfade) {
    if (Test-Path -LiteralPath $sp) {
        $hits = Get-ChildItem -LiteralPath $sp -Recurse -File -Include *.kt,*.kts -ErrorAction SilentlyContinue |
            Select-String -Pattern 'BaselineProfileRule|baselineprofile' -ErrorAction SilentlyContinue
        foreach ($h in @($hits)) {
            $bpTreffer++
            if ($bpTreffer -le 10) { Zeile ("  " + $h.Path + ":" + $h.LineNumber + ": " + $h.Line.Trim()) }
        }
    }
}
Zeile ("Treffer gesamt: " + $bpTreffer + "  (0 = keine kuratierten Profile im Quellcode)")

# --- Frage 6: Datenschutz-Artefakte ----------------------------------------------
Kopf "FRAGE 6 - Datenschutz-/Store-Artefakte (PRIVACY, fastlane, ...)"
$artefakte = @(Get-ChildItem -LiteralPath $Root -Recurse -Force -ErrorAction SilentlyContinue |
    Where-Object { $_.FullName -notmatch '\\\.git\\' -and $_.FullName -notmatch '\\build\\' -and
                   ($_.Name -match '(?i)privacy|datenschutz|fastlane') })
Zeile ("Dateien/Ordner mit privacy/datenschutz/fastlane im Namen: " + @($artefakte).Count)
foreach ($a in $artefakte) { Zeile ("  " + $a.FullName) }
if (@($artefakte).Count -eq 0) { Zeile "  => Keine solchen Artefakte im Projektordner gefunden." }

# --- Frage 14: Lint ----------------------------------------------------------------
Kopf "FRAGE 14 - Lint-Stand"
$lintReport = Join-Path $Root "app\build\reports\lint-results-debug.html"
Zeile ("Lint-HTML-Report vorhanden: " + (JaNein (Test-Path -LiteralPath $lintReport)))
if (Test-Path -LiteralPath $lintReport) {
    $lr = Get-Item -LiteralPath $lintReport
    Zeile ("  Pfad: " + $lr.FullName)
    Zeile ("  Groesse: " + $lr.Length + " Byte, zuletzt geaendert: " + $lr.LastWriteTime.ToString("yyyy-MM-dd HH:mm"))
    Zeile "  (Report im Browser oeffnen - zaehlt Fehler/Warnungen je Regel.)"
}
foreach ($wf in $wfDateien) {
    foreach ($t in (FindeZeilen $wf.FullName 'lint' 5)) { Zeile ("Workflow " + $wf.Name + ": " + $t.Trim()) }
}
if ($RunLint) {
    Zeile ""
    Zeile "Fuehre jetzt frisch aus: gradlew :app:lint (kann einige Minuten dauern) ..."
    Push-Location $Root
    try {
        & .\gradlew.bat :app:lint 2>&1 | ForEach-Object { Zeile ("  " + $_) }
        Zeile ("ExitCode von Gradle: " + $LASTEXITCODE)
    } catch {
        Zeile ("Lint-Aufruf fehlgeschlagen: " + $_.Exception.Message)
    } finally { Pop-Location }
    if (Test-Path -LiteralPath $lintReport) {
        $lr2 = Get-Item -LiteralPath $lintReport
        Zeile ("Report danach: " + $lr2.LastWriteTime.ToString("yyyy-MM-dd HH:mm") + " Uhr, " + $lr2.Length + " Byte")
    }
} else {
    Zeile "Hinweis: Ohne -RunLint wurde kein neuer Lint-Lauf gestartet (nur vorhandener Report geprueft)."
}

# --- Abschluss -----------------------------------------------------------------------
Zeile ""
Zeile ("=" * 78)
Zeile "ENDE der automatischen Pruefung. Diese Datei wurde zusaetzlich als Textdatei gespeichert."
$ausgabePfad = Join-Path $Root "MauerWerk-Pruefung-automatisch.txt"
$berichtText = ($Bericht -join "`r`n") + "`r`n"
[System.IO.File]::WriteAllText($ausgabePfad, $berichtText, $utf8Bom)
Write-Host ""
Write-Host ("Gespeichert: " + $ausgabePfad) -ForegroundColor Cyan
Write-Host "Diese Datei kann direkt an die KI uebermittelt werden (siehe Script 03)."
exit 0
