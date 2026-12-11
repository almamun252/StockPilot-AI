param([ValidateRange(1024,65535)][int]$BackendPort=8080,[ValidateRange(1024,65535)][int]$FrontendPort=5173,[switch]$NoBrowser,[switch]$DemoMode,[string]$DatabasePath,[ValidateRange(0,86400)][int]$StopAfterSeconds=0)
# PowerShell5.1 compatible. Starts only project-owned processes and uses the retained development database.
$ErrorActionPreference='Stop'
. (Join-Path $PSScriptRoot 'Backend-Common.ps1')
$projectRoot=Split-Path $backendRoot
$frontendRoot=Join-Path $projectRoot 'frontend'
if($DatabasePath){if(-not [IO.Path]::IsPathRooted($DatabasePath)){throw 'DatabasePath must be absolute'};$developmentDatabase=[IO.Path]::GetFullPath($DatabasePath)}
if($DemoMode){
    $demoDatabase=Join-Path $projectRoot 'database/demo/stockpilot-demo.sqlite3'
    if($DatabasePath -and $developmentDatabase -ne [IO.Path]::GetFullPath($demoDatabase)){throw 'Demo mode requires the isolated demo database'}
    $developmentDatabase=$demoDatabase
}
$oldAIEnabled=$env:STOCKPILOT_AI_ENABLED
$oldFallback=$env:STOCKPILOT_AI_DEPLOYMENT_FALLBACK_ENABLED
$backendProcess=$null
$frontendProcess=$null
$oldOrigins=$env:STOCKPILOT_ALLOWED_ORIGINS
$oldProxy=$env:STOCKPILOT_DEV_PROXY_TARGET
function Assert-FreePort([int]$Port) {
    $listener=New-Object System.Net.Sockets.TcpListener([System.Net.IPAddress]::Loopback,$Port)
    try { $listener.Start() } catch { throw "Port $Port is already in use. Choose another port; existing processes were not modified." } finally { $listener.Stop() }
}
function Wait-LocalHealth([string]$Url,$Process) {
    $deadline=(Get-Date).AddSeconds(60)
    while((Get-Date) -lt $deadline) {
        if($Process.HasExited) { throw 'Application exited during startup; inspect the ignored logs directory.' }
        try { $response=Invoke-WebRequest -UseBasicParsing -Uri $Url -TimeoutSec 2; if($response.StatusCode -eq 200){return} } catch { }
        Start-Sleep -Milliseconds 300
    }
    throw "Startup timed out: $Url"
}
try {
    $java=(Get-Command java -ErrorAction Stop).Source
    $node=(Get-Command node -ErrorAction Stop).Source
    $npm=(Get-Command npm.cmd -ErrorAction Stop).Source
    Assert-FreePort $BackendPort
    Assert-FreePort $FrontendPort
    $jar=Join-Path $backendRoot 'target/stockpilot-core-0.3.0-SNAPSHOT-server.jar'
    $needsBuild= -not (Test-Path -LiteralPath $jar)
    if(-not $needsBuild){$needsBuild=[bool](Get-ChildItem -LiteralPath (Join-Path $backendRoot 'src/main') -Recurse -File | Where-Object {$_.LastWriteTime -gt (Get-Item -LiteralPath $jar).LastWriteTime} | Select-Object -First 1)}
    if($needsBuild){Build-Backend}
    if(-not (Test-Path -LiteralPath (Join-Path $frontendRoot 'node_modules/vite/bin/vite.js'))){Push-Location -LiteralPath $frontendRoot;try{& $npm ci --cache .npm-cache;if($LASTEXITCODE -ne 0){throw 'Frontend dependency installation failed'}}finally{Pop-Location}}
    $env:STOCKPILOT_ALLOWED_ORIGINS="http://127.0.0.1:$FrontendPort"
    $env:STOCKPILOT_DEV_PROXY_TARGET="http://127.0.0.1:$BackendPort"
    $backendArgs=@(Get-BackendArguments)+@('--stockpilot.database.migrations-enabled=true',"--server.port=$BackendPort")
    if($DemoMode){
        $backendArgs=@($backendArgs | Where-Object {$_ -notlike '--spring.profiles.active=*'})+@('--spring.profiles.active=dev,demo','--stockpilot.demo.enabled=true',"--stockpilot.demo.project-root=$projectRoot",'--stockpilot.bootstrap.enabled=true')
        $env:STOCKPILOT_AI_ENABLED='false'
        $env:STOCKPILOT_AI_DEPLOYMENT_FALLBACK_ENABLED='false'
    }
    & $java @backendArgs '--stockpilot.command=initialize-db'
    if($LASTEXITCODE -ne 0){throw 'Safe database initialization/migration failed. Existing records were not reset.'}
    if(-not $DemoMode){& $java @backendArgs '--stockpilot.command=ensure-admin' '--stockpilot.bootstrap.enabled=true'; if($LASTEXITCODE -ne 0){throw 'Administrator setup did not complete; existing records were preserved. Restart to resume setup.'}}
    $logs=Join-Path $projectRoot 'logs';New-Item -ItemType Directory -Path $logs -Force | Out-Null
    $quotedArgs=($backendArgs | ForEach-Object {'"'+$_+'"'}) -join ' '
    $backendProcess=Start-Process -FilePath $java -ArgumentList $quotedArgs -WindowStyle Hidden -PassThru -RedirectStandardOutput (Join-Path $logs 'backend.out.log') -RedirectStandardError (Join-Path $logs 'backend.err.log')
    Wait-LocalHealth "http://127.0.0.1:$BackendPort/api/v1/health" $backendProcess
    $vite=Join-Path $frontendRoot 'node_modules/vite/bin/vite.js'
    $frontendProcess=Start-Process -FilePath $node -ArgumentList @(('"'+$vite+'"'),'--host','127.0.0.1','--port',"$FrontendPort",'--strictPort') -WorkingDirectory $frontendRoot -WindowStyle Hidden -PassThru -RedirectStandardOutput (Join-Path $logs 'frontend.out.log') -RedirectStandardError (Join-Path $logs 'frontend.err.log')
    $url="http://127.0.0.1:$FrontendPort"
    Wait-LocalHealth $url $frontendProcess
    Write-Host "StockPilot AI: $url  |  Development database: $developmentDatabase"
    Write-Host 'Press Ctrl+C to stop both application processes. Configure your personal Gemini key in Settings > AI Configuration.'
    if(-not $NoBrowser){Start-Process $url}
    $stopAt=if($StopAfterSeconds -gt 0){(Get-Date).AddSeconds($StopAfterSeconds)}else{[DateTime]::MaxValue}
    while(-not $backendProcess.HasExited -and -not $frontendProcess.HasExited -and (Get-Date) -lt $stopAt){Start-Sleep -Milliseconds 500}
} finally {
    foreach($child in @($frontendProcess,$backendProcess)){if($null -ne $child -and -not $child.HasExited){Stop-Process -Id $child.Id -ErrorAction SilentlyContinue}}
    $env:STOCKPILOT_ALLOWED_ORIGINS=$oldOrigins
    $env:STOCKPILOT_DEV_PROXY_TARGET=$oldProxy
    $env:STOCKPILOT_AI_ENABLED=$oldAIEnabled
    $env:STOCKPILOT_AI_DEPLOYMENT_FALLBACK_ENABLED=$oldFallback
}
