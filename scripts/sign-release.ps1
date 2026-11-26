# Sestaví podepsaný release AAB, ověří podpis, certifikát a verzi a uloží ho do releases\.
#
# Použití (z kořene projektu):
#   powershell -NoProfile -ExecutionPolicy Bypass -File scripts\sign-release.ps1
#   powershell -NoProfile -ExecutionPolicy Bypass -File scripts\sign-release.ps1 -VerifyOnly <cesta.aab>
#
# Hesla: buď keystore.properties (viz keystore.properties.example), nebo je skript vyžádá v okně.
# Hesla se předávají Gradlu jen proměnnými prostředí tohoto procesu, nikdy na příkazové řádce,
# nevypisují se a po skončení se smažou. Gradle je do výstupu ani logu nepíše.
param([string]$VerifyOnly)

# POZOR: žádné globální $ErrorActionPreference = 'Stop'. Ve Windows PowerShell 5.1 by se
# jakýkoli výstup Gradlu na stderr (varování, průběh) změnil v ukončující chybu a skript by
# skončil uprostřed buildu bez výsledku – to byla příčina „tichého“ konce 26. 11. 2026.
$Root = Split-Path $PSScriptRoot -Parent
Set-Location $Root
[Environment]::CurrentDirectory = $Root   # i pro cmd.exe a Gradle, ne jen pro PowerShell

$ExpectedSha256 = '33:03:8A:27:A9:5B:B6:C4:66:EB:19:78:FA:FB:92:98:E7:9E:EC:CD:47:12:C8:A5:A9:83:FF:73:DB:9B:DD:C7'
$StoreFile = 'C:/Users/venca/Music/MojeZnámky'
$KeyAlias = 'mojeznamky'

function Fail([string]$msg) {
    Write-Host ''
    Write-Host "SELHALO: $msg" -ForegroundColor Red
    Write-Host 'Podepsaný AAB NEBYL vytvořen.' -ForegroundColor Red
    exit 1
}

function ConvertFrom-Secure([Security.SecureString]$s) {
    $p = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($s)
    try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($p) } finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($p) }
}

$javaCmd = Get-Command java -ErrorAction SilentlyContinue
if (-not $javaCmd) { Fail 'Nenalezena Java (java v PATH).' }
$javaBin = Split-Path $javaCmd.Source
$jarsigner = Join-Path $javaBin 'jarsigner.exe'
$keytool = Join-Path $javaBin 'keytool.exe'
$sdkLine = Get-Content 'local.properties' | Where-Object { $_ -like 'sdk.dir=*' } | Select-Object -First 1
$sdk = ($sdkLine -replace '^sdk.dir=', '') -replace '\\:', ':' -replace '\\\\', '\'
$aapt2 = Get-ChildItem (Join-Path $sdk 'build-tools') -Recurse -Filter 'aapt2.exe' -ErrorAction SilentlyContinue |
    Sort-Object FullName -Descending | Select-Object -First 1

# --- Ověření podpisu, certifikátu a verze -------------------------------------------------
function Test-Aab([string]$aab, [string]$wantCode, [string]$wantName) {
    if (-not (Test-Path $aab)) { Fail "Soubor $aab neexistuje." }

    # Bez -strict: AAB podepsané AGP i Android Studiem mají vždy varování (self-signed certifikát,
    # bez časového razítka, JarInputStream) a Google Play je přijímá. Rozhoduje "jar verified."
    # a otisk certifikátu níže.
    $verify = & $jarsigner -verify $aab 2>&1 | Out-String
    $summary = $verify -split "`r?`n" | Where-Object { $_ -match 'jar verified|jar is unsigned|no manifest' }
    Write-Host ("jarsigner: " + ($summary -join ' '))
    if ($LASTEXITCODE -ne 0 -or $verify -notmatch 'jar verified') { Fail 'jarsigner: AAB není podepsaný nebo podpis neplatí.' }

    $cert = & $keytool -printcert -jarfile $aab 2>&1 | Out-String
    $actual = [regex]::Match($cert, 'SHA256:\s*([0-9A-F:]+)').Groups[1].Value
    if ($actual -ne $ExpectedSha256) { Fail "Certifikát neodpovídá původnímu upload klíči (nalezeno: $actual)." }

    # Verze přímo z AAB: manifest modulu base (protobuf) -> aapt2 convert -> dump badging.
    if (-not $aapt2) { Fail 'Nenalezen aapt2 v Android SDK build-tools.' }
    Add-Type -AssemblyName System.IO.Compression.FileSystem
    $tmp = Join-Path $env:TEMP ('mz-aab-' + [guid]::NewGuid())
    New-Item -ItemType Directory $tmp | Out-Null
    try {
        $zip = [IO.Compression.ZipFile]::OpenRead((Resolve-Path $aab).Path)
        try {
            $proto = [IO.Compression.ZipFile]::Open((Join-Path $tmp 'proto.zip'), 'Create')
            try {
                foreach ($pair in @(@('base/manifest/AndroidManifest.xml', 'AndroidManifest.xml'), @('base/resources.pb', 'resources.pb'))) {
                    $src = $zip.GetEntry($pair[0]); if (-not $src) { Fail "V AAB chybí $($pair[0])." }
                    $dst = $proto.CreateEntry($pair[1])
                    $in = $src.Open(); $out = $dst.Open(); $in.CopyTo($out); $out.Dispose(); $in.Dispose()
                }
            } finally { $proto.Dispose() }
        } finally { $zip.Dispose() }
        & $aapt2.FullName convert --output-format binary -o (Join-Path $tmp 'bin.apk') (Join-Path $tmp 'proto.zip') 2>&1 | Out-Null
        $badging = (& $aapt2.FullName dump badging (Join-Path $tmp 'bin.apk') 2>&1 | Select-Object -First 1) | Out-String
    } finally { Remove-Item $tmp -Recurse -Force -ErrorAction SilentlyContinue }

    $pkg = [regex]::Match($badging, "name='([^']+)'").Groups[1].Value
    $code = [regex]::Match($badging, "versionCode='(\d+)'").Groups[1].Value
    $name = [regex]::Match($badging, "versionName='([^']+)'").Groups[1].Value
    Write-Host "Balíček: $pkg, versionCode $code, versionName $name"
    if ($pkg -ne 'cz.bakaprumery.app') { Fail "Neočekávaný balíček: $pkg" }
    if ($wantCode -and $code -ne $wantCode) { Fail "versionCode je $code, očekáváno $wantCode." }
    if ($wantName -and $name -ne $wantName) { Fail "versionName je $name, očekáváno $wantName." }
    return $actual
}

$gradle = Get-Content 'app\build.gradle.kts' -Raw
$versionCode = [regex]::Match($gradle, 'versionCode\s*=\s*(\d+)').Groups[1].Value
$versionName = [regex]::Match($gradle, 'versionName\s*=\s*"([^"]+)"').Groups[1].Value

if ($VerifyOnly) {
    $sha = Test-Aab $VerifyOnly $versionCode $versionName
    Write-Host "OK: $VerifyOnly je podepsaný původním upload klíčem ($sha)." -ForegroundColor Green
    exit 0
}

# --- Hesla -----------------------------------------------------------------------------------
$prompted = $false
if (-not (Test-Path 'keystore.properties')) {
    if (-not (Test-Path -LiteralPath $StoreFile)) { Fail "Keystore nenalezen: $StoreFile" }
    $env:MZ_STORE_FILE = $StoreFile
    $env:MZ_KEY_ALIAS = $KeyAlias
    $env:MZ_STORE_PASSWORD = ConvertFrom-Secure (Read-Host -AsSecureString 'Heslo k úložišti klíčů (keystore)')
    $kp = Read-Host -AsSecureString "Heslo ke klíči $KeyAlias (Enter = stejné jako výše)"
    $env:MZ_KEY_PASSWORD = if ($kp.Length -eq 0) { $env:MZ_STORE_PASSWORD } else { ConvertFrom-Secure $kp }
    $prompted = $true
}

# --- Build -----------------------------------------------------------------------------------
New-Item -ItemType Directory -Force 'releases' | Out-Null
$log = "releases\build-$versionName-vc$versionCode.log"
$aab = 'app\build\outputs\bundle\release\app-release.aab'
Remove-Item $aab -ErrorAction SilentlyContinue   # žádný starý soubor nesmí projít jako výsledek
$started = Get-Date
Write-Host "Sestavuji $versionName (vc $versionCode) – výstup také v $log ..."
try {
    # cmd /c + 2>&1: stderr Gradlu je jen text, ne chyba PowerShellu; o úspěchu rozhoduje exit kód.
    # .\ výslovně: s NoDefaultCurrentDirectoryInExePath cmd nehledá v aktuální složce.
    & cmd /c ".\gradlew.bat --no-configuration-cache --no-daemon --console=plain clean test bundleRelease 2>&1" |
        Tee-Object -FilePath $log | ForEach-Object { Write-Host $_ }
    $gradleExit = $LASTEXITCODE
} finally {
    if ($prompted) { Remove-Item Env:MZ_STORE_PASSWORD, Env:MZ_KEY_PASSWORD -ErrorAction SilentlyContinue }
}
if ($gradleExit -ne 0) {
    if (Select-String -Path $log -Pattern 'password was incorrect|Cannot recover key|Keystore was tampered' -Quiet) {
        Fail 'Gradle: nesprávné heslo ke keystore nebo ke klíči.'
    }
    Fail "Gradle skončil s kódem $gradleExit – podrobnosti v $log."
}
if (-not (Test-Path $aab) -or (Get-Item $aab).LastWriteTime -lt $started) { Fail 'Gradle nevytvořil nový AAB.' }

# --- Ověření a uložení -----------------------------------------------------------------------
$sha = Test-Aab $aab $versionCode $versionName
$out = "releases\MojeZnamky-$versionName-vc$versionCode-signed.aab"
Copy-Item $aab $out -Force
Copy-Item 'app\build\outputs\mapping\release\mapping.txt' "releases\MojeZnamky-$versionName-vc$versionCode-mapping.txt" -Force -ErrorAction SilentlyContinue
$hash = (Get-FileHash $out -Algorithm SHA256).Hash
Write-Host ''
Write-Host "OK: $out" -ForegroundColor Green
Write-Host "    versionName $versionName, versionCode $versionCode, balíček cz.bakaprumery.app"
Write-Host "    podpis ověřen jarsignerem, certifikát = původní upload klíč ($sha)"
Write-Host "    SHA-256 souboru: $hash"
exit 0
