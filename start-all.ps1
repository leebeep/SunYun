# ============================================================
# 保税维修工作台 一键启动脚本
# 顺序: JDK 校验 -> Docker 守护进程 -> MySQL/Redis 容器 -> 后端(8080) -> 前端(80)
# 就绪判据: 后端 /captchaImage 返回 code:200；前端 / 返回本项目 index.html
#          （只看端口会误判：端口通不代表 Spring 上下文起来了，也不代表监听者是本项目的）
# ============================================================
$ErrorActionPreference = 'Continue'
$root = Split-Path -Parent $MyInvocation.MyCommand.Path
$logDir = Join-Path $root 'logs'
if (-not (Test-Path $logDir)) { New-Item -ItemType Directory -Path $logDir | Out-Null }

function Test-Port($port) {
    $c = New-Object System.Net.Sockets.TcpClient
    try { $c.Connect('127.0.0.1', $port); return $true }
    catch { return $false }
    finally { $c.Close() }
}

function Test-Ready($url, $pattern, $port) {
    if (-not (Test-Port $port)) { return $false }
    try {
        $r = Invoke-WebRequest -Uri $url -UseBasicParsing -TimeoutSec 5
        return ($r.StatusCode -eq 200 -and $r.Content -match $pattern)
    } catch { return $false }
}

function Wait-Ready($url, $pattern, $port, $seconds, $name) {
    $deadline = (Get-Date).AddSeconds($seconds)
    while ((Get-Date) -lt $deadline) {
        if (Test-Ready $url $pattern $port) { return $true }
        Start-Sleep 3
    }
    Write-Host "[X] $name 未就绪：$url 超时 ${seconds}s（原因见 $logDir）" -ForegroundColor Red
    return $false
}

# pom 目标 Java 17，PATH 上的 java 常是 1.8（起 jar 会 UnsupportedClassVersionError 秒退）
# 按 JDK_HOME -> JAVA_HOME -> 常见安装目录 -> PATH 顺序挑主版本 >= 17 的
function Resolve-Jdk17 {
    $cands = @()
    foreach ($h in @($env:JDK_HOME, $env:JAVA_HOME)) {
        if ($h) { $cands += (Join-Path $h 'bin\java.exe') }
    }
    $cands += Get-ChildItem 'C:\Program Files\Java\jdk-*', 'D:\ProgramData\jdk-*', 'C:\Program Files\Eclipse Adoptium\jdk-*' -Directory -ErrorAction SilentlyContinue |
        ForEach-Object { Join-Path $_.FullName 'bin\java.exe' }
    $cmd = Get-Command java -ErrorAction SilentlyContinue
    if ($cmd) { $cands += $cmd.Source }
    foreach ($c in $cands) {
        if (-not $c -or -not (Test-Path $c)) { continue }
        $raw = (& $c -version 2>&1 | Out-String)
        if ($raw -match 'version\s+"(\d+)' -and [int]$Matches[1] -ge 17) {
            return [pscustomobject]@{ Path = $c; Major = [int]$Matches[1] }
        }
    }
    return $null
}

# 源码（排除 target/）比 jar 新 => 这个 jar 不能复用
function Test-JarStale($jarPath) {
    if (-not (Test-Path $jarPath)) { return $true }
    $jarTime = (Get-Item $jarPath).LastWriteTime
    $newer = Get-ChildItem -Path (Join-Path $root 'ruoyi-backend') -Recurse -File -Include *.java, *.xml, *.yml, *.properties -ErrorAction SilentlyContinue |
        Where-Object { $_.FullName -notmatch '\\target\\' -and $_.LastWriteTime -gt $jarTime } |
        Select-Object -First 1
    return ($null -ne $newer)
}

# 启动前把上一轮日志挪成 .prev.log，避免覆盖掉排障线索
function Start-LogPair($base) {
    $out = Join-Path $logDir "$base.log"
    $err = Join-Path $logDir "$base.err.log"
    foreach ($p in @($out, $err)) {
        if (Test-Path $p) { Move-Item $p ($p -replace '\.log$', '.prev.log') -Force -ErrorAction SilentlyContinue }
    }
    return @{ Out = $out; Err = $err }
}

# ---------- 1. Docker 守护进程 ----------
Write-Host '==> [1/4] 检查 Docker 守护进程...' -ForegroundColor Cyan
docker info *> $null
if ($LASTEXITCODE -ne 0) {
    Write-Host '    Docker 未运行，尝试启动 Docker Desktop...'
    $dd = 'D:\ProgramData\Docker\resources\Docker Desktop.exe'
    $backend = 'D:\ProgramData\Docker\resources\com.docker.backend.exe'
    Start-Process $dd -ErrorAction SilentlyContinue
    Start-Sleep 10
    docker info *> $null
    if ($LASTEXITCODE -ne 0) {
        # 兜底：直接启动后端进程（绕开 URL-handler 启动缺陷）
        Write-Host '    通过 com.docker.backend.exe 启动...'
        Start-Process $backend -ErrorAction SilentlyContinue
    }
    $ok = $false
    for ($i = 0; $i -lt 40; $i++) {
        Start-Sleep 5
        docker info *> $null
        if ($LASTEXITCODE -eq 0) { $ok = $true; break }
    }
    if (-not $ok) { Write-Host '[X] Docker 守护进程启动失败' -ForegroundColor Red; exit 1 }
}
Write-Host '    Docker 守护进程 OK' -ForegroundColor Green

# ---------- 2. MySQL / Redis 容器 ----------
Write-Host '==> [2/4] 启动 MySQL(3308)/Redis(6381) 容器...' -ForegroundColor Cyan
Push-Location $root
docker compose up -d 2>&1 | Out-Null
Pop-Location
$deadline = (Get-Date).AddSeconds(120)
$healthy = 0
do {
    Start-Sleep 5
    # 容器名来自 docker-compose.yml 的 container_name（sunyun-mysql / sunyun-redis），勿按服务名过滤
    $healthy = (docker ps --filter "name=sunyun-" --format "{{.Names}} {{.Status}}" | Select-String "healthy" -SimpleMatch).Count
} while ($healthy -lt 2 -and (Get-Date) -lt $deadline)
if ($healthy -lt 2) { Write-Host '[X] 容器未就绪' -ForegroundColor Red; exit 1 }
Write-Host '    MySQL / Redis healthy' -ForegroundColor Green

# ---------- 3. 后端 ----------
Write-Host '==> [3/4] 启动后端 ruoyi-admin (8080)...' -ForegroundColor Cyan
$jar = Join-Path $root 'ruoyi-backend\ruoyi-admin\target\ruoyi-admin.jar'
$backendUrl = 'http://127.0.0.1:8080/captchaImage'
if (Test-Ready $backendUrl '"code":\s*200' 8080) {
    if (Test-JarStale $jar) {
        Write-Host '    ! 8080 上跑的是旧 jar（后端源码比它新）；改过代码请先跑 stop-all.ps1 再启动' -ForegroundColor Yellow
    }
    Write-Host '    后端已在运行，跳过启动' -ForegroundColor Green
} else {
    $jdk = Resolve-Jdk17
    if (-not $jdk) {
        Write-Host '[X] 未找到 Java 17+ 运行时（PATH 上的 java 版本过低，jar 会秒退）' -ForegroundColor Red
        Write-Host '    设 JDK_HOME 或 JAVA_HOME 指向 JDK 17/21 后重试，例如 D:\ProgramData\jdk-21' -ForegroundColor Red
        exit 1
    }
    $jdkHome = Split-Path (Split-Path $jdk.Path -Parent) -Parent
    $env:JAVA_HOME = $jdkHome
    $env:Path = (Join-Path $jdkHome 'bin') + ';' + $env:Path
    Write-Host "    后端 JDK: $jdkHome (java $($jdk.Major))"

    if (Test-JarStale $jar) {
        Write-Host '    jar 缺失或落后于源码，执行 Maven 打包（日志 logs\mvn.log）...'
        Push-Location (Join-Path $root 'ruoyi-backend')
        mvn -DskipTests -pl ruoyi-admin -am package 2>&1 | Out-File -FilePath (Join-Path $logDir 'mvn.log') -Encoding utf8
        $mvnExit = $LASTEXITCODE
        Pop-Location
        if ($mvnExit -ne 0) { Write-Host '[X] Maven 打包失败，详见 logs\mvn.log' -ForegroundColor Red; exit 1 }
    }
    $blogs = Start-LogPair 'backend'
    Start-Process $jdk.Path -ArgumentList "-jar", "`"$jar`"" `
        -WorkingDirectory (Join-Path $root 'ruoyi-backend') `
        -RedirectStandardOutput $blogs.Out `
        -RedirectStandardError $blogs.Err `
        -WindowStyle Hidden
    if (-not (Wait-Ready $backendUrl '"code":\s*200' 8080 180 '后端')) { exit 1 }
}
Write-Host '    后端 OK: http://localhost:8080' -ForegroundColor Green

# ---------- 4. 前端 ----------
Write-Host '==> [4/4] 启动前端 ruoyi-frontend (80)...' -ForegroundColor Cyan
$frontendUrl = 'http://127.0.0.1:80/'
if (Test-Ready $frontendUrl 'id="app"' 80) {
    Write-Host '    前端已在运行，跳过启动' -ForegroundColor Green
} else {
    if (-not (Test-Path (Join-Path $root 'ruoyi-frontend\node_modules'))) {
        Write-Host '    安装前端依赖（npmmirror 源，日志 logs\npm-install.log）...'
        Push-Location (Join-Path $root 'ruoyi-frontend')
        npm install --registry=https://registry.npmmirror.com 2>&1 | Out-File -FilePath (Join-Path $logDir 'npm-install.log') -Encoding utf8
        $npmExit = $LASTEXITCODE
        Pop-Location
        if ($npmExit -ne 0) { Write-Host '[X] 前端依赖安装失败，详见 logs\npm-install.log' -ForegroundColor Red; exit 1 }
    }
    $flogs = Start-LogPair 'frontend'
    Start-Process "$env:ComSpec" -ArgumentList '/c', 'npm run dev' `
        -WorkingDirectory (Join-Path $root 'ruoyi-frontend') `
        -RedirectStandardOutput $flogs.Out `
        -RedirectStandardError $flogs.Err `
        -WindowStyle Hidden
    if (-not (Wait-Ready $frontendUrl 'id="app"' 80 120 '前端')) {
        if (Test-Port 80) { Write-Host '    80 端口已被其他程序占用（IIS / 别的 dev server），vite 没抢下来；改 ruoyi-frontend\vite.config.js 的 server.port 或先释放 80' -ForegroundColor Red }
        exit 1
    }
}
Write-Host '    前端 OK: http://localhost:80' -ForegroundColor Green

Write-Host ''
Write-Host '================ 保税维修工作台已启动 ================' -ForegroundColor Yellow
Write-Host '  访问地址: http://localhost:80   账号: admin / admin123' -ForegroundColor Yellow
Write-Host '  后端接口: http://localhost:8080' -ForegroundColor Yellow
Write-Host '  日志目录: logs\  (backend.log / frontend.log)' -ForegroundColor Yellow
Write-Host '======================================================' -ForegroundColor Yellow
