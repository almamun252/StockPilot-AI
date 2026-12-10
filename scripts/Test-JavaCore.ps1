param([switch]$Clean)

$ErrorActionPreference = 'Stop'
$backendRoot = (Resolve-Path -LiteralPath (Join-Path $PSScriptRoot '../backend-java')).Path
$oldMavenUserHome = $env:MAVEN_USER_HOME
$oldTemp = $env:TEMP
$oldTmp = $env:TMP

try {
    # Process-local settings only: do not install Maven or alter global Java configuration.
    $env:MAVEN_USER_HOME = Join-Path $backendRoot '.maven'
    $env:TEMP = Join-Path $env:MAVEN_USER_HOME 'tmp'
    $env:TMP = $env:TEMP
    New-Item -ItemType Directory -Path $env:TEMP -Force | Out-Null
    Push-Location -LiteralPath $backendRoot
    try {
        $mavenArguments = @('-B', '-ntp')
        if ($Clean) { $mavenArguments += 'clean' }
        $mavenArguments += 'verify'
        & .\mvnw.cmd @mavenArguments
        if ($LASTEXITCODE -ne 0) { throw 'Maven verification failed' }
        & java -cp target/classes bd.edu.diu.stockpilot.demo.RunAllDemos
        if ($LASTEXITCODE -ne 0) { throw 'Console demonstrations failed' }
    } finally {
        Pop-Location
    }
} finally {
    $env:MAVEN_USER_HOME = $oldMavenUserHome
    $env:TEMP = $oldTemp
    $env:TMP = $oldTmp
}
