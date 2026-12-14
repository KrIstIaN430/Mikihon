# Builds the release APKs and signs them with the Android debug keystore
# (alias androiddebugkey), the same key as the existing
# app\build\outputs\apk\release\app-*-release.apk files.
#
# From PowerShell, in the checkout:
#   powershell -ExecutionPolicy Bypass -File .\scripts\debug-signed-release.ps1
#
# Double-click scripts\debug-signed-release.cmd to run this.

$ErrorActionPreference = 'Stop'

$repoRoot = Split-Path -Parent $PSScriptRoot
Set-Location -LiteralPath $repoRoot

# Same cache the recent assembleRelease commands used.
$env:GRADLE_USER_HOME = Join-Path $env:USERPROFILE '.gradle'

$googleServices = Join-Path $repoRoot 'app\google-services.json'
if (-not (Test-Path -LiteralPath $googleServices)) {
    Write-Host "assembleRelease needs app\google-services.json. That file is not in the repo."
    exit 1
}

$keystore = Join-Path $env:USERPROFILE '.android\debug.keystore'
if (-not (Test-Path -LiteralPath $keystore)) {
    Write-Host "Debug keystore not found: $keystore"
    exit 1
}

& .\gradlew.bat :app:assembleRelease --console=plain
if ($LASTEXITCODE -ne 0) {
    exit $LASTEXITCODE
}

function ConvertFrom-JavaPropertiesPath([string] $value) {
    $builder = New-Object System.Text.StringBuilder
    for ($i = 0; $i -lt $value.Length; $i++) {
        if ($value[$i] -eq '\' -and ($i + 1) -lt $value.Length) {
            [void]$builder.Append($value[$i + 1])
            $i++
        } else {
            [void]$builder.Append($value[$i])
        }
    }
    return $builder.ToString()
}

function Get-AndroidSdk {
    foreach ($candidate in @($env:ANDROID_HOME, $env:ANDROID_SDK_ROOT)) {
        if ($candidate -and (Test-Path -LiteralPath $candidate)) {
            return $candidate
        }
    }
    $localProperties = Join-Path $repoRoot 'local.properties'
    if (Test-Path -LiteralPath $localProperties) {
        foreach ($line in Get-Content -LiteralPath $localProperties) {
            if ($line -match '^\s*sdk\.dir\s*=\s*(.+?)\s*$') {
                $sdkDir = ConvertFrom-JavaPropertiesPath $Matches[1].Trim().Trim('"')
                if (Test-Path -LiteralPath $sdkDir) {
                    return $sdkDir
                }
            }
        }
    }
    return $null
}

$sdk = Get-AndroidSdk
if (-not $sdk) {
    Write-Host "Android SDK not found. Set ANDROID_HOME or sdk.dir in local.properties."
    exit 1
}

# build-tools\<version>\apksigner.bat loads lib\apksigner.jar, not a jar beside the bat.
$apksignerJar = Get-ChildItem -LiteralPath (Join-Path $sdk 'build-tools') -Directory -ErrorAction SilentlyContinue |
    Sort-Object { try { [version](($_.Name -split '-')[0]) } catch { [version]'0.0' } } -Descending |
    ForEach-Object {
        foreach ($relative in @('apksigner.jar', 'lib\apksigner.jar')) {
            $candidate = Join-Path $_.FullName $relative
            if (Test-Path -LiteralPath $candidate) {
                return $candidate
            }
        }
    } |
    Select-Object -First 1
if (-not $apksignerJar) {
    Write-Host "apksigner.jar not found under $sdk\build-tools"
    exit 1
}

$java = 'java'
if ($env:JAVA_HOME) {
    $javaHomeExe = Join-Path $env:JAVA_HOME 'bin\java.exe'
    if (Test-Path -LiteralPath $javaHomeExe) {
        $java = $javaHomeExe
    }
}

$outDir = Join-Path $repoRoot 'app\build\outputs\apk\release'
$unsignedApks = @(Get-ChildItem -LiteralPath $outDir -Filter 'app-*-release-unsigned.apk' -File)
if ($unsignedApks.Count -eq 0) {
    Write-Host "No unsigned release APKs in $outDir"
    exit 1
}

# The last release APKs are v2 and v3 only, signed by androiddebugkey.
# v1 is off, which is what apksigner does for this app's minSdk of 26.
foreach ($unsigned in $unsignedApks) {
    $signedName = $unsigned.Name -replace '-unsigned\.apk$', '.apk'
    $signed = Join-Path $outDir $signedName
    # Call the jar directly. apksigner.bat drops quotes around paths that contain spaces.
    & $java -Xmx1024M -Xss1m -jar $apksignerJar sign `
        --ks $keystore `
        --ks-key-alias androiddebugkey `
        --ks-pass pass:android `
        --key-pass pass:android `
        --v1-signing-enabled false `
        --v2-signing-enabled true `
        --v3-signing-enabled true `
        --v4-signing-enabled false `
        --out $signed `
        $unsigned.FullName
    if ($LASTEXITCODE -ne 0) {
        Write-Host "apksigner failed for $($unsigned.Name)"
        exit $LASTEXITCODE
    }
    Write-Host $signed
}
