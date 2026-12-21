#Requires -Version 5.1
<#
.SYNOPSIS
  MauerWerk: Sammelt die fuer die KI benoetigten Dateien in EINER Textdatei
  (wie der bisherige Gesamtquellcode-Export, aber gezielt und ohne Dubletten).

.DESCRIPTION
  Profil "Wichtig" (Standard, Schritt fuer Schritt):
    Build-Dateien, Manifest, Theme-Dateien, Backup-Regeln, Workflow,
    tools\check_resources.py, assets\KS-Formate.svg, keepRules,
    plus die Ergebnisdatei von Script 02, falls vorhanden.

  Profil "Alle":
    Zusaetzlich alle Textdateien unter app\src\main, app\src\test,
    app\src\androidTest sowie Gradle-/Workflow-Dateien im Root.
    Der Duplikat-Ordner Pruefung_Quellcode wird NICHT mitgesammelt.

  Sicherheit:
    - Niemals gesammelt: *.jks, *.keystore, key.properties, local.properties
      und alle Binaerdateien (Endungen s. $BinaerEndungen).
    - In den gesammelten Kopien werden Zeilen mit Passwort/Secret/Key-Werten
      in Konfigurationsdateien (.properties/.yml/.yaml/.toml/.kts) redaktiert.
    - Dateien groesser als 2 MB werden uebersprungen und im Bericht genannt.
    - Das Projekt wird nicht veraendert; geschrieben wird nur die Ergebnisdatei.

.PARAMETER Profile
  Wichtig (Standard) oder Alle.

.PARAMETER ProjectRoot
  Projektordner. Standard: Ordner dieses Scripts.

.PARAMETER OutputPath
  Ziel-Textdatei. Standard: <Projektroot>\MauerWerk_fuer_KI_<Profil>.txt

.EXAMPLE
  .\03_Dateien-fuer-KI-sammeln.ps1
.EXAMPLE
  .\03_Dateien-fuer-KI-sammeln.ps1 -Profile Alle

.NOTES
  Windows PowerShell 5.1+. Ergebnis ist UTF-8-Text zum Hochladen in den Chat.
#>
[CmdletBinding()]
param(
    [ValidateSet("Wichtig", "Alle")]
    [string]$Profile = "Wichtig",
    [string]$ProjectRoot = "",
    [string]$OutputPath = ""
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

if (-not $OutputPath) {
    $OutputPath = Join-Path $Root ("MauerWerk_fuer_KI_" + $Profile + ".txt")
}

$utf8Bom = New-Object System.Text.UTF8Encoding($true)
$MaxBytes = 2MB

$BinaerEndungen = @('.apk','.aab','.jks','.keystore','.so','.dll','.exe','.zip','.jar','.class',
    '.png','.jpg','.jpeg','.gif','.webp','.ico','.ttf','.otf','.woff','.woff2','.mp3','.mp4',
    '.pdf','.db','.sqlite','.dm','.keystore','.p12','.pem','.der')

function IstGesperrt {
    param([string]$Relativ)
    $name = Split-Path -Leaf $Relativ
    if ($name -in @('local.properties','key.properties')) { return $true }
    $ext = [System.IO.Path]::GetExtension($Relativ).ToLowerInvariant()
    if ($ext -in @('.jks','.keystore','.p12','.pem','.der')) { return $true }
    return $false
}

function RedaktiereZeile {
    param([string]$Zeile, [string]$Relativ)
    $ext = [System.IO.Path]::GetExtension($Relativ).ToLowerInvariant()
    if ($ext -in @('.properties','.yml','.yaml','.toml','.kts','.gradle')) {
        if ($Zeile -match '(?i)(password|passwd|secret|api[_-]?key|access[_-]?token|keystore\.password|storePassword|keyPassword)\s*[:=]') {
            return ($Zeile -replace '(?i)((password|passwd|secret|api[_-]?key|access[_-]?token|keystore\.password|storePassword|keyPassword)\s*[:=]\s*).*$', '${1}***REDAKTION***')
        }
    }
    return $Zeile
}

function LeseDateiAlsText {
    param([string]$Pfad)
    $bytes = [System.IO.File]::ReadAllBytes($Pfad)
    # Binaer-Heuristik: NUL-Bytes -> als binaer behandeln
    foreach ($b in $bytes) { if ($b -eq 0) { return $null } }
    return [System.Text.Encoding]::UTF8.GetString($bytes)
}

# --- Dateiliste zusammenstellen --------------------------------------------------
$dateien = New-Object System.Collections.Generic.List[string]
$gesehen = @{}

function FuegeHinzu([string]$Relativ) {
    $rel = $Relativ -replace '/', '\'
    $key = $rel.ToLowerInvariant()
    if ($script:gesehen.ContainsKey($key)) { return }
    $script:gesehen[$key] = $true
    [void]$script:dateien.Add($rel)
}

if ($Profile -eq "Wichtig") {
    $wichtig = @(
        "app\build.gradle.kts",
        "build.gradle.kts",
        "settings.gradle.kts",
        "gradle.properties",
        "gradle\libs.versions.toml",
        "gradle\wrapper\gradle-wrapper.properties",
        "app\src\main\AndroidManifest.xml",
        "app\src\main\assets\KS-Formate.svg",
        "app\src\main\keepRules\rules.keep",
        "app\src\main\java\de\bauhaupt\mauerwerk\ui\theme\Color.kt",
        "app\src\main\java\de\bauhaupt\mauerwerk\ui\theme\Theme.kt",
        "app\src\main\java\de\bauhaupt\mauerwerk\ui\theme\Type.kt",
        "app\src\main\res\values\themes.xml",
        "app\src\main\res\values\colors.xml",
        "app\src\main\res\xml\backup_rules.xml",
        "app\src\main\res\xml\data_extraction_rules.xml",
        "app\src\main\res\xml\file_paths.xml",
        "app\src\main\res\xml\locale_config.xml",
        ".github\workflows\android.yml",
        "tools\check_resources.py",
        "MauerWerk-Pruefung-automatisch.txt"
    )
    foreach ($w in $wichtig) { FuegeHinzu $w }
} else {
    foreach ($w in @(
        "app\build.gradle.kts","build.gradle.kts","settings.gradle.kts","gradle.properties",
        "gradle\libs.versions.toml","gradle\wrapper\gradle-wrapper.properties", ".gitignore",
        "MauerWerk-Pruefung-automatisch.txt"
    )) { FuegeHinzu $w }

    $textEndungen = @('.kt','.kts','.xml','.svg','.json','.md','.yml','.yaml','.toml','.properties','.txt','.py','.keep')
    $wurzelOrdner = @(
        (Join-Path $Root "app\src\main"),
        (Join-Path $Root "app\src\test"),
        (Join-Path $Root "app\src\androidTest"),
        (Join-Path $Root ".github"),
        (Join-Path $Root "tools")
    )
    foreach ($ordner in $wurzelOrdner) {
        if (-not (Test-Path -LiteralPath $ordner)) { continue }
        foreach ($f in (Get-ChildItem -LiteralPath $ordner -Recurse -File -Force -ErrorAction SilentlyContinue)) {
            if ($f.FullName -match '\\Pruefung_Quellcode\\') { continue }
            $ext = $f.Extension.ToLowerInvariant()
            if ($ext -notin $textEndungen) { continue }
            $rel = $f.FullName.Substring($Root.Length).TrimStart('\')
            FuegeHinzu $rel
        }
    }
}

# --- Sammeln ----------------------------------------------------------------------
$sb = New-Object System.Text.StringBuilder
[void]$sb.AppendLine("MauerWerk - Dateien fuer KI-Uebermittlung (Script 03)")
[void]$sb.AppendLine(("Profil: " + $Profile))
[void]$sb.AppendLine(("Erstellt: " + (Get-Date -Format "yyyy-MM-dd HH:mm:ss")))
[void]$sb.AppendLine(("Projektroot: " + $Root))
[void]$sb.AppendLine("Hinweise:")
[void]$sb.AppendLine(" - Binaerdateien, Keystores, key.properties und local.properties werden NIE gesammelt.")
[void]$sb.AppendLine(" - Passwort-/Secret-Werte in Konfigurationsdateien sind redaktiert.")
[void]$sb.AppendLine(" - Der Duplikat-Ordner Pruefung_Quellcode wird nicht mitgesammelt.")
[void]$sb.AppendLine("")

$anzahlDateien = 0
$anzahlFehlend = 0
$anzahlUebersprungen = 0
$fehlende = @()
$uebersprungene = @()

foreach ($rel in $dateien) {
    $voll = Join-Path $Root $rel
    $trenn = "=" * 80
    if (IstGesperrt $rel) {
        [void]$sb.AppendLine($trenn)
        [void]$sb.AppendLine(("DATEI (aus Sicherheitsgruenden NICHT enthalten): " + $rel))
        [void]$sb.AppendLine($trenn)
        [void]$sb.AppendLine("")
        $anzahlUebersprungen++
        $uebersprungene += ($rel + " (gesperrt)")
        continue
    }
    if (-not (Test-Path -LiteralPath $voll)) {
        [void]$sb.AppendLine($trenn)
        [void]$sb.AppendLine(("DATEI FEHLT: " + $rel))
        [void]$sb.AppendLine($trenn)
        [void]$sb.AppendLine("")
        $anzahlFehlend++
        $fehlende += $rel
        continue
    }
    $item = Get-Item -LiteralPath $voll -Force
    if ($item.Length -gt $MaxBytes) {
        [void]$sb.AppendLine($trenn)
        [void]$sb.AppendLine(("DATEI ZU GROSS (>2MB), NICHT ENTHALTEN: " + $rel + " (" + $item.Length + " Byte)"))
        [void]$sb.AppendLine($trenn)
        [void]$sb.AppendLine("")
        $anzahlUebersprungen++
        $uebersprungene += ($rel + " (zu gross)")
        continue
    }
    $ext = $item.Extension.ToLowerInvariant()
    if ($ext -in $BinaerEndungen) {
        [void]$sb.AppendLine($trenn)
        [void]$sb.AppendLine(("DATEI (Binaer), NICHT ENTHALTEN: " + $rel))
        [void]$sb.AppendLine($trenn)
        [void]$sb.AppendLine("")
        $anzahlUebersprungen++
        $uebersprungene += ($rel + " (binaer)")
        continue
    }
    $inhalt = LeseDateiAlsText $voll
    if ($null -eq $inhalt) {
        [void]$sb.AppendLine($trenn)
        [void]$sb.AppendLine(("DATEI (Binaer erkannt), NICHT ENTHALTEN: " + $rel))
        [void]$sb.AppendLine($trenn)
        [void]$sb.AppendLine("")
        $anzahlUebersprungen++
        $uebersprungene += ($rel + " (binaer erkannt)")
        continue
    }
    [void]$sb.AppendLine($trenn)
    [void]$sb.AppendLine(("DATEI: " + $rel + "  (" + $item.Length + " Byte)"))
    [void]$sb.AppendLine($trenn)
    foreach ($zeile in ($inhalt -split "`r`n|`n")) {
        [void]$sb.AppendLine((RedaktiereZeile $zeile $rel))
    }
    [void]$sb.AppendLine("")
    $anzahlDateien++
}

[void]$sb.AppendLine(("=" * 80))
[void]$sb.AppendLine("ZUSAMMENFASSUNG")
[void]$sb.AppendLine(("=" * 80))
[void]$sb.AppendLine(("Enthaltene Dateien     : " + $anzahlDateien))
[void]$sb.AppendLine(("Fehlende Dateien       : " + $anzahlFehlend))
foreach ($f in $fehlende) { [void]$sb.AppendLine(("  FEHLT: " + $f)) }
[void]$sb.AppendLine(("Nicht enthalten        : " + $anzahlUebersprungen))
foreach ($u in $uebersprungene) { [void]$sb.AppendLine(("  NICHT ENTHALTEN: " + $u)) }
[void]$sb.AppendLine("")
[void]$sb.AppendLine("Dateiverzeichnis app\\src\\main\\assets (falls vorhanden):")
$assetsOrdner = Join-Path $Root "app\src\main\assets"
if (Test-Path -LiteralPath $assetsOrdner) {
    foreach ($f in (Get-ChildItem -LiteralPath $assetsOrdner -File -Force)) {
        [void]$sb.AppendLine(("  " + $f.Name + " (" + $f.Length + " Byte)"))
    }
} else {
    [void]$sb.AppendLine("  (Ordner assets existiert nicht)")
}

[System.IO.File]::WriteAllText($OutputPath, $sb.ToString(), $utf8Bom)

Write-Host ""
Write-Host ("Gesammelt: {0} Dateien, {1} fehlend, {2} nicht enthalten." -f $anzahlDateien, $anzahlFehlend, $anzahlUebersprungen) -ForegroundColor Cyan
Write-Host ("Ergebnisdatei: " + $OutputPath) -ForegroundColor Green
Write-Host "Bitte diese eine Textdatei in den Chat hochladen."
exit 0
