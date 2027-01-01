#!/system/bin/sh
# Runs on the projector as root, started by X300Setup. Usage: sh setup.sh check|home|mirror|certs|zram|eshare|webview|look|app FILE|quiet|dial|lampa|lang NAME|undo|clock|bye
# Does the same as scripts\install.ps1 and scripts\uninstall.ps1. The last line of the output is the answer: OK, SKIP or FAIL.
F=${0%/*}
B=/data/local/x300_next_gen
T=/data/local/tmp
O=/system/vendor/overlay
K=/data/misc/adb/adb_keys
H=local.x300.home
STOCK="com.proj.hobby/.TvLauncherMainActivity com.proj.hobby/.download.BootBroadcastReceiver com.proj.hobby/.receiver.NetWorkChangReceiver com.proj.hobby/.receiver.AudioUserModeReceiver com.proj.hobby/.receiver.InputSourceReceiver com.proj.hobby/.receiver.FocusKeyReceiver com.mstar.setupwizard/.DefaultActivity"
LOOK="X300SystemUI.apk X300Installer.apk X300NoSignal.apk"
ANIM="window_animation_scale transition_animation_scale animator_duration_scale"

fail() { echo FAIL $*; exit 1; }
sum() { busybox md5sum "$1" 2>/dev/null | busybox cut -c1-32; }
ro() { sync; mount -o remount,ro /system 2>/dev/null; true; }
inst() { cp "$1" $T/x300_i.apk; chmod 644 $T/x300_i.apk; r=$(pm install -r $T/x300_i.apk 2>&1); rm $T/x300_i.apk; case "$r" in *Success*) ;; *) fail $r;; esac; }
part() { case "$(pm $1 $2 2>&1)" in *"new state: ${1}d"*) ;; *) return 1;; esac; }   # part enable|disable NAME

check() {
  [ "$(getprop ro.product.model)" = X300 ] || fail this is not a NOMVDIC X300
  case "$(id)" in uid=0*) ;; *) fail no root access;; esac
  [ "$(settings get global device_provisioned)" = 1 ] || fail finish the first setup of the projector
  echo OK $(getprop ro.build.fingerprint)
}

home() {
  mkdir -p $B; k=$(settings get secure default_input_method)
  case "$k" in $H/*|null|"") ;; *) echo $k > $B/keyboard.txt;; esac
  dumpsys package $H | grep -qF $H.AsHome || echo 1 > $B/lampa_first   # over the stock home screen, not an update: see lampa.sh
  inst $F/X300Sound.apk; inst $F/X300Home.apk
  for p in WRITE_SECURE_SETTINGS CHANGE_CONFIGURATION SET_ANIMATION_SCALE READ_EXTERNAL_STORAGE WRITE_EXTERNAL_STORAGE ACCESS_COARSE_LOCATION; do
    r=$(pm grant $H android.permission.$p 2>&1); [ -z "$r" ] || fail $p $r
  done
  appops set $H SYSTEM_ALERT_WINDOW allow
  ime enable $H/.Keys >/dev/null; ime set $H/.Keys >/dev/null
  am startservice -n local.x300.sound/.SoundService >/dev/null
  part enable $H/.AsHome || fail new home screen was not enabled
  for p in $STOCK; do
    part disable $p || { for q in $STOCK; do pm enable $q; done; pm disable $H/.AsHome; fail $p >&2; }   # everything as it was
  done >/dev/null
  echo OK
}

mirror() { inst $F/X300Screen.apk; sh $F/mirror.sh on; }
certs() { rm -r $T/x300_certs 2>/dev/null; cp -r $F/certs $T/x300_certs && sh $F/system.sh certs; }
zram() {
  cp $F/zram.sh $T/x300_zram.sh && sh $F/system.sh zram; rm $T/x300_zram.sh 2>/dev/null
  true
}
lang() {   # the language of Android, in use after the restart
  case "$1" in en-US|uk-UA|ru-RU) setprop persist.sys.locale $1;; *) fail unknown language;; esac
  [ "$(getprop persist.sys.locale)" = "$1" ] && echo OK works after a restart || echo SKIP
}
quiet() { cp $F/quiet.sh $T/x300_quiet.sh && sh $F/system.sh quiet; }
eshare() { sh $F/system.sh eshare; }
dial() { sh $F/dial.sh on; }
lampa() { sh $F/lampa.sh $F/lampa_light.tar; }
webview() {   # no argument: is it needed? "files": X300Setup has downloaded and unpacked it
  if [ "$1" != files ]; then
    for n in $ANIM; do [ "$(settings get global $n)" = null ] && settings put global $n 0.5; done
    case "$(sum /system/app/webview/webview.apk)" in 79647fe5559a7229fe604ca0814d047f) echo NEED;; b7e7b3fce795ed43338ea4ced9ae1a1b) echo OK already there;; *) echo SKIP another version;; esac
    return
  fi
  rm -r $T/x300_wvlib 2>/dev/null
  mv $F/webview.apk $T/x300_webview.apk && mv $F/wvlib $T/x300_wvlib && sh $F/system.sh webview
}

app() { setprop dalvik.vm.dex2oat-swap true; inst "$1"   # swap: less memory while Android prepares a big application
  case "$1" in *org.jellyfin.androidtv*) pm disable org.jellyfin.androidtv/androidx.work.impl.background.systemalarm.RescheduleReceiver >/dev/null;; *org.smarttube.stable*) for r in androidx.work.impl.background.systemalarm.RescheduleReceiver com.liskovsoft.leanbackassistant.channels.UpdateChannelsReceiver; do pm disable org.smarttube.stable/$r; done >/dev/null; appops set org.smarttube.stable SYSTEM_ALERT_WINDOW allow;; *org.xbmc.kodi*) pm disable org.xbmc.kodi/.XBMCBroadcastReceiver >/dev/null;; esac   # they must not start together with the projector
  echo OK
}

unlook() { mount -o remount,rw /system || return 1; for o in $LOOK; do rm $O/$o 2>/dev/null; done; ro; }
look() {
  n=0; for o in $LOOK; do [ "$(sum $O/$o)" = "$(sum $F/$o)" ] && n=$((n+1)); done; [ $n = 3 ] && { echo OK already there; return; }
  [ "$(sum /system/priv-app/SystemUI/SystemUI.apk)" = a06643258d3757cd208d6807ccb6a3bf ] &&
  [ "$(sum /system/priv-app/PackageInstaller/PackageInstaller.apk)" = 493c05d687691bd38314463ab80ed797 ] &&
  [ "$(sum /system/vendor/app/MTvPlayer/MTvPlayer.apk)" = 933154e20d63e794da23676e999848ff ] || { echo SKIP another version of the system windows; return; }
  mount -o remount,rw /system || fail remount
  mkdir -p $O; chmod 755 $O; ok=1
  for o in $LOOK; do cp $F/$o $O/$o; chown root:root $O/$o; chmod 644 $O/$o; [ "$(sum $O/$o)" = "$(sum $F/$o)" ] || ok=0; done
  ro; [ $ok = 1 ] && echo OK works after a restart || { unlook; echo FAIL copied with errors, removed again; }
}

undo() {   # the stock home screen first of all, so that the projector is never left without one
  for p in $STOCK; do part enable $p || fail $p; done
  k=com.android.inputmethod.latin/.LatinIME; o=$(busybox cat $B/keyboard.txt 2>/dev/null)
  [ -n "$o" ] && ime list -a -s | busybox tr -d '\r' | grep -qxF "$o" && k=$o
  ime enable $k >/dev/null; ime set $k >/dev/null; rm $B/keyboard.txt $B/lampa_lite $B/lampa_player $B/lampa_first 2>/dev/null
  sh $F/mirror.sh off >/dev/null 2>&1; sh $F/dial.sh off >/dev/null 2>&1
  for p in $H local.x300.sound local.x300.screen; do [ -n "$(pm path $p)" ] && pm uninstall $p >/dev/null; [ -z "$(pm path $p)" ] || fail $p; done
  n=0; for o in $LOOK; do [ -e $O/$o ] && n=1; done; [ $n = 0 ] || unlook || fail remount
  for n in $ANIM; do [ "$(settings get global $n)" = 0.5 ] && settings delete global $n >/dev/null; done
  sh $F/system.sh undo
}

clock() { settings put global auto_time 0; settings put global auto_time 1; echo OK; }   # Android asks the network for the time again
bye() { [ -n "$(pm path top.rootu.lampa)" ] || rm $B/lampa_first 2>/dev/null; grep -v ' X300Setup$' $K > $T/x300_keys; busybox cat $T/x300_keys > $K; rm $T/x300_keys; echo OK; }   # the key of X300Setup is not needed any more

s=$1; shift
case "$s" in check|home|mirror|certs|zram|eshare|webview|look|app|quiet|dial|lampa|lang|undo|clock|bye) $s "$@";; *) echo FAIL unknown step;; esac
