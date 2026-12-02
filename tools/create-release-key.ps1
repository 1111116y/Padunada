# Membuat kunci tanda tangan rilis Padunada dan mendaftarkannya di local.properties (tidak masuk git).
#
#   powershell -ExecutionPolicy Bypass -File tools\create-release-key.ps1
#
# Kata sandi diketik langsung oleh Anda (tidak tampil di layar). SIMPAN kunci (.jks) dan kata sandinya di
# tempat aman + cadangan: tanpa kunci yang sama, versi aplikasi berikutnya tidak bisa memperbarui yang lama.

param(
    [string]$KeystorePath = (Join-Path $env:USERPROFILE ".padunada\padunada-release.jks"),
    [string]$Alias = "padunada",
    [string]$Keytool = "D:\android studio\jbr\bin\keytool.exe"
)

$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
$localProps = Join-Path $root "local.properties"

if (-not (Test-Path $Keytool)) { $Keytool = "keytool" }
if (Test-Path $KeystorePath) {
    Write-Host "Kunci sudah ada di $KeystorePath - tidak ditimpa." -ForegroundColor Yellow
    exit 1
}

function Read-Plain([string]$prompt) {
    $secure = Read-Host -Prompt $prompt -AsSecureString
    $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
    try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) } finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
}

$pass = Read-Plain "Kata sandi kunci (minimal 6 karakter)"
$again = Read-Plain "Ulangi kata sandi"
if ($pass.Length -lt 6 -or $pass -ne $again) { Write-Host "Kata sandi tidak cocok atau terlalu pendek." -ForegroundColor Red; exit 1 }
$name = Read-Host "Nama pemilik / tim (untuk sertifikat, mis. Tim Padunada)"
if ([string]::IsNullOrWhiteSpace($name)) { $name = "Padunada" }

New-Item -ItemType Directory -Force (Split-Path -Parent $KeystorePath) | Out-Null
& $Keytool -genkeypair -v -keystore $KeystorePath -alias $Alias -keyalg RSA -keysize 4096 -validity 10000 `
    -storepass $pass -keypass $pass -dname "CN=$name, O=Padunada, C=ID" | Out-Null
if ($LASTEXITCODE -ne 0) { Write-Host "keytool gagal." -ForegroundColor Red; exit 1 }

# Tulis/ganti baris padunada.release.* di local.properties.
$lines = @()
if (Test-Path $localProps) { $lines = Get-Content $localProps | Where-Object { $_ -notmatch '^padunada\.release\.' } }
$storeFile = $KeystorePath -replace '\\', '/'
$lines += "padunada.release.storeFile=$storeFile"
$lines += "padunada.release.storePassword=$pass"
$lines += "padunada.release.keyAlias=$Alias"
$lines += "padunada.release.keyPassword=$pass"
Set-Content -Path $localProps -Value $lines -Encoding utf8

Write-Host "Kunci rilis dibuat: $KeystorePath" -ForegroundColor Green
Write-Host "local.properties diperbarui. Build rilis sekarang memakai kunci ini (gradlew assembleRelease)."
Write-Host "PENTING: cadangkan file .jks dan kata sandinya. Jangan masukkan ke git."
