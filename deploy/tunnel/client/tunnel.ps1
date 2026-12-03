# 保税维修平台 - 数据库隧道守护（由计划任务在登录时拉起，不需窗口）
# 断线自动重连：ssh 每次退出后等 15 秒重试；日志写 tunnel.log
param(
    [string]$Dir = (Join-Path $env:LOCALAPPDATA 'BondedTunnel')
)

$ErrorActionPreference = 'Continue'
$confPath = Join-Path $Dir 'config.txt'
if (-not (Test-Path $confPath)) { exit 1 }

$conf = @{}
Get-Content $confPath | ForEach-Object {
    if ($_ -match '^\s*([a-z]+)\s*=\s*(.+?)\s*$') { $conf[$matches[1]] = $matches[2] }
}
$server = $conf['server']; $user = $conf['user']
$rport = $conf['rport'];   $lport = $conf['lport']
$sport = '22'
if ($conf['port']) { $sport = $conf['port'] }
$key = Join-Path $Dir 'id_br_tunnel'
$log = Join-Path $Dir 'tunnel.log'

function Write-Log($msg) {
    if ((Test-Path $log) -and ((Get-Item $log).Length -gt 512KB)) {
        Move-Item $log "$log.old" -Force
    }
    Add-Content -Path $log -Value ('{0:yyyy-MM-dd HH:mm:ss} {1}' -f (Get-Date), $msg) -Encoding UTF8
}

if (-not (Get-Command ssh -ErrorAction SilentlyContinue)) { Write-Log '未找到 ssh 命令，请重跑 install.ps1'; exit 1 }
if (-not (Test-Path $key)) { Write-Log '缺少私钥 id_br_tunnel，请重跑 install.ps1'; exit 1 }

Write-Log "隧道启动 -> $user@$server`:$sport 本机:$lport => 远端 127.0.0.1:$rport"
while ($true) {
    $sshArgs = @(
        '-N',
        '-o', 'BatchMode=yes',
        '-o', 'ExitOnForwardFailure=yes',
        '-o', 'ServerAliveInterval=30',
        '-o', 'ServerAliveCountMax=3',
        '-o', 'StrictHostKeyChecking=accept-new',
        '-p', $sport,
        '-i', $key,
        '-L', ("{0}:127.0.0.1:{1}" -f $lport, $rport),
        ("{0}@{1}" -f $user, $server)
    )
    try {
        $proc = Start-Process -FilePath 'ssh' -ArgumentList $sshArgs -WindowStyle Hidden -PassThru -Wait
        Write-Log ("ssh 退出 exitcode={0}，15 秒后重连" -f $proc.ExitCode)
    } catch {
        Write-Log "ssh 启动失败：$($_.Exception.Message)，15 秒后重连"
    }
    Start-Sleep -Seconds 15
}
