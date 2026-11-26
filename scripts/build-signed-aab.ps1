# Sestaví podepsaný release AAB, ověří podpis a porovná ho s původním upload certifikátem.
# Použití (z kořene projektu):  powershell -ExecutionPolicy Bypass -File scripts\build-signed-aab.ps1
# Hesla: buď keystore.properties (viz .example), nebo je skript vyžádá v okně (nikam se neukládají).

$ErrorActionPreference = 'Stop'
Set-Location (Split-Path $PSScriptRoot -Parent)

# SHA-256 upload certifikátu, kterým byl podepsán AAB versionCode 20 nahraný do Play Console.
$ExpectedSha256 = '33:03:8A:27:A9:5B:B6:C4:66:EB:19:78:FA:FB:92:98:E7:9E:EC:CD:47:12:C8:A5:A9:83:FF:73:DB:9B:DD:C7'

function ConvertFrom-Secure([Security.SecureString]$s) {
    $p = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($s)
    try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($p) } finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($p) }
}

$promptedForPasswords = $false
if (-not (Test-Path 'keystore.properties')) {
    # Hesla zadá člověk přímo sem; drží se jen v proměnných tohoto procesu a na konci se smažou.
    $env:MZ_STORE_FILE = 'C:/Users/venca/Music/MojeZnámky'
    $env:MZ_KEY_ALIAS = 'mojeznamky'
    $env:MZ_STORE_PASSWORD = ConvertFrom-Secure (Read-Host -AsSecureString 'Heslo k úložišti klíčů (keystore)')
    $kp = Read-Host -AsSecureString 'Heslo ke klíči mojeznamky (Enter = stejné jako výše)'
    $env:MZ_KEY_PASSWORD = if ($kp.Length -eq 0) { $env:MZ_STORE_PASSWORD } else { ConvertFrom-Secure $kp }
    $promptedForPasswords = $true
}

$gradle = Get-Content 'app\build.gradle.kts' -Raw
$versionCode = [regex]::Match($gradle, 'versionCode\s*=\s*(\d+)').Groups[1].Value
$versionName = [regex]::Match($gradle, 'versionName\s*=\s*"([^"]+)"').Groups[1].Value

try {
    & .\gradlew.bat --no-configuration-cache --no-daemon clean test bundleRelease
    if ($LASTEXITCODE -ne 0) { throw 'Gradle build selhal (zkontroluj hesla).' }
} finally {
    if ($promptedForPasswords) {
        Remove-Item Env:MZ_STORE_PASSWORD, Env:MZ_KEY_PASSWORD -ErrorAction SilentlyContinue
    }
}

$aab = 'app\build\outputs\bundle\release\app-release.aab'
$javaBin = Split-Path (Get-Command java).Source
$jarsigner = Join-Path $javaBin 'jarsigner.exe'
$keytool = Join-Path $javaBin 'keytool.exe'

& $jarsigner -verify $aab | Out-String | Write-Host
if ($LASTEXITCODE -ne 0) { throw 'AAB není správně podepsaný.' }

$cert = & $keytool -printcert -jarfile $aab | Out-String
$actual = [regex]::Match($cert, 'SHA256:\s*([0-9A-F:]+)').Groups[1].Value
if ($actual -ne $ExpectedSha256) {
    throw "Podpis NEODPOVÍDÁ původnímu upload klíči!`n  očekáváno: $ExpectedSha256`n  skutečnost: $actual"
}

New-Item -ItemType Directory -Force 'releases' | Out-Null
$out = "releases\MojeZnamky-$versionName-vc$versionCode-signed.aab"
Copy-Item $aab $out -Force
Copy-Item 'app\build\outputs\mapping\release\mapping.txt' "releases\MojeZnamky-$versionName-vc$versionCode-mapping.txt" -Force -ErrorAction SilentlyContinue
$hash = (Get-FileHash $out -Algorithm SHA256).Hash
Write-Host ''
Write-Host "OK: $out" -ForegroundColor Green
Write-Host "    versionName $versionName, versionCode $versionCode"
Write-Host "    podpis = původní upload klíč ($actual)"
Write-Host "    SHA-256 souboru: $hash"
