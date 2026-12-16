# Shared by application, JNI probe and JVM behavior tests. Runtime dependencies
# are deliberately separate from the compiler's own dependency graph.
$androidJvmRoot = Split-Path -Parent $PSScriptRoot
$androidKotlinHome = Join-Path $androidJvmRoot '.tools/kotlin-2.0.21'
$androidKotlinRuntime = Join-Path $androidKotlinHome 'lib/kotlin-stdlib.jar'

function Invoke-AndroidTool([string]$Executable, [string[]]$Arguments) {
    & $Executable @Arguments
    if ($LASTEXITCODE -ne 0) { throw "Command failed ($LASTEXITCODE): $Executable" }
}

function New-AndroidBuildStage([string]$Name) {
    # A new stage also prevents renamed Java sources leaving stale classes/DEX.
    $stage = Join-Path $androidJvmRoot ('.local/kotlin-migration/builds/' + $Name + '/' + [guid]::NewGuid().ToString('N'))
    New-Item -ItemType Directory -Force $stage | Out-Null
    return $stage
}

function Write-AndroidArguments([string]$Path, [string[]]$Arguments) {
    $lines = $Arguments | ForEach-Object { '"' + $_.Replace('\', '/').Replace('"', '\"') + '"' }
    [IO.File]::WriteAllLines($Path, $lines, (New-Object Text.UTF8Encoding($false)))
}

function Invoke-AndroidJvmClass {
    param([string[]]$Classpath, [string]$MainClass, [string[]]$Arguments = @())
    # Windows Java launchers can also lose Unicode passed directly in -cp.
    # A classpath JAR keeps launcher arguments ASCII; manifest URLs encode all
    # Unicode paths, including directory entries, without copying the classes.
    $relative = '.local/kotlin-migration/launchers/' + [guid]::NewGuid().ToString('N')
    $directory = Join-Path (Get-Location).ProviderPath $relative
    New-Item -ItemType Directory -Force $directory | Out-Null
    $urls = foreach ($entry in $Classpath) {
        $resolved = (Resolve-Path -LiteralPath $entry).ProviderPath
        if (Test-Path -LiteralPath $resolved -PathType Container) { $resolved = $resolved.TrimEnd('\', '/') + '/' }
        ([Uri]$resolved).AbsoluteUri
    }
    $line = 'Class-Path: ' + ($urls -join ' ')
    $lines = @('Manifest-Version: 1.0')
    while ($line.Length -gt 70) { $lines += $line.Substring(0, 70); $line = ' ' + $line.Substring(70) }
    $lines += $line
    $bytes = [Text.Encoding]::ASCII.GetBytes(($lines -join "`r`n") + "`r`n`r`n")
    Add-Type -AssemblyName System.IO.Compression
    $stream = [IO.File]::Create((Join-Path $directory 'classpath.jar'))
    $archive = New-Object IO.Compression.ZipArchive($stream, [IO.Compression.ZipArchiveMode]::Create)
    try {
        $manifest = $archive.CreateEntry('META-INF/MANIFEST.MF').Open()
        try { $manifest.Write($bytes, 0, $bytes.Length) }
        finally { $manifest.Dispose() }
    } finally { $archive.Dispose(); $stream.Dispose() }
    Invoke-AndroidTool 'java' (@('-cp', "$relative/classpath.jar", $MainClass) + $Arguments)
}

function Invoke-AndroidJvmCompile {
    param([string[]]$Sources, [string]$Classes, [string[]]$Classpath = @())
    if (-not (Test-Path -LiteralPath $androidKotlinRuntime)) {
        throw 'Missing pinned Kotlin compiler/runtime. Run python scripts/setup-tools.py'
    }
    New-Item -ItemType Directory -Force $Classes | Out-Null
    if (@(Get-ChildItem -LiteralPath $Classes -Force).Count -ne 0) { throw "Classes directory must be empty: $Classes" }
    $kotlin = @($Sources | Where-Object { $_ -like '*.kt' })
    $javaSources = @($Sources | Where-Object { $_ -like '*.java' })
    $compilePath = @($Classes, $androidKotlinRuntime) + $Classpath
    $cp = $compilePath -join [IO.Path]::PathSeparator
    $stage = Split-Path -Parent $Classes
    if ($kotlin.Count -gt 0) {
        $arguments = @('-no-stdlib', '-no-reflect', '-Xjdk-release=8', '-Xlambdas=class', '-classpath', $cp, '-d', $Classes) + $Sources
        $response = Join-Path $stage 'kotlinc.args'
        Write-AndroidArguments $response $arguments
        # Keep the launcher argument ASCII. Java's Windows launcher can replace
        # non-ASCII characters in @file paths on an English system locale.
        # Source/output paths remain UTF-8 inside the compiler response file.
        Push-Location $stage
        try { Invoke-AndroidTool 'java' @('-Xmx1g', '-cp', "$androidKotlinHome/lib/*", 'org.jetbrains.kotlin.cli.jvm.K2JVMCompiler', '@kotlinc.args') }
        finally { Pop-Location }
    }
    if ($javaSources.Count -gt 0) {
        $arguments = @('-encoding', 'UTF-8', '-Xlint:-options', '--release', '8', '-classpath', $cp, '-d', $Classes) + $javaSources
        $response = Join-Path $stage 'javac.args'
        Write-AndroidArguments $response $arguments
        Push-Location $stage
        try { Invoke-AndroidTool 'javac' @('@javac.args') }
        finally { Pop-Location }
    }
}

function Add-AndroidDex([string]$Aapt, [string]$Apk, [string]$DexDirectory) {
    $files = @(Get-ChildItem -LiteralPath $DexDirectory -Filter 'classes*.dex' | Sort-Object Name | ForEach-Object Name)
    if ($files.Count -eq 0) { throw 'D8 produced no classes*.dex' }
    Push-Location $DexDirectory
    try { Invoke-AndroidTool $Aapt (@('add', '-f', $Apk) + $files) }
    finally { Pop-Location }
}

function Add-AndroidNotices([string]$Aapt, [string]$Apk, [string]$Stage) {
    $directory = Join-Path $Stage 'notices'
    New-Item -ItemType Directory -Force "$directory/assets/licenses" | Out-Null
    $entries = @()
    foreach ($name in @('remote-third-party.txt', 'Kotlin.txt', 'Kotlin-NOTICE.txt')) {
        Copy-Item -LiteralPath (Join-Path $androidJvmRoot "licenses/$name") -Destination "$directory/assets/licenses/$name"
        $entries += "assets/licenses/$name"
    }
    Push-Location $directory
    try { Invoke-AndroidTool $Aapt (@('add', '-f', $Apk) + $entries) }
    finally { Pop-Location }
}
