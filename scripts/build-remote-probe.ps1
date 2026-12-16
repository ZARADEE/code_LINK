$ErrorActionPreference='Stop'
$root=Split-Path -Parent $PSScriptRoot
. (Join-Path $PSScriptRoot 'android-jvm-tools.ps1')
$tools=Join-Path $root '.tools/android-sdk/build-tools/android-15'
$androidJar=Join-Path $root '.tools/android-sdk/platforms/android-35/android.jar'
$stage=New-AndroidBuildStage 'probe'
New-Item -ItemType Directory -Force "$stage/classes","$stage/dex" | Out-Null
function Native([string]$Exe,[string[]]$Arguments){& $Exe @Arguments;if($LASTEXITCODE -ne 0){throw "Failed: $Exe"}}
Native "$tools/aapt.exe" @('package','-f','-M',"$root/native/remote/probe/android/AndroidManifest.xml",'-I',$androidJar,'-F',"$stage/unsigned.apk")
Add-AndroidNotices "$tools/aapt.exe" "$stage/unsigned.apk" $stage
$entry = @(Get-ChildItem "$root/android/app/src/main/java/com/codelink/app/RemoteNative.*" | Where-Object { $_.Extension -in @('.kt', '.java') })
if ($entry.Count -ne 1) { throw 'Expected exactly one RemoteNative implementation' }
Invoke-AndroidJvmCompile -Sources @("$root/native/remote/probe/android/ProbeActivity.java", $entry[0].FullName) -Classes "$stage/classes" -Classpath @($androidJar)
Native 'python' @("$PSScriptRoot/check-android-jvm-api.py", "$stage/classes")
Native 'jar' @('--create','--file',"$stage/classes.jar",'-C',"$stage/classes",'.')
Native "$tools/d8.bat" @('--lib',$androidJar,'--min-api','28','--output',"$stage/dex","$stage/classes.jar",$androidKotlinRuntime)
Add-AndroidDex "$tools/aapt.exe" "$stage/unsigned.apk" "$stage/dex"
Push-Location "$root/.local/remote-native/android"
try{Native "$tools/aapt.exe" @('add','-f',"$stage/unsigned.apk",'lib/arm64-v8a/libcodelink_remote.so')}finally{Pop-Location}
Native "$tools/zipalign.exe" @('-f','-P','16','4',"$stage/unsigned.apk","$stage/aligned.apk")
Native "$tools/apksigner.bat" @('sign','--ks',"$root/.local/CodeLink.debug.keystore",'--ks-key-alias','codelink','--ks-pass','pass:codelinkdebug','--key-pass','pass:codelinkdebug','--out',"$stage/probe.apk","$stage/aligned.apk")
Native "$tools/apksigner.bat" @('verify', '--verbose', "$stage/probe.apk")
Native "$tools/zipalign.exe" @('-c', '-P', '16', '4', "$stage/probe.apk")
Native 'python' @("$PSScriptRoot/check-android-apk.py", "$stage/probe.apk", '--probe')
New-Item -ItemType Directory -Force "$root/.local/remote-probe/android" | Out-Null
Copy-Item -Force "$stage/probe.apk" "$root/.local/remote-probe/android/probe.apk"
Write-Output "Probe APK: $stage/probe.apk"
