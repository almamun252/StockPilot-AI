# Read-only diagnostics: never loads the DLL or alters Windows policy.
$ErrorActionPreference = 'Stop'
$projectRoot = (Resolve-Path -LiteralPath (Join-Path $PSScriptRoot '..')).Path
$jar = Join-Path $projectRoot 'backend-java/.maven/repository/org/xerial/sqlite-jdbc/3.55.0.0/sqlite-jdbc-3.55.0.0.jar'
$officialUrl = 'https://repo.maven.apache.org/maven2/org/xerial/sqlite-jdbc/3.55.0.0/sqlite-jdbc-3.55.0.0.jar'
$officialHash = ([string](Invoke-RestMethod -Uri ($officialUrl + '.sha256'))).Trim().ToLowerInvariant()
$localHash = (Get-FileHash -LiteralPath $jar -Algorithm SHA256).Hash.ToLowerInvariant()
if ($localHash -ne $officialHash) { throw 'SQLite artifact checksum mismatch; do not execute it' }
Write-Output "Official artifact: org.xerial:sqlite-jdbc:3.55.0.0"
Write-Output "SHA256 verified: $localHash"
Add-Type -AssemblyName System.IO.Compression.FileSystem
$archive = [IO.Compression.ZipFile]::OpenRead($jar)
try {
    $entry = $archive.GetEntry('org/sqlite/native/Windows/x86_64/sqlitejdbc.dll')
    $inputStream = $entry.Open()
    $sha = [Security.Cryptography.SHA256]::Create()
    try {
        $bytes = $sha.ComputeHash($inputStream)
        Write-Output ("Embedded DLL SHA256: " + [BitConverter]::ToString($bytes).Replace('-','').ToLowerInvariant())
    } finally { $inputStream.Dispose(); $sha.Dispose() }
} finally { $archive.Dispose() }
try {
    Get-WinEvent -FilterHashtable @{LogName='Microsoft-Windows-CodeIntegrity/Operational'; StartTime=(Get-Date).AddDays(-1)} -MaxEvents 300 |
        Where-Object { $_.Message -match 'sqlitejdbc|0283ac0f-fff1-49ae-ada1-8a933130cad6' } |
        Select-Object TimeCreated,Id,Message | Format-List
} catch { Write-Output "Policy event access unavailable: $($_.Exception.Message)" }
Write-Output 'Send only relevant SQLite events and test summaries; do not send credentials or session/CSRF values.'
