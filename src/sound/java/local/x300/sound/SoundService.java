package local.x300.sound;
import android.app.Service;
import android.content.Intent;
import android.database.*;
import android.net.Uri;
import android.os.*;
import android.util.Log;

/** Adds our equalizer presets to the stock menu items: 0 = Movie, 2 = Music. Mode 1 (User) is left to the stock menu. */
public class SoundService extends Service {
  static final String TAG = "X300Sound";
  static final Uri URI = Uri.parse("content://mstar.tv.usersetting/soundsetting");
  static final int CMD_EQ = 35;          // never send 36: it restarts the projector
  static final int[] HZ = {100, 500, 1500, 5000, 10000};
  static final int[] MOVIE_DB = {1, -2, 3, 2, 5};
  static final int[] MUSIC_DB = {4, -4, 1, 3, 4};
  static final int MAX_DB = 5;           // limit of the stock menu
  static final long KEEP_MS = 60000;
  private HandlerThread thread; private Handler h; private ContentObserver obs; private int applied = -1;
  private volatile int[] temp;     // bands of the Bluetooth speaker screen, instead of any mode while it is open
  private boolean flat;   // stock sound: leave the equalizer off in modes 0 and 2

  private final Runnable check = new Runnable() { public void run() {
    int m = mode();
    if (m != applied) apply(m);
  }};
  // The stock launcher switches the equalizer off when it is recreated. Any band command switches it on again
  // (enableBasicSoundEffect(E_EQ) does nothing in this firmware, although it returns OK).
  private final Runnable keep = new Runnable() { public void run() {
    try { int m = mode(); if (m != applied) apply(m); else if (temp != null) cmd(CMD_EQ, 11 + temp[0], HZ[0]); else if (!flat && (m == 0 || m == 2)) cmd(CMD_EQ, 11 + bands(m)[0], HZ[0]); }
    catch (Throwable t) { Log.e(TAG, "keep", t); }
    h.postDelayed(this, KEEP_MS);
  }};

  @Override public void onCreate() {
    flat = getSharedPreferences("sound", 0).getBoolean("flat", false);
    thread = new HandlerThread("sound"); thread.start(); h = new Handler(thread.getLooper());
    obs = new ContentObserver(h) { @Override public void onChange(boolean self) { h.removeCallbacks(check); h.postDelayed(check, 1500); } };
    getContentResolver().registerContentObserver(Uri.parse("content://mstar.tv.usersetting"), true, obs);
  }
  @Override public int onStartCommand(Intent i, int f, int id) {
    long d = i == null ? 1000 : i.getIntExtra("delay", 1000);
    if (i != null && i.hasExtra("flat")) {
      flat = i.getBooleanExtra("flat", false); applied = -1;
      getSharedPreferences("sound", 0).edit().putBoolean("flat", flat).apply();
    }
    if (i != null && i.hasExtra("bands")) {   // edited in the new home screen
      int[] b = i.getIntArrayExtra("bands"); int m = i.getIntExtra("mode", -1);
      if (b != null && b.length == HZ.length && (m == 0 || m == 2)) {
        String s = ""; for (int v : b) s += (s.isEmpty() ? "" : ",") + Math.max(-MAX_DB, Math.min(MAX_DB, v));
        getSharedPreferences("sound", 0).edit().putString("bands" + m, s).apply(); applied = -1;
      }
    }
    if (i != null && i.hasExtra("temp")) {   // five levels, or empty: back to the chosen mode
      int[] b = i.getIntArrayExtra("temp"); int[] n = null;
      if (b != null && b.length == HZ.length) { n = new int[b.length]; for (int k = 0; k < b.length; k++) n[k] = Math.max(-MAX_DB, Math.min(MAX_DB, b[k])); }
      temp = n; applied = -1;
    }
    h.removeCallbacks(keep); h.postDelayed(keep, d);
    return START_STICKY;
  }
  @Override public void onDestroy() { getContentResolver().unregisterContentObserver(obs); thread.quit(); }
  @Override public IBinder onBind(Intent i) { return null; }

  private int mode() {
    Cursor c = null;
    try { c = getContentResolver().query(URI, new String[]{"SoundMode"}, null, null, null);
      if (c != null && c.moveToFirst()) return c.getInt(0);
    } catch (Throwable t) { Log.e(TAG, "mode", t); } finally { if (c != null) c.close(); }
    return applied;
  }
  private void apply(int m) {
    try {
      if (temp != null || !flat && (m == 0 || m == 2)) {
        // Band commands always run on the amplifier's Music table, so both presets are built on it.
        int[] db = temp != null ? temp : bands(m);
        for (int k = 0; k < HZ.length; k++) cmd(CMD_EQ, 11 + db[k], HZ[k]);
      }
      applied = m; Log.i(TAG, "applied mode " + m + (temp != null ? " speaker" : flat ? " stock" : ""));
    } catch (Throwable t) { Log.e(TAG, "apply " + m, t); }
  }
  private static Object tv() throws Exception { return Class.forName("com.mstar.android.tvapi.common.TvManager").getMethod("getInstance").invoke(null); }
  private static void cmd(int c, int a, int b) throws Exception {
    Object t = tv(); t.getClass().getMethod("SendCmdToTVOS", int.class, int.class, int.class, int.class).invoke(t, c, a, b, 0);
  }
  private int[] bands(int m) {
    int[] def = m == 0 ? MOVIE_DB : MUSIC_DB;
    try { String[] p = getSharedPreferences("sound", 0).getString("bands" + m, "").split(","); if (p.length != HZ.length) return def;
      int[] r = new int[HZ.length]; for (int k = 0; k < r.length; k++) r[k] = Integer.parseInt(p[k]); return r;
    } catch (Throwable t) { return def; }
  }
}
