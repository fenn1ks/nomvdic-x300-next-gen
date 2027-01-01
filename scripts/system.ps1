# Refreshes old parts of Android 6. Stock files are kept on the projector in /data/local/x300_next_gen, uninstall.bat returns them.
$WebViewUrl = 'https://github.com/bromite/bromite/releases/download/96.0.4664.183/arm64_SystemWebView.apk'
$WebViewSha256 = '94C8E2E8C2571B2FC6B2FCFFD1E64850AB4CE160800B9EEB1D16B8E3B2FF92DB'

function Send-Script([string]$Name, [string]$To) {   # the projector needs plain LF line ends
  $temp = [IO.Path]::GetTempFileName()
  [IO.File]::WriteAllText($temp, [IO.File]::ReadAllText((Join-Path $PSScriptRoot "device\$Name")).Replace("`r", ''))
  $null = Invoke-Adb -s $script:Device push $temp $To; Remove-Item $temp
}
function Invoke-SystemStep([string]$Step) {
  $last = ((Invoke-Shell "sh /data/local/tmp/x300_system.sh $Step") -split "`n")[-1]
  $color = if ($last -match '^OK') { 'Gray' } else { 'Yellow' }
  Write-Host ("  {0,-9} {1}" -f $Step, $last) -ForegroundColor $color
  return $last
}
function Expand-Libraries([string]$Apk, [string]$Dir) {   # packed again with gzip, so that they are copied twice as fast
  Add-Type -AssemblyName System.IO.Compression.FileSystem
  if (Test-Path $Dir) { Remove-Item $Dir -Recurse -Force }; $null = New-Item -ItemType Directory $Dir
  $zip = [IO.Compression.ZipFile]::OpenRead($Apk)
  try {
    foreach ($e in $zip.Entries) {
      if ($e.FullName -notmatch '^lib/(arm64-v8a|armeabi-v7a)/([\w.]+\.so)$') { continue }
      $from = $e.Open(); $to = [IO.File]::Create((Join-Path $Dir "$($Matches[1])_$($Matches[2]).gz"))
      $gz = New-Object IO.Compression.GZipStream($to, [IO.Compression.CompressionMode]::Compress)
      try { $from.CopyTo($gz) } finally { $gz.Dispose(); $to.Dispose(); $from.Dispose() }
    }
  } finally { $zip.Dispose() }
  return $Dir
}
function Update-System {
  Send-Script 'system.sh' '/data/local/tmp/x300_system.sh'
  $null = Invoke-Adb -s $script:Device push (Join-Path $Root 'cacerts') '/data/local/tmp/x300_certs'
  $null = Invoke-SystemStep 'certs'
  Send-Script 'zram.sh' '/data/local/tmp/x300_zram.sh'
  $null = Invoke-SystemStep 'zram'
  $null = Invoke-SystemStep 'eshare'
  if ((Get-RemoteMd5 '/system/app/webview/webview.apk') -eq '79647fe5559a7229fe604ca0814d047f') {
    try {
      Write-Host '  downloading  WebView 96, 87 MB'
      [Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12; $ProgressPreference = 'SilentlyContinue'
      $dir = Join-Path $Root 'downloads'; $null = New-Item -ItemType Directory -Force $dir; $file = Join-Path $dir 'webview.apk'
      if (-not (Test-Path $file) -or (Get-FileHash $file).Hash -ne $WebViewSha256) { Invoke-WebRequest $WebViewUrl -OutFile $file -UseBasicParsing -TimeoutSec 900 }
      if ((Get-FileHash $file).Hash -ne $WebViewSha256) { Remove-Item $file; throw 'the file is damaged' }
      Write-Host '  copying, a few minutes'
      $null = Invoke-Adb -s $script:Device push $file '/data/local/tmp/x300_webview.apk'
      $null = Invoke-Adb -s $script:Device push (Expand-Libraries $file (Join-Path $dir 'x300_wvlib')) '/data/local/tmp/'
      $null = Invoke-SystemStep 'webview'
    } catch { Write-Host "  WebView was skipped: $($_.Exception.Message)" -ForegroundColor Yellow }
  } else { Write-Host '  webview   already changed or another version, left as it is' }
  foreach ($n in 'window_animation_scale', 'transition_animation_scale', 'animator_duration_scale') {
    if ((Invoke-Shell "settings get global $n") -eq 'null') { $null = Invoke-Shell "settings put global $n 0.5" }
  }
  $null = Invoke-Shell 'rm /data/local/tmp/x300_system.sh'
}
function Disable-AppStart {   # SmartTube and Jellyfin switch their own start back on, so the projector switches it off at every power-on
  if ((Invoke-Shell 'pm path org.smarttube.stable; pm path org.jellyfin.androidtv') -notmatch 'package:') { return }
  Send-Script 'system.sh' '/data/local/tmp/x300_system.sh'; Send-Script 'quiet.sh' '/data/local/tmp/x300_quiet.sh'
  $null = Invoke-SystemStep 'quiet'
  $null = Invoke-Shell 'rm /data/local/tmp/x300_system.sh'
}
function Restore-System {
  Send-Script 'system.sh' '/data/local/tmp/x300_system.sh'
  $last = Invoke-SystemStep 'undo'
  foreach ($n in 'window_animation_scale', 'transition_animation_scale', 'animator_duration_scale') { if ((Invoke-Shell "settings get global $n") -eq '0.5') { $null = Invoke-Shell "settings delete global $n" } }
  $null = Invoke-Shell 'rm /data/local/tmp/x300_system.sh'
  if ($last -notmatch '^OK') { throw 'Some stock system files were not returned. Do not restart the projector, start uninstall.bat again.' }
}