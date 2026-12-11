#Requires -Version 5.1
param([string]$DatabasePath)
$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot 'Backend-Common.ps1')
if ($DatabasePath) {
    if (-not [IO.Path]::IsPathRooted($DatabasePath)) { throw 'DatabasePath must be absolute' }
    $developmentDatabase = [IO.Path]::GetFullPath($DatabasePath)
}
if (-not (Test-Path -LiteralPath $developmentDatabase -PathType Leaf)) {
    throw 'Existing database not found. Recovery never creates or replaces a database.'
}
Write-Host 'Local administrator recovery requires authorized access to this computer and database.'
Write-Host 'Stop StockPilot AI before recovery. Only the selected existing administrator password will change.'
Build-Backend
$administratorEmail = Read-Host 'Administrator email'
if ([string]::IsNullOrWhiteSpace($administratorEmail) -or $administratorEmail.Contains("`r") -or $administratorEmail.Contains("`n")) {
    throw 'Enter a single-line administrator email'
}
$finished = $false
while (-not $finished) {
    $securePassword = Read-Host 'New demo password (6-128 characters)' -AsSecureString
    $secureConfirmation = Read-Host 'Confirm new password' -AsSecureString
    $passwordPointer = [IntPtr]::Zero
    $confirmationPointer = [IntPtr]::Zero
    $process = $null
    try {
        $passwordPointer = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($securePassword)
        $confirmationPointer = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secureConfirmation)
        $plainPassword = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($passwordPointer)
        $confirmation = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($confirmationPointer)
        if ([string]::IsNullOrWhiteSpace($plainPassword) -or $plainPassword.Length -lt 6 -or $plainPassword.Length -gt 128 -or $plainPassword.Contains("`n") -or $plainPassword.Contains("`r")) {
            Write-Host 'Use a single-line password containing 6-128 characters. Try again.'
            continue
        }
        if (-not [string]::Equals($plainPassword,$confirmation,[StringComparison]::Ordinal)) {
            Write-Host 'Passwords do not match. Try again.'
            continue
        }
        $start = New-Object System.Diagnostics.ProcessStartInfo
        $start.FileName = (Get-Command java -ErrorAction Stop).Source
        $start.WorkingDirectory = $backendRoot
        $start.UseShellExecute = $false
        $start.CreateNoWindow = $true
        $start.RedirectStandardInput = $true
        $arguments = @(Get-BackendArguments) + @('--stockpilot.command=reset-admin', '--stockpilot.recovery.enabled=true', '--stockpilot.recovery.stdin=true', '--stockpilot.database.allow-create=false', '--stockpilot.database.migrations-enabled=false')
        # Only nonsecret, project-generated arguments are quoted here; credentials use stdin.
        $start.Arguments = ($arguments | ForEach-Object { '"' + $_ + '"' }) -join ' '
        $process = [System.Diagnostics.Process]::Start($start)
        # .NET Framework used by PS5.1 has no StandardInputEncoding property.
        $inputWriter = [IO.StreamWriter]::new($process.StandardInput.BaseStream,[Text.UTF8Encoding]::new($false),1024,$true)
        try {
            $inputWriter.WriteLine($administratorEmail)
            $inputWriter.WriteLine($plainPassword)
            $inputWriter.WriteLine($confirmation)
        } finally { $inputWriter.Dispose(); $process.StandardInput.Close() }
        $process.WaitForExit()
        if ($process.ExitCode -ne 0) { throw 'Administrator recovery failed. Check the safe Java error above; missing/non-administrator accounts cannot be reset.' }
        Write-Host 'SUCCESS: administrator password reset. Prior sessions are revoked. Restart StockPilot AI.'
        $finished = $true
    } finally {
        $plainPassword = $null
        $confirmation = $null
        if ($passwordPointer -ne [IntPtr]::Zero) { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($passwordPointer) }
        if ($confirmationPointer -ne [IntPtr]::Zero) { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($confirmationPointer) }
        $securePassword.Dispose()
        $secureConfirmation.Dispose()
        if ($null -ne $process) {
            if (-not $process.HasExited) { $process.Kill(); $process.WaitForExit() }
            $process.Dispose()
        }
    }
}
