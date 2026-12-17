$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot 'android-jvm-tools.ps1')
$stage = New-AndroidBuildStage ('jvm-tests with spaces ' + [char]0x4E2D + [char]0x6587)
$source = Join-Path $androidJvmRoot 'android/app/src/main/java/com/codelink/app'
$sources = @()
foreach ($name in @('ReminderState', 'OutputCache', 'WorkspaceStats', 'SessionCatalog', 'UiMessages', 'ConnectionPolicy')) {
    $files = @(Get-ChildItem -LiteralPath $source | Where-Object { $_.BaseName -eq $name -and $_.Extension -in @('.kt', '.java') })
    if ($files.Count -ne 1) { throw "Expected exactly one implementation of $name" }
    $sources += $files[0].FullName
}
$sources += Get-ChildItem (Join-Path $androidJvmRoot 'android/tests') -Recurse -File | Where-Object { $_.Extension -in @('.java', '.kt') } | ForEach-Object FullName
$json = Join-Path $androidJvmRoot '.tools/json-test.jar'
if (-not (Test-Path -LiteralPath $json)) { throw 'Run python scripts/setup-tools.py for the JVM JSON test dependency' }
Invoke-AndroidJvmCompile -Sources $sources -Classes "$stage/classes" -Classpath @($json)
$cp = @("$stage/classes", $androidKotlinRuntime, $json)
Push-Location $androidJvmRoot
try {
    foreach ($test in @('ReminderStateTest', 'OutputCacheTest', 'WorkspaceStatsTest', 'MigrationCompatibilityTest', 'SessionCatalogTest', 'JvmInteropTest', 'UiMessagesTest', 'ConnectionPolicyTest')) {
        Invoke-AndroidJvmClass -Classpath $cp -MainClass "com.codelink.app.$test"
    }
} finally { Pop-Location }
Invoke-AndroidTool 'python' @((Join-Path $PSScriptRoot 'localize-sources.py'), 'generate')
$localized = Join-Path $androidJvmRoot '.local/localized/en/android/app/src/main/java/com/codelink/app/UiMessages.kt'
$messageTest = Join-Path $androidJvmRoot 'android/tests/UiMessagesTest.java'
$englishStage = New-AndroidBuildStage 'jvm-messages-en'
Invoke-AndroidJvmCompile -Sources @($localized, $messageTest) -Classes "$englishStage/classes"
Invoke-AndroidJvmClass -Classpath @("$englishStage/classes", $androidKotlinRuntime) -MainClass 'com.codelink.app.UiMessagesTest' -Arguments @('en')
Write-Output "JVM behavior and mixed compilation passed: $stage"
