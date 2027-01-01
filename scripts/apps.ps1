# Applications of other authors. They are not kept here: each one is downloaded from the official page of its author and checked.
# Tag and File are patterns of the wanted release. Sha256 is set only where GitHub does not publish the checksum itself.
$AppList = @(
  @{ Name = 'SmartTube';  About = 'YouTube, also from a phone: part of the system, recommended';                     Pkg = 'org.smarttube.stable';      Path = 'yuliskov/SmartTube/releases?per_page=12';           Tag = '^\d+\.\d+s$'; File = 'stable.*arm64-v8a\.apk$' },
  @{ Name = 'Lampa';      About = 'film catalogue, no sources: recommended';   Pkg = 'top.rootu.lampa';           Path = 'lampa-app/LAMPA/releases/latest';                   Tag = '.'; File = '^app-lite-release\.apk$' },
  @{ Name = 'DDD Player'; About = 'films from Lampa and Files: part of the system, recommended';   Pkg = 'top.rootu.dddplayer';       Path = 'usmanec/dddplayer/releases/latest';                 Tag = '.'; File = '^app-release\.apk$' },
  @{ Name = 'TV Bro';     About = 'browser for a remote: recommended';         Pkg = 'com.phlox.tvwebbrowser';    Path = 'truefedex/tv-bro/releases/tags/v1.8.6';             Tag = '.'; File = '^tvbro1\.8\.6\.apk$'; Sha256 = 'b9a4fcf32990882d72e146429983c33778f0db2bfd1339d235cbc73fe1c397a9' },
  @{ Name = 'Moonlight';  About = 'games from a computer';        Pkg = 'com.limelight';             Path = 'moonlight-stream/moonlight-android/releases/latest'; Tag = '.'; File = '^app-nonRoot-release\.apk$' },
  @{ Name = 'Jellyfin';   About = 'media library of a computer';  Pkg = 'org.jellyfin.androidtv';    Path = 'jellyfin/jellyfin-androidtv/releases/latest';       Tag = '.'; File = '^jellyfin-androidtv-.*-release\.apk$' },
  # Extra: never installed with "all", only when it is chosen
  @{ Name = 'Just+ Player'; About = 'another player, if DDD Player does not suit you: choose it with [c]'; Pkg = 'com.justplus.player'; Path = 'just-plus-player/just-plus-player/releases/latest'; Tag = '.'; File = '^JustPlus\.Player\.apk$'; Extra = $true },
  # Kodi is not on GitHub: one tested version from its own site, with the checksum published there
  @{ Name = 'Kodi';       About = 'player and media library';     Pkg = 'org.xbmc.kodi';             Url = 'https://mirrors.kodi.tv/releases/android/arm64-v8a/kodi-21.3-Omega-arm64-v8a.apk'; Sha256 = '34e7526705a038fa12f70161d0c1cc38f10deb0fee305b46fbd46ff015d05b44' })

function Get-AppFile($App) {
  [Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
  $ProgressPreference = 'SilentlyContinue'   # the progress bar makes downloads many times slower
  $found = $null
  if ($App.Url) { $found = @{ browser_download_url = $App.Url } } else {
  $answer = Invoke-RestMethod "https://api.github.com/repos/$($App.Path)" -Headers @{ 'User-Agent' = 'x300-installer' } -TimeoutSec 20
  foreach ($release in @($answer | ForEach-Object { $_ })) {
    if ($release.tag_name -notmatch $App.Tag) { continue }
    $found = $release.assets | Where-Object { $_.name -match $App.File } | Select-Object -First 1
    if ($found) { break }
  }
  }
  if (-not $found) { throw 'no suitable file on the page of the author' }
  $sum = if ("$($found.digest)" -match '^sha256:([0-9a-f]{64})$') { $Matches[1] } else { $App.Sha256 }
  if (-not $sum) { throw 'the author gives no checksum' }
  $dir = Join-Path $Root 'downloads'; $null = New-Item -ItemType Directory -Force $dir
  $file = Join-Path $dir "$($App.Pkg).apk"
  if (-not (Test-Path $file) -or (Get-FileHash $file).Hash -ne $sum) {
    Invoke-WebRequest $found.browser_download_url -OutFile $file -UseBasicParsing -TimeoutSec 300
    if ((Get-FileHash $file).Hash -ne $sum) { Remove-Item $file; throw 'the file is damaged' }
  }
  return $file
}

function Install-Apps([string]$Mode) {
  if ($Mode -eq 'ask') {
    foreach ($a in $AppList) { Write-Host ("  {0,-13} {1}" -f $a.Name, $a.About) }
    Write-Host '  Without SmartTube, YouTube from a phone does not work. Without DDD Player, Files need another player.'
    Write-Host '  DDD Player suits this projector best of the players we tried: it plays AC3, E-AC3 and DTS sound and gets the whole list of episodes from Lampa.'
    Write-Host '  Chrome can be added separately through the my_apps folder. The last version for Android 6: 106.0.5249.126.'
    $key = Read-Host 'Install them? [a] all except Just+ Player, [c] choose, [n] none'
    $Mode = if ($key -match '^\s*a') { 'all' } elseif ($key -match '^\s*c') { 'choose' } else { 'no' }
  }
  if ($Mode -eq 'no') { return }
  $null = Invoke-Shell 'setprop dalvik.vm.dex2oat-swap true'   # less memory while Android prepares a big application
  foreach ($a in $AppList) {
    if ((Invoke-Shell "pm path $($a.Pkg)") -match '^package:') { Write-Host "  already there  $($a.Name)"; continue }
    if ($a.Extra -and $Mode -ne 'choose') { continue }
    if ($Mode -eq 'choose' -and -not (Confirm-Step "  $($a.Name)?")) { continue }
    try {
      Write-Host "  downloading  $($a.Name)"; $file = Get-AppFile $a
      Write-Host '  installing, up to two minutes'
      $answer = Invoke-Adb -s $script:Device install $file
      if ($answer -notmatch '(?m)^Success') { throw $answer }
      # Jellyfin plans background work after every start of the projector; it works without that
      if ($a.Pkg -eq 'org.smarttube.stable') { foreach ($r in 'androidx.work.impl.background.systemalarm.RescheduleReceiver', 'com.liskovsoft.leanbackassistant.channels.UpdateChannelsReceiver') { $null = Invoke-Shell "pm disable $($a.Pkg)/$r" }; $null = Invoke-Shell "appops set $($a.Pkg) SYSTEM_ALERT_WINDOW allow" }   # the second: videos sent from a phone
      if ($a.Pkg -eq 'org.jellyfin.androidtv') { $null = Invoke-Shell "pm disable $($a.Pkg)/androidx.work.impl.background.systemalarm.RescheduleReceiver" }
      # It would start together with the projector and take memory; it works without that
      if ($a.Pkg -eq 'org.xbmc.kodi') { $null = Invoke-Shell "pm disable $($a.Pkg)/.XBMCBroadcastReceiver" }
      Write-Host "  installed  $($a.Name)"
    } catch { Write-Host "  $($a.Name) was skipped: $($_.Exception.Message)" -ForegroundColor Yellow }
  }
  # Anything else, for example a browser: APK files that the user has put here
  foreach ($f in Get-ChildItem (Join-Path $Root 'my_apps') -Filter *.apk -ErrorAction SilentlyContinue) {
    $answer = Invoke-Adb -s $script:Device install -r $f.FullName
    if ($answer -match '(?m)^Success') { Write-Host "  installed  $($f.Name)" } else { Write-Host "  $($f.Name) was skipped: $answer" -ForegroundColor Yellow }
  }
  foreach ($f in Get-ChildItem (Join-Path $Root 'my_apps') -Filter *.apkm -ErrorAction SilentlyContinue) { Install-Bundle $f }
}

# An .apkm file is an archive with one application in parts. Only the parts for this projector are taken.
function Get-BundleParts($File, [string]$Dir) {
  Add-Type -AssemblyName System.IO.Compression.FileSystem
  if (Test-Path $Dir) { Remove-Item $Dir -Recurse -Force }; $null = New-Item -ItemType Directory -Force $Dir
  $zip = [IO.Compression.ZipFile]::OpenRead($File.FullName)
  try {
    foreach ($e in $zip.Entries) {
      if ($e.FullName -match '^(base|split_config\.(arm64_v8a|en|ru|uk)|split_(?!config\.)[\w.]+)\.apk$' -and $e.FullName -notmatch '\.config\.(?!(arm64_v8a|en|ru|uk)\.apk$)') { [IO.Compression.ZipFileExtensions]::ExtractToFile($e, (Join-Path $Dir $e.FullName)) }
    }
  } finally { $zip.Dispose() }
  return @(Get-ChildItem $Dir -Filter *.apk | ForEach-Object { $_.FullName })
}
function Install-Bundle($File) {
  $dir = Join-Path $Root 'downloads\parts'
  try {
    $parts = Get-BundleParts $File $dir
    if (-not ($parts -match 'base\.apk$')) { throw 'there is no base.apk inside' }
    $answer = Invoke-Adb -s $script:Device install-multiple -r @parts
    if ($answer -notmatch '(?m)^Success') { throw $answer }
    Write-Host "  installed  $($File.Name)"
  } catch { Write-Host "  $($File.Name) was skipped: $($_.Exception.Message)" -ForegroundColor Yellow }
  finally { if (Test-Path $dir) { Remove-Item $dir -Recurse -Force } }
}
