[CmdletBinding()]
param(
    [ValidateSet('zh-CN', 'en')][string]$Language = 'zh-CN',
    [switch]$CheckOnly
)
$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot
try {
    $manifest = [xml](Get-Content -LiteralPath (Join-Path $projectRoot 'android\app\src\main\AndroidManifest.xml') -Raw)
    $version = $manifest.manifest.GetAttribute('versionName', 'http://schemas.android.com/apk/res/android')
    $releaseDir = Join-Path $projectRoot ('dist\releases\v' + $version)
    $archiveName = 'CodeLink-Windows-v' + $version + '-' + $Language + '.zip'
    $archive = Join-Path $releaseDir $archiveName
    $releaseUrl = 'https://github.com/ZARADEE/code_LINK/releases/download/v' + $version
    $installDir = Join-Path $projectRoot ('dist\windows\' + $Language)
    $localBuild = Join-Path $projectRoot $(if ($Language -eq 'en') { 'dist\desktop-en' } else { 'dist\desktop' })
    if ((Test-Path -LiteralPath (Join-Path $localBuild 'build-files.json')) -and
        (Test-Path -LiteralPath (Join-Path $localBuild 'CodeLink.exe'))) {
        $installDir = $localBuild
    }
    $executable = Join-Path $installDir 'CodeLink.exe'
    if (-not (Test-Path -LiteralPath $executable -PathType Leaf)) {
        if (-not (Test-Path -LiteralPath $archive -PathType Leaf)) {
            if ($CheckOnly) { throw "Windows release package is missing: $archive" }
            New-Item -ItemType Directory -Path $releaseDir -Force | Out-Null
            Write-Output "Downloading the official Code Link $version Windows package..."
            Invoke-WebRequest -UseBasicParsing -Uri ($releaseUrl + '/' + $archiveName) -OutFile ($archive + '.download')
            Move-Item -LiteralPath ($archive + '.download') -Destination $archive
        }
        $checksums = Join-Path $releaseDir 'SHA256SUMS.txt'
        if (-not (Test-Path -LiteralPath $checksums -PathType Leaf)) {
            if ($CheckOnly) { throw "Missing checksum file: $checksums" }
            Invoke-WebRequest -UseBasicParsing -Uri ($releaseUrl + '/SHA256SUMS.txt') -OutFile $checksums
        }
        $line = Get-Content -LiteralPath $checksums | Where-Object { $_ -match ('^[a-fA-F0-9]{64}\s+' + [regex]::Escape($archiveName) + '$') } | Select-Object -First 1
        if (-not $line) { throw "The checksum file does not list $archiveName" }
        $expected = ($line -split '\s+')[0]
        if ((Get-FileHash -LiteralPath $archive -Algorithm SHA256).Hash -ne $expected) { throw "Checksum mismatch: $archiveName" }
        New-Item -ItemType Directory -Path $installDir -Force | Out-Null
        Expand-Archive -LiteralPath $archive -DestinationPath $installDir
    }
    foreach ($name in @('CodeLink.exe', 'CodeLink.Host.exe', 'clink.exe', 'CodeLink.Core.dll', 'coreclr.dll', 'codelink_remote.dll', 'runtime.json')) {
        if (-not (Test-Path -LiteralPath (Join-Path $installDir $name) -PathType Leaf)) { throw "The application directory is incomplete; missing $name in $installDir" }
    }
    $actualVersion = (Get-Item -LiteralPath $executable).VersionInfo.ProductVersion -replace '\+.*$', ''
    if ($actualVersion -ne $version) { throw "Installed Windows version $actualVersion differs from repository version $version. Preserve the state directory before installing the matching release." }
    if ($CheckOnly) { Write-Output $executable; exit 0 }
    Start-Process -FilePath $executable -WorkingDirectory $installDir
    Write-Output "Code Link $version started: $executable"
} catch {
    Write-Error $_
    exit 1
}
