# Requires Windows PowerShell 5.1+, the existing Android SDK/JDK, Node and npm.
[CmdletBinding()]
param([switch]$Verify)
$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path $PSScriptRoot -Parent
$mobileRoot = Join-Path $projectRoot 'mobile-android'
$previousJava = $env:JAVA_HOME
$previousLocation = Get-Location
function Invoke-Checked([string]$Program, [string[]]$Arguments) {
    & $Program @Arguments
    if ($LASTEXITCODE -ne 0) { throw "$Program failed with exit code $LASTEXITCODE" }
}
try {
    $sdkPath = $env:ANDROID_HOME
    if (-not $sdkPath) { $sdkPath = $env:ANDROID_SDK_ROOT }
    if (-not $sdkPath) { $sdkPath = Join-Path $env:LOCALAPPDATA 'Android\Sdk' }
    if (-not (Test-Path (Join-Path $sdkPath 'platforms\android-37.0\android.jar'))) { throw "Android SDK platform 37.0 is required at $sdkPath" }
    $bundledJdk = 'C:\Program Files\Android\Android Studio\jbr'
    if (Test-Path (Join-Path $bundledJdk 'bin\java.exe')) { $env:JAVA_HOME = $bundledJdk }
    if (-not (Test-Path (Join-Path $env:JAVA_HOME 'bin\java.exe'))) { throw 'Set JAVA_HOME to the inspected Android Studio JDK.' }
    $sdkProperty = 'sdk.dir=' + $sdkPath.Replace('\','/')
    [IO.File]::WriteAllText((Join-Path $mobileRoot 'android\local.properties'), $sdkProperty + [Environment]::NewLine, (New-Object Text.UTF8Encoding($false)))
    Set-Location $mobileRoot
    if (-not (Test-Path 'node_modules\@capacitor\cli')) { Invoke-Checked 'npm.cmd' @('ci','--no-audit','--no-fund') }
    Set-Location (Join-Path $projectRoot 'frontend')
    if (-not (Test-Path 'node_modules\vite')) { Invoke-Checked 'npm.cmd' @('ci','--no-audit','--no-fund') }
    Invoke-Checked 'node.exe' @('node_modules/typescript/bin/tsc','-b')
    Invoke-Checked 'node.exe' @('node_modules/vite/bin/vite.js','build','--config','vite.mobile.config.ts')
    Set-Location $mobileRoot
    Invoke-Checked 'node.exe' @('scripts/secure-assets.mjs')
    Invoke-Checked 'node.exe' @('node_modules/@capacitor/cli/bin/capacitor','sync','android')
    Set-Location (Join-Path $mobileRoot 'android')
    $gradleTasks = @('--no-daemon',':app:assembleDebug')
    if ($Verify) { $gradleTasks += ':app:testDebugUnitTest' }
    Invoke-Checked '.\gradlew.bat' $gradleTasks
    $artifactRoot = Join-Path $mobileRoot 'artifacts'
    New-Item -ItemType Directory -Force -Path $artifactRoot | Out-Null
    $outputPath = Join-Path $artifactRoot 'StockPilot-AI-v0.13.2-demo.apk'
    Copy-Item -LiteralPath 'app\build\outputs\apk\debug\app-debug.apk' -Destination $outputPath -Force
    Write-Host "APK: $outputPath"
    Get-FileHash -Algorithm SHA256 -LiteralPath $outputPath
} finally {
    $env:JAVA_HOME = $previousJava
    Set-Location $previousLocation
}
