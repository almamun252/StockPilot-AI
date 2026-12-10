param([ValidateRange(1024,65535)][int]$Port = 8080)
. (Join-Path $PSScriptRoot 'Backend-Common.ps1')
Build-Backend
$arguments = @(Get-BackendArguments) + @("--server.port=$Port")
& java @arguments
if ($LASTEXITCODE -ne 0) { throw 'Backend startup or execution failed; inspect the local diagnostic' }
