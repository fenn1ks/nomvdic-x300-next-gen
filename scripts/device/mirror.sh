#!/system/bin/sh
# Runs on the projector as root. Usage: mirror.sh on|off. The application X300 Screen must be installed. The last line of the output is the answer.
# The factory receivers (AirPlay, Chromecast, DLNA) are only switched off: the first two no longer work with new phones, together they hold about 90 MB of memory.
S=local.x300.screen
FACTORY="com.ecloud.eairplay com.allshare.chromcast.castapp com.ecloud.emedia"

wifi() {   # Android and Windows connect only if Wi-Fi Direct works without an interface of its own. Root is needed to say that to wpa_supplicant.
  a=$(pm path $S | busybox head -n 1 | busybox tr -d '\r'); [ -n "$a" ] || return 1
  case "$(CLASSPATH=${a#package:} app_process /system/bin $S.Direct $1 2>&1)" in *DONE*) ;; *) return 1;; esac
}

case "$1" in
  on)
    for p in $FACTORY; do [ -z "$(pm path $p)" ] || case "$(pm disable $p 2>&1)" in *"new state: disabled"*) ;; *) echo FAIL $p; exit 1;; esac; done
    wifi 1 && echo OK || echo SKIP Android and Windows: turn on Wi-Fi and install again;;
  off)
    wifi 0; settings delete global x300_name >/dev/null
    for p in $FACTORY; do [ -z "$(pm path $p)" ] || pm enable $p >/dev/null 2>&1; done; echo OK;;
  *) echo FAIL unknown step;;
esac
