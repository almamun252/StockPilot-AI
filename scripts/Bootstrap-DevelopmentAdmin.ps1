#Requires -Version 7.0
. (Join-Path $PSScriptRoot 'Backend-Common.ps1')
Build-Backend
$administratorEmail = Read-Host 'Local administrator email'
$administratorName = Read-Host 'Display name'
if ($administratorEmail.Contains("`n") -or $administratorName.Contains("`n")) { throw 'Use single-line values' }
$securePassword = Read-Host 'Password (6-128 characters in local development)' -AsSecureString
$passwordPointer = [IntPtr]::Zero
$process = $null
try {
    $start = [System.Diagnostics.ProcessStartInfo]::new()
    $start.FileName = (Get-Command java).Source
    $start.WorkingDirectory = $backendRoot
    $start.UseShellExecute = $false
    $start.CreateNoWindow = $true
    $start.RedirectStandardInput = $true
    $start.StandardInputEncoding = [System.Text.UTF8Encoding]::new($false)
    foreach ($argument in (@(Get-BackendArguments) + @('--stockpilot.command=bootstrap-admin', '--stockpilot.bootstrap.enabled=true', '--stockpilot.bootstrap.stdin=true'))) {
        $start.ArgumentList.Add($argument)
    }
    $process = [System.Diagnostics.Process]::Start($start)
    # The password goes through stdin, never command arguments or an environment variable.
    $passwordPointer = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($securePassword)
    $plainPassword = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($passwordPointer)
    if ($plainPassword.Contains("`n") -or $plainPassword.Contains("`r")) { throw 'Use a single-line password' }
    $process.StandardInput.WriteLine($administratorEmail)
    $process.StandardInput.WriteLine($administratorName)
    $process.StandardInput.WriteLine($plainPassword)
    $process.StandardInput.Close()
    $process.WaitForExit()
    if ($process.ExitCode -ne 0) { throw 'Administrator bootstrap failed; an existing administrator is never reset' }
} finally {
    $plainPassword = $null
    if ($passwordPointer -ne [IntPtr]::Zero) { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($passwordPointer) }
    $securePassword.Dispose()
    if ($null -ne $process) {
        if (-not $process.HasExited) { $process.Kill(); $process.WaitForExit() }
        $process.Dispose()
    }
}
