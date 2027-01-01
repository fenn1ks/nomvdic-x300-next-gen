#!/system/bin/sh
# Runs on the projector as root. Usage: system.sh certs|zram|quiet|eshare|webview|undo
# Every stock file is copied to $B and compared before it is touched. The last line of the output is the answer.
B=/data/local/x300_next_gen
T=/data/local/tmp
CA=/system/etc/security/cacerts
IR=/system/bin/install-recovery.sh
W=/system/app/webview
E=/system/app/EShareServer/EShareServer.apk
ES_STOCK=d7c0a44a6fff7719e15a2e7651c0769a
IR_STOCK=6f46c7d00e1195f8dfa153b2b5850ab8
IR_SIZE=507
WV_STOCK=79647fe5559a7229fe604ca0814d047f
WV_NEW=b7e7b3fce795ed43338ea4ced9ae1a1b

sum() { busybox md5sum "$1" 2>/dev/null | busybox cut -c1-32; }
rw() { mount -o remount,rw /system || { echo FAIL remount; exit 1; }; }
ro() { sync; mount -o remount,ro /system 2>/dev/null; true; }   # stays writable until a restart if the replaced WebView is still in use
keep() {   # keep STOCK_FILE NAME: a checked copy, made once
  mkdir -p $B; chmod 700 $B
  [ -s $B/$2 ] || cp $1 $B/$2
  cmp $1 $B/$2 >/dev/null || { echo FAIL backup $2; exit 1; }
}

certs() {
  n=0; bad=0; for f in $T/x300_certs/*; do [ -e $CA/${f##*/} ] || n=1; done
  [ $n = 1 ] || { rm -r $T/x300_certs; echo OK already there; return; }
  n=0; mkdir -p $B; rw
  for f in $T/x300_certs/*; do
    c=${f##*/}
    [ -e $CA/$c ] && continue
    echo $c >> $B/certs.txt
    cp $f $CA/$c && chmod 644 $CA/$c && chcon u:object_r:system_file:s0 $CA/$c
    if cmp $f $CA/$c >/dev/null; then n=$((n+1)); else rm $CA/$c; bad=1; fi
  done
  ro; rm -r $T/x300_certs
  [ $bad = 0 ] && echo OK $n added || echo FAIL some certificates were not copied
}

starts() {   # starts FILE WORDS: adds FILE to the script that Android runs at every power-on. The stock part of it always stays as it was
  grep -qF "$2" $IR && { rm $1; echo OK already there; return; }
  C=$T/x300_check; busybox dd if=$IR of=$C bs=$IR_SIZE count=1 2>/dev/null
  [ "$(sum $C)" = $IR_STOCK ] || { rm $C $1; echo SKIP another version of install-recovery.sh; return; }
  mkdir -p $B; chmod 700 $B; [ "$(sum $B/install-recovery.sh)" = $IR_STOCK ] || busybox cat $C > $B/install-recovery.sh
  [ "$(sum $B/install-recovery.sh)" = $IR_STOCK ] || { echo FAIL backup install-recovery.sh; exit 1; }
  busybox cat $IR > $C; busybox cat $IR $1 > $C.new; rw
  busybox cat $C.new > $IR; ro
  if cmp $C.new $IR >/dev/null && grep -qF "$2" $IR; then echo OK works after a restart
  else rw; busybox cat $C > $IR; ro; echo FAIL returned the file as it was; fi
  rm $C $C.new $1
}
zram() { starts $T/x300_zram.sh 'swapon /dev/block/zram0'; }
quiet() { starts $T/x300_quiet.sh 'start of $p is off'; }

eshare() {   # Android starts this old receiver even when it is switched off, so its file is moved away
  [ -e $E ] || { echo OK already there; return; }
  [ "$(sum $E)" = $ES_STOCK ] || { echo SKIP another version of EShare; return; }
  off=$(pm list packages -d | busybox tr -d '\r')
  for p in com.ecloud.eairplay com.ecloud.emedia; do   # only these two use it
    [ -z "$(pm path $p)" ] || echo "$off" | grep -qx package:$p || { echo SKIP $p is still on; return; }
  done
  [ -s $B/EShareServer.apk ] || [ $(busybox df -m /data | busybox tail -n 1 | busybox tr -s ' ' | busybox cut -d' ' -f4) -gt 100 ] || { echo SKIP not enough space; return; }
  keep $E EShareServer.apk; rw
  rm $E; ro
  [ -e $E ] && echo FAIL the file was not removed || echo OK works after a restart
}
eshare_back() {
  cp $B/EShareServer.apk $E; chown root:root $E; chmod 644 $E; chcon u:object_r:system_file:s0 $E
  sync; [ "$(sum $E)" = $ES_STOCK ]
}

webview_back() {
  rm -r $W/lib 2>/dev/null
  rm $W/webview.apk 2>/dev/null
  cp $B/webview.apk $W/webview.apk; chmod 644 $W/webview.apk; chcon u:object_r:system_file:s0 $W/webview.apk
  setprop persist.sys.webview.vmsize 104857600
  sync
  [ "$(sum $W/webview.apk)" = $WV_STOCK ]
}
unpack() {   # libraries for both kinds of applications
  X=$T/x300_wv; rm -r $X 2>/dev/null; mkdir -p $X
  mkdir -p $X/lib/arm64-v8a $X/lib/armeabi-v7a
  for f in $T/x300_wvlib/*; do   # names like arm64-v8a_libwebviewchromium.so.gz (from the computer) or without .gz (from X300Setup); busybox unzip cannot read this APK
    n=${f##*/}; n=${n%.gz}; o=$X/lib/${n%%_*}/${n#*_}
    case $f in *.gz) busybox gunzip -c $f > $o;; *) mv $f $o;; esac || return 1
  done
  [ "$(sum $X/lib/arm64-v8a/libwebviewchromium.so)" = 642116eb412df4735f90711a03805e9b ] &&
  [ "$(sum $X/lib/arm64-v8a/libcrashpad_handler_trampoline.so)" = f46eaa87645d2bbb3ddd598dc40b3a03 ] &&
  [ "$(sum $X/lib/armeabi-v7a/libwebviewchromium.so)" = 3e34ab76ac3c80be79d93affc2ee93b5 ] &&
  [ "$(sum $X/lib/armeabi-v7a/libcrashpad_handler_trampoline.so)" = 43f34d15b4cbf9ae8b418c2d8277ecbd ]
}
webview() {
  now=$(sum $W/webview.apk)
  [ "$now" = $WV_NEW ] && { echo OK already there; return; }
  [ "$now" = $WV_STOCK ] || { echo SKIP another version of WebView; return; }
  [ "$(sum $T/x300_webview.apk)" = $WV_NEW ] || { echo FAIL damaged file; return; }
  [ $(busybox df -m /system | busybox tail -n 1 | busybox tr -s ' ' | busybox cut -d' ' -f4) -gt 330 ] || { echo SKIP not enough space in /system; return; }
  unpack || { rm -r $T/x300_wv $T/x300_wvlib; echo FAIL unpacking; return; }
  keep $W/webview.apk webview.apk; rw
  rm $W/webview.apk; mkdir -p $W/lib/arm64 $W/lib/arm
  cp $T/x300_webview.apk $W/webview.apk
  cp $X/lib/arm64-v8a/*.so $W/lib/arm64/; cp $X/lib/armeabi-v7a/*.so $W/lib/arm/
  chmod 755 $W/lib $W/lib/arm64 $W/lib/arm; chmod 644 $W/webview.apk $W/lib/arm64/*.so $W/lib/arm/*.so
  chcon u:object_r:system_file:s0 $W/webview.apk $W/lib $W/lib/arm64 $W/lib/arm $W/lib/arm64/*.so $W/lib/arm/*.so
  sync; ok=1
  cmp $T/x300_webview.apk $W/webview.apk >/dev/null || ok=0
  for f in $X/lib/arm64-v8a/*.so; do cmp $f $W/lib/arm64/${f##*/} >/dev/null || ok=0; done
  for f in $X/lib/armeabi-v7a/*.so; do cmp $f $W/lib/arm/${f##*/} >/dev/null || ok=0; done
  if [ $ok = 1 ]; then setprop persist.sys.webview.vmsize 157286400; r='OK works after a restart'
  elif webview_back; then r='FAIL returned the stock WebView'; else r='FAIL and the stock WebView was not returned, do NOT restart, start uninstall.bat'; fi
  ro; rm -r $X $T/x300_wvlib; rm $T/x300_webview.apk
  echo $r
}

undo() {   # only what this installer has changed
  r=OK; [ -d $B ] || { echo OK nothing to return; return; }
  rw
  if [ -s $B/certs.txt ]; then for c in $(busybox cat $B/certs.txt); do case $c in *[!0-9a-f.]*) ;; *) rm $CA/$c;; esac; done; rm $B/certs.txt; fi
  if [ -s $B/install-recovery.sh ]; then busybox cat $B/install-recovery.sh > $IR; [ "$(sum $IR)" = $IR_STOCK ] && rm $B/install-recovery.sh || r=FAIL; fi
  if [ -s $B/EShareServer.apk ]; then eshare_back && rm $B/EShareServer.apk || r=FAIL; fi
  if [ -s $B/webview.apk ]; then webview_back && rm $B/webview.apk || r=FAIL; fi
  ro; echo $r stock system files
}

case "$1" in certs|zram|quiet|eshare|webview|undo) $1;; *) echo FAIL unknown step;; esac
