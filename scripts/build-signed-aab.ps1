# Sestaví podepsaný release AAB, ověří podpis a porovná ho s původním upload certifikátem.
# Použití (z kořene projektu):  powershell -ExecutionPolicy Bypass -File scripts\build-signed-aab.ps1
# Předpoklad: keystore.properties (viz keystore.properties.example) s vyplněnými hesly.

$ErrorActionPreference = 'Stop'
Set-Location (Split-Path $PSScriptRoot -Parent)

# SHA-256 upload certifikátu, kterým byl podepsán AAB versionCode 20 nahraný do Play Console.
$ExpectedSha256 = '33:03:8A:27:A9:5B:B6:C4:66:EB:19:78:FA:FB:92:98:E7:9E:EC:CD:47:12:C8:A5:A9:83:FF:73:DB:9B:DD:C7'

if (-not (Test-Path 'keystore.properties')) {
    throw 'Chybí keystore.properties – zkopíruj keystore.properties.example a doplň hesla.'
}

$gradle = Get-Content 'app\build.gradle.kts' -Raw
$versionCode = [regex]::Match($gradle, 'versionCode\s*=\s*(\d+)').Groups[1].Value
$versionName = [regex]::Match($gradle, 'versionName\s*=\s*"([^"]+)"').Groups[1].Value

& .\gradlew.bat --no-configuration-cache clean test bundleRelease
if ($LASTEXITCODE -ne 0) { throw 'Gradle build selhal.' }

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
