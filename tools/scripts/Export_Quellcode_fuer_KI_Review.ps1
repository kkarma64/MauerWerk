[CmdletBinding()]
param(
    # Universell: Ohne Angabe wird der Ordner verwendet, in dem
    # dieses Skript liegt ($PSScriptRoot) - also der Projektstamm,
    # in den Batch + Skript kopiert wurden. Kein fester Projektname.
    [Parameter(Position = 0)]
    [string]$ProjectRoot,

    [Parameter(Position = 1)]
    [string]$OutputTxt
)

$ErrorActionPreference = 'Stop'

try {
    # Fallback 1: Skript-Ordner (Normalfall beim Doppelklick ueber die Batch)
    if ([string]::IsNullOrWhiteSpace($ProjectRoot)) {
        $ProjectRoot = $PSScriptRoot
    }
    # Fallback 2: Aktuelles Arbeitsverzeichnis
    if ([string]::IsNullOrWhiteSpace($ProjectRoot)) {
        $ProjectRoot = (Get-Location).Path
    }

    # Expand environment variables and remove quotes accidentally passed by a caller.
    $ProjectRoot = [Environment]::ExpandEnvironmentVariables($ProjectRoot.Trim().Trim([char]34))
    if (-not (Test-Path -LiteralPath $ProjectRoot -PathType Container)) {
        throw "Projektordner nicht gefunden oder ungueltiger Pfad: [$ProjectRoot]"
    }
    $ProjectRoot = (Get-Item -LiteralPath $ProjectRoot).FullName.TrimEnd([char[]]@('\','/'))
    if (-not (Test-Path -LiteralPath (Join-Path $ProjectRoot 'app') -PathType Container)) {
        throw "Der angegebene Ordner sieht nicht wie ein Android-Projektstamm aus (Ordner 'app' fehlt): $ProjectRoot. Bitte Batch + Skript direkt in den Projektstamm kopieren oder -ProjectRoot uebergeben."
    }

    $projectName = Split-Path -Leaf $ProjectRoot
    if ([string]::IsNullOrWhiteSpace($projectName)) {
        throw "Der Projektordner hat keinen gueltigen Namen: $ProjectRoot"
    }
    $stamp = Get-Date -Format 'yyyyMMdd_HHmmss'

    # TXT-Ziel: Standardmaessig im uebergeordneten Ordner des Projekts,
    # z. B. D:\Android-Studio\AndroidStudioProjects\<Projekt>_Gesamtquellcode_<Datum>.txt
    $defaultTxtName = "${projectName}_Gesamtquellcode_${stamp}.txt"
    if ([string]::IsNullOrWhiteSpace($OutputTxt)) {
        $parent = Split-Path -Parent $ProjectRoot
        if ([string]::IsNullOrWhiteSpace($parent)) { $parent = (Get-Location).Path }
        $OutputTxt = Join-Path $parent $defaultTxtName
    } else {
        $OutputTxt = [Environment]::ExpandEnvironmentVariables($OutputTxt.Trim().Trim([char]34))
        # Falls ein Ordner statt einer Datei uebergeben wurde: Standardnamen darin ablegen.
        if (Test-Path -LiteralPath $OutputTxt -PathType Container) {
            $OutputTxt = Join-Path $OutputTxt $defaultTxtName
        } else {
            $OutputTxt = [IO.Path]::GetFullPath($OutputTxt)
        }
    }

    # Bestehende Dateien niemals ueberschreiben (insbesondere keine Projektdateien).
    if (Test-Path -LiteralPath $OutputTxt) {
        throw "Die Zieldatei existiert bereits. Bitte einen anderen Namen waehlen: $OutputTxt"
    }

    # Ziel innerhalb des Projekts ist erlaubt, wird aber aus dem Export ausgeschlossen.
    $projectPrefix = $ProjectRoot.TrimEnd([char[]]@('\','/')) + [IO.Path]::DirectorySeparatorChar
    if ($OutputTxt.StartsWith($projectPrefix, [StringComparison]::OrdinalIgnoreCase)) {
        Write-Warning "Ziel-TXT liegt innerhalb des Projekts und wird aus dem Export ausgeschlossen: $OutputTxt"
    }

    # --- Auswahlregeln -------------------------------------------------------
    $excludedDirectories = @(
        '.git', '.gradle', '.idea', '.kotlin', '.cxx', '.externalNativeBuild',
        'build', 'outputs', 'captures', '.svn', 'node_modules'
    )

    # Sicherheitsrelevante / maschinenlokale / generierte Dateien: NIE exportieren.
    $excludedFileNames = @(
        'local.properties', 'key.properties', 'secrets.properties',
        'google-services.json', '.env', 'credentials.json', 'BACKUP_INFO.txt',
        'Backup_AndroidProjekt.bat', 'Backup_AndroidProjekt.ps1',
        'Export_Quellcode_fuer_KI_Review.bat', 'Export_Quellcode_fuer_KI_Review.ps1'
    )
    $excludedFilePatterns = @(
        '*.jks', '*.keystore', '*.p12', '*.pfx', '*.pem', '*.key',
        '*.env', '.env.*', '*.log', '*credential*', '*secret*',
        '*password*', '*service-account*.json', '*serviceaccount*.json',
        '*_Gesamtquellcode_*.txt', '*_Sicherung_*.txt', '*_KI_Review_*.txt'
    )

    # Textdateien, die fuer das Verstehen des Projekts relevant sind.
    $includeExtensions = @(
        '.kt', '.kts', '.java', '.xml', '.gradle', '.properties',
        '.md', '.json', '.toml', '.yml', '.yaml', '.pro', '.txt'
    )
    $includeFileNames = @(
        '.gitignore', 'README', 'README.md', 'README.txt',
        'LICENSE', 'LICENSE.md', 'LICENSE.txt',
        'settings.gradle', 'settings.gradle.kts',
        'build.gradle', 'build.gradle.kts', 'gradle.properties',
        'AndroidManifest.xml', 'proguard-rules.pro',
        'libs.versions.toml', 'gradle-wrapper.properties'
    )

    $maxFileSizeBytes = 1MB

    $allFiles = Get-ChildItem -LiteralPath $ProjectRoot -File -Recurse -Force
    $candidates = New-Object System.Collections.Generic.List[object]
    $excludedSensitive = New-Object System.Collections.Generic.List[string]
    $skippedLarge = New-Object System.Collections.Generic.List[string]
    $skippedBinary = New-Object System.Collections.Generic.List[string]

    foreach ($file in $allFiles) {
        $relative = $file.FullName.Substring($ProjectRoot.Length).TrimStart('\','/')
        $parts = $relative -split '[\\/]'
        if (@($parts | Where-Object { $excludedDirectories -contains $_ }).Count -gt 0) { continue }

        # Die Ziel-TXT selbst niemals mit exportieren.
        if ($file.FullName.Equals($OutputTxt, [StringComparison]::OrdinalIgnoreCase)) { continue }

        $isExcluded = $false
        if ($excludedFileNames -contains $file.Name) {
            $isExcluded = $true
        } else {
            foreach ($pattern in $excludedFilePatterns) {
                if ($file.Name -like $pattern) { $isExcluded = $true; break }
            }
        }
        if ($isExcluded) {
            $excludedSensitive.Add($relative)
            continue
        }

        $ext = $file.Extension.ToLowerInvariant()
        $isIncluded = ($includeExtensions -contains $ext) -or ($includeFileNames -contains $file.Name)
        if (-not $isIncluded) { continue }

        if ($file.Length -gt $maxFileSizeBytes) {
            $skippedLarge.Add("$relative ($([math]::Round($file.Length / 1MB, 2)) MB)")
            continue
        }

        # Sortier-Prioritaet: Build-/Projektkonfiguration zuerst, dann
        # Manifest, Kotlin/Java, XML-Ressourcen, Rest.
        $relLower = $relative.ToLowerInvariant().Replace('\','/')
        $priority = 5
        if ($relLower -match '^(readme|license|\.gitignore)') {
            $priority = 0
        } elseif ($relLower -in @('settings.gradle','settings.gradle.kts','build.gradle','build.gradle.kts','gradle.properties','gradle/libs.versions.toml','gradle/wrapper/gradle-wrapper.properties')) {
            $priority = 1
        } elseif ($relLower -in @('app/build.gradle','app/build.gradle.kts','app/src/main/androidmanifest.xml','app/proguard-rules.pro')) {
            $priority = 2
        } elseif ($ext -in @('.kt','.java','.kts')) {
            $priority = 3
        } elseif ($ext -eq '.xml') {
            $priority = 4
        }

        $candidates.Add([pscustomobject]@{
            File = $file
            Relative = $relative
            Extension = $ext
            Priority = $priority
        })
    }

    if ($candidates.Count -eq 0) { throw 'Keine relevanten Quell-/Konfigurationsdateien gefunden.' }

    # Inhalte einlesen, Binaerdateien (Null-Byte) ueberspringen.
    $entries = New-Object System.Collections.Generic.List[object]
    foreach ($item in $candidates) {
        try {
            $content = [IO.File]::ReadAllText($item.File.FullName, [Text.Encoding]::UTF8)
        } catch {
            $content = Get-Content -LiteralPath $item.File.FullName -Raw -Encoding UTF8 -ErrorAction Stop
        }
        if ($content.Contains([char]0)) {
            $skippedBinary.Add($item.Relative)
            continue
        }
        $lineCount = @($content -split "`n").Count
        $entries.Add([pscustomobject]@{
            File = $item.File
            Relative = $item.Relative
            Extension = $item.Extension
            Priority = $item.Priority
            Content = $content
            LineCount = $lineCount
        })
    }

    if ($entries.Count -eq 0) { throw 'Keine lesbaren Textdateien zum Exportieren gefunden.' }

    $entries = @($entries | Sort-Object -Property Priority, Relative)

    # --- TXT schreiben (UTF-8 mit BOM) ---------------------------------------
    $separator = '=' * 80
    $parent = Split-Path -Parent $OutputTxt
    if (-not (Test-Path -LiteralPath $parent)) { New-Item -ItemType Directory -Path $parent -Force | Out-Null }

    $writer = New-Object IO.StreamWriter($OutputTxt, $false, (New-Object Text.UTF8Encoding($true)))
    try {
        $writer.WriteLine($separator)
        $writer.WriteLine('GESAMT-QUELLCODE FUER KI-CODE-REVIEW (UTF-8)')
        $writer.WriteLine("Projekt: $projectName")
        $writer.WriteLine("Erstellt: $(Get-Date -Format 'yyyy-MM-dd HH:mm:ss zzz')")
        $writer.WriteLine("Ursprung: $ProjectRoot")
        $writer.WriteLine("Anzahl enthaltener Dateien: $($entries.Count)")
        $writer.WriteLine($separator)
        $writer.WriteLine('')
        $writer.WriteLine('INHALTSVERZEICHNIS')
        $writer.WriteLine('-------------------')
        $i = 1
        foreach ($e in $entries) {
            $writer.WriteLine(("{0,4}. {1}  ({2} Zeilen)" -f $i, $e.Relative, $e.LineCount))
            $i++
        }
        $writer.WriteLine('')
        $writer.WriteLine('HINWEISE FUER DIE KI-AUSWERTUNG')
        $writer.WriteLine('-------------------------------')
        $writer.WriteLine('- Die Reihenfolge ist nach Bedeutung sortiert: Projekt-/Build-Konfiguration,')
        $writer.WriteLine('  AndroidManifest, Kotlin/Java-Quellcode, XML-Ressourcen, Rest (Properties/JSON/MD).')
        $writer.WriteLine('- Pfade in den DATEI-Abschnitten sind vollstaendig (Laufwerk + Ordner + Dateiname).')
        $writer.WriteLine('- Binaerdateien (Bilder, Fonts, APKs, JARs, .so usw.) sind nicht enthalten.')
        $writer.WriteLine("- Ausgeschlossene Ordner: $($excludedDirectories -join ', ')")
        if ($excludedSensitive.Count -gt 0) {
            $writer.WriteLine('- Aus Sicherheitsgruenden ausgelassene Dateien:')
            foreach ($s in $excludedSensitive) { $writer.WriteLine("  - $s") }
        } else {
            $writer.WriteLine('- Aus Sicherheitsgruenden ausgelassene Dateien: keine gefunden')
        }
        if ($skippedLarge.Count -gt 0) {
            $writer.WriteLine('- Uebersprungene Dateien (groesser als 1 MB):')
            foreach ($s in $skippedLarge) { $writer.WriteLine("  - $s") }
        }
        if ($skippedBinary.Count -gt 0) {
            $writer.WriteLine('- Uebersprungene Binaerdateien:')
            foreach ($s in $skippedBinary) { $writer.WriteLine("  - $s") }
        }
        $writer.WriteLine('')

        foreach ($e in $entries) {
            $fullForward = $e.File.FullName.Replace('\','/')
            $writer.WriteLine($separator)
            $writer.WriteLine("DATEI: $fullForward")
            $writer.WriteLine($separator)
            $writer.Write($e.Content)
            if (-not $e.Content.EndsWith("`n")) { $writer.WriteLine('') }
            $writer.WriteLine('')
        }

        $writer.WriteLine($separator)
        $writer.WriteLine('ENDE DES GESAMT-QUELLCODE-EXPORTS')
        $writer.WriteLine("Anzahl enthaltener Dateien: $($entries.Count)")
        $writer.WriteLine($separator)
    }
    finally {
        $writer.Dispose()
    }

    Write-Host "Gesamtquellcode-Export erstellt: $OutputTxt" -ForegroundColor Green
    Write-Host "Enthaltene Dateien: $($entries.Count)"
    if ($excludedSensitive.Count -gt 0) {
        Write-Warning "Aus Sicherheitsgruenden ausgelassene Dateien: $($excludedSensitive.Count) (siehe Kopf der TXT-Datei)."
    }
}
catch {
    Write-Error $_
    exit 1
}
