# Lokalny dev bez Dockera. Dane są w pliku .local\slavsztanga.sqlite.
# Uruchomienie: powershell -ExecutionPolicy Bypass -File scripts/dev.ps1
# Zatrzymanie:  powershell -ExecutionPolicy Bypass -File scripts/dev.ps1 -Stop
param([switch]$Stop)

$ErrorActionPreference = "Stop"
if (Get-Variable -Name PSNativeCommandUseErrorActionPreference -ErrorAction SilentlyContinue) {
  $PSNativeCommandUseErrorActionPreference = $false
}

$Root = (Resolve-Path (Join-Path $PSScriptRoot "..")).Path
$Local = Join-Path $Root ".local"
$DbFile = Join-Path $Local "slavsztanga.sqlite"
$DbUrl = "sqlite:" + ($DbFile -replace '\\', '/') + "?mode=rwc"

function Stop-Dev {
  foreach ($name in @("backend.pid", "web.pid")) {
    $pidFile = Join-Path $Local $name
    if (-not (Test-Path $pidFile)) { continue }
    $procId = (Get-Content $pidFile -Raw).Trim()
    if ($procId -match '^\d+$') {
      & taskkill.exe /T /F /PID $procId | Out-Null
    }
    Remove-Item $pidFile -Force -ErrorAction SilentlyContinue
  }
  Write-Host "Zatrzymane."
}

function Set-EnvLine([string]$Path, [string]$Key, [string]$Value) {
  $lines = @()
  if (Test-Path $Path) { $lines = [System.IO.File]::ReadAllLines($Path) }
  $found = $false
  $next = foreach ($line in $lines) {
    if ($line -match "^\s*$Key=") {
      $found = $true
      "$Key=$Value"
    } else {
      $line
    }
  }
  if (-not $found) { $next = @($next) + "$Key=$Value" }
  $utf8 = New-Object System.Text.UTF8Encoding $false
  [System.IO.File]::WriteAllLines($Path, $next, $utf8)
}

if ($Stop) {
  Stop-Dev
  exit 0
}

New-Item -ItemType Directory -Force -Path $Local | Out-Null
$envFile = Join-Path $Root ".env"
if (-not (Test-Path $envFile)) {
  $jwt = -join ((1..48) | ForEach-Object { "{0:x}" -f (Get-Random -Maximum 16) })
  $utf8 = New-Object System.Text.UTF8Encoding $false
  [System.IO.File]::WriteAllLines($envFile, @(
    "DATABASE_URL=$DbUrl"
    "REDIS_URL="
    "JWT_SECRET=$jwt"
    "BIND=127.0.0.1:8080"
    "CORS_ORIGINS=http://localhost:3000"
    "COOKIE_SECURE=false"
    "TRUST_PROXY=false"
    "SUPERADMIN_LOGIN=admin"
    "SUPERADMIN_PASSWORD=AdminHaslo123"
    "SUPERADMIN_NAME=Właściciel"
    "SUPERADMIN_SEX=male"
    "DOMAIN=localhost"
  ), $utf8)
  Write-Host "Zapisany .env. Login: admin / AdminHaslo123"
}
Set-EnvLine $envFile "DATABASE_URL" $DbUrl
Set-EnvLine $envFile "REDIS_URL" ""

$webEnv = Join-Path $Root "frontend-web\.env.local"
if (-not (Test-Path $webEnv)) {
  Set-Content -Path $webEnv -Value "NEXT_PUBLIC_API_URL=http://localhost:8080" -Encoding ascii
}

if (-not (Get-Command cargo -ErrorAction SilentlyContinue)) {
  throw "Brak polecenia cargo. Zainstaluj Rust ze rustup."
}
if (-not (Get-Command pnpm -ErrorAction SilentlyContinue)) {
  throw "Brak polecenia pnpm."
}

$webDir = Join-Path $Root "frontend-web"
if (-not (Test-Path (Join-Path $webDir "node_modules"))) {
  & pnpm install --frozen-lockfile --dir $webDir
  if ($LASTEXITCODE -ne 0) { throw "pnpm install nie powiódł się." }
}

function Test-PortOpen([int]$Port) {
  $client = New-Object System.Net.Sockets.TcpClient
  try {
    $wait = $client.BeginConnect("127.0.0.1", $Port, $null, $null)
    return [bool]($wait.AsyncWaitHandle.WaitOne(400, $false) -and $client.Connected)
  } catch {
    return $false
  } finally {
    $client.Close()
  }
}

function Start-Logged([string]$Command, [string]$Directory, [string]$PidName) {
  $proc = Start-Process -FilePath "cmd.exe" -ArgumentList "/k", $Command -WorkingDirectory $Directory -PassThru
  Set-Content -Path (Join-Path $Local $PidName) -Value $proc.Id -Encoding ascii
}

if (-not (Test-PortOpen 8080)) {
  Start-Logged "cargo run" (Join-Path $Root "backend") "backend.pid"
} else {
  Write-Host "Port 8080 jest zajęty, nie uruchamiam drugiego API."
}
if (-not (Test-PortOpen 3000)) {
  Start-Logged "pnpm dev" $webDir "web.pid"
} else {
  Write-Host "Port 3000 jest zajęty, nie uruchamiam drugiego weba."
}

Write-Host ""
Write-Host "Baza:  $DbFile"
Write-Host "API:   http://127.0.0.1:8080/health"
Write-Host "Web:   http://localhost:3000"
Write-Host "Zatrzymanie: powershell -ExecutionPolicy Bypass -File scripts\dev.ps1 -Stop"
