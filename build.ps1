param(
    [Parameter(Mandatory=$false)]
    [ValidateSet('build','runGui','runApp')]
    [string]$Action = 'build'
)

$root = Split-Path -Parent $MyInvocation.MyCommand.Definition
Set-Location $root

Write-Host "Using Java: $(java -version 2>&1 | Select-Object -First 1)"

# Ensure target/classes exists
New-Item -ItemType Directory -Force -Path target\classes | Out-Null

# Create sources list using ASCII to avoid javac @file encoding problems
Get-ChildItem -Recurse -Path src\main\java -Filter *.java | ForEach-Object { $_.FullName } | Set-Content -Encoding ASCII sources.txt

Write-Host "Compiling..."
cmd /c "javac -encoding UTF-8 -d target\classes @sources.txt"
if ($LASTEXITCODE -ne 0) { Write-Error "Compilation failed (exit $LASTEXITCODE)"; exit $LASTEXITCODE }
Write-Host "Compilation succeeded."

if ($Action -eq 'runGui') {
    Write-Host "Running GUI..."
    $java = "java"
    if (-not (Get-Command $java -ErrorAction SilentlyContinue)) { Write-Error "Java not found in PATH."; exit 1 }
    $cp = "target\classes"
    $jdbc = Join-Path -Path $root -ChildPath "lib\sqlite-jdbc-3.42.0.0.jar"
    if (Test-Path $jdbc) { $cp = "$cp;$jdbc" }
    & $java -cp $cp com.quizapp.GuiApp
} elseif ($Action -eq 'runApp') {
    Write-Host "Running console App..."
    $java = "java"
    if (-not (Get-Command $java -ErrorAction SilentlyContinue)) { Write-Error "Java not found in PATH."; exit 1 }
    & $java -cp "target\classes" com.quizapp.App
} else {
    Write-Host "Build complete. Use -Action runGui or runApp to launch."
}
