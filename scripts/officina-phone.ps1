# Installs a signed build over the one on the phone and takes pictures of the demo workshop.
# It never uninstalls, never clears data and sends nothing. Usage: .\officina-phone.ps1 -Build 88 -Sha256 <from the release message>
param([Parameter(Mandatory)][int]$Build, [Parameter(Mandatory)][string]$Sha256, [string]$Out = "$env:TEMP\officina-$Build")
$ErrorActionPreference = 'Stop'; $app = 'in.karthik.sitepulse'
$adb = (Get-Command adb -ErrorAction SilentlyContinue).Source; if (-not $adb) { $adb = "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" }
New-Item -ItemType Directory -Force $Out | Out-Null; $apk = "$Out\app-release.apk"
if (@(& $adb devices | Select-String "`tdevice$").Count -ne 1) { throw 'Connect exactly one phone, unlock it and allow USB debugging.' }
Invoke-WebRequest "https://github.com/Premkumar8/SitePulse/releases/download/build-$Build/app-release.apk" -OutFile $apk
if ((Get-FileHash $apk -Algorithm SHA256).Hash -ne $Sha256) { throw 'The file is not the tested one. Nothing was installed.' }
'Before: ' + (& $adb shell dumpsys package $app | Select-String 'versionName|firstInstallTime' | ForEach-Object { $_.ToString().Trim() })
& $adb install -r $apk
'After: ' + (& $adb shell dumpsys package $app | Select-String 'versionName|firstInstallTime' | ForEach-Object { $_.ToString().Trim() })
& $adb logcat -c; & $adb shell am start -W -n "$app/.MainActivity" | Out-Null
Write-Host 'Now go through docs/officina/CHECKLIST-TELEFONO.md on the phone. Press Enter after each page you want a picture of, and type q to finish.'
$n = 0; while ((Read-Host) -ne 'q') { $n++; & $adb shell screencap -p /data/local/tmp/officina.png; & $adb pull /data/local/tmp/officina.png "$Out\page-$n.png" | Out-Null; "page-$n.png" }
& $adb shell rm -f /data/local/tmp/officina.png
if (& $adb logcat -d | Select-String 'FATAL EXCEPTION' -Context 0, 3 | Select-String $app) { 'FAIL the app crashed' } else { 'PASS no crash in the system log' }
"Pictures: $Out"
