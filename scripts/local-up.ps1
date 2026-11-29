$ErrorActionPreference = "Stop"

$repoRoot = Split-Path -Parent $PSScriptRoot
Set-Location $repoRoot

function Fail([string]$Message) {
    Write-Error $Message
    exit 1
}

try {
    docker info --format "{{.ServerVersion}}" | Out-Null
} catch {
    Fail @"
Docker is not running. Local MySQL cannot start.

1. Start Docker Desktop and wait until it is ready.
2. Run this script again: .\scripts\local-up.ps1
"@
}

Write-Host "Starting local MySQL on 127.0.0.1:3307..."
docker compose -f compose.local.yaml up -d --wait
if ($LASTEXITCODE -ne 0) {
    Fail "docker compose -f compose.local.yaml up failed. Check Docker Desktop and host port 3307."
}

$env:SPRING_PROFILES_ACTIVE = "dev"
$env:DB_PASSWORD = "lyrashop_local"

# Only import SePay settings from the local .env file. Do not print secrets.
$localEnv = Join-Path $repoRoot '.env'
if (Test-Path -LiteralPath $localEnv) {
    foreach ($line in [System.IO.File]::ReadAllLines($localEnv)) {
        if ($line -match '^\s*(SEPAY_BANK_CODE|SEPAY_ACCOUNT_NUMBER|SEPAY_ACCOUNT_NAME|SEPAY_WEBHOOK_SECRET|SEPAY_API_TOKEN|SEPAY_API_MODE)\s*=(.*)$') {
            $name = $matches[1]
            $value = $matches[2].Trim()
            if ($value.Length -ge 2 -and (($value.StartsWith('"') -and $value.EndsWith('"')) -or
                    ($value.StartsWith("'") -and $value.EndsWith("'")))) {
                $value = $value.Substring(1, $value.Length - 2)
            }
            [System.Environment]::SetEnvironmentVariable($name, $value, 'Process')
        }
    }
}

Write-Host "MySQL is up. Starting Spring Boot on http://127.0.0.1:8080 ..."
Write-Host "Health: http://127.0.0.1:8081/actuator/health"
Write-Host "Stop MySQL later with: .\scripts\local-down.ps1"

& .\gradlew.bat --no-daemon bootRun --args="--spring.profiles.active=dev"
if ($LASTEXITCODE -ne 0) {
    exit $LASTEXITCODE
}
