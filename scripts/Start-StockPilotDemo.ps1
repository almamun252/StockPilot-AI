#Requires -Version 5.1
param([int]$BackendPort=8080,[int]$FrontendPort=5173,[switch]$NoBrowser,[int]$StopAfterSeconds=0)
$ErrorActionPreference='Stop'
Write-Host 'UNIVERSITY DEMO MODE - All accounts, prices and transactions are synthetic.'
Write-Host 'Accounts: admin@stockpilot.demo, manager@stockpilot.demo, staff@stockpilot.demo, farmer@stockpilot.demo, trader@stockpilot.demo'
Write-Host 'Demo-only password: Demo@123'
& (Join-Path $PSScriptRoot 'Start-StockPilot.ps1') -DemoMode -BackendPort $BackendPort -FrontendPort $FrontendPort -NoBrowser:$NoBrowser -StopAfterSeconds $StopAfterSeconds
