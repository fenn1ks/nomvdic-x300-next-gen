package local.x300.home;

import android.app.ActivityManager;
import android.content.Context;
import java.io.*;

/** Processor load since the previous call, processor temperature and memory. Reads two small system files. */
final class Load {
  private long busy, all;
  int cpu = -1, temp = -1, used, total;

  Load read(Context c) {
    try (BufferedReader r = new BufferedReader(new FileReader("/proc/stat"), 512)) {
      String[] s = r.readLine().trim().split("\\s+"); long a = 0, b;
      for (int i = 1; i < Math.min(s.length, 9); i++) a += Long.parseLong(s[i]);
      b = a - Long.parseLong(s[4]) - Long.parseLong(s[5]);   // without idle and waiting for the disk
      cpu = all > 0 && a > all ? (int) Math.max(0, Math.min(100, 100 * (b - busy) / (a - all))) : -1; all = a; busy = b;
    } catch (Exception x) { cpu = -1; }
    try (BufferedReader r = new BufferedReader(new FileReader("/sys/devices/system/cpu/temperature"), 128)) {
      String s = r.readLine(); temp = Hw.num(s.substring(s.indexOf('=') + 1), -1);
    } catch (Exception x) { temp = -1; }
    ActivityManager.MemoryInfo m = new ActivityManager.MemoryInfo(); ((ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE)).getMemoryInfo(m);
    total = (int) (m.totalMem >> 20); used = total - (int) (m.availMem >> 20);
    return this;
  }
  int mem() { return total == 0 ? 0 : 100 * used / total; }
}