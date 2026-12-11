#Requires -Version 5.1
$ErrorActionPreference='Stop'
. (Join-Path $PSScriptRoot 'Backend-Common.ps1')
$projectRoot=Split-Path $backendRoot
$demoDatabase=Join-Path $projectRoot 'database/demo/stockpilot-demo.sqlite3'
if(-not (Test-Path -LiteralPath $demoDatabase -PathType Leaf)){throw 'No existing demo database. Use Start-StockPilotDemo.ps1 first.'}
Write-Host 'WARNING: Reset removes demo edits and personal AI settings from the active demo database. A recovery copy is retained locally.'
Write-Host 'Stop the demo backend first. Development/production databases and external encryption keys are never reset.'
$confirmation=Read-Host 'Type RESET to rebuild the synthetic demo dataset'
if($confirmation -cne 'RESET'){throw 'Demo reset cancelled; no records changed.'}
Build-Backend
$arguments=@(('-Dorg.sqlite.tmpdir='+ (Join-Path $backendRoot '.maven/tmp')),'-jar',(Join-Path $backendRoot 'target/stockpilot-core-0.3.0-SNAPSHOT-server.jar'),'--spring.profiles.active=dev,demo',"--stockpilot.database.path=$demoDatabase",'--stockpilot.database.allow-create=true','--stockpilot.database.migrations-enabled=true','--stockpilot.bootstrap.enabled=true','--stockpilot.demo.enabled=true',"--stockpilot.demo.project-root=$projectRoot",'--stockpilot.command=reset-demo','--stockpilot.demo.reset-confirmed=true')
& java @arguments
if($LASTEXITCODE -ne 0){throw 'Demo reset failed. The original database was preserved or restored; inspect the local diagnostic message.'}
