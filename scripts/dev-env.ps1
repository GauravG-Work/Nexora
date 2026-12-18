# Run with . .\scripts\dev-env.ps1 from the repository root.
$sentinelRoot = Split-Path -Parent $PSScriptRoot
$sentinelJdk = Get-ChildItem 'C:\Program Files\Microsoft' -Directory -Filter 'jdk-21*' -ErrorAction SilentlyContinue |
    Sort-Object Name -Descending | Select-Object -First 1
if (-not $sentinelJdk) { throw 'Microsoft OpenJDK 21 was not found.' }
$env:JAVA_HOME = $sentinelJdk.FullName

$sentinelPython = & py -3.12 -c 'import sys; print(sys.executable)'
if ($LASTEXITCODE -ne 0) { throw 'Python 3.12 was not found through the Python launcher.' }
$sentinelNode = Get-ChildItem $env:NVM_HOME -Directory -Filter 'v24.*' -ErrorAction SilentlyContinue |
    Sort-Object { [version]($_.Name.TrimStart('v')) } -Descending | Select-Object -First 1
if (-not $sentinelNode) { throw 'Node.js 24 was not found in NVM_HOME.' }

$sentinelPaths = @(
    (Join-Path $env:JAVA_HOME 'bin'),
    (Split-Path -Parent $sentinelPython),
    $sentinelNode.FullName,
    (Join-Path $sentinelRoot '.tools\apache-maven-3.9.11\bin'),
    (Join-Path $env:LOCALAPPDATA 'Microsoft\WinGet\Links')
)
$env:Path = ($sentinelPaths -join ';') + ';' + $env:Path
