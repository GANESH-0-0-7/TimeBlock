<#  Stops the services started by start.ps1.  #>
$pidFile = Join-Path $PSScriptRoot '..\run\pids.txt'
if (-not (Test-Path $pidFile)) { Write-Host 'Nothing to stop.'; return }
foreach ($id in Get-Content $pidFile) {
    $p = Get-Process -Id ([int]$id) -ErrorAction SilentlyContinue
    if ($p -and $p.ProcessName -eq 'java') { Stop-Process -Id $p.Id -Force; Write-Host "Stopped $id" }
}
Remove-Item $pidFile
