param([switch]$Install,[ValidateSet('zh-CN','en')][string]$Language='zh-CN',[switch]$SkipNativeBuild)
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
. (Join-Path $PSScriptRoot 'android-jvm-tools.ps1')
if(-not $SkipNativeBuild){ & (Join-Path $PSScriptRoot 'build-remote.ps1') -Platform Android }
$native = Join-Path $root '.local/remote-native/android'
if(-not(Test-Path "$native/lib/arm64-v8a/libcodelink_remote.so")){throw 'Missing Android remote library'}
$buildTools = Join-Path $root '.tools/android-sdk/build-tools/android-15'
$platform = Join-Path $root '.tools/android-sdk/platforms/android-35'
$source = Join-Path $root 'android/app/src/main'
if ($Language -eq 'en') {
    & python (Join-Path $PSScriptRoot 'localize-sources.py') generate
    if ($LASTEXITCODE -ne 0) { throw 'English translation validation failed' }
    $source = Join-Path $root '.local/localized/en/android/app/src/main'
}
$stage = New-AndroidBuildStage "app-$Language"
$generated = Join-Path $stage 'generated'
$classes = Join-Path $stage 'classes'
$dex = Join-Path $stage 'dex'
$classJar = Join-Path $stage 'classes.jar'
$keystore = Join-Path $root '.local/CodeLink.debug.keystore'
$unsigned = Join-Path $stage 'unsigned.apk'
$aligned = Join-Path $stage 'aligned.apk'
$output = Join-Path $root "dist/CodeLink-Android-$Language.apk"
$androidJar = Join-Path $platform 'android.jar'
$zxing = Join-Path $root '.tools/zxing-core.jar'
$remoteNotices = Join-Path $root 'licenses/remote-third-party.txt'
$aapt = Join-Path $buildTools 'aapt.exe'
$d8 = Join-Path $buildTools 'd8.bat'
$jar = (Get-Command jar).Source
$zipalign = Join-Path $buildTools 'zipalign.exe'
$apksigner = Join-Path $buildTools 'apksigner.bat'

foreach ($file in @($androidJar, $zxing, $aapt, $d8, $zipalign, $apksigner, $remoteNotices)) {
    if (-not (Test-Path -LiteralPath $file)) { throw "Missing Android build input: $file" }
}
foreach ($directory in @($generated, $classes, $dex, (Split-Path -Parent $output))) {
    New-Item -ItemType Directory -Force -Path $directory | Out-Null
}

function Invoke-Native([string]$Executable, [string[]]$Arguments) {
    & $Executable @Arguments
    if ($LASTEXITCODE -ne 0) { throw "Command failed ($LASTEXITCODE): $Executable" }
}

$manifest = Join-Path $source 'AndroidManifest.xml'
$resources = Join-Path $source 'res'
$assets = Join-Path $source 'assets'
Invoke-Native $aapt @('package', '-f', '-m', '-J', $generated, '-M', $manifest, '-S', $resources, '-A', $assets, '-I', $androidJar, '-F', $unsigned)
Add-AndroidNotices $aapt $unsigned $stage
$sources = @(Get-ChildItem (Join-Path $source 'java') -Recurse -File | Where-Object { $_.Extension -in @('.kt', '.java') } | ForEach-Object FullName)
$sources += Join-Path $generated 'com/codelink/app/R.java'
Invoke-AndroidJvmCompile -Sources $sources -Classes $classes -Classpath @($androidJar, $zxing)
Invoke-Native 'python' @((Join-Path $PSScriptRoot 'check-android-jvm-api.py'), $classes, '--bridge')
Invoke-Native $jar @('--create', '--file', $classJar, '-C', $classes, '.')
Invoke-Native $d8 @('--lib', $androidJar, '--min-api', '28', '--output', $dex, $classJar, $zxing, $androidKotlinRuntime)
Add-AndroidDex $aapt $unsigned $dex
Push-Location $native
try { Invoke-Native $aapt @('add', '-f', $unsigned, 'lib/arm64-v8a/libcodelink_remote.so') }
finally { Pop-Location }
Invoke-Native $zipalign @('-f', '-P', '16', '4', $unsigned, $aligned)

if (-not (Test-Path -LiteralPath $keystore)) {
    $keytool = (Get-Command keytool).Source
    Invoke-Native $keytool @('-genkeypair', '-keystore', $keystore, '-storepass', 'codelinkdebug', '-keypass', 'codelinkdebug', '-alias', 'codelink', '-keyalg', 'RSA', '-keysize', '2048', '-validity', '10000', '-dname', 'CN=Code Link Debug')
}
Invoke-Native $apksigner @('sign', '--ks', $keystore, '--ks-key-alias', 'codelink', '--ks-pass', 'pass:codelinkdebug', '--key-pass', 'pass:codelinkdebug', '--out', $output, $aligned)
Invoke-Native $apksigner @('verify', '--verbose', '--print-certs', $output)
Invoke-Native $zipalign @('-c', '-P', '16', '4', $output)
Invoke-Native 'python' @((Join-Path $PSScriptRoot 'check-android-apk.py'), $output)

if ($Install) {
    $adb = Join-Path $root '.tools/platform-tools/adb.exe'
    $port = $null
    $candidates = if ($env:CODELINK_ADB_PORT) { @($env:CODELINK_ADB_PORT) } else {
        @('5037','5038') | Where-Object {
            $client = New-Object Net.Sockets.TcpClient
            try { $client.ConnectAsync('127.0.0.1', [int]$_).Wait(200) -and $client.Connected }
            catch { $false }
            finally { $client.Dispose() }
        }
    }
    if (@($candidates).Count -eq 0) { $candidates = @('5037') }
    foreach($candidate in $candidates) {
        $devices = & $adb -P $candidate devices -l
        if ($LASTEXITCODE -eq 0 -and ($devices | Where-Object { $_ -match '^\S+\s+device(?:\s|$)' })) { $port=$candidate;break }
    }
    if ($null -eq $port) { throw 'No authorized Android device on ADB port 5038 or 5037' }
    Invoke-Native $adb @('-P', $port, '-d', 'install', '-r', $output)
}
Write-Output "APK: $output"
