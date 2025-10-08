# Start the SimpleServer in background, write logs and PID
param(
    [int]$Port = 8081
)

$jarCp = "target\classes;lib\sqlite-jdbc-3.42.0.0.jar"
$log = "server.log"
$err = "server.err"

# Ensure old PID file is removed
if (Test-Path server.pid) { Remove-Item server.pid -Force }

Start-Process -FilePath 'java' -ArgumentList "-cp", $jarCp, "com.quizapp.backend.simple.SimpleServer", "$Port" -RedirectStandardOutput $log -RedirectStandardError $err -NoNewWindow
Write-Output "Started server (see $log and $err)."
Write-Output "Wait a moment then run: Get-Content .\server.log -Tail 50"