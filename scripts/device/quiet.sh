
# X300 mod: SmartTube and Jellyfin switch their own start back on, so it is switched off at every power-on, before Android starts apps
n=0
while [ $n -lt 120 ] && ! service check package 2>/dev/null | grep -q ': found'; do sleep 0.5; n=$((n+1)); done
for p in org.smarttube.stable org.jellyfin.androidtv; do
  [ -d /data/data/$p ] || continue
  n=0
  until pm disable $p/androidx.work.impl.background.systemalarm.RescheduleReceiver 2>/dev/null | grep -q 'state: disabled' || [ $n -ge 5 ]; do sleep 0.5; n=$((n+1)); done
  log -t x300mod "start of $p is off, tries $n"
done
