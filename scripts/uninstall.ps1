# Removes X300 Next Gen and returns the stock home screen. Usage: uninstall.bat [-Ip 192.168.1.50] [-Yes] [-Reboot yes|no]
param([string]$Ip, [ValidateSet('ask', 'yes', 'no')][string]$Reboot = 'ask', [switch]$Yes)
. "$PSScriptRoot\common.ps1"
. "$PSScriptRoot\system.ps1"

try {
  Write-Host 'This removes X300 Next Gen together with its settings and returns the stock home screen.'
  Connect-Projector $Ip
  if (-not $Yes -and -not (Confirm-Step 'Continue?')) { throw 'Stopped. Nothing was changed.' }

  Write-Step 'Stock home screen'   # first of all, so that the projector is never left without a home screen
  Enable-StockParts

  Write-Step 'Keyboard'
  $file = Join-Path $Root 'previous_keyboard.txt'; $keyboard = 'com.android.inputmethod.latin/.LatinIME'
  $list = (Invoke-Shell 'ime list -a -s') -split "`n"
  if (Test-Path $file) { $old = (Get-Content $file -TotalCount 1).Trim(); if ($list -contains $old) { $keyboard = $old } }
  Write-Host (Invoke-Shell "ime enable $keyboard; ime set $keyboard")

  Write-Step 'Applications'
  $null = Invoke-Mirror 'off'   # before the application is gone: it is needed for that
  $null = Invoke-Dial 'off'
  $null = Invoke-Shell 'rm /data/local/x300_next_gen/lampa_lite /data/local/x300_next_gen/lampa_player /data/local/x300_next_gen/lampa_first 2>/dev/null'
  foreach ($p in 'local.x300.home', 'local.x300.sound', 'local.x300.screen') {
    if ((Invoke-Shell "pm path $p") -match '^package:') { Write-Host "  $p : $(Invoke-Adb -s $script:Device uninstall $p)" }
  }

  Write-Step 'Look of the system windows'
  if (-not (Remove-Overlays)) { Write-Host '  was not installed' }

  Write-Step 'Certificates, WebView and memory'
  Restore-System
  Write-Host '  Applications of other authors stay, remove them on the projector if you want.'
  $null = Invoke-Shell 'am start -n com.proj.hobby/.TvLauncherMainActivity'

  Write-Step 'Done'
  Write-Host 'A restart is needed to finish.'
  if ($Reboot -eq 'yes' -or ($Reboot -eq 'ask' -and (Confirm-Step 'Restart the projector now?'))) { $null = Invoke-Adb -s $script:Device reboot }
} catch { Write-Host ''; Write-Host "ERROR: $($_.Exception.Message)" -ForegroundColor Red; exit 1 }
