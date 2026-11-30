$ErrorActionPreference = 'Stop'
$repoRoot = (Resolve-Path (Join-Path $PSScriptRoot '../..')).Path
$pythonPath = Join-Path $repoRoot '.local/ai-local/venv/Scripts/python.exe'
if (!(Test-Path -LiteralPath $pythonPath)) { throw 'Install the local inference environment first.' }
if (Get-NetTCPConnection -LocalPort 19216 -State Listen -ErrorAction SilentlyContinue) { throw 'Port 19216 is occupied; do not start a duplicate service.' }
$entryPath = Join-Path $PSScriptRoot 'service.py'
$runtimePath = Join-Path $repoRoot '.local/runtime'
$process = Start-Process -FilePath $pythonPath -ArgumentList @(('"' + $entryPath + '"')) -WorkingDirectory $repoRoot -WindowStyle Hidden -RedirectStandardOutput (Join-Path $runtimePath 'ai-local.stdout.log') -RedirectStandardError (Join-Path $runtimePath 'ai-local.stderr.log') -PassThru
Write-Output "Local inference started PID $($process.Id), listening only on 127.0.0.1:19216 after model verification."
