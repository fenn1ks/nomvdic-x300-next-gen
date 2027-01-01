package local.x300.home;

import android.app.ActivityManager;
import android.content.Context;
import android.content.pm.*;
import android.os.Debug;
import android.provider.Settings;
import android.util.Log;
import java.io.*;
import java.util.*;

/** Applications of the user that are in memory now. Android 6 hides them from applications, /proc does not. Call from a worker thread. */
final class Running {
  static class App { String pkg, name; int mb; boolean busy; List<Integer> pids = new ArrayList<>(); }   // busy = on the screen or playing music

  static ActivityManager am(Context c) { return (ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE); }
  static int freeMb(Context c) { ActivityManager.MemoryInfo i = new ActivityManager.MemoryInfo(); am(c).getMemoryInfo(i); return (int) (i.availMem >> 20); }

  /** Needed all the time: our own parts, the current keyboard, Chromecast. */
  private static boolean needed(Context c, String p) {
    String k = Settings.Secure.getString(c.getContentResolver(), Settings.Secure.DEFAULT_INPUT_METHOD);
    return p.startsWith("local.x300.") || p.equals("com.allshare.chromcast.castapp") || (k != null && k.startsWith(p + "/"));
  }
  static List<App> list(Context c) {
    Map<String, App> found = new HashMap<>(); PackageManager pm = c.getPackageManager(); String[] dirs = new File("/proc").list();
    if (dirs != null) for (String d : dirs) {
      if (!Character.isDigit(d.charAt(0))) continue;
      try {
        String name = line("/proc/" + d + "/cmdline"); int z = name.indexOf('\0'); if (z >= 0) name = name.substring(0, z);
        String pkg = name.contains(":") ? name.substring(0, name.indexOf(':')) : name;
        if (!pkg.contains(".") || pkg.contains("/") || needed(c, pkg)) continue;
        ApplicationInfo a = pm.getApplicationInfo(pkg, 0); if ((a.flags & ApplicationInfo.FLAG_SYSTEM) != 0) continue;
        App r = found.get(pkg); if (r == null) { r = new App(); r.pkg = pkg; r.name = String.valueOf(a.loadLabel(pm)); found.put(pkg, r); }
        r.pids.add(Integer.parseInt(d)); r.busy |= !text("/proc/" + d + "/cgroup").contains("bg_non_interactive"); r.mb += swap(d);   // the priority itself is closed to other applications
      } catch (PackageManager.NameNotFoundException | IOException | NumberFormatException x) { /* not an application, or it has just ended */ }
    }
    for (App r : found.values()) {
      int[] p = new int[r.pids.size()]; for (int i = 0; i < p.length; i++) p[i] = r.pids.get(i);
      int kb = 0; for (Debug.MemoryInfo m : am(c).getProcessMemoryInfo(p)) if (m != null) kb += m.getTotalPss(); r.mb = (r.mb + kb) >> 10;
    }
    tidy(); List<App> l = new ArrayList<>(found.values()); Collections.sort(l, (x, y) -> y.mb - x.mb); return l;
  }
  /** Names and icons of other applications leave up to 20 MB of native memory, which Android does not count and therefore does not free for a long time. Takes about 20 ms, only on a worker thread. */
  static void tidy() { Runtime.getRuntime().gc(); System.runFinalization(); }
  private static String line(String f) throws IOException { try (BufferedReader r = new BufferedReader(new FileReader(f), 256)) { String s = r.readLine(); return s == null ? "" : s; } }
  private static String text(String f) throws IOException { StringBuilder b = new StringBuilder(); try (BufferedReader r = new BufferedReader(new FileReader(f), 256)) { for (String s; (s = r.readLine()) != null; ) b.append(s).append('\n'); } return b.toString(); }
  /** KB pushed out to the compressed memory. */
  private static int swap(String pid) throws IOException {
    try (BufferedReader r = new BufferedReader(new FileReader("/proc/" + pid + "/status"), 1024)) {
      for (String s; (s = r.readLine()) != null; ) if (s.startsWith("VmSwap:")) return Hw.num(s.replaceAll("\\D", ""), 0);
    } return 0;
  }
  /** 0 = not in the memory, 1 = in the background, 2 = on the screen or playing. */
  static int state(String pkg) {
    String[] dirs = new File("/proc").list(); int r = 0;
    if (dirs != null) for (String d : dirs) if (Character.isDigit(d.charAt(0))) try { if (line("/proc/" + d + "/cmdline").trim().equals(pkg)) r = Math.max(r, text("/proc/" + d + "/cgroup").contains("bg_non_interactive") ? 1 : 2); } catch (IOException e) { /* it has just ended */ }
    return r;
  }
  /** Milliseconds since the start of the application, -1 = it is not in the memory. */
  static long age(String pkg) {
    String[] dirs = new File("/proc").list();
    if (dirs != null) for (String d : dirs) if (Character.isDigit(d.charAt(0))) try { if (line("/proc/" + d + "/cmdline").trim().equals(pkg)) { String s = line("/proc/" + d + "/stat"); return android.os.SystemClock.elapsedRealtime() - Long.parseLong(s.substring(s.lastIndexOf(')') + 2).split(" ")[19]) * 10; } } catch (IOException | RuntimeException e) { /* it has just ended */ }
    return -1;
  }
  static void close(Context c, String pkg) { Log.i("X300Home", "close " + pkg); am(c).killBackgroundProcesses(pkg); }
  /** Before a film from a phone: the firmware takes about 180 MB for the video at once, and if other applications hold them, Android closes everything, the film too. Quick, without measuring. Players are not touched. */
  static void makeRoom(Context c, String keep) {
    PackageManager pm = c.getPackageManager(); String[] dirs = new File("/proc").list(); Set<String> out = new HashSet<>(); int was = freeMb(c);
    if (dirs != null) for (String d : dirs) if (Character.isDigit(d.charAt(0))) try {
      String p = line("/proc/" + d + "/cmdline").trim(); int z = p.indexOf('\0'); if (z >= 0) p = p.substring(0, z); if (p.contains(":")) p = p.substring(0, p.indexOf(':'));
      if (!p.contains(".") || p.contains("/") || p.equals(keep) || p.equals("top.rootu.dddplayer") || p.equals("org.xbmc.kodi") || needed(c, p) || !text("/proc/" + d + "/cgroup").contains("bg_non_interactive")) continue;
      if ((pm.getApplicationInfo(p, 0).flags & ApplicationInfo.FLAG_SYSTEM) == 0 || p.equals("com.google.android.youtube.tv")) out.add(p);
    } catch (PackageManager.NameNotFoundException | IOException x) { /* not an application, or it has just ended */ }
    for (String p : out) close(c, p); Log.i("X300Home", "room for the film: " + was + " -> " + freeMb(c) + " MB");
  }
  /** Everything in the background. Lampa stays while its film is on the screen: the player reports the watched place to it. */
  static int closeAll(Context c, List<App> l) {
    boolean film = false; int n = 0; for (App a : l) film |= a.busy && !"top.rootu.lampa".equals(a.pkg);
    for (App a : l) if (!a.busy && !(film && "top.rootu.lampa".equals(a.pkg))) { close(c, a.pkg); n++; }
    return n;
  }
}
