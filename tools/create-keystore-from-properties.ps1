# Rebuild the Rina Proxy release keystore using the passwords ALREADY in keystore.properties.
#
#   powershell -ExecutionPolicy Bypass -File tools\create-keystore-from-properties.ps1 [-Force]
#
# The passwords are read straight from the file and handed to keytool through
# environment variables. They are never echoed, never printed, never stored in
# your shell history.
#
# -Force  overwrite an existing keystore. The old one is backed up next to it
#         first (rinaproxy-release.jks.bak-<timestamp>).
#
# Optional certificate fields (defaults shown):
#   -Cn "Francis Bayanado" -Ou "Rina Proxy" -Org "FraDo0" -City Manila -State "Metro Manila" -Country PH

$ErrorActionPreference = "Stop"

$RepoRoot = Split-Path -Parent $PSScriptRoot
$AppDir = Join-Path $RepoRoot "app"
$Properties = Join-Path $RepoRoot "keystore.properties"

$CN = "Francis Bayanado"; $OU = "Rina Proxy"; $Org = "FraDo0"
$City = "Manila"; $State = "Metro Manila"; $Country = "PH"
$Force = $false
for ($i = 0; $i -lt $args.Count; $i++) {
    switch ($args[$i]) {
        "-Cn"     { $CN = $args[$i+1]; $i++ }
        "-Ou"     { $OU = $args[$i+1]; $i++ }
        "-Org"    { $Org = $args[$i+1]; $i++ }
        "-City"   { $City = $args[$i+1]; $i++ }
        "-State"  { $State = $args[$i+1]; $i++ }
        "-Country" { $Country = $args[$i+1]; $i++ }
        "-Force"  { $Force = $true }
    }
}

if (-not (Test-Path $Properties)) { Write-Host "ERROR: $Properties not found."; exit 1 }

# Read a property without echoing it.
function Get-Prop([string]$Name) {
    $line = Select-String -Path $Properties -Pattern ("^" + [regex]::Escape($Name) + "=") | Select-Object -First 1
    if (-not $line) { return "" }
    return ($line.Line -split "=", 2)[1].TrimEnd("`r")
}

$StorePass = Get-Prop "storePassword"
$KeyPass = Get-Prop "keyPassword"
$Alias = Get-Prop "keyAlias"
$StoreFileRel = Get-Prop "storeFile"

if (-not $StorePass -or $StorePass -eq "CHANGE_ME") {
    Write-Host "ERROR: storePassword in keystore.properties is still the placeholder."
    exit 1
}
if (-not $KeyPass -or $KeyPass -eq "CHANGE_ME") {
    Write-Host "NOTE: keyPassword is the placeholder - using the keystore password for the key too."
    $KeyPass = $StorePass
}
if (-not $Alias -or $Alias -eq "CHANGE_ME") { $Alias = "rinaproxy" }
if (-not $StoreFileRel -or $StoreFileRel -eq "CHANGE_ME") { $StoreFileRel = "../rinaproxy-release.jks" }

# Gradle resolves storeFile with file(...) inside the app module, so a relative
# path is relative to app\ - not to the repository root.
if ([System.IO.Path]::IsPathRooted($StoreFileRel)) { $Keystore = $StoreFileRel }
else { $Keystore = Join-Path $AppDir $StoreFileRel }

if (Test-Path $Keystore) {
    if (-not $Force) {
        Write-Host "ERROR: $Keystore already exists."
        Write-Host "       Re-run with -Force to replace it. The existing file is backed up"
        Write-Host "       first, but replacing the key changes the app's signature."
        exit 1
    }
    $Backup = "$Keystore.bak-$(Get-Date -Format 'yyyyMMdd-HHmmss')"
    Copy-Item $Keystore $Backup -Force
    Remove-Item $Keystore -Force
    Write-Host "Existing keystore backed up to: $Backup"
}

# --- JDK (keytool) --------------------------------------------------------
$Keytool = Get-Command keytool -ErrorAction SilentlyContinue
if (-not $Keytool) {
    $JavaHome = $env:JAVA_HOME
    if (-not $JavaHome) {
        $candidates = Get-ChildItem "$HOME\tools" -Directory -Filter "jdk-*" -ErrorAction SilentlyContinue |
                      Sort-Object Name -Descending
        if ($candidates) { $JavaHome = $candidates[0].FullName }
    }
    if (-not $JavaHome) { Write-Host "ERROR: keytool not found. Set JAVA_HOME to a JDK."; exit 1 }
    $env:JAVA_HOME = $JavaHome
    $env:PATH = "$JavaHome\bin;$env:PATH"
    $Keytool = Get-Command keytool
}

Write-Host "==> Creating keystore from keystore.properties"
Write-Host "    keystore : $Keystore"
Write-Host "    alias    : $Alias"
Write-Host "    cert     : CN=$CN, OU=$OU, O=$Org, L=$City, ST=$State, C=$Country"
Write-Host "    validity : 10000 days (~27 years)"
Write-Host ""

$env:RR_STORE_PASS = $StorePass
$env:RR_KEY_PASS = $KeyPass
& $Keytool.Source -genkeypair -v `
    -keystore $Keystore `
    -storetype JKS `
    -alias $Alias `
    -keyalg RSA -keysize 4096 -validity 10000 `
    -dname "CN=$CN, OU=$OU, O=$Org, L=$City, ST=$State, C=$Country" `
    -storepass:env RR_STORE_PASS `
    -keypass:env RR_KEY_PASS
if ($LASTEXITCODE -ne 0) { Write-Host "ERROR: keytool failed."; exit 1 }

Write-Host ""
Write-Host "==> Verifying keystore..."
& $Keytool.Source -list -v -keystore $Keystore -alias $Alias -storepass:env RR_STORE_PASS 2>&1 |
    Select-String "SHA256:" | Select-Object -First 1 | ForEach-Object { Write-Host "    certificate SHA-256: $($_.Line.Trim())" }
if ($LASTEXITCODE -ne 0) { Write-Host "ERROR: keystore could not be opened with the password from keystore.properties."; exit 1 }
Remove-Item Env:\RR_STORE_PASS, Env:\RR_KEY_PASS -ErrorAction SilentlyContinue

Write-Host ""
Write-Host "==> Keystore created: $Keystore"
Write-Host ""
Write-Host "The published v1.0.4 release was signed with a different certificate:"
Write-Host "    1cf603eb771048acce33dbfb97ad89ce84e82e9f10a5b13f1c0e890167e6beb2"
Write-Host "If the two differ, an APK signed with this keystore cannot be installed"
Write-Host "over the published build (Android rejects the signature change) and the"
Write-Host "CI secret KEYSTORE_BASE64 has to be replaced with this keystore."
Write-Host ""
Write-Host "Next: .\gradlew.bat assembleRelease"
