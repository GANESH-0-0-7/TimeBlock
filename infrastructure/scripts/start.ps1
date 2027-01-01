<#  Starts TimeBlock on Windows.  Usage: .\infrastructure\scripts\start.ps1 [-Build]  #>
param([switch]$Build)
$ErrorActionPreference = 'Stop'
$root = (Resolve-Path "$PSScriptRoot\..\..").Path
$run = Join-Path $root 'infrastructure\run'
$logs = Join-Path $run 'logs'
New-Item -ItemType Directory -Force $logs | Out-Null

foreach ($cmd in 'java', 'mvn', 'git', 'node') {
    if (-not (Get-Command $cmd -ErrorAction SilentlyContinue)) { throw "'$cmd' was not found on PATH" }
}
if (-not ((cmd /c 'java -version 2>&1') -match 'version "21')) { Write-Warning 'Java 21 is required' }

function New-Secret {
    $bytes = New-Object byte[] 48
    [System.Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
    [Convert]::ToBase64String($bytes) -replace '[+/=]', ''
}
$envFile = Join-Path $root 'infrastructure\.env'
if (-not (Test-Path $envFile)) {
    $password = Read-Host 'Password of the PostgreSQL role "timeblock" (see infrastructure\postgres\init.sql)'
    @("TIMEBLOCK_DB_PASSWORD=$password", "TIMEBLOCK_JWT_SECRET=$(New-Secret)", "TIMEBLOCK_INTERNAL_KEY=$(New-Secret)",
      'TIMEBLOCK_DATA_DIR=D:/TimeBlockData') | Set-Content -Encoding ascii $envFile
    Write-Host "Created $envFile"
}
Get-Content $envFile | Where-Object { $_ -match '^\s*[^#].*=' } | ForEach-Object {
    $name, $value = $_ -split '=', 2
    [Environment]::SetEnvironmentVariable($name.Trim(), $value.Trim(), 'Process')
}

function Test-Port([int]$port) {
    $client = New-Object System.Net.Sockets.TcpClient
    try { $client.Connect('127.0.0.1', $port); $true } catch { $false } finally { $client.Dispose() }
}
if (-not (Test-Port 5432)) { throw 'PostgreSQL is not listening on 5432. Start the postgresql service.' }
if (-not (Test-Port 6379)) { Write-Warning 'Redis is not running: caching and rate limiting are disabled. See infrastructure\redis\README.md' }
if (-not (Test-Port 5672)) { Write-Warning 'RabbitMQ is not running: notifications and analytics are delayed. See infrastructure\rabbitmq\README.md' }

$services = [ordered]@{ 'service-registry' = 8761; 'auth-service' = 8081; 'user-service' = 8082; 'repository-service' = 8083
    'git-hosting-service' = 8084; 'collaboration-service' = 8085; 'issue-service' = 8086; 'notification-service' = 8087
    'analytics-service' = 8088; 'api-gateway' = 8080 }
foreach ($port in $services.Values) { if (Test-Port $port) { throw "Port $port is already in use. Run stop.ps1 first." } }

if ($Build -or -not (Test-Path "$root\backend\api-gateway\target\api-gateway-1.0.0.jar")) {
    Push-Location "$root\backend"
    try { mvn -q -DskipTests package; if ($LASTEXITCODE -ne 0) { throw 'Maven build failed' } } finally { Pop-Location }
}

$pids = @()
foreach ($name in $services.Keys) {
    $jar = "$root\backend\$name\target\$name-1.0.0.jar"
    $p = Start-Process java -PassThru -WindowStyle Hidden -WorkingDirectory $root `
        -ArgumentList '-Xmx256m', '-XX:+UseSerialGC', '-jar', "`"$jar`"" `
        -RedirectStandardOutput "$logs\$name.log" -RedirectStandardError "$logs\$name.err.log"
    $pids += "$($p.Id)"
    if ($name -eq 'service-registry') { Start-Sleep -Seconds 8 }
}
$pids | Set-Content "$run\pids.txt"

Write-Host 'Waiting for services...'
foreach ($name in $services.Keys) {
    $deadline = (Get-Date).AddMinutes(4)
    while ($true) {
        try { Invoke-RestMethod "http://localhost:$($services[$name])/actuator/health" -TimeoutSec 2 | Out-Null; break }
        catch {
            if ($name -eq 'service-registry') { break }
            if ((Get-Date) -gt $deadline) { throw "$name did not start. See $logs\$name.log" }
            Start-Sleep -Seconds 2
        }
    }
    Write-Host "  $name is up"
}
# A healthy service is only routable once the gateway has fetched it from Eureka.
$deadline = (Get-Date).AddMinutes(2)
foreach ($route in '/api/v1/users', '/api/v1/repos') {
    while ($true) {
        try { Invoke-RestMethod "http://localhost:8080$route" -TimeoutSec 5 | Out-Null; break }
        catch { if ((Get-Date) -gt $deadline) { throw "Gateway cannot route $route" }; Start-Sleep -Seconds 2 }
    }
}
Write-Host "TimeBlock API and Git endpoint: http://localhost:8080"
Write-Host "Start the web app with:  cd frontend; npm install; npm run dev"
