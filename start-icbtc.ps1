# ICBTC - one-click start of the whole microservice platform + panel demo (Windows)
# Double-click the "ICBTC Demo - Start" desktop shortcut (created on the first run), or:
#   powershell -ExecutionPolicy Bypass -File .\start-icbtc.ps1                 start everything
#   powershell -ExecutionPolicy Bypass -File .\start-icbtc.ps1 -CheckOnly      final checks only
#   ... -LiveLlmCheck   also ask Gemini one question (uses API tokens - only when you want it)
#   ... -NoLlm          run with the offline rule engines only (no Gemini calls at all)
#   ... -H2             use local H2 files instead of PostgreSQL
#   ... -ResetData      wipe the demo databases and start from fresh seed data
#   ... -DevServer      serve the frontend with the Vite dev server instead of a production build
#
# What it starts (each service logs to logs\<service>.log):
#   kafka-broker          Kafka (KRaft, port chosen at start) + :8090 health/info
#   core-banking-service  :8081  banking, agents, AI copilot, approvals, knowledge base
#   data-quality-service  :8084  legacy data profiling, dry-run migration, dual-run
#   notification-service  :8083  consumes Kafka events, in-app + webhook notifications
#   api-gateway           :8080  single entry point (routes /api/... to the services)
#   frontend              :5173  React app (proxies /api to the gateway)
#   dev tunnel            https://icbtc-demo-5173.use2.devtunnels.ms  (same phone link every time)
#
# Databases: PostgreSQL (icbtc_core, icbtc_dq, icbtc_notify) when POSTGRES_ADMIN_PASSWORD is set in
# icbtc-local-env.txt; otherwise local H2 files under data\ (both keep data across restarts).
# Secrets live in icbtc-local-env.txt next to this script (git-ignored - never commit it).
# NOTE: this file is plain ASCII on purpose - Windows PowerShell 5.1 misreads
# non-ASCII characters (such as em-dashes) in UTF-8 files without a BOM.

param([switch]$CheckOnly, [switch]$LiveLlmCheck, [switch]$NoLlm, [switch]$H2, [switch]$ResetData, [switch]$DevServer)

$DemoPassword = "testing"     # password for every seeded demo user (demo only)
$TunnelName = "icbtc-demo"    # permanent dev tunnel -> fixed phone link
$ServicePorts = @(8080, 8081, 8083, 8084, 8090, 9092, 5173)

$ErrorActionPreference = "Stop"
$RepoRoot = Split-Path -Parent $MyInvocation.MyCommand.Path
Set-Location $RepoRoot
$ToolsDir = Join-Path $env:LOCALAPPDATA "Tools"
New-Item -ItemType Directory -Force -Path $ToolsDir | Out-Null

function Refresh-Path {
    $machine = [Environment]::GetEnvironmentVariable("Path", "Machine")
    $user = [Environment]::GetEnvironmentVariable("Path", "User")
    $env:Path = "$machine;$user"
}

function Add-ToUserPath($dir) {
    $userPath = [Environment]::GetEnvironmentVariable("Path", "User")
    if ($userPath -notlike "*$dir*") {
        [Environment]::SetEnvironmentVariable("Path", "$userPath;$dir", "User")
    }
    if ($env:Path -notlike "*$dir*") { $env:Path = "$env:Path;$dir" }
}

function Update-WingetSource {
    if (Get-Command winget -ErrorAction SilentlyContinue) {
        Write-Host "Refreshing the winget package list (fixes stale search results)..." -ForegroundColor Yellow
        try { winget source update --name winget | Out-Null } catch { }
        try { winget source update --name msstore | Out-Null } catch { }
        Refresh-Path
    }
}

# Java 25 is used as installed - no version check, no separate JDK install.

function Install-Maven {
    Write-Host "Installing Maven with winget..." -ForegroundColor Yellow
    winget install --id Apache.Maven --accept-source-agreements --accept-package-agreements
    Refresh-Path
    if (Get-Command mvn -ErrorAction SilentlyContinue) { return }
    Write-Host "winget could not find Maven - downloading it directly from Apache..." -ForegroundColor Yellow
    $zip = Join-Path $ToolsDir "apache-maven-3.9.9-bin.zip"
    $urls = @(
        "https://dlcdn.apache.org/maven/maven-3/3.9.9/binaries/apache-maven-3.9.9-bin.zip",
        "https://archive.apache.org/dist/maven/maven-3/3.9.9/binaries/apache-maven-3.9.9-bin.zip"
    )
    $done = $false
    foreach ($u in $urls) {
        try {
            Invoke-WebRequest -Uri $u -OutFile $zip -UseBasicParsing
            $done = $true
            break
        } catch {
            Write-Host "Download from $u failed, trying the next mirror..." -ForegroundColor Yellow
        }
    }
    if (-not $done) { throw "Could not download Maven from Apache. Check your internet connection and try again." }
    Expand-Archive -Path $zip -DestinationPath $ToolsDir -Force
    Remove-Item $zip -ErrorAction SilentlyContinue
    $mvnBin = Join-Path $ToolsDir "apache-maven-3.9.9\bin"
    if (-not (Test-Path (Join-Path $mvnBin "mvn.cmd"))) { throw "Maven download finished but $mvnBin\mvn.cmd was not found" }
    Add-ToUserPath $mvnBin
    Refresh-Path
    if (-not (Get-Command mvn -ErrorAction SilentlyContinue)) { throw "Maven was extracted to $mvnBin but mvn is still not on PATH" }
}

function Ensure-Command($name, $wingetId, $displayName, $manualUrl) {
    if (Get-Command $name -ErrorAction SilentlyContinue) {
        $ver = (cmd /c "$name --version 2>nul" | Select-Object -First 1)
        Write-Host "[ok] $displayName found: $ver" -ForegroundColor Green
        return
    }
    if (-not (Get-Command winget -ErrorAction SilentlyContinue)) {
        Write-Host "winget is not available, so I cannot install $displayName for you." -ForegroundColor Red
        Write-Host "Install it manually from $manualUrl, then run this script again."
        exit 1
    }
    Write-Host "Installing $displayName with winget (this takes a few minutes)..." -ForegroundColor Yellow
    winget install --id $wingetId --accept-source-agreements --accept-package-agreements
    Refresh-Path
    if (-not (Get-Command $name -ErrorAction SilentlyContinue)) {
        Write-Host "Could not install $displayName with winget." -ForegroundColor Red
        Write-Host "Install it manually from $manualUrl, then run this script again."
        exit 1
    }
}


# --- Panel demo helpers -------------------------------------------------------

# Runs a native command without PowerShell 5.1 turning its stderr into a terminating error.
function Invoke-Native($exe, [string[]]$argList) {
    $oldPref = $ErrorActionPreference
    $ErrorActionPreference = "Continue"
    $out = & $exe @argList 2>&1 | ForEach-Object { "$_" }
    $code = $LASTEXITCODE
    $ErrorActionPreference = $oldPref
    return [pscustomobject]@{ Code = $code; Text = ($out -join "`n") }
}

function Wait-Http($url, $tries) {
    for ($i = 0; $i -lt $tries; $i++) {
        try {
            $r = Invoke-WebRequest -Uri $url -UseBasicParsing -TimeoutSec 5
            if ($r.StatusCode -eq 200) { return $true }
        } catch { Start-Sleep -Seconds 2 }
    }
    return $false
}

# Stops the java/node process listening on a port (only those - never anything else).
function Stop-PortOwner($port) {
    $pids = Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue |
        Select-Object -ExpandProperty OwningProcess -Unique
    foreach ($p in $pids) {
        $proc = Get-Process -Id $p -ErrorAction SilentlyContinue
        if ($proc -and ($proc.ProcessName -in @("java", "node"))) {
            Write-Host "Stopping $($proc.ProcessName) on port $port (pid $p)" -ForegroundColor Yellow
            Stop-Process -Id $p -Force -ErrorAction SilentlyContinue
        }
    }
}

function Get-DevTunnelExe {
    $cmd = Get-Command devtunnel -ErrorAction SilentlyContinue
    if ($cmd) { return $cmd.Source }
    $found = Get-ChildItem (Join-Path $env:LOCALAPPDATA "Microsoft\WinGet\Packages") -Filter devtunnel.exe -Recurse -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($found) { return $found.FullName }
    return $null
}

function Stop-TunnelKeeper {
    Get-CimInstance Win32_Process -Filter "Name='powershell.exe'" -ErrorAction SilentlyContinue |
        Where-Object { $_.CommandLine -like "*ICBTC-TUNNEL-KEEPER*" } |
        ForEach-Object { Stop-Process -Id $_.ProcessId -Force -ErrorAction SilentlyContinue }
    Get-Process devtunnel -ErrorAction SilentlyContinue | Stop-Process -Force -ErrorAction SilentlyContinue
}

# Opens the "ICBTC tunnel keeper" window. It:
#  - hosts the permanent tunnel, so the phone link is always the same URL;
#  - checks the phone link every 15 s and restarts the tunnel if it stops answering
#    (for example right after you switch Wi-Fi networks or move to a phone hotspot);
#  - keeps the laptop and screen awake while the window is open (nothing is changed
#    in your power settings - closing the window returns to normal).
function Start-TunnelKeeper($dtExe, $tunnelId, $publicUrl) {
    $keeper = @'
# ICBTC-TUNNEL-KEEPER
$host.UI.RawUI.WindowTitle = "ICBTC tunnel keeper - keep this window open during the demo"
$dt = "__DT__"; $tunnel = "__TUNNEL__"; $url = "__URL__"
Add-Type -Namespace Icbtc -Name Power -MemberDefinition '[DllImport("kernel32.dll")] public static extern uint SetThreadExecutionState(uint esFlags);'
# ES_CONTINUOUS | ES_SYSTEM_REQUIRED | ES_DISPLAY_REQUIRED
function Stay-Awake { [Icbtc.Power]::SetThreadExecutionState([uint32]2147483651) | Out-Null }
Write-Host "Phone link: $url/login" -ForegroundColor Green
Write-Host "Keeping the laptop awake while this window is open. Switching networks is fine - the link reconnects by itself." -ForegroundColor Green
while ($true) {
    Stay-Awake
    Write-Host "$(Get-Date -Format T)  starting tunnel $tunnel" -ForegroundColor Cyan
    $p = Start-Process -FilePath $dt -ArgumentList "host", $tunnel -NoNewWindow -PassThru
    Start-Sleep -Seconds 10
    $fails = 0
    while (-not $p.HasExited) {
        Stay-Awake
        Start-Sleep -Seconds 15
        $localUp = $true
        try { Invoke-WebRequest "http://localhost:5173/" -UseBasicParsing -TimeoutSec 5 | Out-Null } catch { $localUp = $false }
        if (-not $localUp) { Write-Host "$(Get-Date -Format T)  frontend on :5173 is not running" -ForegroundColor Yellow; continue }
        try { Invoke-WebRequest "$url/" -UseBasicParsing -TimeoutSec 10 | Out-Null; $fails = 0 }
        catch { $fails++; Write-Host "$(Get-Date -Format T)  phone link not answering ($fails/3)" -ForegroundColor Yellow }
        if ($fails -ge 3) {
            Write-Host "$(Get-Date -Format T)  restarting the tunnel (network change?)" -ForegroundColor Yellow
            Stop-Process -Id $p.Id -Force -ErrorAction SilentlyContinue
            break
        }
    }
    Start-Sleep -Seconds 3
}
'@
    $keeper = $keeper.Replace("__DT__", $dtExe).Replace("__TUNNEL__", $tunnelId).Replace("__URL__", $publicUrl)
    $encoded = [Convert]::ToBase64String([Text.Encoding]::Unicode.GetBytes($keeper))
    # The marker in the command line lets Stop-TunnelKeeper find this window again.
    Start-Process powershell -ArgumentList "-NoProfile", "-ExecutionPolicy", "Bypass", "-NoExit", "-Command", "`$m='ICBTC-TUNNEL-KEEPER'; iex ([Text.Encoding]::Unicode.GetString([Convert]::FromBase64String('$encoded')))"
}

function Test-Login($baseUrl) {
    try {
        $body = @{ username = "admin@abcbank.demo"; password = $DemoPassword } | ConvertTo-Json
        $r = Invoke-WebRequest -Uri "$baseUrl/api/v1/auth/login" -Method Post -ContentType "application/json" -Body $body -UseBasicParsing -TimeoutSec 15
        return ($r.StatusCode -eq 200)
    } catch { return $false }
}

# Asks the Knowledge Assistant one question and reports which LLM answered.
# Returns the provider/model string (e.g. "gemini / gemini-3.6-flash"), or $null on failure.
function Get-LiveAnswerProvider($baseUrl) {
    try {
        $login = @{ username = "admin@abcbank.demo"; password = $DemoPassword } | ConvertTo-Json
        $token = (Invoke-RestMethod -Uri "$baseUrl/api/v1/auth/login" -Method Post -ContentType "application/json" -Body $login -TimeoutSec 15).token
        $ask = @{ question = "What is the savings account interest rate?" } | ConvertTo-Json
        $r = Invoke-RestMethod -Uri "$baseUrl/api/v1/knowledge/ask" -Method Post -ContentType "application/json" -Body $ask -Headers @{ Authorization = "Bearer $token" } -TimeoutSec 60
        return "$($r.provider) / $($r.model)"
    } catch { return $null }
}

function Test-Url($url) {
    try { return ((Invoke-WebRequest -Uri $url -UseBasicParsing -TimeoutSec 15).StatusCode -eq 200) } catch { return $false }
}

# Final pre-demo checklist. Returns the number of failed checks.

# --- Microservice helpers -----------------------------------------------------

$LogDir = Join-Path $RepoRoot "logs"
$DataDir = Join-Path $RepoRoot "data"
New-Item -ItemType Directory -Force -Path $LogDir, $DataDir | Out-Null

function Get-Token($username) {
    try {
        $body = @{ username = $username; password = $DemoPassword } | ConvertTo-Json
        return (Invoke-RestMethod -Uri "http://localhost:8080/api/v1/auth/login" -Method Post -ContentType "application/json" -Body $body -TimeoutSec 15).token
    } catch { return $null }
}

# Starts one Java service hidden, with its own environment variables and a log file,
# then waits for its health endpoint.
function Start-JavaService($name, $jar, [hashtable]$vars, $healthUrl, $tries) {
    foreach ($k in $vars.Keys) { Set-Item "env:$k" $vars[$k] }
    $log = Join-Path $LogDir "$name.log"
    Start-Process -FilePath "java" -ArgumentList "-Xmx400m", "--enable-native-access=ALL-UNNAMED", "-jar", "`"$jar`"" -WorkingDirectory $RepoRoot -WindowStyle Hidden -RedirectStandardOutput $log -RedirectStandardError "$log.err" | Out-Null
    foreach ($k in $vars.Keys) { Remove-Item "env:$k" -ErrorAction SilentlyContinue }
    Write-Host "Starting $name (log: logs\$name.log) ..." -ForegroundColor Yellow
    if (Wait-Http $healthUrl $tries) {
        Write-Host "[ok] $name is up" -ForegroundColor Green
        return $true
    }
    Write-Host "[!!] $name did not come up - see logs\$name.log" -ForegroundColor Red
    return $false
}

function Find-Psql {
    $p = Get-ChildItem "C:\Program Files\PostgreSQL\*\bin\psql.exe" -ErrorAction SilentlyContinue | Sort-Object FullName -Descending | Select-Object -First 1
    if ($p) { return $p.FullName }
    $c = Get-Command psql -ErrorAction SilentlyContinue
    if ($c) { return $c.Source }
    return $null
}

# Creates the icbtc role and the three service databases on the local PostgreSQL
# (idempotent). Needs the PostgreSQL admin password from icbtc-local-env.txt.
function Initialize-Postgres {
    $admin = "$env:POSTGRES_ADMIN_PASSWORD".Trim()
    if (-not $admin) { return $false }
    $psql = Find-Psql
    if (-not $psql) { Write-Host "[!!] psql not found - using H2 files instead of PostgreSQL." -ForegroundColor Yellow; return $false }
    $adminUser = if ("$env:POSTGRES_ADMIN_USER".Trim()) { "$env:POSTGRES_ADMIN_USER".Trim() } else { "postgres" }
    $env:PGPASSWORD = $admin
    try {
        $ok = Invoke-Native $psql @("-h", "localhost", "-U", $adminUser, "-d", "postgres", "-tAc", "SELECT 1")
        if ($ok.Code -ne 0) { Write-Host "[!!] Could not log in to PostgreSQL as $adminUser - check POSTGRES_ADMIN_PASSWORD. Using H2 files." -ForegroundColor Yellow; return $false }
        $pw = $env:ICBTC_DB_PASSWORD
        $role = Invoke-Native $psql @("-h", "localhost", "-U", $adminUser, "-d", "postgres", "-tAc", "SELECT 1 FROM pg_roles WHERE rolname='icbtc'")
        $stmt = if ($role.Text.Trim() -eq "1") { "ALTER ROLE icbtc WITH LOGIN PASSWORD '$pw'" } else { "CREATE ROLE icbtc WITH LOGIN PASSWORD '$pw'" }
        Invoke-Native $psql @("-h", "localhost", "-U", $adminUser, "-d", "postgres", "-c", $stmt) | Out-Null
        foreach ($db in @("icbtc_core", "icbtc_dq", "icbtc_notify")) {
            if ($ResetData) {
                Invoke-Native $psql @("-h", "localhost", "-U", $adminUser, "-d", "postgres", "-c", "DROP DATABASE IF EXISTS $db WITH (FORCE)") | Out-Null
            }
            $has = Invoke-Native $psql @("-h", "localhost", "-U", $adminUser, "-d", "postgres", "-tAc", "SELECT 1 FROM pg_database WHERE datname='$db'")
            if ($has.Text.Trim() -ne "1") {
                Invoke-Native $psql @("-h", "localhost", "-U", $adminUser, "-d", "postgres", "-c", "CREATE DATABASE $db OWNER icbtc") | Out-Null
                Write-Host "Created PostgreSQL database $db" -ForegroundColor Green
            }
        }
        return $true
    } finally {
        Remove-Item env:PGPASSWORD -ErrorAction SilentlyContinue
    }
}

function Test-JarsStale {
    $pairs = @(
        @("backend", "backend\target\icbtc-backend-0.1.0-SNAPSHOT.jar"),
        @("services\kafka-broker", "services\kafka-broker\target\icbtc-kafka-broker-0.1.0-SNAPSHOT.jar"),
        @("services\notification-service", "services\notification-service\target\icbtc-notification-service-0.1.0-SNAPSHOT.jar"),
        @("services\data-quality-service", "services\data-quality-service\target\icbtc-data-quality-service-0.1.0-SNAPSHOT.jar"),
        @("services\api-gateway", "services\api-gateway\target\icbtc-api-gateway-0.1.0-SNAPSHOT.jar"))
    foreach ($p in $pairs) {
        $jar = Join-Path $RepoRoot $p[1]
        if (-not (Test-Path $jar)) { return $true }
        # A runnable Spring Boot jar is tens of MB; a small one is a half-finished build (e.g. an interrupted mvn run).
        if ((Get-Item $jar).Length -lt 5MB) { return $true }
        $t = (Get-Item $jar).LastWriteTime
        $src = Join-Path $RepoRoot $p[0]
        if (Get-ChildItem (Join-Path $src "src\main"), (Join-Path $src "pom.xml") -Recurse -File -ErrorAction SilentlyContinue | Where-Object { $_.LastWriteTime -gt $t } | Select-Object -First 1) { return $true }
    }
    return $false
}

# End-to-end event check: re-profiling legacy data publishes DQ_PROFILE_COMPLETED to Kafka;
# the notification service must turn it into a notification for data engineers.
function Test-EventRoundTrip {
    $token = Get-Token "data@abcbank.demo"
    if (-not $token) { return $false }
    $h = @{ Authorization = "Bearer $token" }
    try {
        # Compare the newest notification id (the list is capped at 50, so a count stops growing
        # once PostgreSQL keeps older notifications across restarts).
        $newest = { $ids = @((Invoke-RestMethod "http://localhost:8080/api/v1/notifications" -Headers $h -TimeoutSec 10).items | ForEach-Object { [long]$_.id }); if ($ids.Count) { ($ids | Measure-Object -Maximum).Maximum } else { 0 } }
        $before = & $newest
        Invoke-RestMethod "http://localhost:8080/api/v1/data-quality/profile" -Method Post -Headers $h -TimeoutSec 60 | Out-Null
        for ($i = 0; $i -lt 15; $i++) {
            Start-Sleep -Seconds 1
            if ((& $newest) -gt $before) { return $true }
        }
    } catch { }
    return $false
}

function Get-LlmMode {
    try {
        $t = Get-Token "admin@abcbank.demo"
        $s = Invoke-RestMethod "http://localhost:8080/api/v1/ai/status" -Headers @{ Authorization = "Bearer $t" } -TimeoutSec 10
        return "$($s.provider) (models: $(($s.modelChain) -join ', '))"
    } catch { return "unknown" }
}

# Final pre-demo checklist. Returns the number of failed checks.
function Invoke-DemoChecks($publicUrl) {
    Write-Host ""
    Write-Host "=== Final checks ===" -ForegroundColor Cyan
    $fails = 0
    $rows = @(
        @("Kafka broker (KRaft)", { Test-Url "http://localhost:8090/actuator/health" }),
        @("core-banking-service (:8081)", { Test-Url "http://localhost:8081/actuator/health" }),
        @("data-quality-service (:8084)", { Test-Url "http://localhost:8084/actuator/health" }),
        @("notification-service (:8083)", { Test-Url "http://localhost:8083/actuator/health" }),
        @("API gateway sees every service UP (:8080)", {
            try { (Invoke-RestMethod "http://localhost:8080/gateway/health" -TimeoutSec 15).status -eq "UP" } catch { $false } }),
        @("Frontend (:5173)", { Test-Url "http://localhost:5173/" }),
        @("Login works with password '$DemoPassword'", { Test-Login "http://localhost:5173" }),
        @("Event-driven flow: data-quality -> Kafka -> notification", { Test-EventRoundTrip })
    )
    if ($LiveLlmCheck) {
        $rows += , @("Gemini LLM answers live (uses tokens)", {
            $who = Get-LiveAnswerProvider "http://localhost:5173"
            if ($who) { Write-Host "         answered by: $who" -ForegroundColor Gray }
            return ($who -like "gemini*")
        })
    }
    if ($publicUrl) {
        $rows += , @("Phone link opens ($publicUrl)", { Test-Url "$publicUrl/login" })
        $rows += , @("Login works over the phone link", { Test-Login $publicUrl })
        $rows += , @("QR join screen opens over the phone link", { Test-Url "$publicUrl/join" })
    } else {
        $rows += , @("Phone link (dev tunnel) configured", { $false })
    }
    $rows += , @("Tunnel keeper window running (keeps link up + laptop awake)", {
        [bool](Get-CimInstance Win32_Process -Filter "Name='powershell.exe'" -ErrorAction SilentlyContinue | Where-Object { $_.CommandLine -like "*ICBTC-TUNNEL-KEEPER*" })
    })
    foreach ($row in $rows) {
        $ok = & $row[1]
        if ($ok) { Write-Host "  [PASS] $($row[0])" -ForegroundColor Green }
        else { Write-Host "  [FAIL] $($row[0])" -ForegroundColor Red; $fails++ }
    }
    Write-Host "  [INFO] AI provider: $(Get-LlmMode)" -ForegroundColor Gray
    if (-not $LiveLlmCheck) { Write-Host "  [INFO] Gemini live check skipped to save tokens (use the 'Gemini Live Check' shortcut when you want it)." -ForegroundColor Gray }
    Write-Host "  [INFO] Database: $script:DbMode" -ForegroundColor Gray

    $battery = Get-CimInstance Win32_Battery -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($battery -and $battery.BatteryStatus -ne 2) {
        Write-Host "  [WARN] Running on battery ($($battery.EstimatedChargeRemaining)%). Plug in the charger for the demo." -ForegroundColor Yellow
    } elseif ($battery) {
        Write-Host "  [PASS] Charger plugged in ($($battery.EstimatedChargeRemaining)%)" -ForegroundColor Green
    }
    $sleepHex = (powercfg /query SCHEME_CURRENT SUB_SLEEP STANDBYIDLE 2>$null | Select-String "Current AC Power Setting Index") -replace ".*0x", ""
    if ($sleepHex) {
        $mins = [math]::Round([Convert]::ToInt32("$sleepHex".Trim(), 16) / 60)
        $desc = if ($mins -eq 0) { "never" } else { "after $mins min" }
        Write-Host "  [INFO] Windows sleep when plugged in: $desc - the tunnel keeper window blocks this while it is open." -ForegroundColor Gray
    }
    Write-Host "  [INFO] Do NOT close the laptop lid during the demo (that still sleeps the laptop and drops the phone link)." -ForegroundColor Gray
    $lan = Get-NetIPAddress -AddressFamily IPv4 -ErrorAction SilentlyContinue |
        Where-Object { $_.IPAddress -notlike "127.*" -and $_.IPAddress -notlike "169.254.*" -and $_.PrefixOrigin -ne "WellKnown" } |
        Select-Object -First 1 -ExpandProperty IPAddress
    if ($lan) { Write-Host "  [INFO] Same-Wi-Fi address on this network: http://${lan}:5173 (changes with the network; the phone link does not)" -ForegroundColor Gray }

    if ($fails -eq 0) { Write-Host "All checks passed - ready for the panel." -ForegroundColor Green }
    else { Write-Host "$fails check(s) failed - see above and the logs folder. Re-run the start shortcut to restart everything." -ForegroundColor Red }
    return $fails
}

# Desktop shortcuts: start everything, final checks only, and an opt-in Gemini live check.
function New-DemoShortcuts {
    $desktop = [Environment]::GetFolderPath("Desktop")
    $script = Join-Path $RepoRoot "start-icbtc.ps1"
    $shell = New-Object -ComObject WScript.Shell
    $items = @(
        @("ICBTC Demo - Start.lnk", "-NoProfile -ExecutionPolicy Bypass -File `"$script`""),
        @("ICBTC Demo - Final Checks.lnk", "-NoProfile -ExecutionPolicy Bypass -File `"$script`" -CheckOnly"),
        @("ICBTC Demo - Gemini Live Check.lnk", "-NoProfile -ExecutionPolicy Bypass -File `"$script`" -CheckOnly -LiveLlmCheck")
    )
    foreach ($item in $items) {
        $path = Join-Path $desktop $item[0]
        if (-not (Test-Path $path)) {
            $lnk = $shell.CreateShortcut($path)
            $lnk.TargetPath = "powershell.exe"
            $lnk.Arguments = $item[1]
            $lnk.WorkingDirectory = $RepoRoot
            $lnk.Save()
            Write-Host "Created desktop shortcut: $($item[0])" -ForegroundColor Green
        }
    }
}

function Stop-Everything {
    Stop-TunnelKeeper
    foreach ($p in $ServicePorts) { Stop-PortOwner $p }
}

if (-not $CheckOnly) {
# --- 1. Prerequisites -------------------------------------------------------
Write-Host "=== ICBTC local run - checking prerequisites ===" -ForegroundColor Cyan
# Only refresh winget when something is actually missing (saves time on demo day).
if (-not ((Get-Command java -EA SilentlyContinue) -and (Get-Command mvn -EA SilentlyContinue) -and (Get-Command node -EA SilentlyContinue))) { Update-WingetSource }

Ensure-Command "java" "EclipseAdoptium.Temurin.25.JDK" "Java 25" "https://adoptium.net/temurin/releases/?version=25\"

if (-not (Get-Command mvn -ErrorAction SilentlyContinue)) { Install-Maven }
$ver = (cmd /c "mvn --version 2>nul" | Select-Object -First 1)
Write-Host "[ok] Maven found: $ver" -ForegroundColor Green

Ensure-Command "node" "OpenJS.NodeJS.LTS" "Node.js" "https://nodejs.org/en/download"
Ensure-Command "npm"  "OpenJS.NodeJS.LTS" "npm" "https://nodejs.org/en/download"

}

# --- 2. Secrets, AI mode and database ----------------------------------------
Write-Host ""
Write-Host "=== Secrets ===" -ForegroundColor Cyan
$envFile = Join-Path $RepoRoot "icbtc-local-env.txt"
if (Test-Path $envFile) {
    Get-Content $envFile | ForEach-Object {
        $line = $_.Trim()
        if ($line -and -not $line.StartsWith("#")) {
            $idx = $line.IndexOf("=")
            if ($idx -gt 0) {
                Set-Item "env:$($line.Substring(0, $idx).Trim())" $line.Substring($idx + 1).Trim()
            }
        }
    }
    Write-Host "[ok] Loaded icbtc-local-env.txt" -ForegroundColor Green
}
if (-not $env:ICBTC_JWT_SECRET) {
    $bytes = New-Object byte[] 32
    (New-Object System.Security.Cryptography.RNGCryptoServiceProvider).GetBytes($bytes)
    $env:ICBTC_JWT_SECRET = [Convert]::ToBase64String($bytes)
}
if (-not $env:ICBTC_DB_PASSWORD) {
    $chars = "abcdefghjkmnpqrstuvwxyzABCDEFGHJKMNPQRSTUVWXYZ23456789"
    $env:ICBTC_DB_PASSWORD = -join (1..20 | ForEach-Object { $chars[(Get-Random -Maximum $chars.Length)] })
}
$env:ICBTC_DEMO_PASSWORD = $DemoPassword
$GeminiPlaceholder = "paste-your-gemini-key-here"
$geminiKey = "$env:GEMINI_API_KEY".Trim()
if (-not $geminiKey -or $geminiKey -eq $GeminiPlaceholder) { $geminiKey = "$env:ICBTC_LLM_API_KEY".Trim() }
$hasGemini = [bool]($geminiKey -and $geminiKey -ne $GeminiPlaceholder)
@(
    "ICBTC_JWT_SECRET=$env:ICBTC_JWT_SECRET",
    "ICBTC_DEMO_PASSWORD=$env:ICBTC_DEMO_PASSWORD",
    "# Google AI Studio / Gemini API key (same key as ChirpQuest). Paste it after the = sign.",
    "GEMINI_API_KEY=$(if ($hasGemini) { $geminiKey } else { $GeminiPlaceholder })",
    "# Local PostgreSQL admin login (used once to create the icbtc user and databases). Leave empty to use H2 files.",
    "POSTGRES_ADMIN_USER=$(if ("$env:POSTGRES_ADMIN_USER".Trim()) { "$env:POSTGRES_ADMIN_USER".Trim() } else { 'postgres' })",
    "POSTGRES_ADMIN_PASSWORD=$("$env:POSTGRES_ADMIN_PASSWORD".Trim())",
    "# Generated password of the icbtc database user.",
    "ICBTC_DB_PASSWORD=$env:ICBTC_DB_PASSWORD",
    "# Optional: Teams/Slack incoming webhook URL for ACTION/WARN notifications (empty = simulated).",
    "ICBTC_NOTIFY_WEBHOOK_URL=$("$env:ICBTC_NOTIFY_WEBHOOK_URL".Trim())"
) | Out-File -FilePath $envFile -Encoding ascii
Write-Host "Demo password for every demo user: $DemoPassword" -ForegroundColor Green

if ($hasGemini -and -not $NoLlm) {
    $LlmProvider = "gemini"
    Write-Host "[ok] Gemini key found - agents use the real LLM (with rule-engine fallback)." -ForegroundColor Green
} else {
    $LlmProvider = "mock"
    if ($NoLlm) { Write-Host "[ok] -NoLlm: offline rule engines only, no Gemini calls." -ForegroundColor Green }
    else { Write-Host "[!!] No Gemini key - using the offline rule engines. Add GEMINI_API_KEY to $envFile to enable the LLM." -ForegroundColor Yellow }
}

if (-not $CheckOnly) {
    Write-Host ""
    Write-Host "=== Stopping any earlier ICBTC run ===" -ForegroundColor Cyan
    Stop-Everything

    Write-Host ""
    Write-Host "=== Database ===" -ForegroundColor Cyan
    $UsePostgres = (-not $H2) -and (Initialize-Postgres)
    if ($UsePostgres) {
        $script:DbMode = "PostgreSQL (icbtc_core, icbtc_dq, icbtc_notify on localhost:5432)"
    } else {
        if ($ResetData) { Remove-Item (Join-Path $DataDir "*") -Recurse -Force -ErrorAction SilentlyContinue }
        $script:DbMode = "H2 files in data\ (add POSTGRES_ADMIN_PASSWORD to use PostgreSQL)"
    }
    Write-Host "[ok] $script:DbMode" -ForegroundColor Green

    # --- 3. Build ----------------------------------------------------------
    Write-Host ""
    Write-Host "=== Build ===" -ForegroundColor Cyan
    Set-Location $RepoRoot
    if (Test-JarsStale) {
        Write-Host "Building all services (first build downloads dependencies - a few minutes)..." -ForegroundColor Yellow
        $env:MAVEN_OPTS = "--enable-native-access=ALL-UNNAMED"
        $oldPref = $ErrorActionPreference
        $ErrorActionPreference = "Continue"
        mvn -q -DskipTests package
        $buildExit = $LASTEXITCODE
        $ErrorActionPreference = $oldPref
        if ($buildExit -ne 0) { throw "Build failed (Maven exit code $buildExit). See the output above." }
    }
    Write-Host "[ok] All service jars are up to date" -ForegroundColor Green

    # --- 4. Services (order matters: broker -> core -> data quality -> notifications -> gateway)
    Write-Host ""
    Write-Host "=== Microservices ===" -ForegroundColor Cyan
    $common = @{ ICBTC_JWT_SECRET = $env:ICBTC_JWT_SECRET; ICBTC_KAFKA_BOOTSTRAP_SERVERS = "localhost:9092" }
    function Merge($a, $b) { $m = @{}; foreach ($k in $a.Keys) { $m[$k] = $a[$k] }; foreach ($k in $b.Keys) { $m[$k] = $b[$k] }; return $m }
    function Db($name, $h2file) {
        if ($UsePostgres) {
            return @{ SPRING_DATASOURCE_URL = "jdbc:postgresql://localhost:5432/$name"; SPRING_DATASOURCE_USERNAME = "icbtc"; SPRING_DATASOURCE_PASSWORD = $env:ICBTC_DB_PASSWORD }
        }
        return @{ SPRING_DATASOURCE_URL = "jdbc:h2:file:$((Join-Path $DataDir $h2file) -replace '\\','/');AUTO_SERVER=TRUE"; SPRING_DATASOURCE_USERNAME = "sa"; SPRING_DATASOURCE_PASSWORD = "" }
    }
    $jar = @{
        broker = Join-Path $RepoRoot "services\kafka-broker\target\icbtc-kafka-broker-0.1.0-SNAPSHOT.jar"
        core = Join-Path $RepoRoot "backend\target\icbtc-backend-0.1.0-SNAPSHOT.jar"
        dq = Join-Path $RepoRoot "services\data-quality-service\target\icbtc-data-quality-service-0.1.0-SNAPSHOT.jar"
        notify = Join-Path $RepoRoot "services\notification-service\target\icbtc-notification-service-0.1.0-SNAPSHOT.jar"
        gateway = Join-Path $RepoRoot "services\api-gateway\target\icbtc-api-gateway-0.1.0-SNAPSHOT.jar"
    }
    $ok = Start-JavaService "kafka-broker" $jar.broker @{} "http://localhost:8090/actuator/health" 60
    # The embedded KRaft broker chooses its own port: ask it, and hand that address to every service.
    try { $common["ICBTC_KAFKA_BOOTSTRAP_SERVERS"] = (Invoke-RestMethod "http://localhost:8090/broker" -TimeoutSec 10).bootstrapServers } catch { }
    Write-Host "[ok] Kafka bootstrap address: $($common["ICBTC_KAFKA_BOOTSTRAP_SERVERS"])" -ForegroundColor Green
    $coreVars = Merge $common @{
        SERVER_PORT = "8081"; ICBTC_DEMO_PASSWORD = $DemoPassword; ICBTC_KAFKA_ENABLED = "true"; ICBTC_LOGIN_RATE_PER_MINUTE = "20"
        ICBTC_LLM_PROVIDER = $LlmProvider; ICBTC_DATA_QUALITY_URL = "http://localhost:8084"
    }
    if ($LlmProvider -eq "gemini") { $coreVars["ICBTC_LLM_API_KEY"] = $geminiKey }
    if ($UsePostgres) { $coreVars["SPRING_PROFILES_ACTIVE"] = "postgres" } else { $coreVars["SPRING_JPA_HIBERNATE_DDL_AUTO"] = "update" }
    $coreVars = Merge $coreVars (Db "icbtc_core" "icbtc-core")
    $ok = (Start-JavaService "core-banking-service" $jar.core $coreVars "http://localhost:8081/actuator/health" 90) -and $ok
    $ok = (Start-JavaService "data-quality-service" $jar.dq (Merge $common (Db "icbtc_dq" "icbtc-dq")) "http://localhost:8084/actuator/health" 90) -and $ok
    $notifyVars = Merge (Merge $common (Db "icbtc_notify" "icbtc-notify")) @{ ICBTC_NOTIFY_WEBHOOK_URL = "$env:ICBTC_NOTIFY_WEBHOOK_URL" }
    $ok = (Start-JavaService "notification-service" $jar.notify $notifyVars "http://localhost:8083/actuator/health" 90) -and $ok
    $ok = (Start-JavaService "api-gateway" $jar.gateway @{} "http://localhost:8080/gateway-actuator/health" 60) -and $ok
    if (-not $ok) { Write-Host "One or more services failed to start - the final checks below show which. Logs: $LogDir" -ForegroundColor Red }

    # --- 5. Frontend -------------------------------------------------------
    Write-Host ""
    Write-Host "=== Frontend (port 5173) ===" -ForegroundColor Cyan
    Set-Location (Join-Path $RepoRoot "frontend")
    $lockMarker = "node_modules\.package-lock.json"
    if ((-not (Test-Path $lockMarker)) -or ((Get-Item "package-lock.json").LastWriteTime -gt (Get-Item $lockMarker).LastWriteTime)) {
        Write-Host "Installing frontend dependencies..." -ForegroundColor Yellow
        $oldPref = $ErrorActionPreference; $ErrorActionPreference = "Continue"
        cmd /c "npm install"
        $ErrorActionPreference = $oldPref
    }
    $feLog = Join-Path $LogDir "frontend.log"
    if ($DevServer) {
        Start-Process -FilePath "cmd" -ArgumentList "/c", "npm run dev > `"$feLog`" 2>&1" -WorkingDirectory (Get-Location) -WindowStyle Hidden
    } else {
        $dist = "dist\index.html"
        $stale = -not (Test-Path $dist)
        if (-not $stale) {
            $t = (Get-Item $dist).LastWriteTime
            $stale = [bool](Get-ChildItem "src", "index.html", "vite.config.ts", "package.json" -Recurse -File -ErrorAction SilentlyContinue | Where-Object { $_.LastWriteTime -gt $t } | Select-Object -First 1)
        }
        if ($stale) {
            Write-Host "Building the production frontend..." -ForegroundColor Yellow
            $oldPref = $ErrorActionPreference; $ErrorActionPreference = "Continue"
            cmd /c "npm run build"
            $feExit = $LASTEXITCODE
            $ErrorActionPreference = $oldPref
            if ($feExit -ne 0) { throw "Frontend build failed (npm exit code $feExit)." }
        }
        Start-Process -FilePath "cmd" -ArgumentList "/c", "npx vite preview --port 5173 --strictPort > `"$feLog`" 2>&1" -WorkingDirectory (Get-Location) -WindowStyle Hidden
    }
    if (Wait-Http "http://localhost:5173/" 60) { Write-Host "[ok] Frontend is up: http://localhost:5173" -ForegroundColor Green }
    else { Write-Host "[!!] Frontend did not come up - see logs\frontend.log" -ForegroundColor Red }
    Set-Location $RepoRoot
} else {
    $script:DbMode = if ("$env:POSTGRES_ADMIN_PASSWORD".Trim() -and -not $H2) { "PostgreSQL (as configured at start)" } else { "H2 files in data\" }
}

# --- 5. Fixed public link for phones (Microsoft Dev Tunnel) ------------------
Write-Host ""
Write-Host "=== Phone link (dev tunnel '$TunnelName') ===" -ForegroundColor Cyan
$PublicUrl = $null
$dt = Get-DevTunnelExe
if (-not $dt -and -not $CheckOnly) {
    Write-Host "Installing the Dev Tunnels CLI with winget..." -ForegroundColor Yellow
    winget install --id Microsoft.devtunnel --accept-source-agreements --accept-package-agreements
    Refresh-Path
    $dt = Get-DevTunnelExe
}
if (-not $dt) {
    Write-Host "Dev Tunnels CLI not found - phones can only use the same-Wi-Fi link." -ForegroundColor Red
} else {
    $who = Invoke-Native $dt @("user", "show")
    if ($who.Text -notmatch "Logged in") {
        if ($CheckOnly) {
            Write-Host "Dev Tunnels is not signed in. Run the full start script to sign in." -ForegroundColor Red
        } else {
            Write-Host "Sign in to Dev Tunnels in the browser window that opens (one time)..." -ForegroundColor Yellow
            & $dt user login
        }
    }
    $show = Invoke-Native $dt @("show", $TunnelName, "--json")
    if ($show.Code -ne 0 -and -not $CheckOnly) {
        Write-Host "Creating the permanent tunnel '$TunnelName' (same link every time)..." -ForegroundColor Yellow
        $c = Invoke-Native $dt @("create", $TunnelName, "--allow-anonymous", "--expiration", "30d", "-d", "ICBTC panel demo")
        if ($c.Code -ne 0) { Write-Host $c.Text; Write-Host "Could not create the tunnel. If the name is taken, change `$TunnelName at the top of this script." -ForegroundColor Red }
        $show = Invoke-Native $dt @("show", $TunnelName, "--json")
    }
    if ($show.Code -eq 0) {
        $info = ($show.Text | ConvertFrom-Json).tunnel
        if (-not ($info.ports | Where-Object { $_.portNumber -eq 5173 }) -and -not $CheckOnly) {
            Invoke-Native $dt @("port", "create", $TunnelName, "-p", "5173", "--protocol", "http") | Out-Null
        }
        # Tunnel id looks like "icbtc-demo.use2" -> https://icbtc-demo-5173.use2.devtunnels.ms
        $parts = $info.tunnelId.Split(".")
        $PublicUrl = "https://$($parts[0])-5173.$($parts[1]).devtunnels.ms"
        if (-not $CheckOnly) {
            Start-TunnelKeeper $dt $info.tunnelId $PublicUrl
            Write-Host "Waiting for the phone link to come online..." -ForegroundColor Yellow
            if (Wait-Http "$PublicUrl/" 30) { Write-Host "[ok] Phone link is live: $PublicUrl" -ForegroundColor Green }
            else { Write-Host "Phone link not answering yet - check the 'ICBTC tunnel keeper' window." -ForegroundColor Red }
        }
    }
}


# --- 7. Shortcuts, final checks, presenter menu ------------------------------
if (-not $CheckOnly) { New-DemoShortcuts }
$JoinUrl = if ($PublicUrl) { "http://localhost:5173/join?url=$PublicUrl" } else { "http://localhost:5173/join" }
Invoke-DemoChecks $PublicUrl | Out-Null

Write-Host ""
Write-Host "=== ICBTC is running ===" -ForegroundColor Green
Write-Host "Phone link (never changes): $(if ($PublicUrl) { "$PublicUrl/login" } else { 'not available' })"
Write-Host "QR join screen:             $JoinUrl"
Write-Host "Laptop:                     http://localhost:5173"
Write-Host "Service health:             http://localhost:8080/gateway/health"
Write-Host "Login:                      any demo user, e.g. analyst@abcbank.demo / $DemoPassword"
if (-not $CheckOnly) { Start-Process $JoinUrl }

while (-not [Console]::IsInputRedirected) {
    Write-Host ""
    Write-Host "[C] Final checks  [G] Gemini live check (uses tokens)  [J] QR screen  [L] Logs  [S] Stop everything  [Q] Close menu" -ForegroundColor Cyan
    $key = [Console]::ReadKey($true).KeyChar.ToString().ToUpper()
    switch ($key) {
        "C" { Invoke-DemoChecks $PublicUrl | Out-Null }
        "G" { $script:LiveLlmCheck = $true; Invoke-DemoChecks $PublicUrl | Out-Null; $script:LiveLlmCheck = $false }
        "J" { Start-Process $JoinUrl }
        "L" { Start-Process $LogDir }
        "S" {
            Stop-Everything
            Write-Host "Stopped the tunnel, frontend, gateway, services and Kafka." -ForegroundColor Yellow
            Write-Host "Tip after the panel: change `$DemoPassword at the top of this script and restart." -ForegroundColor Yellow
            exit 0
        }
        "Q" { exit 0 }
    }
}
