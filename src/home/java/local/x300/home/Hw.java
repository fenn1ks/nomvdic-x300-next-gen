package local.x300.home;

import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.*;

/** The same system calls that the stock menu makes. Call from a worker thread. */
final class Hw {
  static final Uri SYSTEM = Uri.parse("content://mstar.tv.usersetting/systemsetting");
  static final Uri SOUND = Uri.parse("content://mstar.tv.usersetting/soundsetting");
  static final int LED_FULL = 0, LED_ECO = 1, LED_BATTERY = 2;   // the three stock levels; the LED current is never touched
  // Commands of SendCmdToTVOS used by the stock menu. Never send 36: it restarts the projector.
  static final int CMD_LED = 4, CMD_FLIP = 8, CMD_SOUND = 15, CMD_ALTITUDE = 25, CMD_BAND = 35;   // never send 36: it restarts the projector

  private static Object get(String cls) throws Exception { return Class.forName(cls).getMethod("getInstance").invoke(null); }
  static Object tv() throws Exception { return get("com.mstar.android.tvapi.common.TvManager"); }
  static Object picture() throws Exception { return get("com.mstar.android.tv.TvPictureManager"); }

  static int call(Object o, String name, int... a) throws Exception {
    Class<?>[] t = new Class<?>[a.length]; Object[] v = new Object[a.length];
    for (int i = 0; i < a.length; i++) { t[i] = int.class; v[i] = a[i]; }
    Object r = o.getClass().getMethod(name, t).invoke(o, v);
    return r instanceof Integer ? (Integer) r : r instanceof Boolean && !(Boolean) r ? 0 : 1;
  }
  static void cmd(int c, int v) throws Exception { call(tv(), "SendCmdToTVOS", c, v, 0, 0); }
  static String env(String k) throws Exception { Object t = tv(); return (String) t.getClass().getMethod("getEnvironment", String.class).invoke(t, k); }
  static void env(String k, String v) throws Exception { Object t = tv(); t.getClass().getMethod("setEnvironment", String.class, String.class).invoke(t, k, v); }

  static String prop(String k) {
    try { return (String) Class.forName("android.os.SystemProperties").getMethod("get", String.class).invoke(null, k); } catch (Throwable t) { return ""; }
  }
  static void prop(String k, String v) { try { Class.forName("android.os.SystemProperties").getMethod("set", String.class, String.class).invoke(null, k, v); } catch (Throwable t) { android.util.Log.e("X300Home", "prop " + k, t); } }
  static boolean wired() { String v = prop(SOURCE); return "dc".equals(v) || MASK.equals(v); }
  static final String SOURCE = "sys.power.type", MASK = "x300";
  /** The stock panel sets full light on mains whatever the user has chosen: a flash at every press of the "settings" button. While it opens it reads another source and sets Eco. */
  static void mask(boolean on) { if (on ? "dc".equals(prop(SOURCE)) : MASK.equals(prop(SOURCE))) prop(SOURCE, on ? MASK : "dc"); }

  // A change of the picture mode puts the light out for a second (white of the DLP controller), so only the last of several quick steps is applied
  private static volatile int modeWant = -1, modeTurn;
  static int mode() throws Exception { int w = modeWant; return w >= 0 ? w : call(picture(), "getPictureMode"); }
  static void mode(int v, final Runnable after) {
    modeWant = v; final int n = ++modeTurn;
    new Thread(() -> { SystemClock.sleep(900); if (n != modeTurn) return; modeNow(); if (after != null) after.run(); }).start();
  }
  /** Applies a waiting mode at once: the sliders belong to the mode. */
  static synchronized void modeNow() {
    int v = modeWant; if (v < 0) return; modeTurn++;
    try { if (call(picture(), "getPictureMode") != v) call(picture(), "setPictureMode", v); } catch (Throwable t) { android.util.Log.e("X300Home", "picture mode", t); }
    if (modeWant == v) modeWant = -1;
  }

  static int led() throws Exception { return num(env("EnvLEDMode"), LED_FULL); }
  static final String[] LAMP = {"Полный", "Эко", "Экономия батареи"}; private static android.widget.Toast label;
  /** Our own short label instead of the stock "Full" / "ECO", in a free corner: top right, or bottom left while the quick panel covers the right side. */
  static void lampLabel(final Context c) {
    new Handler(Looper.getMainLooper()).post(() -> { try {
      android.widget.TextView v = new android.widget.TextView(c); float u = c.getResources().getDisplayMetrics().widthPixels / 1920f; v.setText(T.t("Свет лампы") + ": " + T.t(LAMP[led()]));
      v.setTextSize(0, 34 * u); v.setTextColor(Home.LIGHT); v.setTypeface(android.graphics.Typeface.create("sans-serif-medium", 0)); int p = (int) (30 * u); v.setPadding(p, p * 2 / 3, p, p * 2 / 3);
      android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable(); g.setColor(0xF0151617); g.setCornerRadius(16 * u); g.setStroke(1, 0xFF34373A); v.setBackground(g);
      if (label != null) label.cancel(); label = new android.widget.Toast(c.getApplicationContext()); label.setView(v); label.setDuration(android.widget.Toast.LENGTH_SHORT);
      boolean panel = QuickMenu.isOpen(); label.setGravity(panel ? android.view.Gravity.BOTTOM | android.view.Gravity.LEFT : android.view.Gravity.TOP | android.view.Gravity.RIGHT, (int) (96 * u), (int) ((panel ? 8 : 64) * u)); label.show();
    } catch (Throwable t) { android.util.Log.e("X300Home", "lamp label", t); } });
  }
  static void led(Context c, int mode) throws Exception {
    if (mode == LED_FULL && !wired()) mode = LED_ECO;   // stock rule: no full power on battery
    // The stock menu also sends LED_FULL / ECO_MODE_BUTTON here: these only draw a "Full" / "ECO" label over the screen (HotKeyService).
    cmd(CMD_LED, mode); env("EnvLEDMode", String.valueOf(mode));
  }

  // -- power
  // Power off, checked 28.12.2026: with "switch on when the mains comes" = yes the board starts again 15 seconds after the shutdown, with "no" it stays off, quietly.
  // So "no" is set for the time of being off, powerRestore() returns "yes" after the next start. Do not use TvManager.enterSleepMode: the fan runs at full speed.
  static void powerOff(Context c) throws Exception {
    if (powerOn() != 0) { c.getSharedPreferences("power", 0).edit().putInt("on", powerOn()).commit(); powerOn(0); }
    if (powerOn() != 0) throw new IllegalStateException("power mode not changed");   // it would only restart
    try { Runtime.getRuntime().exec("sync").waitFor(); } catch (Exception e) { android.util.Log.e("X300Home", "sync", e); }
    prop("sys.powerctl", "shutdown");
  }
  static void powerRestore(Context c) {
    SharedPreferences p = c.getSharedPreferences("power", 0); int v = p.getInt("on", 0); if (v == 0) return;
    try { powerOn(v); if (powerOn() == v) p.edit().clear().commit(); android.util.Log.i("X300Home", "power-on mode returned: " + powerOn()); } catch (Throwable t) { android.util.Log.e("X300Home", "power restore", t); }
  }
  static final int VOLUMES = 12;   // steps of 5, up to 60 of 100
  /** The volume chosen for the start, 0 = as it was. */
  static void bootVolume(Context c) {
    int v = c.getSharedPreferences("home", 0).getInt("volume", 0); if (v <= 0) return; android.media.AudioManager a = (android.media.AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
    int s = android.media.AudioManager.STREAM_MUSIC; a.setStreamVolume(s, Math.min(v, a.getStreamMaxVolume(s)), 0); android.util.Log.i("X300Home", "start volume " + v + ", now " + a.getStreamVolume(s));
  }
  /** The sound of the film at the start, the same call as in the stock menu. */
  static int bootSound() throws Exception { return call(get("com.mstar.android.tv.TvFactoryManager"), "getPowerOnMusicMode") == 0 ? 0 : 1; }
  static void bootSound(int v) throws Exception { call(get("com.mstar.android.tv.TvFactoryManager"), "setPowerOnMusicMode", v); }
  static void restart() throws Exception { proj("resetLedState", "0"); env("FRestar", "true"); prop("sys.powerctl", "reboot"); }   // ends like Android's own restart; both marks as in the stock menu
  /** Light off, sound stays; the system switches the light on by itself on any button. */
  static void lightOff() throws Exception { Object t = tv(); call(t, "SendCmdToTVOS", 34, 8, 0, 0); call(t, "SendCmdToTVOS", 12, 1, 0, 0); call(t, "SendCmdToTVOS", 5, 0, 0, 0); prop("mstar.bIsLedTurnOff", "true"); }
  /** What to do when the mains comes back: 0 = stay off, 2 = switch on. */
  static int powerOn() throws Exception { Object f = factory(); return ((Enum<?>) f.getClass().getMethod("getEnvironmentPowerMode").invoke(f)).ordinal(); }
  static void powerOn(int v) throws Exception { Object f = factory(); Class<?> e = Class.forName("com.mstar.android.tvapi.factory.vo.EnumAcOnPowerOnMode"); f.getClass().getMethod("setEnvironmentPowerMode", e).invoke(f, e.getEnumConstants()[v]); }
  private static Object factory() throws Exception { Object t = tv(); return t.getClass().getMethod("getFactoryManager").invoke(t); }

  static void sound(int mode) throws Exception { call(get("com.mstar.android.tv.TvAudioManager"), "setAudioSoundMode", mode); cmd(CMD_SOUND, mode); }

  /** true = works at once. That needs: pm grant local.x300.home android.permission.SET_ANIMATION_SCALE; without it the value is read at the next start. */
  static boolean animation(android.content.Context c, float f) {
    for (String s : new String[]{"window_animation_scale", "transition_animation_scale", "animator_duration_scale"}) android.provider.Settings.Global.putFloat(c.getContentResolver(), s, f);
    try { Object w = Class.forName("android.view.WindowManagerGlobal").getMethod("getWindowManagerService").invoke(null); Class.forName("android.view.IWindowManager").getMethod("setAnimationScales", float[].class).invoke(w, (Object) new float[]{f, f, f}); return true; }
    catch (Throwable t) { android.util.Log.w("X300Home", "animation " + t.getCause()); return false; }
  }

  // -- focus, keystone, zoom: service "lc_middleware", android.lc.IProjectionManager: 1 = setCommand, 2 = getCommand

  private static IBinder lc() throws Exception {
    IBinder b = (IBinder) Class.forName("android.os.ServiceManager").getMethod("getService", String.class).invoke(null, "lc_middleware");
    if (b == null) throw new IllegalStateException("no lc_middleware"); return b;
  }
  static String proj(String key) throws Exception {
    Parcel d = Parcel.obtain(), r = Parcel.obtain();
    try { d.writeInterfaceToken("android.lc.IProjectionManager"); d.writeInt(0); d.writeString(key); lc().transact(2, d, r, 0); r.readException(); return r.readString(); }
    finally { d.recycle(); r.recycle(); }
  }
  static void proj(String key, String value) throws Exception {
    Parcel d = Parcel.obtain(), r = Parcel.obtain();
    try { d.writeInterfaceToken("android.lc.IProjectionManager"); d.writeInt(0); d.writeString(key); d.writeString(value); lc().transact(1, d, r, 0); r.readException(); }
    finally { d.recycle(); r.recycle(); }
  }

  // -- frame format, HDR, 3D: the same calls and order of values as in the stock panel

  static final String[] FRAMES = {"Авто", "4:3", "16:9", "16:10"}, HDR = {"Выключен", "Авто"}, POWER = {"Слабая", "Средняя", "Сильная"}, THREE = {"Авто", "Выключено", "Кадры по очереди", "Упаковка кадров", "Верх и низ", "Рядом"}, EYES = {"Нет", "Да"};
  private static final String[] ARC = {"E_AUTO", "E_4x3", "E_16x9", "E_14x9"};   // the panel calls the last one 16:10
  private static final int[] FORMAT = {0, 9, 3, 2, 1}; private static volatile int want = -1, turn;
  static int frame() throws Exception { String n = String.valueOf(picture().getClass().getMethod("getVideoArc").invoke(picture())); for (int i = 0; i < ARC.length; i++) if (ARC[i].equals(n)) return i; return -1; }
  static void frame(int v) throws Exception { call(picture(), "setVideoArcType", ((Enum<?>) Class.forName("com.mstar.android.tvapi.common.vo.EnumVideoArcType").getField(ARC[v]).get(null)).ordinal()); }
  static int hdr(Context c) { return db(c, SYSTEM, "u8HDREnable") == 0 ? 0 : 1; }
  static void hdr(Context c, int v) throws Exception { db(c, SYSTEM, "u8HDREnable", v); call(picture(), "setHdrAttributes", 0, 0, v == 0 ? 0 : 3); }
  private static Object hdrNow() throws Exception { Object p = picture(); return p.getClass().getMethod("getHdrAttributes", int.class, int.class).invoke(p, 0, 0); }
  /** Without an HDR film on the screen the system accepts a level and silently ignores it. */
  static boolean hdrRuns() throws Exception { Object a = hdrNow(); return a.getClass().getField("isRunning").getBoolean(a); }
  static int power() throws Exception { Object a = hdrNow(); return a.getClass().getField("level").getInt(a); }
  static void power(int v) throws Exception { call(picture(), "setHdrAttributes", 0, 0, v); }
  private static Object s3d() throws Exception { return get("com.mstar.android.tv.TvS3DManager"); }
  static int three() throws Exception { if (want >= 0) return want; if (call(s3d(), "getSelfAdaptiveDetectMode") != 0) return 0; int f = call(s3d(), "get3dDisplayFormat"); for (int i = 0; i < FORMAT.length; i++) if (FORMAT[i] == f) return i + 1; return -1; }
  /** Every change rebuilds the picture, so passing through the list must not apply each value: only the one that stays for a second. */
  static void three(final int v) {
    want = v; final int n = ++turn;
    new Thread(() -> { SystemClock.sleep(1200); if (n != turn) return; try { Object m = s3d(); if (v > 0) call(m, "setSelfAdaptiveDetectMode", 0); call(m, "set3dDisplayFormat", v == 0 ? 0 : FORMAT[v - 1]); if (v == 0) call(m, "setSelfAdaptiveDetectMode", 1); android.util.Log.i("X300Home", "3D " + v); } catch (Throwable t) { android.util.Log.e("X300Home", "3D", t); } if (n == turn) want = -1; }).start();
  }
  static int eyes() throws Exception { return call(s3d(), "getThreeDVideoLrViewSwitch"); }
  static void eyes(Context c, int v) throws Exception { db(c, SYSTEM, "u83DLRSWITCH", v); call(s3d(), "setThreeDVideoLrViewSwitch", v); }

  // -- saved settings

  static int db(Context c, Uri u, String col) {
    Cursor q = c.getContentResolver().query(u, new String[]{col}, null, null, null);
    if (q == null) return -1;
    try { return q.moveToFirst() ? q.getInt(0) : -1; } finally { q.close(); }
  }
  static void db(Context c, Uri u, String col, int v) {
    ContentValues x = new ContentValues(); x.put(col, v); c.getContentResolver().update(u, x, null, null);
  }
  static int num(String s, int def) { try { return Integer.parseInt(s.trim()); } catch (Throwable t) { return def; } }
}
