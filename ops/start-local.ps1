[CmdletBinding()]
param(
    [string]$PsqlPath
)

$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot

if (-not $PsqlPath) {
    $psqlCommand = Get-Command psql -ErrorAction SilentlyContinue
    if ($psqlCommand) {
        $PsqlPath = $psqlCommand.Source
    } else {
        $PsqlPath = Get-ChildItem 'C:\Program Files\PostgreSQL\*\bin\psql.exe' -ErrorAction SilentlyContinue |
            Sort-Object FullName -Descending |
            Select-Object -First 1 -ExpandProperty FullName
    }
}
if (-not $PsqlPath -or -not (Test-Path -LiteralPath $PsqlPath)) {
    throw 'psql was not found. Run again with -PsqlPath pointing to psql.exe.'
}
$mavenCommand = Get-Command mvn -ErrorAction Stop

# Save environment values so this script changes only its own startup session.
$settings = @{
    DB_URL = 'jdbc:postgresql://localhost:5433/chamnongdai'
    DB_USER = 'chamnongdai'
    PGCONNECT_TIMEOUT = '5'
    SPRING_DATASOURCE_URL = 'jdbc:postgresql://localhost:5433/chamnongdai'
    SPRING_DATASOURCE_USERNAME = 'chamnongdai'
    SPRING_FLYWAY_URL = 'jdbc:postgresql://localhost:5433/chamnongdai'
    SPRING_FLYWAY_USER = 'chamnongdai'
    SPRING_FLYWAY_ENABLED = 'true'
    SPRING_PROFILES_ACTIVE = 'default'
}
$passwordNames = @('DB_PASSWORD', 'PGPASSWORD', 'SPRING_DATASOURCE_PASSWORD', 'SPRING_FLYWAY_PASSWORD')
$previous = @{}
foreach ($name in (@($settings.Keys) + $passwordNames)) {
    $previous[$name] = [Environment]::GetEnvironmentVariable($name, 'Process')
}

Push-Location $projectRoot
try {
    foreach ($name in $settings.Keys) {
        [Environment]::SetEnvironmentVariable($name, $settings[$name], 'Process')
    }
    $securePassword = Read-Host 'Enter the chamnongdai password that worked in psql' -AsSecureString
    try {
        $password = [Net.NetworkCredential]::new('', $securePassword).Password
        if ([string]::IsNullOrEmpty($password)) { throw 'A database password is required.' }
        foreach ($name in $passwordNames) {
            [Environment]::SetEnvironmentVariable($name, $password, 'Process')
        }
    } finally {
        $securePassword.Dispose()
        $password = $null
    }

    & $PsqlPath -X -w -h localhost -p 5433 -U chamnongdai -d chamnongdai `
        -v ON_ERROR_STOP=1 -c 'SELECT current_database(), current_user;'
    if ($LASTEXITCODE -ne 0) {
        throw 'PostgreSQL authentication failed. Spring Boot was not started.'
    }
    Write-Host 'Authentication succeeded. Starting Spring Boot with Flyway enabled.'
    & $mavenCommand.Source spring-boot:run
    if ($LASTEXITCODE -ne 0) { throw 'Spring Boot failed; inspect the first Caused by or Flyway error above.' }
} finally {
    foreach ($name in $previous.Keys) {
        [Environment]::SetEnvironmentVariable($name, $previous[$name], 'Process')
    }
    Pop-Location
}
