# Stop the SimpleServer by reading server.pid
if (-Not (Test-Path server.pid)) { Write-Output "server.pid not found"; exit 1 }
$pid = Get-Content server.pid | ForEach-Object { [int]$_ }
if ($pid) {
    try {
        Stop-Process -Id $pid -Force
        Remove-Item server.pid -Force
        Write-Output "Stopped server pid=$pid"
    } catch {
        $err = $_.ToString()
        Write-Output ("Failed to stop pid={0}: {1}" -f $pid, $err)
    }
} else {
    Write-Output "Invalid pid file"
}
