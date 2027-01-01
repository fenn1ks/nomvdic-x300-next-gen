#!/system/bin/sh
# Runs on the projector as root. Usage: lampa.sh FILE.tar. X300 Home must be installed. The last line of the output is the answer.
# Turns on "Lite version" in Lampa, because it is lighter for the projector. A new Lampa gets FILE.tar: one setting, light_version = true.
# A Lampa with data gets one record more, its history and other settings stay. This is done once: whoever turns it off later keeps that choice.
S=top.rootu.lampa
P=/data/data/$S
W=$P/app_webview
L="Default/Local Storage/leveldb"
B=/data/local/x300_next_gen

runs() { busybox grep -qs "^$S" /proc/[0-9]*/cmdline; }
own() { busybox chown -R $U:$U "$1"; busybox chmod -R u=rwX,go= "$1"; restorecon -R "$1" 2>/dev/null; }
ok() { mkdir -p $B; echo 1 > $B/lampa_lite; sync; echo OK; exit; }

[ -n "$(pm path $S)" ] && [ -d $P ] || { echo SKIP Lampa is not installed; exit; }
U=$(busybox stat -c %u $P)
[ -f "$W/$L/CURRENT" ] && [ -f $B/lampa_lite ] && { echo OK; exit; }
[ "$(busybox md5sum /system/app/webview/webview.apk | busybox cut -c1-32)" = 79647fe5559a7229fe604ca0814d047f ] && { echo SKIP it needs the new WebView; exit; }   # the stock one keeps settings in another way
n=0; while runs && [ $n -lt 8 ]; do am kill $S; sleep 1; n=$((n+1)); done   # it keeps its settings open
runs && { echo SKIP close Lampa and install again; exit; }

if [ -f "$W/$L/CURRENT" ]; then
  a=$(pm path local.x300.home | busybox head -n 1 | busybox tr -d '\r'); [ -n "$a" ] || { echo FAIL X300 Home is not installed; exit 1; }
  r=$(CLASSPATH=${a#package:} app_process /system/bin local.x300.home.LampaLite $P 2>&1 | busybox tail -n 1 | busybox tr -d '\r')
  [ "$r" = DONE ] && ok; echo "SKIP turn it on in Lampa: Settings, Interface ($r)"; exit
fi
[ -e "$W/$L" ] && { echo SKIP turn it on in Lampa: Settings, Interface; exit; }
n=0; [ -e $W ] && n=1; busybox mkdir -p $W/Default
# The stock WebView kept this folder one level higher. The new one would move it over ours at the first start, so it is moved now.
[ -d "$W/Local Storage" ] && [ ! -e "$W/Default/Local Storage" ] && mv "$W/Local Storage" "$W/Default/Local Storage"
busybox tar xf "$1" -C $W && [ -f "$W/$L/CURRENT" ] && { [ $n = 1 ] && own $W/Default || own $W; ok; }
[ $n = 1 ] && busybox rm -rf "$W/$L" || busybox rm -rf $W; echo SKIP turn it on in Lampa: Settings, Interface
