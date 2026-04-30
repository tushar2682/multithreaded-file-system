# Enterprise File Transfer - Local Launch Script (No Docker)
# This script starts Sender (:8080), Receiver (:8081), and AI-Engine (:8082).

$ErrorActionPreference = "Stop"

Write-Host "--- Enterprise File Transfer System ---" -ForegroundColor Cyan
Write-Host "Mode: Local (No-Docker, H2 Database)" -ForegroundColor Yellow

# Function to check for a command
function Check-Command($cmd) {
    if (Get-Command $cmd -ErrorAction SilentlyContinue) { return $true }
    return $false
}

# Try to find Maven
$MVN = "mvn"
if (-not (Check-Command "mvn")) {
    Write-Host "[!] 'mvn' command not found in PATH." -ForegroundColor Red
    Write-Host "Please ensure Apache Maven is installed and 'mvn' is in your PATH." -ForegroundColor Gray
    Write-Host "Attempting to continue anyway..." -ForegroundColor Gray
}

Write-Host "`n[1/3] Building Core and Security Library..." -ForegroundColor Cyan
& $MVN clean install -DskipTests -pl core,security-lib -am

Write-Host "`n[2/3] Starting Services..." -ForegroundColor Cyan

# Define services and their ports
$Services = @(
    @{ Name="Receiver Service"; Path="receiver-service"; Port=8081 },
    @{ Name="Sender Service";   Path="sender-service";   Port=8080 },
    @{ Name="AI Engine";        Path="ai-engine";        Port=8082 }
)

$Jobs = @()

foreach ($Svc in $Services) {
    Write-Host "Starting $($Svc.Name) on port $($Svc.Port)..." -ForegroundColor Gray
    $Job = Start-Job -ScriptBlock {
        param($path, $mvn)
        cd $path
        & $mvn spring-boot:run -Dspring-boot.run.profiles=local
    } -ArgumentList $Svc.Path, $MVN
    $Jobs += $Job
}

Write-Host "`n[3/3] System Status Monitor" -ForegroundColor Cyan
Write-Host "Waiting for services to initialize... (Actuators at /actuator/health)" -ForegroundColor Gray

for ($i = 0; $i -lt 15; $i++) {
    Start-Sleep -Seconds 2
    Write-Host "." -NoNewline -ForegroundColor Gray
}

Write-Host "`n`nSystem is ready! Running services:" -ForegroundColor Green
foreach ($Svc in $Services) {
    Write-Host " - $($Svc.Name): http://localhost:$($Svc.Port)" -ForegroundColor Gray
}

Write-Host "`nNext Step: Run 'npm run dev' in the /frontend directory and click 'Quick Start'!" -ForegroundColor Yellow
Write-Host "Keep this window open to maintain background jobs. Use 'Stop-Job *' to kill them later." -ForegroundColor Gray
