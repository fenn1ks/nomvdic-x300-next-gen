# Installs X300 Next Gen. Usage: install.bat [-Ip 192.168.1.50] [-System yes|no] [-Apps all|no] [-Look yes|no] [-Reboot yes|no]
param([string]$Ip, [ValidateSet('ask', 'yes', 'no')][string]$System = 'ask', [ValidateSet('ask', 'all', 'no')][string]$Apps = 'ask', [ValidateSet('ask', 'yes', 'no')][string]$Look = 'ask', [ValidateSet('ask', 'yes', 'no')][string]$Reboot = 'ask')
. "$PSScriptRoot\common.ps1"
. "$PSScriptRoot\system.ps1"
. "$PSScriptRoot\apps.ps1"

function Install-Apk([string]$File) {
  $answer = Invoke-Adb -s $script:Device install -r (Join-Path $Root "apk\$File")
  if ($answer -notmatch '(?m)^Success') { throw "$File was not installed: $answer" }
  Write-Host "  installed  $File"
}

function Install-Overlays {
  foreach ($o in $Overlays) {
    if ((Get-RemoteMd5 $o.Target) -ne $o.Md5) { Write-Host "  skipped: $($o.Target) is another version. Nothing in /system was changed." -ForegroundColor Yellow; return $false }
  }
  foreach ($o in $Overlays) { $null = Invoke-Adb -s $script:Device push (Join-Path $Root "apk\overlays\$($o.File)") "/data/local/tmp/$($o.File)" }
  $good = $true
  $null = Invoke-Shell 'mount -o remount,rw /system'
  try {
    $null = Invoke-Shell "mkdir -p $OverlayDir; chmod 755 $OverlayDir"
    foreach ($o in $Overlays) {
      $to = "$OverlayDir/$($o.File)"
      $null = Invoke-Shell "cp /data/local/tmp/$($o.File) $to; chown root:root $to; chmod 644 $to; rm /data/local/tmp/$($o.File)"
      $want = (Get-FileHash (Join-Path $Root "apk\overlays\$($o.File)") -Algorithm MD5).Hash.ToLower()
      if ((Get-RemoteMd5 $to) -eq $want) { Write-Host "  installed  $($o.File)" } else { $good = $false; break }
    }
  } finally { $null = Invoke-Shell 'sync; mount -o remount,ro /system' }
  if (-not $good) { $null = Remove-Overlays; throw 'An overlay was copied with errors, so all of them were removed.' }
  return $true
}

try {
  Write-Host 'X300 Next Gen by fenn1ks. Unofficial, use at your own risk.'
  Connect-Projector $Ip
  if ($script:Fingerprint -ne $Tested) {
    Write-Host "This was tested only on $Tested" -ForegroundColor Yellow
    if (-not (Confirm-Step 'Your firmware is different. Continue anyway?')) { throw 'Stopped. Nothing was changed.' }
  }
  if ((Invoke-Shell 'settings get global device_provisioned') -ne '1') { throw 'Finish the first setup of the projector, then start again.' }

  Write-Step 'Applications'
  $keyboard = Invoke-Shell 'settings get secure default_input_method'
  if ($keyboard -match '^[\w.]+/[\w.]+$' -and $keyboard -notmatch '^local\.x300\.home/') { Set-Content (Join-Path $Root 'previous_keyboard.txt') $keyboard -Encoding ASCII }
  # over the stock home screen, not an update: see scripts\device\lampa.sh
  $null = Invoke-Shell 'mkdir -p /data/local/x300_next_gen; dumpsys package local.x300.home | grep -qF local.x300.home.AsHome || echo 1 > /data/local/x300_next_gen/lampa_first'
  Install-Apk 'X300Sound.apk'
  Install-Apk 'X300Home.apk'

  Write-Step 'Screen mirroring'
  Install-Apk 'X300Screen.apk'
  $answer = Invoke-Mirror 'on'
  if ($answer -match '^OK') { Write-Host '  ready, the factory AirPlay, Chromecast and DLNA receivers are switched off' } else { Write-Host "  $answer" -ForegroundColor Yellow }

  Write-Step 'Permissions'
  foreach ($p in 'WRITE_SECURE_SETTINGS', 'CHANGE_CONFIGURATION', 'SET_ANIMATION_SCALE', 'READ_EXTERNAL_STORAGE', 'WRITE_EXTERNAL_STORAGE', 'ACCESS_COARSE_LOCATION') {
    $answer = Invoke-Shell "pm grant local.x300.home android.permission.$p"
    if ($answer) { throw "$p was not granted: $answer" }
    Write-Host "  granted  $p"
  }
  $null = Invoke-Shell 'appops set local.x300.home SYSTEM_ALERT_WINDOW allow'
  $null = Invoke-Shell 'ime enable local.x300.home/.Keys; ime set local.x300.home/.Keys'
  $null = Invoke-Shell 'am startservice -n local.x300.sound/.SoundService'

  Write-Step 'Home screen'
  Set-Part 'local.x300.home/.AsHome' 'enable'
  try { foreach ($p in $StockParts) { Set-Part $p 'disable' } }
  catch { Write-Host 'Returning the stock home screen...' -ForegroundColor Yellow; foreach ($p in $StockParts) { $null = Invoke-Shell "pm enable $p" }; $null = Invoke-Shell 'pm disable local.x300.home/.AsHome'; throw }
  $null = Invoke-Shell 'am start -a android.intent.action.MAIN -c android.intent.category.HOME'

  Write-Step 'Fresh certificates, WebView, compressed memory, old EShare off (recommended)'
  Write-Host 'Lampa and many sites need them. Changes files in /system, the stock ones are kept for uninstall.bat.'
  Write-Host 'Keep the projector on mains power and do not switch it off during this step.'
  if ($System -eq 'yes' -or ($System -eq 'ask' -and (Confirm-Step 'Update them?'))) { Update-System }

  Write-Step 'Applications of other authors (optional)'
  Install-Apps $Apps
  Disable-AppStart

  Write-Step 'YouTube from a phone'
  $answer = Invoke-Dial 'on'
  if ($answer -match '^OK') { Write-Host '  ready after a restart: tap the cast button in YouTube on the phone' } else { Write-Host "  $answer" -ForegroundColor Yellow }

  if ((Invoke-Shell 'pm path top.rootu.lampa') -match '^package:') {
    Write-Step 'Lampa: light mode, films open in DDD Player'
    $answer = Invoke-Lampa
    if ($answer -match '^OK') { Write-Host '  ready' } else { Write-Host "  $answer" -ForegroundColor Yellow }
  } else { $null = Invoke-Shell 'rm /data/local/x300_next_gen/lampa_first 2>/dev/null' }

  Write-Step 'Look of the system windows (optional)'
  Write-Host 'Volume bar, install window and the "no signal" plate in the same style. Adds three files to /system.'
  if ($Look -eq 'yes' -or ($Look -eq 'ask' -and (Confirm-Step 'Install them?'))) { $null = Install-Overlays }

  Write-Step 'Done'
  Write-Host 'The Home button opens the new screen only after a restart.'
  if ($Reboot -eq 'yes' -or ($Reboot -eq 'ask' -and (Confirm-Step 'Restart the projector now?'))) { $null = Invoke-Adb -s $script:Device reboot }
  Write-Host 'To remove everything later, start uninstall.bat.'
} catch { Write-Host ''; Write-Host "ERROR: $($_.Exception.Message)" -ForegroundColor Red; exit 1 }
