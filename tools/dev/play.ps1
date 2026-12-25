param(
    [Parameter(Mandatory = $true, Position = 0)][ValidateSet('client', 'server')][string]$Side,
    [string]$Mc = '1.21.1',
    [string]$Loader = 'neoforge'
)
$ErrorActionPreference = 'Stop'
$root = Resolve-Path (Join-Path $PSScriptRoot '..\..')
$jdk = Join-Path $env:USERPROFILE '.gradle\jdks'
$j25 = Get-ChildItem $jdk -Directory -Filter '*25*' -ErrorAction SilentlyContinue | Select-Object -First 1
if ($j25) { $env:JAVA_HOME = $j25.FullName }
$task = ':' + $Loader + ':' + $(if ($Side -eq 'client') { 'runClient' } else { 'runServer' })
Set-Location (Join-Path $root "mc\$Mc")
Write-Host "Starting $Side for Minecraft $Mc ($Loader) ..."
& .\gradlew.bat $task --console=plain
