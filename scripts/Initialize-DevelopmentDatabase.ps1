. (Join-Path $PSScriptRoot 'Backend-Common.ps1')
Build-Backend
$arguments = @(Get-BackendArguments) + @('--stockpilot.command=initialize-db')
& java @arguments
if ($LASTEXITCODE -ne 0) { throw 'Development database initialization failed' }
