<#
run-all.ps1 - Convenience wrapper to run common project tasks from the project root.
Usage examples:
    .\run-all.ps1 -Action build
    .\run-all.ps1 -Action runGui
    .\run-all.ps1 -Action server -Port 8081
    .\run-all.ps1 -Action app
    .\run-all.ps1 -Action admin
    .\run-all.ps1 -Action docker-build
#>
param(
    [Parameter(Mandatory=$true)]
    [ValidateSet('build','runGui','runApp','runAdmin','server','docker-build','docker-run','help')]
    [string]$Action,

    [int]$Port = 8081
)

$root = Split-Path -Parent $MyInvocation.MyCommand.Definition
Set-Location $root

function Show-Help {
    Write-Host "run-all.ps1 - helper to manage common tasks"
    Write-Host "Usage:`n  .\run-all.ps1 -Action <build|runGui|runApp|runAdmin|server|docker-build|docker-run|help> [-Port 8081]"
}

switch ($Action) {
    'help' {
        Show-Help
    }
    'build' {
        Write-Host "Building project..."
        & .\build.ps1 -Action build
        exit $LASTEXITCODE
    }
    'runGui' {
        Write-Host "Building then running GUI..."
        & .\build.ps1 -Action build
        if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
        & .\build.ps1 -Action runGui
        exit $LASTEXITCODE
    }
    'runApp' {
        Write-Host "Building then running console App..."
        & .\build.ps1 -Action build
        if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
        & .\build.ps1 -Action runApp
        exit $LASTEXITCODE
    }
    'runAdmin' {
        Write-Host "Building then running Admin console..."
        & .\build.ps1 -Action build
        if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
        java -cp "target\classes" com.quizapp.AdminApp
        exit $LASTEXITCODE
    }
    'server' {
        Write-Host "Starting SimpleServer on port $Port (background)..."
        & .\run-server.ps1 -Port $Port
        exit $LASTEXITCODE
    }
    'docker-build' {
        Write-Host "Building Docker image 'quizapp:local' (requires Docker)..."
        docker build -t quizapp:local .
        exit $LASTEXITCODE
    }
    'docker-run' {
        Write-Host "Running Docker container (maps 8081)..."
        docker run -p 8081:8081 --env PORT=$Port quizapp:local
        exit $LASTEXITCODE
    }
    default { Show-Help }
}
