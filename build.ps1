# Builds every APK from src into build\. Needs JDK 17, Android build-tools 34 and android.jar of platform 23.
#   .\build.ps1                                        takes JAVA_HOME and ANDROID_HOME
#   .\build.ps1 -Jdk C:\jdk17 -Tools C:\bt34 -Platform C:\android-23\android.jar
# Your own signing key is created in keys\ (never publish that folder). Android does not update an application signed with another key: uninstall the old one first.
param([string]$Jdk = $env:JAVA_HOME, [string]$Tools = "$env:ANDROID_HOME\build-tools\34.0.0", [string]$Platform = "$env:ANDROID_HOME\platforms\android-23\android.jar")
$ErrorActionPreference = 'Stop'; $r = $PSScriptRoot; $out = "$r\build"; $key = "$r\keys\my.jks"; $env:JAVA_HOME = $Jdk
if (-not $env:X300_KEYPASS) { $env:X300_KEYPASS = 'android' }
foreach ($p in "$Jdk\bin\javac.exe", "$Tools\aapt2.exe", $Platform) { if (-not (Test-Path $p)) { throw "Not found: $p" } }
function Test-Step([string]$Name) { if ($LASTEXITCODE) { throw "$Name failed" } }
if (-not (Test-Path $key)) {
  New-Item -ItemType Directory -Force "$r\keys" | Out-Null
  & "$Jdk\bin\keytool.exe" -genkeypair -keystore $key -storepass:env X300_KEYPASS -keypass:env X300_KEYPASS -alias x300 -keyalg RSA -keysize 2048 -validity 10000 -dname 'CN=X300 Next Gen'; Test-Step keytool
}

function Build-Apk([string]$Source, [string]$Apk) {
  $s = "$r\src\$Source"; $o = "$out\tmp"; if (Test-Path $o) { Remove-Item $o -Recurse -Force }
  New-Item -ItemType Directory "$o\cls", "$o\dex" | Out-Null
  $link = @('link', '-I', $Platform, '--manifest', "$s\AndroidManifest.xml", '--java', "$o\gen", '-o', "$o\u.apk")
  if (Test-Path "$s\ids.txt") { $link += '--stable-ids', "$s\ids.txt", '--no-resource-removal' }
  if (Test-Path "$s\res") { & "$Tools\aapt2.exe" compile --dir "$s\res" -o "$o\res.zip"; Test-Step 'aapt2 compile'; $link += "$o\res.zip" }
  & "$Tools\aapt2.exe" @link; Test-Step 'aapt2 link'
  if (Test-Path "$s\java") {
    $java = Get-ChildItem "$s\java", "$o\gen" -Recurse -Filter *.java -ErrorAction SilentlyContinue | ForEach-Object { $_.FullName }
    & "$Jdk\bin\javac.exe" -encoding UTF-8 -Xlint:-options -source 8 -target 8 -bootclasspath "$Platform;$Tools\core-lambda-stubs.jar" -d "$o\cls" $java; Test-Step javac
    $cls = Get-ChildItem "$o\cls" -Recurse -Filter *.class | ForEach-Object { $_.FullName }
    & "$Jdk\bin\java.exe" -cp "$Tools\lib\d8.jar" com.android.tools.r8.D8 --release --min-api 23 --lib $Platform --output "$o\dex" $cls; Test-Step d8
    Push-Location "$o\dex"; & "$Tools\aapt.exe" add "$o\u.apk" classes.dex | Out-Null; Pop-Location; Test-Step 'aapt add'
    if ($Source -eq 'setup') {   # everything that the installer puts on the projector; aapt2 on Windows would write "\" in these names
      $x = "$o\assets\x300"; New-Item -ItemType Directory $x | Out-Null
      Copy-Item "$out\X300Home.apk", "$out\X300Sound.apk", "$out\X300Screen.apk", "$out\overlays\*.apk" $x; Copy-Item "$r\cacerts" "$x\certs" -Recurse
      foreach ($f in 'system.sh', 'zram.sh', 'mirror.sh', 'setup.sh') { [IO.File]::WriteAllText("$x\$f", [IO.File]::ReadAllText("$r\scripts\device\$f").Replace("`r", ''), (New-Object Text.UTF8Encoding $false)) }
      Push-Location $o; $in = Get-ChildItem assets -Recurse -File | ForEach-Object { $_.FullName.Substring($o.Length + 1).Replace('\', '/') }
      & "$Tools\aapt.exe" add "$o\u.apk" $in | Out-Null; Pop-Location; Test-Step 'aapt add assets'
    }
  }
  if (Test-Path "$s\lib") { Push-Location $s; $in = Get-ChildItem lib -Recurse -File | ForEach-Object { $_.FullName.Substring($s.Length + 1).Replace('\', '/') }; & "$Tools\aapt.exe" add "$o\u.apk" $in | Out-Null; Pop-Location; Test-Step 'aapt add lib' }
  & "$Tools\zipalign.exe" -f 4 "$o\u.apk" "$o\a.apk"; Test-Step zipalign
  & "$Jdk\bin\java.exe" -jar "$Tools\lib\apksigner.jar" sign --v4-signing-enabled false --ks $key --ks-pass env:X300_KEYPASS --out "$out\$Apk" "$o\a.apk"; Test-Step apksigner
  Remove-Item $o -Recurse -Force; Write-Host "built  build\$Apk"
}
New-Item -ItemType Directory -Force "$out\overlays" | Out-Null
Build-Apk 'home' 'X300Home.apk'
Build-Apk 'sound' 'X300Sound.apk'
Build-Apk 'screen' 'X300Screen.apk'
Build-Apk 'overlays\systemui' 'overlays\X300SystemUI.apk'
Build-Apk 'overlays\installer' 'overlays\X300Installer.apk'
Build-Apk 'overlays\nosignal' 'overlays\X300NoSignal.apk'
Build-Apk 'setup' 'X300Setup.apk'   # the last one: it carries the others inside
