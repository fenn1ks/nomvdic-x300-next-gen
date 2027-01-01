package local.x300.home;

import android.content.*;

/** Sound presets and their equalizer, shared by the home screen and the quick menu. Call from a worker thread. */
final class Sound {
  // In the order of the list on the screen: three groups of three.
  static final String[] GROUPS = {"Музыка", "Кино", "Другое"};
  static final String[] NAMES = {"Объёмный, бас +", "Объёмный", "Музыка +", "Кино", "Кино объёмное", "Фильм +", "Пользователь", "Музыка, заводская", "Фильм, заводской"};
  static final String[] ABOUT = {"Для любой музыки: глубокий бас и чистый верх", "То же самое, но бас легче", "Ярко, с плотным ударом баса", "Ясная речь и плотный бас", "Больше баса для боёв и взрывов", "Яркий звук для фильмов", "Ваш звук: двигайте любую из 12 полос", "Без наших настроек", "Без наших настроек"};
  private static final String[] KEY = {"v1", "v0", "music", "cinema", "cinema2", "film", "user", "music0", "film0"};   // names in the saved settings: the order may change, these may not
  private static final int[] MODE = {2, 2, 2, 2, 2, 2, 2, 2, 0}, AMP = {0, 1, 4, 2, 3, 5, 6, -1, -1};   // stock mode; preset inside the amplifier (X300 Sound), -1 = none
  static final int DEFAULT = 0, N = NAMES.length, BANDS = 12; private static final int MUSIC = 2, FILM = 5, USER = 6, STOCK = 7;

  static final int[] HZ5 = {100, 500, 1500, 5000, 10000};   // the stock equalizer of the speaker screen
  static final String[] HZ = {"80", "125", "200", "315", "500", "800", "1,25к", "2к", "3,15к", "5к", "8к", "12,5к"};
  static final String[] MEANS = {"Самый низ: гул и удары", "Удар барабана, взрывы", "Полнота, объём", "Теплота голоса", "Гулкость, «бочка»", "Носовой звук", "Тело голоса", "Разборчивость слов", "Близость голоса", "Чёткость, шорохи", "Тарелки, звон", "Воздух, простор"};
  /** Levels of the 12 bands in every preset. For Music + and Film + it is the factory table together with the five bands before it. The saved settings hold only what was changed. */
  private static final float[][] BASE = {
    {12, 7, -2.5f, -6, -4, -4.5f, 0, -3.5f, -4, -5, 1.5f, 3.5f}, {12, 6, -2.5f, -6, -4, -3.5f, 2, -4.5f, -4, -5.5f, 1, 3.5f}, {15, 6, -1.5f, -3.5f, -9, 0, -5.5f, -3, .5f, 5, -2.5f, -6.5f},
    {12, 6.5f, -4, -8.5f, -4, 0, -2, -4.5f, -1.5f, -6, 1.5f, 3.5f}, {12, 7.5f, -2, -6, -4.5f, -4, 2, -6, 0, -5.5f, 4, 0}, {12, 3.5f, -2.5f, -3, -7, 2, -3.5f, -1.5f, 1, 4, -2, -5.5f},
    {12, 7, -2.5f, -6, -4, -4.5f, 0, -3.5f, -4, -5, 1.5f, 3.5f}, null, null};
  static final int TOP = 16, LOW = -12;   // the scale on the screen
  private static final int[] UP = {2, 2, 4, 5, 5, 5, 5, 5, 5, 4, 4, 4}, UP_USER = {2, 2, 7, 7, 6, 6, 6, 6, 6, 4, 4, 4};   // X300 Sound has the same upper limits

  static boolean fixed(int p) { return p >= STOCK; }
  static float base(int p, int band) { return BASE[p][band]; }
  static int max(int p, int band) { return Math.min((p == USER ? UP_USER : UP)[band], (int) Math.floor(TOP - BASE[p][band])); }
  static int min(int p, int band) { return Math.max(p == USER ? -24 : -6, (int) Math.ceil(LOW - BASE[p][band])); }
  static String text(float v) { String s = v == Math.round(v) ? "" + Math.abs(Math.round(v)) : "" + Math.abs(v); return (v > 0 ? "+" : v < 0 ? "−" : "") + (T.lang() == T.EN ? s : s.replace('.', ',')); }

  private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("home", 0); }
  private static Intent service() { return new Intent().setClassName("local.x300.sound", "local.x300.sound.SoundService"); }
  /** The presets inside the amplifier need X300 Sound 2.0 or newer. */
  static boolean ready(Context c) { try { return c.getPackageManager().getPackageInfo("local.x300.sound", 0).versionCode >= 5; } catch (android.content.pm.PackageManager.NameNotFoundException x) { return false; } }

  static int mode(Context c) { return Hw.db(c, Hw.SOUND, "SoundMode"); }
  /** The preset that plays now, -1 = unknown. The stock menu can change the mode without us, so the mode decides first. */
  static int current(Context c, int mode) {
    SharedPreferences s = prefs(c); if (mode != 0 && mode != 2) return -1;
    if (s.getBoolean("flat", false)) return mode == 2 ? STOCK : STOCK + 1; if (mode == 0) return FILM;
    String k = s.getString("preset", ""); for (int i = 0; i < N; i++) if (MODE[i] == 2 && !fixed(i) && KEY[i].equals(k)) return i; return MUSIC;
  }
  /** Once after an installation: the preset of a new projector and of the ones that had a preset we do not have any more. */
  static void first(Context c) throws Exception {
    SharedPreferences s = prefs(c); if (s.contains("preset") || !ready(c)) return;
    if (!s.contains("flat") || !s.getBoolean("flat", false) && mode(c) == 2 && s.getInt("music", 1) > 1) set(c, DEFAULT); else s.edit().putString("preset", "music").apply();
  }

  static void set(Context c, int p) throws Exception {
    boolean f = fixed(p); if (!f && !ready(c)) throw new IllegalStateException("old X300 Sound");
    Intent s = service().putExtra("flat", f).putExtra("amp", AMP[p]).putExtra("delay", 400); if (!f) s.putExtra("add", eq(c, p));
    prefs(c).edit().putBoolean("flat", f).putString("preset", KEY[p]).apply(); c.startService(s);
    Hw.sound(MODE[p]);
  }
  /** What was changed in the 12 bands of a preset. */
  static int[] eq(Context c, int p) {
    int[] v = new int[BANDS]; if (fixed(p)) return v; String[] s = prefs(c).getString("eq_" + KEY[p], "").split(",");
    if (s.length == BANDS) for (int k = 0; k < BANDS; k++) v[k] = Math.max(min(p, k), Math.min(max(p, k), Hw.num(s[k], 0))); return v;
  }
  /** The preset must be the one that plays. */
  static void eq(Context c, int p, int[] v) {
    String s = ""; for (int x : v) s += (s.isEmpty() ? "" : ",") + x; prefs(c).edit().putString("eq_" + KEY[p], s).apply();
    c.startService(service().putExtra("amp", AMP[p]).putExtra("add", v).putExtra("delay", 50));
  }

  // ---- the quick menu moves the 12 bands in four groups of three

  static final String[] ZONES = {"Бас", "Тело звука", "Голос", "Верх"};
  static int zone(int[] v, int z) { return Math.round((v[z * 3] + v[z * 3 + 1] + v[z * 3 + 2]) / 3f); }
  /** Moves the three together, each to its own limit. */
  static int[] zone(int p, int[] v, int z, int d) { v = v.clone(); for (int k = z * 3; k < z * 3 + 3; k++) v[k] = Math.max(min(p, k), Math.min(max(p, k), v[k] + d)); return v; }
}
