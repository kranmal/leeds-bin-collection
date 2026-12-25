# Builds and tests the app on Windows, then puts "Leeds Bin Collection.apk" here.
# Works in a short temporary folder, because Android builds fail on very long Windows paths.
param([string[]]$Tasks = @(':app:testDebugUnitTest', ':app:assembleRelease'), [string]$Work = "$env:TEMP\binday-build")
# Uses JAVA_HOME and ANDROID_HOME, or a jdk and sdk kept in an "android-tools" folder in your user folder.
$tools = "$env:USERPROFILE\android-tools"
if (Test-Path "$tools\jdk") { $env:JAVA_HOME = (Get-ChildItem "$tools\jdk" -Directory | Select-Object -First 1).FullName }
if (Test-Path "$tools\sdk") { $env:ANDROID_HOME = "$tools\sdk" }
robocopy $PSScriptRoot $Work /E /XD build .gradle .git /XF *.apk /NFL /NDL /NJH /NJS | Out-Null
Push-Location $Work
& .\gradlew.bat @Tasks --console=plain --no-daemon
$code = $LASTEXITCODE
Pop-Location
$apk = "$Work\app\build\outputs\apk\release\app-release.apk"
if ($code -eq 0 -and ($Tasks -match 'assembleRelease')) { Copy-Item $apk "$PSScriptRoot\Leeds Bin Collection.apk" -Force }
exit $code