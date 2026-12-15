# Verifikasi APK rilis Localify (Windows PowerShell). Contoh:
#   .\scripts\verify_apk.ps1 -Apk app\build\outputs\apk\release\app-release.apk
# Butuh ANDROID_HOME (atau ANDROID_SDK_ROOT) berisi build-tools (apksigner, aapt2).
param([Parameter(Mandatory = $true)][string]$Apk)

$sdk = if ($env:ANDROID_HOME) { $env:ANDROID_HOME } else { $env:ANDROID_SDK_ROOT }
if (-not $sdk) { Write-Error "Set ANDROID_HOME atau ANDROID_SDK_ROOT"; exit 1 }
$bt = Get-ChildItem "$sdk\build-tools" | Sort-Object Name -Descending | Select-Object -First 1
$apksigner = Join-Path $bt.FullName "apksigner.bat"
$aapt2 = Join-Path $bt.FullName "aapt2.exe"
if (-not (Test-Path $Apk)) { Write-Error "APK tidak ditemukan: $Apk"; exit 1 }
$failed = $false

Write-Host "== Ukuran ==" ; "{0:N1} MB" -f ((Get-Item $Apk).Length / 1MB)

Write-Host "== Tanda tangan ==" 
& $apksigner verify --verbose --print-certs $Apk
if ($LASTEXITCODE -ne 0) { Write-Host "GAGAL: tanda tangan tidak valid / APK unsigned"; $failed = $true }

Write-Host "== Badging ==" 
$badging = & $aapt2 dump badging $Apk
$badging | Select-String "^package:|sdkVersion|targetSdkVersion|application-label:'"

Write-Host "== Permission ==" 
$perms = $badging | Select-String "^uses-permission"
$perms
if ($perms -match "android.permission.INTERNET") { Write-Host "GAGAL: permission INTERNET ada (Localify harus offline)"; $failed = $true }

Write-Host "== Debuggable? =="
if ($badging -match "application-debuggable") { Write-Host "GAGAL: APK debuggable"; $failed = $true } else { Write-Host "OK: tidak debuggable" }

if ($failed) { Write-Host "`nHASIL: ADA YANG GAGAL"; exit 1 } else { Write-Host "`nHASIL: LOLOS pemeriksaan otomatis (uji fungsional tetap manual, lihat TEST_PLAN.md)" }
