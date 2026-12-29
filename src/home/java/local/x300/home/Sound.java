package local.x300.home;

import android.content.*;

/** Sound presets and their equalizer, shared by the home screen and the quick menu. Call from a worker thread. */
final class Sound {
  private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("home", 0); }
  private static Intent service() { return new Intent().setClassName("local.x300.sound", "local.x300.sound.SoundService"); }

  static boolean flat(Context c) { return prefs(c).getBoolean("flat", false); }
  static int mode(Context c) { return Hw.db(c, Hw.SOUND, "SoundMode"); }
  /** Several of our presets share the stock Music mode and differ in bands; "music" remembers which one was chosen. */
  static boolean is(Context c, int preset, int mode) {
    if (Home.MODE_IDS[preset] != mode) return false; if (mode == 1) return true;
    boolean f = flat(c); return (Home.MODE_FLAT[preset] == 1) == f && (f || mode != 2 || prefs(c).getInt("music", 1) == preset);
  }
  /** The preset that plays now, -1 = unknown. */
  static int current(Context c) { int m = mode(c); for (int i = 0; i < Home.MODES.length; i++) if (is(c, i, m)) return i; return -1; }

  static void set(Context c, int preset) throws Exception {
    boolean f = Home.MODE_FLAT[preset] == 1; SharedPreferences.Editor e = prefs(c).edit().putBoolean("flat", f); Intent s = service().putExtra("flat", f).putExtra("delay", 400);
    if (!f && Home.MODE_IDS[preset] == 2) { e.putInt("music", preset); s.putExtra("mode", 2).putExtra("bands", eq(c, preset)); }
    e.apply(); c.startService(s);
    Hw.sound(Home.MODE_IDS[preset]);
  }
  static int[] eq(Context c, int preset) throws Exception {
    int[] v = Home.DEF[preset].clone();
    if (Home.MODE_IDS[preset] == 1) for (int k = 0; k < 5; k++) v[k] = Hw.db(c, Hw.SYSTEM, "u8EQ" + Home.HZ[k]) - 11;
    else { String[] s = prefs(c).getString("eq" + preset, "").split(","); if (s.length == 5) for (int k = 0; k < 5; k++) v[k] = Hw.num(s[k], v[k]); }
    return v;
  }
  static void eq(Context c, int preset, int[] v) throws Exception {
    if (Home.MODE_IDS[preset] == 1) for (int k = 0; k < 5; k++) { Hw.db(c, Hw.SYSTEM, "u8EQ" + Home.HZ[k], v[k] + 11); Hw.call(Hw.tv(), "SendCmdToTVOS", Hw.CMD_BAND, v[k] + 11, Home.HZ[k], 0); }
    else {
      String s = ""; for (int x : v) s += (s.isEmpty() ? "" : ",") + x; prefs(c).edit().putString("eq" + preset, s).apply();
      c.startService(service().putExtra("mode", Home.MODE_IDS[preset]).putExtra("bands", v).putExtra("delay", 50));
    }
  }
}
