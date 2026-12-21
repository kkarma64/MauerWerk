[CmdletBinding()]
param(
    # Universell: Ohne Angabe wird der Ordner verwendet, in dem
    # dieses Skript liegt ($PSScriptRoot) - also der Projektstamm,
    # in den Batch + Skript kopiert wurden. Kein fester Projektname.
    [Parameter(Position = 0)]
    [string]$ProjectRoot,

    [Parameter(Position = 1)]
    [string]$OutputZip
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

    # ZIP-Ziel: Standardmaessig im uebergeordneten Ordner des Projekts,
    # z. B. D:\Android-Studio\AndroidStudioProjects\<Projekt>_Sicherung_<Datum>.zip
    $defaultZipName = "${projectName}_Sicherung_${stamp}.zip"
    if ([string]::IsNullOrWhiteSpace($OutputZip)) {
        $parent = Split-Path -Parent $ProjectRoot
        if ([string]::IsNullOrWhiteSpace($parent)) { $parent = (Get-Location).Path }
        $OutputZip = Join-Path $parent $defaultZipName
    } else {
        $OutputZip = [Environment]::ExpandEnvironmentVariables($OutputZip.Trim().Trim([char]34))
        # Falls ein Ordner statt einer Datei uebergeben wurde: Standardnamen darin ablegen.
        if (Test-Path -LiteralPath $OutputZip -PathType Container) {
            $OutputZip = Join-Path $OutputZip $defaultZipName
        } else {
            $OutputZip = [IO.Path]::GetFullPath($OutputZip)
        }
    }

    # Never create the archive inside the source project.
    $projectPrefix = $ProjectRoot.TrimEnd([char[]]@('\','/')) + [IO.Path]::DirectorySeparatorChar
    if ($OutputZip.StartsWith($projectPrefix, [StringComparison]::OrdinalIgnoreCase) -or
        $OutputZip.Equals($ProjectRoot, [StringComparison]::OrdinalIgnoreCase)) {
        throw 'Das ZIP muss ausserhalb des Projektordners gespeichert werden.'
    }

    $excludedDirectories = @(
        '.git', '.gradle', '.idea', '.kotlin', '.cxx', '.externalNativeBuild',
        'build', 'outputs', 'captures'
    )
    $excludedFiles = @(
        'local.properties', 'key.properties', 'secrets.properties',
        '*.jks', '*.keystore', '*.p12', '*.pfx', '*.pem', '*.key'
    )

    $stage = Join-Path ([IO.Path]::GetTempPath()) ('AndroidProjekt_Sicherung_' + [guid]::NewGuid().ToString('N'))
    try {
        New-Item -ItemType Directory -Path $stage -Force | Out-Null
        $allFiles = Get-ChildItem -LiteralPath $ProjectRoot -File -Recurse -Force
        $included = New-Object System.Collections.Generic.List[object]
        $excludedSensitive = New-Object System.Collections.Generic.List[string]

        foreach ($file in $allFiles) {
            $relative = $file.FullName.Substring($ProjectRoot.Length).TrimStart('\','/')
            $parts = $relative -split '[\\/]'
            if (@($parts | Where-Object { $excludedDirectories -contains $_ }).Count -gt 0) { continue }

            $isSensitive = $false
            foreach ($pattern in $excludedFiles) {
                if ($file.Name -like $pattern) { $isSensitive = $true; break }
            }
            if ($isSensitive) {
                $excludedSensitive.Add($relative)
                continue
            }
            $included.Add([pscustomobject]@{ File = $file; Relative = $relative })
        }

        if ($included.Count -eq 0) { throw 'Keine Projektdateien zum Sichern gefunden.' }
        foreach ($item in $included) {
            $destination = Join-Path $stage $item.Relative
            $directory = Split-Path -Parent $destination
            if (-not (Test-Path -LiteralPath $directory)) {
                New-Item -ItemType Directory -Path $directory -Force | Out-Null
            }
            Copy-Item -LiteralPath $item.File.FullName -Destination $destination
        }

        $manifest = @(
            "Projekt-Sicherung: $projectName",
            "Erstellt: $(Get-Date -Format 'yyyy-MM-dd HH:mm:ss zzz')",
            "Ursprung: $ProjectRoot",
            "Enthaltene Dateien: $($included.Count)",
            '',
            'Bewusst ausgelassen: Build-/Cache-Ordner (.git, .gradle, .idea, build, outputs usw.),',
            'maschinenlokale local.properties sowie potenziell geheime Signatur-/Schluesseldateien.',
            'Android SDK/Gradle-Caches sind nicht enthalten und werden bei Bedarf neu geladen.',
            '',
            'Ausgelassene potenziell geheime Dateien (falls vorhanden):'
        )
        if ($excludedSensitive.Count -gt 0) {
            $manifest += $excludedSensitive | ForEach-Object { " - $_" }
        } else {
            $manifest += ' - keine gefunden'
        }
        Set-Content -LiteralPath (Join-Path $stage 'BACKUP_INFO.txt') -Value $manifest -Encoding UTF8

        $parent = Split-Path -Parent $OutputZip
        if (-not (Test-Path -LiteralPath $parent)) { New-Item -ItemType Directory -Path $parent -Force | Out-Null }
        if (Test-Path -LiteralPath $OutputZip) { Remove-Item -LiteralPath $OutputZip -Force }
        Add-Type -AssemblyName System.IO.Compression.FileSystem
        [IO.Compression.ZipFile]::CreateFromDirectory($stage, $OutputZip, [IO.Compression.CompressionLevel]::Optimal, $false)

        $archive = [IO.Compression.ZipFile]::OpenRead($OutputZip)
        try {
            if ($archive.Entries.Count -lt ($included.Count + 1)) {
                throw "Das ZIP enthaelt zu wenige Eintraege ($($archive.Entries.Count)); erwartet mindestens $($included.Count + 1)."
            }
        } finally {
            $archive.Dispose()
        }

        Write-Host "Projekt-Sicherung erstellt: $OutputZip" -ForegroundColor Green
        Write-Host "Enthaltene Projektdateien: $($included.Count) (+ BACKUP_INFO.txt)"
        if ($excludedSensitive.Count -gt 0) {
            Write-Warning "Aus Sicherheitsgruenden ausgelassene Schluessel-/Signaturdateien: $($excludedSensitive.Count). Diese separat und sicher sichern."
        }
    }
    finally {
        if (Test-Path -LiteralPath $stage) { Remove-Item -LiteralPath $stage -Recurse -Force }
    }
}
catch {
    Write-Error $_
    exit 1
}
