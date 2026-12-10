# Shared process-local tooling. Dot-source from the development scripts.
$ErrorActionPreference = 'Stop'
$backendRoot = (Resolve-Path -LiteralPath (Join-Path $PSScriptRoot '../backend-java')).Path
$developmentDatabase = Join-Path (Split-Path $backendRoot) 'database/development/accounts.sqlite3'

function Build-Backend {
    $previousMaven = $env:MAVEN_USER_HOME
    $previousTemp = $env:TEMP
    $previousTmp = $env:TMP
    try {
        $env:MAVEN_USER_HOME = Join-Path $backendRoot '.maven'
        $env:TEMP = Join-Path $env:MAVEN_USER_HOME 'tmp'
        $env:TMP = $env:TEMP
        New-Item -ItemType Directory -Path $env:TEMP -Force | Out-Null
        Push-Location -LiteralPath $backendRoot
        try {
            # Building a runnable artifact does not claim that verification passed.
            & .\mvnw.cmd -B -ntp -DskipTests package
            if ($LASTEXITCODE -ne 0) { throw 'Backend packaging failed' }
        } finally { Pop-Location }
    } finally {
        $env:MAVEN_USER_HOME = $previousMaven
        $env:TEMP = $previousTemp
        $env:TMP = $previousTmp
    }
}

function Get-BackendArguments {
    @(
        "-Dorg.sqlite.tmpdir=$(Join-Path $backendRoot '.maven/tmp')",
        '-jar', (Join-Path $backendRoot 'target/stockpilot-core-0.3.0-SNAPSHOT-server.jar'),
        '--spring.profiles.active=dev',
        "--stockpilot.database.path=$developmentDatabase"
    )
}
