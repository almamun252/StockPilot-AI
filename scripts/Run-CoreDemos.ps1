$ErrorActionPreference = 'Stop'
$backendRoot = (Resolve-Path -LiteralPath (Join-Path $PSScriptRoot '../backend-java')).Path
$sourceRoot = Join-Path $backendRoot 'src/main/java/bd/edu/diu/stockpilot'
$outputRoot = Join-Path $backendRoot 'target/core-only'
New-Item -ItemType Directory -Path $outputRoot -Force | Out-Null
$sources = @('domain','service','local','util','demo') | ForEach-Object {
    Get-ChildItem -LiteralPath (Join-Path $sourceRoot $_) -Recurse -Filter '*.java' | Select-Object -ExpandProperty FullName
}
# javac sees only the original core sources, with no framework or JDBC classpath.
& javac --release 21 -encoding UTF-8 -d $outputRoot @sources
if ($LASTEXITCODE -ne 0) { throw 'Independent Java core compilation failed' }
Push-Location -LiteralPath $backendRoot
try {
    & java -cp $outputRoot bd.edu.diu.stockpilot.demo.RunAllDemos
    if ($LASTEXITCODE -ne 0) { throw 'Console scenarios failed' }
} finally { Pop-Location }
