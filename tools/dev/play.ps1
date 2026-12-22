<#
 Starts a development game or server of Moving Day. Gradle downloads the right Java by itself.

   .\tools\dev\play.ps1 client                          Minecraft 1.21.1 NeoForge client (singleplayer or join a server)
   .\tools\dev\play.ps1 server                          dedicated server on localhost:25565
   .\tools\dev\play.ps1 client -Mc 1.20.1 -Loader forge

 -Mc      1.19.2 | 1.20.1 | 1.21.1 (default) | 26.1.2 | 26.3 | 26.4
 -Loader  neoforge (default) | forge | fabric
#>
param(
    [Parameter(Mandatory = $true, Position = 0)][ValidateSet('client', 'server')][string]$Side,
    [string]$Mc = '1.21.1',
    [string]$Loader = 'neoforge'
)
$ErrorActionPreference = 'Stop'
$root = Resolve-Path (Join-Path $PSScriptRoot '..\..')
$jdk = Join-Path $env:USERPROFILE '.gradle\jdks'
$j25 = Get-ChildItem $jdk -Directory -Filter '*25*' -ErrorAction SilentlyContinue | Select-Object -First 1
if ($j25) { $env:JAVA_HOME = $j25.FullName }   # a Java 25 that Gradle downloaded earlier
$task = ':' + $Loader + ':' + $(if ($Side -eq 'client') { 'runClient' } else { 'runServer' })
Set-Location (Join-Path $root "mc\$Mc")
Write-Host "Starting $Side for Minecraft $Mc ($Loader) ..."
& .\gradlew.bat $task --console=plain
