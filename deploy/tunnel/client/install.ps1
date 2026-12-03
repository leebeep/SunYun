# 保税维修平台 - 数据库隧道一键安装（企业侧，右键"使用 PowerShell 运行"）
# 默认安装：放私钥 + 注册登录自启（启动文件夹，无需管理员权限）+ 立即起隧道
# 自检：powershell -ExecutionPolicy Bypass -File install.ps1 -Check
# 卸载：powershell -ExecutionPolicy Bypass -File install.ps1 -Uninstall
param(
    [switch]$Check,
    [switch]$Uninstall
)

$ErrorActionPreference = 'Stop'
$Dir = Join-Path $env:LOCALAPPDATA 'BondedTunnel'
$Startup = Join-Path $env:APPDATA 'Microsoft\Windows\Start Menu\Programs\Startup'
$LnkName = '保税维修数据库隧道.lnk'

function Read-Conf([string]$path) {
    $h = @{}
    if (Test-Path $path) {
        Get-Content $path | ForEach-Object {
            if ($_ -match '^\s*([a-z]+)\s*=\s*(.+?)\s*$') { $h[$matches[1]] = $matches[2] }
        }
    }
    return $h
}

$conf = Read-Conf (Join-Path $Dir 'config.txt')
$lport = '3307'
if ($conf['lport']) { $lport = $conf['lport'] }

function Get-Listener {
    Get-NetTCPConnection -LocalPort ([int]$lport) -State Listen -ErrorAction SilentlyContinue |
        Where-Object { $_.LocalAddress -in @('127.0.0.1', '::1') }
}
function Test-TunnelProc {
    # 只认本通道的 ssh，避免被本机其它占用同端口的程序（如自带的数据库）冒认成功
    [bool](Get-CimInstance Win32_Process -Filter "Name='ssh.exe'" -ErrorAction SilentlyContinue |
        Where-Object { $_.CommandLine -like '*id_br_tunnel*' })
}
function Stop-Tunnel {
    # 守护循环父进程必须一起停，否则它 15 秒后把 ssh 重新拉起，卸载/重装都等于没做
    Get-CimInstance Win32_Process -ErrorAction SilentlyContinue |
        Where-Object {
            ($_.Name -eq 'ssh.exe' -and $_.CommandLine -like '*id_br_tunnel*') -or
            ($_.Name -match '^(powershell|pwsh)\.exe$' -and $_.CommandLine -like '*BondedTunnel*tunnel.ps1*')
        } |
        ForEach-Object { Stop-Process -Id $_.ProcessId -Force -ErrorAction SilentlyContinue }
    Start-Sleep -Seconds 1
}

# ---------- 自检 ----------
if ($Check) {
    Write-Host "=== 隧道自检 ==="
    if (Test-Path (Join-Path $Startup $LnkName)) { Write-Host '[OK] 开机自启已注册' }
    else { Write-Host '[X ] 未安装（启动文件夹里没有自启项），请先运行 install.ps1' }
    $up = Test-TunnelProc
    $listen = [bool](Get-Listener)
    if ($up -and $listen) { Write-Host ("[OK] 隧道进程在运行，本机 127.0.0.1:{0} 已监听" -f $lport) }
    elseif ($listen) {
        Write-Host ("[X ] 本机 127.0.0.1:{0} 已被其它程序占用（常见于客户端自带的数据库），隧道起不来。" -f $lport)
        Write-Host '     处理：改安装包 config.txt 里的 lport 为其它端口（如 13399），重跑 install.ps1，客户端连接串用新端口。'
    }
    else {
        Write-Host ("[X ] 隧道未运行、本机 127.0.0.1:{0} 未监听。日志最后 10 行：" -f $lport)
        if (Test-Path (Join-Path $Dir 'tunnel.log')) { Get-Content (Join-Path $Dir 'tunnel.log') -Tail 10 }
    }
    exit 0
}

# ---------- 卸载 ----------
if ($Uninstall) {
    Remove-Item (Join-Path $Startup $LnkName) -Force -ErrorAction SilentlyContinue
    Stop-Tunnel
    # 私钥被 icacls 收紧过，删之前先还原继承，否则 Remove-Item 会静默留下这把钥匙
    $keyPath = Join-Path $Dir 'id_br_tunnel'
    if (Test-Path $keyPath) { & icacls.exe $keyPath /reset 2>$null | Out-Null }
    Remove-Item $Dir -Recurse -Force -ErrorAction SilentlyContinue
    if (Test-Path $Dir) { Write-Host ('[!] 自启项已删，但目录未删净（私钥可能仍在）：{0}' -f $Dir) }
    else { Write-Host '已卸载隧道（自启项与本机私钥已删除）。服务端账号回收请通知运维（部署手册 §5）。' }
    exit 0
}

# ---------- 安装 ----------
# 1) OpenSSH 客户端：Win10 1809+ 自带，缺失时尝试按需功能安装（需管理员）
if (-not (Get-Command ssh -ErrorAction SilentlyContinue)) {
    Write-Host '未找到 ssh，尝试安装 OpenSSH 客户端组件...'
    try {
        Add-WindowsCapability -Online -Name 'OpenSSH.Client~~~~0.0.1.0' | Out-Null
    } catch {
        Write-Host '[X] 自动安装失败。请手动：设置 → 应用 → 可选功能 → 添加功能 → OpenSSH 客户端，然后重跑本脚本'
        exit 1
    }
    if (-not (Get-Command ssh -ErrorAction SilentlyContinue)) { Write-Host '[X] 安装后仍找不到 ssh，请重启电脑后重跑'; exit 1 }
}
Write-Host ('[OK] ssh 组件：{0}' -f (Get-Command ssh).Source)

# 2) 落文件到本机目录（安装包以后可删除），私钥权限收紧
Stop-Tunnel   # 重装时先停掉上一版循环，否则它会锁住目录里的文件
New-Item -ItemType Directory -Force -Path $Dir | Out-Null
Copy-Item (Join-Path $PSScriptRoot 'tunnel.ps1') $Dir -Force
Copy-Item (Join-Path $PSScriptRoot 'config.txt') $Dir -Force
Copy-Item (Join-Path $PSScriptRoot 'id_br_tunnel') $Dir -Force
$keyPath = Join-Path $Dir 'id_br_tunnel'
# 权限只留当前用户；给 F 不给 R，否则换发新包时覆盖不掉
& icacls.exe $keyPath /inheritance:r /grant:r ('{0}:F' -f $env:USERNAME) | Out-Null

# 装完才拿得到真实配置（首次安装时 $Dir 还不存在），后面的判定必须用它
$conf = Read-Conf (Join-Path $Dir 'config.txt')
$lport = '3307'
if ($conf['lport']) { $lport = $conf['lport'] }

# 3) 本机端口预检：占用者不是本隧道时，ssh 会因转发失败直接退出，必须换端口
$listener = Get-Listener
if ($listener -and -not (Test-TunnelProc)) {
    $own = Get-Process -Id $listener[0].OwningProcess -ErrorAction SilentlyContinue
    $ownName = if ($own) { $own.ProcessName } else { '其它程序' }
    Write-Host ('[X] 本机 127.0.0.1:{0} 已被 {1} 占用，隧道无法监听该端口。' -f $lport, $ownName)
    Write-Host '    请改安装包 config.txt 的 lport（如 13399）后重跑本脚本，客户端连接串用新端口。'
    exit 1
}

# 4) 登录自启：启动文件夹里的隐藏窗口快捷方式（不需要管理员权限，也不闪黑框）
$lnkPath = Join-Path $Startup $LnkName
$sc = (New-Object -ComObject WScript.Shell).CreateShortcut($lnkPath)
$sc.TargetPath = Join-Path $PSHOME 'powershell.exe'
$sc.Arguments = ('-NoProfile -WindowStyle Hidden -ExecutionPolicy Bypass -File "{0}"' -f (Join-Path $Dir 'tunnel.ps1'))
$sc.WorkingDirectory = $Dir
$sc.WindowStyle = 7
$sc.Description = '保税维修平台 - 海关申报数据库通道（断线自动重连）'
$sc.Save()
Write-Host ('[OK] 开机自启已写入：{0}' -f $lnkPath)

# 5) 立即起一次，别等下次登录
Start-Process -FilePath $sc.TargetPath -ArgumentList $sc.Arguments -WindowStyle Hidden
Start-Sleep -Seconds 5

if ((Test-TunnelProc) -and (Get-Listener)) {
    Write-Host ''
    Write-Host ('[OK] 隧道已建立：本机 127.0.0.1:{0} -> 服务器 127.0.0.1:{1}' -f $lport, $conf['rport'])
    Write-Host ('     客户端数据库配置填 jdbc:mysql://localhost:{0}/bonded_repair' -f $lport)
    Write-Host '     以后开机自动连接，无需操作。有问题运行：install.ps1 -Check'
} else {
    Write-Host ''
    Write-Host '[!] 安装完成但隧道未通。运行 install.ps1 -Check 看原因（多为当前网络屏蔽了服务器的 22 端口）。'
    if (Test-Path (Join-Path $Dir 'tunnel.log')) { Get-Content (Join-Path $Dir 'tunnel.log') -Tail 5 }
}
