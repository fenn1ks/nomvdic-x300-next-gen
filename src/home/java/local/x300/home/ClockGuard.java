package local.x300.home;

import android.content.*;
import android.provider.Settings;
import android.util.Log;

/**
 * Every stock screen puts the clock back to 2021 until the property lc.ntpTimeGet.success is "true". Only the stock home screen used to set it.
 * Set it ourselves as soon as the clock is right. The second part is a safety net: a wrong date makes Android ask for the network time again.
 */
public class ClockGuard extends BroadcastReceiver {
  private static final long OLDEST = 1798400000000L;   // 27 December 2026: an earlier date is certainly wrong
  private static final String KEY = "lc.ntpTimeGet.success";

  /** true = the clock is right. */
  static boolean mark() {
    if (System.currentTimeMillis() < OLDEST) return false;
    if (!"true".equals(Hw.prop(KEY))) { Hw.prop(KEY, "true"); Log.i("X300Home", "clock mark: " + Hw.prop(KEY)); }
    return true;
  }
  /** dex2oat-swap (set at start): preparing a new app moves about a quarter of its memory to a temporary file, measured 238 -> 180 MB.
   * After a restart Android was once found with the spare system keyboard selected instead of ours. */
  private static void keyboard(Context c) {
    ContentResolver r = c.getContentResolver(); String ours = "local.x300.home/.Keys", on = Settings.Secure.getString(r, Settings.Secure.ENABLED_INPUT_METHODS), now = Settings.Secure.getString(r, Settings.Secure.DEFAULT_INPUT_METHOD);
    if (on == null || !on.contains(ours) || ours.equals(now)) return;
    try { Settings.Secure.putString(r, Settings.Secure.DEFAULT_INPUT_METHOD, ours); Log.i("X300Home", "keyboard was " + now + ", ours again"); } catch (SecurityException e) { Log.e("X300Home", "keyboard", e); }
  }
  @Override public void onReceive(Context c, Intent i) {
    if (Intent.ACTION_BOOT_COMPLETED.equals(i.getAction())) { Hw.prop("dalvik.vm.dex2oat-swap", "true"); keyboard(c); Hw.bootVolume(c); final Context a = c.getApplicationContext(); new Thread(() -> { Hw.powerRestore(a); android.os.SystemClock.sleep(30000); Dial.quiet(a); }).start(); }   // after our power off
    if (!mark()) watch(c);
  }
  private static boolean watching;
  /** The projector starts with a date of the past, and Android asks for the network time before Wi-Fi is up and then waits long. Ask again until the clock is right: without it no protected site opens. */
  static synchronized void watch(Context c) {
    if (watching || mark()) return; watching = true; final Context a = c.getApplicationContext();
    new Thread(() -> {
      try {
        ContentResolver r = a.getContentResolver(); android.net.ConnectivityManager m = (android.net.ConnectivityManager) a.getSystemService(Context.CONNECTIVITY_SERVICE);
        for (int i = 0; i < 200 && !mark(); i++) {
          android.net.NetworkInfo n = m.getActiveNetworkInfo();
          if (n != null && n.isConnected() && i % 2 == 0 && Settings.Global.getInt(r, Settings.Global.AUTO_TIME, 0) == 1) {
            try { Settings.Global.putInt(r, Settings.Global.AUTO_TIME, 0); } finally { Settings.Global.putInt(r, Settings.Global.AUTO_TIME, 1); }
            Log.i("X300Home", "clock is wrong, network time requested");
          }
          Thread.sleep(3000);
        }
      } catch (Throwable t) { Log.e("X300Home", "clock", t); } finally { synchronized (ClockGuard.class) { watching = false; } }
    }).start();
  }
}