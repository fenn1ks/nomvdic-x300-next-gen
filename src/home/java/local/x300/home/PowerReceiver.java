package local.x300.home;

import android.content.*;
import android.util.Log;

/** Takes over a duty of the stock screens: mains -> full lamp, battery -> Eco. Acts only when the power source changes. */
public class PowerReceiver extends BroadcastReceiver {
  private static String last;
  static int battery = -1;   // charge, 5 steps

  @Override public void onReceive(final Context c, Intent i) {
    battery = i.getIntExtra("batterymode", -1);
    String type = Hw.prop(Hw.SOURCE);
    if (Hw.MASK.equals(type)) { if (!PowerMenu.masked) Hw.mask(false); type = "dc"; }   // a mask left by a closed process
    final String now = type;
    if (now.isEmpty() || now.equals(last)) return;
    final SharedPreferences p = c.getSharedPreferences("power", 0);
    final String before = last != null ? last : p.getString("type", "");
    last = now;
    if (now.equals(before)) return;
    final PendingResult r = goAsync();
    new Thread(() -> {
      try {
        // On the very first run on mains keep the level that the user has chosen.
        if (!before.isEmpty() || !"dc".equals(now)) { Hw.led(c, "dc".equals(now) ? Hw.LED_FULL : Hw.LED_ECO); Hw.lampLabel(c); Log.i("X300Home", "power " + before + " -> " + now); }
        p.edit().putString("type", now).commit();
      } catch (Throwable t) { Log.e("X300Home", "power", t); last = null; }
      finally { r.finish(); }
    }).start();
  }
}
