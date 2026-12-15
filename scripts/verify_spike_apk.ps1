<#
 Spike 8.0 - verifikasi APK (JALANKAN DI PC; belum pernah dijalankan di sandbox ini).
 Pemakaian:  .\scripts\verify_spike_apk.ps1 -Apk app\build\outputs\apk\debug\app-debug.apk [-BaselineApk <apk v0.8.1>] [-BuildTools <folder build-tools>] [-Ndk <folder NDK>]
 Keluaran: ABI di lib/, native-code (badging), izin INTERNET, zipalign 16 KB, align segmen LOAD ELF.
#>
param(
  [Parameter(Mandatory=$true)][string]$Apk,
  [string]$BaselineApk,
  [string]$BuildTools = "$env:ANDROID_HOME\build-tools\35.0.0",
  [string]$Ndk = "$env:ANDROID_HOME\ndk\27.3.13750724"
)
$ErrorActionPreference = "Continue"
Add-Type -AssemblyName System.IO.Compression.FileSystem
function Show-Libs($path, $label) {
  Write-Host "== lib/ di $label ($path)"
  $z = [IO.Compression.ZipFile]::OpenRead((Resolve-Path $path))
  try { $z.Entries | Where-Object { $_.FullName -like 'lib/*' } | ForEach-Object { "{0,10}  {1}" -f $_.Length, $_.FullName } } finally { $z.Dispose() }
}
if ($BaselineApk) { Show-Libs $BaselineApk "BASELINE"; & "$BuildTools\aapt2.exe" dump badging $BaselineApk | Select-String "native-code" }
Show-Libs $Apk "SPIKE"
& "$BuildTools\aapt2.exe" dump badging $Apk | Select-String "native-code|uses-permission"
$perm = & "$BuildTools\aapt2.exe" dump permissions $Apk
if ($perm -match "INTERNET") { Write-Host "GAGAL: INTERNET ada" -ForegroundColor Red } else { Write-Host "OK: tanpa INTERNET" }
Write-Host "== zipalign 16 KB"
& "$BuildTools\zipalign.exe" -c -P 16 -v 4 $Apk | Select-String "lib/|Verification"
Write-Host "== segmen LOAD ELF (arm64) - harus align 2**14"
$tmp = Join-Path $env:TEMP "spike_elf"; Remove-Item $tmp -Recurse -Force -ErrorAction SilentlyContinue; New-Item -ItemType Directory $tmp | Out-Null
[IO.Compression.ZipFile]::ExtractToDirectory((Resolve-Path $Apk), $tmp)
$objdump = Get-ChildItem "$Ndk\toolchains\llvm\prebuilt\*\bin\llvm-objdump.exe" | Select-Object -First 1
Get-ChildItem "$tmp\lib" -Recurse -Filter *.so | ForEach-Object {
  Write-Host $_.FullName.Replace($tmp,'')
  & $objdump.FullName -p $_.FullName | Select-String "LOAD"
}
