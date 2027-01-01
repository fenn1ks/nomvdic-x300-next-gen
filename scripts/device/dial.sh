#!/system/bin/sh
# Runs on the projector as root. Usage: dial.sh on|off. X300 Home must be installed. The last line of the output is the answer.
# YouTube from a phone: X300 Home answers the phone and starts SmartTube only when a video is sent, so SmartTube does not wait in the memory.
H=local.x300.home
S=org.smarttube.stable
M=com.liskovsoft.smartyoutubetv2.common.misc
W=/data/local/tmp/x300_dial_time
HD=/data/data/local.x300.home
SD=/data/data/org.smarttube.stable

own() { busybox stat -c %u:%g $1; }
runs() { busybox grep -qs "^$S" /proc/[0-9]*/cmdline; }

case "$1" in
  on)
    [ -n "$(pm path $S)" ] || { echo SKIP SmartTube is not installed; exit; }
    a=$(pm path $H | busybox head -n 1 | busybox tr -d '\r'); [ -n "$a" ] || { echo FAIL X300 Home is not installed; exit 1; }
    for c in $M.RemoteControlService $M.RemoteControlReceiver androidx.work.impl.background.systemalarm.RescheduleReceiver com.liskovsoft.leanbackassistant.channels.UpdateChannelsReceiver; do pm disable $S/$c; done >/dev/null 2>&1
    echo x > $W
    appops set $S SYSTEM_ALERT_WINDOW allow   # without it SmartTube cannot come to the screen by itself
    n=0; while runs && [ $n -lt 8 ]; do am kill $S; sleep 1; n=$((n+1)); done   # it would write its old settings over the new ones
    r=busy; runs || r=$(CLASSPATH=${a#package:} app_process /system/bin $H.DialSetup $SD $HD 2>&1 | busybox tail -n 1 | busybox tr -d '\r')
    o=$(own $SD); chown $o $SD/files; chmod 771 $SD/files; for f in $SD/files/global_prefs $SD/files/app_prefs; do [ -d $f ] && { chown $o $f; chmod 700 $f; }; done
    for f in $SD/files/global_prefs/media_service_data $SD/files/app_prefs/device_link_data; do [ -f $f ] && { chown $o $f; chmod 600 $f; }; done
    o=$(own $HD); [ -d $HD/files ] && { chown $o $HD/files; chmod 771 $HD/files; }; [ -f $HD/files/dial ] && { chown $o $HD/files/dial; chmod 600 $HD/files/dial; }
    n=0; while [ ! /data/system/users/0/package-restrictions.xml -nt $W ] && [ $n -lt 13 ]; do sleep 1; n=$((n+1)); done; sync; rm $W   # Android writes what is switched off up to 10 seconds later: a restart before that would lose it
    case "$r" in
      DONE) echo OK works after a restart;;
      *) pm enable $S/$M.RemoteControlService >/dev/null; pm enable $S/$M.RemoteControlReceiver >/dev/null
         [ "$r" = busy ] && echo SKIP close SmartTube and install again || echo SKIP no answer from YouTube, install again later: $r;;
    esac;;
  off)   # SmartTube receives videos by itself again, as long as it is running
    [ -n "$(pm path $S)" ] && for c in RemoteControlService RemoteControlReceiver; do pm enable $S/$M.$c; done >/dev/null 2>&1
    rm /data/data/local.x300.home/files/dial 2>/dev/null; echo OK;;
  *) echo FAIL unknown step;;
esac
