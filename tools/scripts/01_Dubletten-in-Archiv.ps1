#Requires -Version 5.1
<#
.SYNOPSIS
  MauerWerk: Dubletten/Altlasten aus dem Projektroot in ein Archiv AUSSERHALB
  des Projekts verschieben (Standard, reversibel) oder auf Wunsch hart loeschen.

.DESCRIPTION
  Betroffene Ziele (relativ zum Projektroot, je Datei/Ordner):
    - Pruefung_Quellcode\                                  (alte Vollkopie des Projekts)
    - window_dump.xml                                     (Root-Artefakt)
    - Quellcode_Komplett_KT_XML_KTS.txt                   (interner Export)
    - files in app\release\ mit output-metadata.json / mapping.txt (Build-Artefakte)
    - optionale Zusatzliste in $ExtraZiele unten

  Sicherheit:
    - Ohne -Execute wird NICHTS veraendert (nur Anzeige + Groessen).
    - Mit -Execute fragt das Script um Bestaetigung (JO loeschen-verschieben:
      Eingabe "JA" erforderlich), ausser mit -Force.
    - Standardaktion ist VERSCHIEBEN in ein Archiv neben dem Projektordner,
      nicht Loeschen. Hartes Loeschen nur mit -HardDelete.
    - Es werden ausschliesslich die gelisteten Ziele angefasst. app\src,
      app\build.gradle.kts usw. sind nie Ziele. Symlinks/Junctions werden
      uebersprungen.
    - Das Script verweigert die Arbeit, wenn der Zielordner nicht wie ein
      MauerWerk-Projektroot aussieht (app\build.gradle.kts + settings.gradle.kts).

.PARAMETER Execute
  Fuehrt die Aktion wirklich aus. Ohne diesen Schalter: nur Vorschau.

.PARAMETER HardDelete
  Loescht die Ziele unwiderruflich statt sie ins Archiv zu verschieben.
  Erfordert Eingabe von LOESCHEN an der Rueckfrage.

.PARAMETER Force
  Unterdrueckt die Rueckfrage (nur fuer erfahrene Anwender).

.PARAMETER IncludeReleaseFolder
  Nimmt zusaetzlich den kompletten Ordner app\release auf (Build-Artefakte,
  inkl. ggf. vorhandener unsignierter APKs). Ohne diesen Schalter werden aus
  app\release nur output-metadata.json und mapping.txt behandelt.

.PARAMETER ProjectRoot
  Projektordner. Standard: Ordner, in dem dieses Script liegt
  (bitte Script in D:\Android-Studio\AndroidStudioProjects\MauerWerk\ ablegen).

.PARAMETER ArchiveRoot
  Ziel-Archivordner. Standard: <Elternordner des Projektroots>\MauerWerk-Dubletten-Archiv-<Zeitstempel>

.EXAMPLE
  .\01_Dubletten-in-Archiv.ps1
  Zeigt nur die Vorschau.

.EXAMPLE
  .\01_Dubletten-in-Archiv.ps1 -Execute
  Verschiebt die Ziele nach Rueckfrage ins Archiv.

.EXAMPLE
  .\01_Dubletten-in-Archiv.ps1 -Execute -HardDelete
  Loescht die Ziele unwiderruflich nach Rueckfrage.

.NOTES
  Windows PowerShell 5.1+. Keine Administratorrechte noetig.
#>
[CmdletBinding()]
param(
    [switch]$Execute,
    [switch]$HardDelete,
    [switch]$Force,
    [switch]$IncludeReleaseFolder,
    [string]$ProjectRoot = "",
    [string]$ArchiveRoot = ""
)

$ErrorActionPreference = "Stop"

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
        $app = Join-Path $p "app\build.gradle.kts"
        $set = Join-Path $p "settings.gradle.kts"
        if ((Test-Path -LiteralPath $app) -and (Test-Path -LiteralPath $set)) {
            return (Resolve-Path -LiteralPath $p).Path
        }
    }
    return $null
}

function Get-RelativPfad {
    param([string]$Basis, [string]$Pfad)
    $b = (Resolve-Path -LiteralPath $Basis).Path.TrimEnd('\') + '\'
    $voll = (Resolve-Path -LiteralPath $Pfad).Path
    if ($voll.StartsWith($b, [System.StringComparison]::OrdinalIgnoreCase)) {
        return $voll.Substring($b.Length)
    }
    return $voll
}

function Get-OrdnerStatistik {
    param([string]$Pfad)
    $item = Get-Item -LiteralPath $Pfad -Force
    if (-not $item.PSIsContainer) {
        return @{ Dateien = 1; Groesse = [int64]$item.Length }
    }
    $dateien = Get-ChildItem -LiteralPath $Pfad -Recurse -File -Force -ErrorAction SilentlyContinue
    $summe = [int64]0
    foreach ($d in $dateien) { $summe += [int64]$d.Length }
    return @{ Dateien = @($dateien).Count; Groesse = $summe }
}

function Format-Groesse {
    param([int64]$Bytes)
    if ($Bytes -ge 1MB) { return "{0:N2} MB" -f ($Bytes / 1MB) }
    if ($Bytes -ge 1KB) { return "{0:N1} KB" -f ($Bytes / 1KB) }
    return "$Bytes Byte"
}

# --- Projektroot ermitteln und pruefen -------------------------------------
$Root = Resolve-ProjectRoot -Wunsch $ProjectRoot
if (-not $Root) {
    Write-Host ""
    Write-Host "FEHLER: Kein MauerWerk-Projektroot gefunden." -ForegroundColor Red
    Write-Host "Bitte dieses Script in den Projektordner legen:"
    Write-Host "  D:\Android-Studio\AndroidStudioProjects\MauerWerk\"
    Write-Host "oder mit -ProjectRoot <Pfad> starten."
    exit 2
}

# Optional erweiterbare Zusatzziele (relativ). Standard: leer.
$ExtraZiele = @(
    # "app\src\main\res\values\alteKopie.xml"
)

$Ziele = @(
    "Pruefung_Quellcode",
    "window_dump.xml",
    "Quellcode_Komplett_KT_XML_KTS.txt",
    "app\release\output-metadata.json",
    "app\release\mapping.txt"
)
if ($IncludeReleaseFolder) { $Ziele += "app\release" }
$Ziele += $ExtraZiele

# Archivziel bestimmen
if (-not $ArchiveRoot) {
    $eltern = Split-Path -Parent $Root
    $zeit = Get-Date -Format "yyyyMMdd-HHmmss"
    $ArchiveRoot = Join-Path $eltern ("MauerWerk-Dubletten-Archiv-" + $zeit)
}

Write-Host ""
Write-Host "MauerWerk - Dubletten in Archiv verschieben" -ForegroundColor Cyan
Write-Host ("Projektroot : " + $Root)
Write-Host ("Archivziel  : " + $ArchiveRoot)
Write-Host ("Modus       : " + $(if ($HardDelete) { "HART LOESCHEN" } elseif ($Execute) { "INS ARCHIV VERSCHIEBEN" } else { "NUR VORSCHAU (Dry-Run)" }))
Write-Host ""

# --- Ziele einsammeln --------------------------------------------------------
$gefunden = @()
$gesamtDateien = 0
[long]$gesamtGroesse = 0
foreach ($rel in $Ziele) {
    $voll = Join-Path $Root $rel
    if (-not (Test-Path -LiteralPath $voll)) {
        Write-Host ("  [fehlt, wird uebersprungen] " + $rel) -ForegroundColor DarkGray
        continue
    }
    $item = Get-Item -LiteralPath $voll -Force
    if ($item.Attributes -band [System.IO.FileAttributes]::ReparsePoint) {
        Write-Host ("  [WARNUNG: Link/Junction - wird aus Sicherheitsgruenden uebersprungen] " + $rel) -ForegroundColor Yellow
        continue
    }
    $realRel = Get-RelativPfad -Basis $Root -Pfad $voll
    $stat = Get-OrdnerStatistik -Pfad $voll
    $gesamtDateien += [int]$stat.Dateien
    $gesamtGroesse += [int64]$stat.Groesse
    $gefunden += [pscustomobject]@{
        Relativ = $realRel
        Voll    = (Resolve-Path -LiteralPath $voll).Path
        IstOrdner = [bool]$item.PSIsContainer
        Dateien = [int]$stat.Dateien
        Groesse = [int64]$stat.Groesse
    }
    Write-Host ("  [gefunden] {0}  ({1} Dateien, {2})" -f $realRel, $stat.Dateien, (Format-Groesse ([int64]$stat.Groesse)))
}

Write-Host ""
if ($gefunden.Count -eq 0) {
    Write-Host "Keine Ziele gefunden. Es ist nichts zu tun." -ForegroundColor Green
    exit 0
}
Write-Host ("Gesamt: {0} Ziele, {1} Dateien, {2}" -f $gefunden.Count, $gesamtDateien, (Format-Groesse $gesamtGroesse))
Write-Host ""

if (-not $Execute) {
    Write-Host "VORSCHAU beendet - es wurde nichts veraendert." -ForegroundColor Yellow
    Write-Host "Zum Ausfuehren:  .\01_Dubletten-in-Archiv.ps1 -Execute"
    Write-Host "Hart loeschen:   .\01_Dubletten-in-Archiv.ps1 -Execute -HardDelete"
    exit 0
}

# --- Rueckfrage ---------------------------------------------------------------
if (-not $Force) {
    if ($HardDelete) {
        Write-Host "WARNUNG: Die Ziele werden UNWIDERRUFLICH geloescht!" -ForegroundColor Red
        $antwort = Read-Host "Zum Loeschen bitte LOESCHEN eingeben"
        if ($antwort -ne "LOESCHEN") { Write-Host "Abgebrochen. Es wurde nichts veraendert."; exit 0 }
    } else {
        $antwort = Read-Host "Ziele in das Archiv verschieben? (JA eingeben zum Fortfahren)"
        if ($antwort -ne "JA") { Write-Host "Abgebrochen. Es wurde nichts veraendert."; exit 0 }
    }
}

# --- Ausfuehren ----------------------------------------------------------------
$protokoll = @()
$protokoll += ("MauerWerk Dubletten-Aktion - " + (Get-Date -Format "yyyy-MM-dd HH:mm:ss"))
$protokoll += ("Projektroot: " + $Root)
$protokoll += ("Modus: " + $(if ($HardDelete) { "HART LOESCHEN" } else { "INS ARCHIV: " + $ArchiveRoot }))
$protokoll += ""

if (-not $HardDelete) {
    if (-not (Test-Path -LiteralPath $ArchiveRoot)) {
        New-Item -ItemType Directory -Path $ArchiveRoot -Force | Out-Null
    }
}

$fehler = 0
foreach ($z in $gefunden) {
    try {
        if ($HardDelete) {
            Remove-Item -LiteralPath $z.Voll -Recurse -Force
            $zeile = "[geloescht] " + $z.Relativ
            Write-Host $zeile -ForegroundColor Yellow
        } else {
            $zielPfad = Join-Path $ArchiveRoot $z.Relativ
            $zielOrdner = Split-Path -Parent $zielPfad
            if (-not (Test-Path -LiteralPath $zielOrdner)) {
                New-Item -ItemType Directory -Path $zielOrdner -Force | Out-Null
            }
            if (Test-Path -LiteralPath $zielPfad) {
                $zielPfad = $zielPfad + ".konflikt-" + (Get-Date -Format "HHmmss")
            }
            Move-Item -LiteralPath $z.Voll -Destination $zielPfad -Force
            $zeile = "[archiviert] " + $z.Relativ + "  ->  " + $zielPfad
            Write-Host $zeile -ForegroundColor Green
        }
        $protokoll += $zeile
    } catch {
        $fehler++
        $zeile = "[FEHLER] " + $z.Relativ + " : " + $_.Exception.Message
        Write-Host $zeile -ForegroundColor Red
        $protokoll += $zeile
    }
}
$protokoll += ""
$protokoll += ("Ergebnis: {0} erfolgreich, {1} Fehler." -f ($gefunden.Count - $fehler), $fehler)

if (-not $HardDelete) {
    $logPfad = Join-Path $ArchiveRoot "Protokoll.txt"
    $protokoll | Out-File -LiteralPath $logPfad -Encoding utf8
    Write-Host ""
    Write-Host ("Archiv: " + $ArchiveRoot) -ForegroundColor Cyan
    Write-Host ("Protokoll: " + $logPfad)
} else {
    $logPfad = Join-Path $Root "Dubletten-Loeschprotokoll.txt"
    $protokoll | Out-File -LiteralPath $logPfad -Encoding utf8
    Write-Host ""
    Write-Host ("Protokoll: " + $logPfad)
}

Write-Host ""
Write-Host "Naechste Schritte:"
Write-Host "  1) In Android Studio: Build > Clean Project (optional, raeumt Artefakte auf)"
Write-Host "  2) Git-Status pruefen (geloeschte/verschobene Dateien werden angezeigt)"
Write-Host "  3) Diese Aenderung als eigenen Commit speichern, getrennt von Code-Aenderungen"
if ($fehler -gt 0) { exit 1 }
exit 0
