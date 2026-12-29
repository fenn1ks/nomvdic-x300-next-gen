
# X300 mod: compressed swap in RAM (zram, 320 MB)
if [ -e /sys/block/zram0/disksize ] && ! grep -q zram0 /proc/swaps; then
  echo 335544320 > /sys/block/zram0/disksize
  mkswap /dev/block/zram0 && swapon /dev/block/zram0
  log -t x300mod "zram swapon rc=$?"
fi
