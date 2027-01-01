# Shared by install.ps1 and uninstall.ps1. Works in Windows PowerShell 5.1 and in PowerShell 7.
$ErrorActionPreference = 'Stop'
$Root = Split-Path $PSScriptRoot
$Tested = 'NOMVDIC/X300/X300:6.0/MRA58K/04.20.010.00.00:user/release-keys'

# Parts of the stock launcher that would fight with the new one. They are switched off, never deleted.
$StockParts = @(
  'com.proj.hobby/.TvLauncherMainActivity', 'com.proj.hobby/.download.BootBroadcastReceiver',
  'com.proj.hobby/.receiver.NetWorkChangReceiver', 'com.proj.hobby/.receiver.AudioUserModeReceiver',
  'com.proj.hobby/.receiver.InputSourceReceiver', 'com.proj.hobby/.receiver.FocusKeyReceiver',
  'com.mstar.setupwizard/.DefaultActivity')

# Optional overlays: our file, the stock application it repaints, MD5 of the only version it was made for.
$Overlays = @(
  @{ File = 'X300SystemUI.apk';  Target = '/system/priv-app/SystemUI/SystemUI.apk';                 Md5 = 'a06643258d3757cd208d6807ccb6a3bf' },
  @{ File = 'X300Installer.apk'; Target = '/system/priv-app/PackageInstaller/PackageInstaller.apk'; Md5 = '493c05d687691bd38314463ab80ed797' },
  @{ File = 'X300NoSignal.apk';  Target = '/system/vendor/app/MTvPlayer/MTvPlayer.apk';             Md5 = '933154e20d63e794da23676e999848ff' })
$OverlayDir = '/system/vendor/overlay'

# Runs one step of scripts\device\mirror.sh and returns its last line.
function Invoke-Mirror([string]$Step) {
  Send-Script 'mirror.sh' '/data/local/tmp/x300_mirror.sh'
  $last = ((Invoke-Shell "sh /data/local/tmp/x300_mirror.sh $Step") -split "`n")[-1]
  $null = Invoke-Shell 'rm /data/local/tmp/x300_mirror.sh'
  return $last
}

# The same for scripts\device\dial.sh: YouTube from a phone.
function Invoke-Dial([string]$Step) {
  Send-Script 'dial.sh' '/data/local/tmp/x300_dial.sh'
  $last = ((Invoke-Shell "sh /data/local/tmp/x300_dial.sh $Step") -split "`n")[-1]
  $null = Invoke-Shell 'rm /data/local/tmp/x300_dial.sh'
  return $last
}

# The same for scripts\device\lampa.sh: "Lite version" of Lampa, which is easier for the projector, and DDD Player as its player.
function Invoke-Lampa {
  Send-Script 'lampa.sh' '/data/local/tmp/x300_lampa.sh'; $null = Invoke-Adb -s $script:Device push (Join-Path $PSScriptRoot 'device\lampa_light.tar') /data/local/tmp/x300_lampa.tar
  $last = ((Invoke-Shell 'sh /data/local/tmp/x300_lampa.sh /data/local/tmp/x300_lampa.tar') -split "`n")[-1]
  $null = Invoke-Shell 'rm /data/local/tmp/x300_lampa.sh /data/local/tmp/x300_lampa.tar'
  return $last
}

function Write-Step([string]$Text) { Write-Host ''; Write-Host "== $Text" -ForegroundColor Cyan }
function Confirm-Step([string]$Question) { return (Read-Host "$Question [y/N]") -match '^\s*(y|yes)\s*$' }

function Find-Adb {
  $found = Get-Command adb -ErrorAction SilentlyContinue
  if ($found) { return $found.Source }
  $local = Join-Path $Root 'platform-tools\adb.exe'
  if (Test-Path $local) { return $local }
  $url = 'https://dl.google.com/android/repository/platform-tools-latest-windows.zip'
  Write-Host 'adb was not found. It is a free tool made by Google.'
  if (-not (Confirm-Step "Download it now from $url ?")) { throw "adb is needed. Unpack platform-tools into $Root and start again." }
  $zip = Join-Path $Root 'platform-tools.zip'
  [Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
  Invoke-WebRequest $url -OutFile $zip -UseBasicParsing
  Expand-Archive $zip $Root -Force
  Remove-Item $zip
  if (-not (Test-Path $local)) { throw 'adb.exe is missing in the downloaded file.' }
  return $local
}

# Android 6 does not report exit codes through adb, so every answer is checked by its text.
function Invoke-Adb {
  $old = $ErrorActionPreference; $ErrorActionPreference = 'Continue'
  try { $lines = & $script:Adb @args 2>&1 | ForEach-Object { "$_" } } finally { $ErrorActionPreference = $old }
  return (($lines -join "`n") -replace "`r", '').Trim()
}
function Invoke-Shell([string]$Command) { return Invoke-Adb -s $script:Device shell -n $Command }   # -n: adb must not take the answers typed by the user

function Connect-Projector([string]$Ip) {
  $script:Adb = Find-Adb
  if (-not $Ip) { $Ip = (Read-Host 'IP address of the projector (for example 192.168.1.50)').Trim() }
  $parsed = $null
  if ($Ip -notmatch '^\d+\.\d+\.\d+\.\d+$' -or -not [Net.IPAddress]::TryParse($Ip, [ref]$parsed)) { throw "Not an IP address: $Ip" }
  $script:Device = "${Ip}:5555"
  Write-Step "Connecting to $script:Device"
  Write-Host (Invoke-Adb connect $script:Device)
  for ($i = 0; $i -lt 30 -and ($answer = Invoke-Shell 'echo ready') -ne 'ready'; $i++) {   # the first time a person has to allow this computer
    if ($answer -notmatch 'unauthorized|authorizing|offline') { break }
    if ($i -eq 0) { Write-Host 'If the projector asks about debugging, tick "Always allow" and press OK. Waiting up to a minute...' -ForegroundColor Yellow }
    Start-Sleep 2; $null = Invoke-Adb connect $script:Device
  }
  if ($answer -ne 'ready') { throw 'No connection. Is ADB debugging on, and is the projector in the same network?' }
  if ((Invoke-Shell 'getprop ro.product.model') -ne 'X300') { throw 'This is not a NOMVDIC X300. Nothing was changed.' }
  if ((Invoke-Shell 'id') -notmatch 'uid=0') { throw 'ADB has no root access on this projector. Nothing was changed.' }
  $script:Fingerprint = Invoke-Shell 'getprop ro.build.fingerprint'
  Write-Host "Firmware: $script:Fingerprint"
}

function Get-RemoteMd5([string]$Path) {
  $answer = Invoke-Shell "md5sum $Path"
  if ($answer -match '^([0-9a-f]{32})\s') { return $Matches[1] }
  return ''
}
function Set-Part([string]$Name, [string]$Verb) {
  $want = if ($Verb -eq 'disable') { 'new state: disabled' } else { 'new state: enabled' }
  $answer = Invoke-Shell "pm $Verb $Name"
  if ($answer -notmatch $want) { throw "pm $Verb $Name : $answer" }
  Write-Host "  $Verb  $Name"
}
function Enable-StockParts { foreach ($p in $StockParts) { Set-Part $p 'enable' } }

function Remove-Overlays {
  $have = @($Overlays | Where-Object { (Invoke-Shell "ls $OverlayDir/$($_.File)") -eq "$OverlayDir/$($_.File)" })
  if ($have.Count -eq 0) { return $false }
  $null = Invoke-Shell 'mount -o remount,rw /system'
  try { foreach ($o in $have) { $null = Invoke-Shell "rm $OverlayDir/$($o.File)"; Write-Host "  removed  $($o.File)" } }
  finally { $null = Invoke-Shell 'sync; mount -o remount,ro /system' }
  return $true
}
