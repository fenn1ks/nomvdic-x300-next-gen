package local.x300.home;

import android.app.Activity;
import android.content.*;
import android.content.pm.*;
import android.database.Cursor;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.net.*;
import android.os.*;
import android.provider.Settings;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.Log;
import android.view.*;
import java.io.File;
import java.util.*;

/** Light home screen for the remote control. No services, no background work: receivers live only while it is visible. */
public class Home extends Activity {
  static final String TAG = "X300Home";
  static final int COLS = 5, HOLD_MS = 600;
  static final String[] FAV_DEFAULT = {"org.smarttube.stable", "com.google.android.youtube.tv", "top.rootu.lampa", "com.android.chrome", "top.rootu.dddplayer", "org.videolan.vlc"};   // only the installed ones are shown
  static final int HDMI = 23, USB_C = 24;    // inputSrc values used by the stock launcher

  static class Tile {
    String name, pkg; int icon, color; boolean system, empty; Bitmap bmp; Runnable run;
  }

  private Screen view;
  private final Handler ui = new Handler(Looper.getMainLooper());
  private HandlerThread worker; private Handler bg;
  private SharedPreferences prefs;
  private final List<Tile> apps = new ArrayList<>(), favTiles = new ArrayList<>(); private boolean loading;
  private final List<String> fav = new ArrayList<>();
  private boolean online, wired; private int playing = -1;
  private boolean visible; static volatile boolean shown;   // shown: for PhoneSound

  private final BroadcastReceiver events = new BroadcastReceiver() { @Override public void onReceive(Context c, Intent i) {
    if ("com.proj.proj.battery.mode".equals(i.getAction())) PowerReceiver.battery = i.getIntExtra("batterymode", -1);
    status();
  }};
  private final Runnable minute = new Runnable() { public void run() {
    status();
    ui.postDelayed(this, 60000 - System.currentTimeMillis() % 60000 + 50);
  }};

  /** Processor and memory in the corner of the main page: every 10 s, only while it is on the screen. */
  private final Load load = new Load(); private String cpu = "", ram = "";
  private final Runnable measure = new Runnable() { public void run() {
    load.read(Home.this); final String a = load.cpu < 0 ? "" : load.cpu + "%", b = load.mem() + "%";
    ui.post(() -> { if (!a.equals(cpu) || !b.equals(ram)) { cpu = a; ram = b; if (view.page == Screen.MAIN) view.invalidate(); } });
    bg.postDelayed(this, a.isEmpty() ? 1000 : 10000);
  }};

  @Override protected void onCreate(Bundle b) {
    super.onCreate(b);
    prefs = getSharedPreferences("home", 0);
    fav.addAll(Arrays.asList(prefs.getString("fav", TextUtils.join(",", FAV_DEFAULT)).split(",")));
    fav.remove("");
    worker = new HandlerThread("load", android.os.Process.THREAD_PRIORITY_BACKGROUND); worker.start(); bg = new Handler(worker.getLooper());
    view = new Screen(this);
    setContentView(view);
    if (getIntent().hasExtra("audio")) view.audio(); else if (getIntent().hasExtra("set")) view.settings(getIntent().getIntExtra("set", 1));
    view.requestFocus();
  }
  @Override protected void onStart() {
    super.onStart(); visible = true; shown = true;
    IntentFilter f = new IntentFilter(ConnectivityManager.CONNECTIVITY_ACTION);
    f.addAction("com.proj.proj.battery.mode");
    registerReceiver(events, f);
    minute.run(); ClockGuard.watch(this); Dial.start(this);
    ui.removeCallbacks(freeBack); loadBack(); if (view.page == Screen.SET) refresh(view.set);
    bg.post(this::loadFav); bg.post(() -> { try { Sound.first(this); } catch (Throwable t) { Log.e(TAG, "first sound", t); } }); bg.post(measure); ui.postDelayed(closeStock, 20000); bootSource();
  }
  @Override protected void onStop() {
    visible = false; stay(); ui.postDelayed(freeBack, 3000); bg.removeCallbacks(measure); ui.removeCallbacks(closeStock); unregisterReceiver(events); ui.removeCallbacks(minute); view.reset();
    super.onStop(); shown = false;
  }
  @Override protected void onDestroy() { worker.quit(); super.onDestroy(); }
  @Override protected void onNewIntent(Intent i) {
    super.onNewIntent(i); setIntent(i);
    if (i.hasCategory(Intent.CATEGORY_HOME)) view.home(); else if (i.hasExtra("audio")) { view.home(); view.audio(); } else if (i.hasExtra("set")) { view.home(); view.settings(i.getIntExtra("set", 1)); }
  }

  // ---- background of the pages: see Backdrop, kept only while the screen is visible
  private void loadBack() {
    final String k = Backdrop.key(this); final int n = Backdrop.id(this), l = Backdrop.light(this); if (n == 0) { dropBack(); return; } if (view.back != null && view.back.key.equals(k)) return;
    bg.post(() -> { final Backdrop b = new Backdrop(this, n, l, k); ui.post(() -> { if (!k.equals(Backdrop.key(this))) return; view.back = b; view.invalidate(); if (!visible) ui.postDelayed(freeBack, 3000); }); });
  }
  private void dropBack() { view.back = null; view.invalidate(); }
  private final Runnable freeBack = this::dropBack;

  private void status() {
    NetworkInfo n = ((ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE)).getActiveNetworkInfo();
    online = n != null && n.isConnected();
    wired = Hw.wired();
    view.invalidate();
  }

  // ---- applications

  private Tile tile(PackageManager pm, ApplicationInfo a) {
    final String p = a.packageName; Tile t = new Tile(); t.pkg = p; t.color = color(p);
    t.name = "com.proj.hobby".equals(p) ? "Заводской экран" : String.valueOf(a.loadLabel(pm));
    try { t.bmp = bitmap(a.loadIcon(pm), 96); } catch (Throwable x) { Log.w(TAG, "icon " + p, x); }
    t.run = () -> openApp(p); return t;
  }
  /** One row: 4 applications and "All". Two rows: 5 and 4, "All" stays the last one. */
  private boolean two() { return prefs.getInt("rows", 1) == 2; }
  private int favMax() { return two() ? 2 * COLS - 1 : COLS - 1; }
  /** Only the tiles of the main page are kept in memory. */
  private final Runnable tidy = Running::tidy;
  private void loadFav() {
    final PackageManager pm = getPackageManager(); final List<Tile> list = new ArrayList<>();
    for (String p : new ArrayList<>(fav)) {
      if (list.size() == favMax()) break;
      Tile t = null; for (Tile o : favTiles) if (p.equals(o.pkg)) t = o;
      try { ApplicationInfo a = pm.getApplicationInfo(p, 0); list.add(t != null ? t : tile(pm, a)); } catch (PackageManager.NameNotFoundException x) { /* removed */ }
    }
    ui.post(() -> { favTiles.clear(); favTiles.addAll(list); view.rebuild(); }); bg.removeCallbacks(tidy); bg.postDelayed(tidy, 2000);
  }
  /** All applications: loaded when the page opens and dropped when it closes. */
  private void loadAll() {
    if (loading) return; loading = true;
    bg.post(() -> {
      final PackageManager pm = getPackageManager(); final Map<String, ApplicationInfo> found = new HashMap<>();
      for (String cat : new String[]{Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER})
        for (ResolveInfo r : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(cat), 0)) found.put(r.activityInfo.packageName, r.activityInfo.applicationInfo);
      // Service parts, not for the user
      for (String p : new String[]{getPackageName(), "com.lc.frameworkapp", "com.mstar.tv.tvplayer.ui", "com.android.dummyactivity",
          "com.android.browser", "com.android.providers.downloads.ui", "com.android.camera2", "com.vstv_india.mediacenter", "local.x300.screen", "com.android.tv.settings"}) found.remove(p);   // the user has Chrome, our files and our settings instead; they stay installed
      final List<Tile> list = new ArrayList<>();
      for (ApplicationInfo a : found.values()) { Tile t = tile(pm, a); t.system = (a.flags & ApplicationInfo.FLAG_SYSTEM) != 0; list.add(t); }
      Collections.sort(list, (x, y) -> x.system != y.system ? (x.system ? 1 : -1) : x.name.compareToIgnoreCase(y.name));
      ui.post(() -> { loading = false; if (view.page == Screen.ALL) { apps.clear(); apps.addAll(list); view.rebuild(); } }); bg.removeCallbacks(tidy); bg.postDelayed(tidy, 2000);
    });
  }
  private static int color(String p) {
    switch (p) {
      case "org.smarttube.stable": return 0xFF6B1520;
      case "top.rootu.lampa": return 0xFF7A3F9D;
      case "org.videolan.vlc": return 0xFF6E3608;
      case "com.android.chrome": return 0xFF2563C9;
      default: return 0xFF3A3E42;
    }
  }
  static Bitmap bitmap(Drawable d, int px) {
    Bitmap b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
    d.setBounds(0, 0, px, px); d.draw(new Canvas(b)); return b;
  }
  private void saveFav() { prefs.edit().putString("fav", TextUtils.join(",", fav)).apply(); }

  private void open(Intent i, String error) {
    try { startActivity(i); } catch (Throwable t) { Log.e(TAG, "open " + i, t); view.say(error); }
  }
  private void openApp(String p) {
    PackageManager pm = getPackageManager();
    Dial.opened(p);
    Intent i = pm.getLeanbackLaunchIntentForPackage(p);
    if (i == null) i = pm.getLaunchIntentForPackage(p);
    if (i == null) view.say("Приложение не найдено"); else open(i, "Приложение не открылось");
  }
  private void source(int id) {
    open(new Intent("mstar.tvsetting.ui.intent.action.RootActivity").setFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("inputSrc", id), "Источник не открылся");
  }
  /** For a TV stick: the chosen input opens by itself, once after the projector has started. Any key within 5 seconds: stay here. */
  private boolean going;
  private final Runnable go = () -> { going = false; int s = prefs.getInt("boot", 0); if (visible && s > 0) source(s == 1 ? HDMI : USB_C); };
  private void bootSource() {
    final String mark = "lc.x300.started"; if ("1".equals(Hw.prop(mark))) return; Hw.prop(mark, "1");   // the property lives until the projector is switched off
    int s = prefs.getInt("boot", 0); if (s == 0 || SystemClock.elapsedRealtime() > 300000) return;
    going = true; view.say(s == 1 ? "Открываю HDMI.  Любая кнопка: остаться здесь" : "Открываю USB-C.  Любая кнопка: остаться здесь", 5000); ui.postDelayed(go, 5000);
  }
  /** true = the opening was cancelled now. */
  private boolean stay() { if (!going) return false; going = false; ui.removeCallbacks(go); return true; }
  private void files(boolean usb) { open(new Intent(this, Files.class).putExtra("usb", usb), "Файлы не открылись"); }
  private void usb() { if (Files.removable().isEmpty()) view.say("Флешка не подключена"); else files(true); }
  /** The stock screen stays installed for rare needs. Once ours is the main one, close the stock process after use to free its memory. */
  private final Runnable closeStock = () -> {
    if (getPackageManager().getComponentEnabledSetting(new ComponentName(this, "local.x300.home.AsHome")) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED)
      ((android.app.ActivityManager) getSystemService(ACTIVITY_SERVICE)).killBackgroundProcesses("com.proj.hobby");
  };
  void factory() { open(new Intent("com.luckstar.intent.action.START_SETTING"), "Настройки не открылись"); }

  // ---- sound: the same two calls as the stock menu

  private void readSound() {
    bg.post(() -> {
      int m = -1; try { Sound.first(this); m = Sound.current(this, Sound.mode(this)); } catch (Throwable t) { Log.e(TAG, "sound", t); }
      final int r = m; ui.post(() -> { playing = r; view.soundRead(); });
    });
  }
  private void setSound(final int i) {
    bg.post(() -> {
      boolean ok = true;
      try { Sound.set(this, i); } catch (Throwable x) { Log.e(TAG, "sound " + i, x); ok = false; }
      final boolean r = ok;
      ui.post(() -> { if (!r) view.say(!Sound.fixed(i) && !Sound.ready(this) ? "Сначала обновите X300 Sound: Система → Обновления приложений" : "Режим звука не переключился", 5000); readSound(); });
    });
  }

  // ---- projector settings: the same values and limits as in the stock menu

  interface Read { String get() throws Exception; }
  interface Change { void to(int step) throws Exception; }
  /** The chosen row: a frame, not a solid white bar, which in a dark room lights up everything around. */
  static void frame(Canvas k, Paint p, RectF b, float round) { p.setColor(0xFF34373A); k.drawRoundRect(b, round, round, p); edge(k, p, b, round); }
  static void edge(Canvas k, Paint p, RectF b, float round) { p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(3); p.setColor(LIGHT); k.drawRoundRect(b, round, round, p); p.setStyle(Paint.Style.FILL); }
  static final int[] TEST = {0xFFC00000, 0xFFC0C000, 0xFF00C000, 0xFF00C0C0, 0xFF0000C0, 0xFFC000C0, 0xFFE0AC90, 0xFF8D5A3C};
  static final int LIGHT = 0xFFF1EEE6, SOFT = 0xFFD9D5CB, GREY = 0xFFA9A69F, INK = 0xFF121212, DARK = 0xFF151617;
  static class Row { boolean bar; String name, value = ""; Read read; Change change; Runnable press; Row(String n) { name = n; } }
  static final String[] TABS = {"Картинка", "Проектор", "Питание, пульт", "Отладка", "Система"};

  private static String pick(String[] a, int i) { return i >= 0 && i < a.length ? a[i] : "другой"; }
  private static int step(int v, int d, int n) { return ((v < 0 || v >= n ? 0 : v) + d + n) % n; }
  private Row list(String name, final String[] names, final IntGet g, final IntSet s) {
    Row r = new Row(name); r.read = () -> pick(names, g.get()); r.change = d -> s.set(step(g.get(), d, names.length)); return r;
  }
  private Row range(String name, final int min, final int max, final IntGet g, final IntSet s) {
    Row r = new Row(name); r.read = () -> String.valueOf(g.get()); r.change = d -> { int v = Math.max(min, Math.min(max, g.get() + d)); if (v != g.get()) s.set(v); }; return r;
  }
  interface IntGet { int get() throws Exception; }
  interface IntSet { void set(int v) throws Exception; }
  /** "1.01 NEXT GEN 3.32, Android 6.0": the factory version, then ours */
  private String firmware() throws Exception {
    String v = (String) Class.forName("android.os.SystemProperties").getMethod("get", String.class, String.class).invoke(null, "ro.customer.version.user", "");
    if (v.startsWith("V")) v = v.substring(1);
    return (v + " NEXT GEN " + getPackageManager().getPackageInfo(getPackageName(), 0).versionName).trim() + ", Android " + android.os.Build.VERSION.RELEASE;
  }
  private Row press(String name, String value, Runnable p) { Row r = new Row(name); r.value = value; r.press = p; return r; }
  private Row pic(String name, final int item) { Row r = range(name, 0, 100, () -> Hw.call(Hw.picture(), "getVideoItem", item), v -> { Hw.modeNow(); Hw.call(Hw.picture(), "setVideoItem", item, v); }); r.bar = true; return r; }
  private Row sys(String name, String[] names, final String col) { return list(name, names, () -> Hw.db(this, Hw.SYSTEM, col), v -> Hw.db(this, Hw.SYSTEM, col, v)); }
  private Row flag(String name, final String key, final String set) {
    return list(name, new String[]{"Нет", "Да"}, () -> "true".equals(Hw.proj(key)) ? 1 : 0, v -> Hw.proj(set, v == 1 ? "true" : "false"));
  }

  private List<Row> rows(int tab) {
    List<Row> l = new ArrayList<>();
    if (tab == 0) {
      l.add(list("Режим", new String[]{"Яркий", "Стандартный", "Мягкий", "Пользователь"}, Hw::mode, v -> Hw.mode(v, () -> ui.post(() -> { if (view.page == Screen.SET) refresh(view.set); }))));
      l.add(pic("Яркость", 0)); l.add(pic("Контраст", 1)); l.add(pic("Насыщенность", 2)); l.add(pic("Резкость", 3));
      l.add(list("Оттенок белого", new String[]{"Холодный", "Нейтральный", "Тёплый", "Свой"}, () -> Hw.call(Hw.picture(), "getColorTempratureIdx"), v -> { Hw.modeNow(); Hw.call(Hw.picture(), "setColorTempratureIdx", v); }));
    } else if (tab == 1) {
      l.add(press("Настроить фокус", "", () -> sendBroadcast(new Intent("intent.show.autofocus.dialog"))));
      l.add(flag("Автофокус", "getAutoFocusEnable", "setAutoFocusEnable"));
      l.add(flag("Автотрапеция", "getKeysStoneEnable", "setKeysStoneEnable"));
      l.add(keystone("Трапеция по вертикали", "getKeysStone", "setKeysStone")); l.add(keystone("Трапеция по горизонтали", "getKeysStoneH", "setKeysStoneH"));
      l.add(list("Положение", new String[]{"Перед экраном, стол", "За экраном, стол", "Перед экраном, потолок", "За экраном, потолок"}, () -> Hw.num(Hw.env("EnvFlip"), 0), v -> { Hw.cmd(Hw.CMD_FLIP, v); Hw.env("EnvFlip", String.valueOf(v)); }));
      l.add(range("Масштаб, %", 80, 100, () -> Hw.num(Hw.proj("getZoom"), 100), v -> Hw.proj("setZoom", String.valueOf(v))));
    } else if (tab == 2) {
      // On battery the stock menu does not offer full power, neither do we.
      final Row led = new Row("Свет лампы"); final String[] n = {"Полный", "Эко", "Экономия батареи"};
      led.read = () -> pick(n, Hw.led());
      led.change = d -> { int v = step(Hw.led(), d, 3); if (v == Hw.LED_FULL && !Hw.wired()) v = d > 0 ? Hw.LED_ECO : Hw.LED_BATTERY; Hw.led(this, v); Hw.lampLabel(this); };
      l.add(led);
      l.add(sys("Автовыключение", new String[]{"Выключено", "10 минут", "20 минут", "30 минут"}, "u8AutoPowerOff"));
      Row s = new Row("Таймер сна"); s.read = () -> SleepTimer.text(this); s.change = d -> SleepTimer.set(this, step(SleepTimer.mode(this), d, SleepTimer.NAMES.length)); l.add(s);
      // More air through the projector where the air is thin
      l.add(list("Высотный режим, выше 1500 м", new String[]{"Нет", "Да"}, () -> Hw.db(this, Hw.SYSTEM, "u8HighAltitudeMode"), v -> { Hw.db(this, Hw.SYSTEM, "u8HighAltitudeMode", v); Hw.cmd(Hw.CMD_ALTITUDE, v); }));
      l.add(list("Включаться при подаче питания", new String[]{"Нет", "Да"}, () -> Hw.powerOn() == 0 ? 0 : 1, v -> Hw.powerOn(v == 1 ? 2 : 0)));
      l.add(list("После включения открывать", new String[]{"Главный экран", "HDMI", "USB-C"}, () -> prefs.getInt("boot", 0), v -> prefs.edit().putInt("boot", v).apply()));
      final String[] vol = new String[Hw.VOLUMES + 1]; vol[0] = "Как была"; for (int i = 1; i < vol.length; i++) vol[i] = String.valueOf(i * 5);
      l.add(list("Громкость при включении", vol, () -> prefs.getInt("volume", 0) / 5, v -> prefs.edit().putInt("volume", v * 5).apply()));
      l.add(list("Звук заставки", new String[]{"Выключен", "Включён"}, Hw::bootSound, Hw::bootSound));
      l.add(press("Подключить пульт по Bluetooth", "", () -> open(new Intent(this, Remote.class), "Экран не открылся")));
    } else if (tab == 3) {
      // Needs once: pm grant local.x300.home android.permission.WRITE_SECURE_SETTINGS. The network port 5555 is already permanent.
      l.add(list("Отладка (ADB)", new String[]{"Выключена", "Включена"}, () -> Settings.Global.getInt(getContentResolver(), Settings.Global.ADB_ENABLED, 0), v -> Settings.Global.putInt(getContentResolver(), Settings.Global.ADB_ENABLED, v)));
      Row a = new Row("Адрес для компьютера"); a.read = () -> address(); l.add(a);
      l.add(list("Установка не из магазина", new String[]{"Запрещена", "Разрешена"}, () -> Settings.Secure.getInt(getContentResolver(), Settings.Secure.INSTALL_NON_MARKET_APPS, 0), v -> Settings.Secure.putInt(getContentResolver(), Settings.Secure.INSTALL_NON_MARKET_APPS, v)));
      l.add(list("Монитор поверх всего", Monitor.CORNERS, () -> Monitor.corner, v -> Monitor.set(this, v)));
      l.add(list("Анимация окон", new String[]{"Выключена", "Быстрая", "Обычная"}, () -> { float f = Settings.Global.getFloat(getContentResolver(), Settings.Global.WINDOW_ANIMATION_SCALE, 1); return f <= 0 ? 0 : f < 1 ? 1 : 2; }, v -> { if (!Hw.animation(this, v / 2f)) view.say("Изменится после перезагрузки"); }));
      l.add(press("Приложения: закрыть, удалить", "", () -> open(new Intent(this, Apps.class), "Экран не открылся")));
    } else {
      l.add(list("Язык / Мова / Language", new String[]{"Русский", "Українська", "English"}, T::lang, v -> language(v == T.UK ? new Locale("uk", "UA") : v == T.EN ? Locale.US : new Locale("ru", "RU"))));
      l.add(press("Обновления приложений", "", () -> open(new Intent(this, Updates.class), "Экран не открылся")));
      Row h = new Row("Лампа проработала"); h.read = () -> Hw.num(Hw.env("EnvTime"), 0) / 60 + T.t(" ч"); l.add(h);
      Row m = new Row("Память, запущенные приложения"); m.press = () -> QuickMenu.show(this, QuickMenu.MEMORY); m.read = () -> { android.app.ActivityManager.MemoryInfo i = new android.app.ActivityManager.MemoryInfo(); ((android.app.ActivityManager) getSystemService(ACTIVITY_SERVICE)).getMemoryInfo(i); return T.t("свободно ") + i.availMem / 1048576 + T.t(" из ") + i.totalMem / 1048576 + T.t(" МБ"); }; l.add(m);
      l.add(list("Языки клавиатуры", Keys.SET_NAMES, () -> Keys.set(this), v -> Keys.set(this, v)));
      Row f = new Row("Прошивка"); f.read = () -> firmware(); l.add(f);
      Row w = press("Имя проектора", "", () -> open(new Intent(this, Name.class), "Экран не открылся")); w.read = () -> Name.get(this); l.add(w);
      l.add(press("Дата и время", "", () -> open(new Intent(this, Clock.class), "Экран не открылся")));
      l.add(press("Все настройки Android", "", () -> open(new Intent(Settings.ACTION_SETTINGS), "Настройки не открылись")));
      l.add(list("Приложения на главном экране", new String[]{"Один ряд, 4", "Два ряда, 9"}, () -> two() ? 1 : 0, v -> { prefs.edit().putInt("rows", v + 1).apply(); loadFav(); }));
      Row b = press("Фон", "", () -> open(new Intent(this, Backs.class), "Экран не открылся")); b.read = () -> Backdrop.NAMES[Backdrop.id(this)]; l.add(b);   // the stock menu has its own icon on the main page
    }
    return l;
  }
  /** Language of the whole system. Needs once: pm grant local.x300.home android.permission.CHANGE_CONFIGURATION */
  private static void language(Locale l) throws Exception {
    Object am = Class.forName("android.app.ActivityManagerNative").getMethod("getDefault").invoke(null);
    android.content.res.Configuration c = (android.content.res.Configuration) am.getClass().getMethod("getConfiguration").invoke(am);
    c.setLocale(l); android.content.res.Configuration.class.getField("userSetLocale").setBoolean(c, true);
    am.getClass().getMethod("updateConfiguration", android.content.res.Configuration.class).invoke(am, c);
  }
  @Override public void onConfigurationChanged(android.content.res.Configuration c) {
    super.onConfigurationChanged(c);
    Locale.setDefault(c.locale); view.minute = -1; refresh(view.set);
    bg.post(() -> { ui.post(() -> { favTiles.clear(); bg.post(this::loadFav); }); });   // application names in the new language
  }
  private String address() {
    android.net.ConnectivityManager m = (android.net.ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
    android.net.LinkProperties p = m.getActiveNetwork() == null ? null : m.getLinkProperties(m.getActiveNetwork());
    if (p != null) for (android.net.LinkAddress a : p.getLinkAddresses()) if (a.getAddress() instanceof java.net.Inet4Address) return a.getAddress().getHostAddress() + ":5555";
    return "нет сети";
  }

  static final String[] BAND = {"Бас, 100 Гц", "Нижняя середина, 500 Гц", "Голос, 1500 Гц", "Чёткость, 5 кГц", "Верх, 10 кГц"};
  /** Manual keystone switches the automatic one off, as in the stock menu. */
  private Row keystone(String name, final String get, final String set) {
    return range(name, -40, 40, () -> Hw.num(Hw.proj(get), 0), v -> { if ("true".equals(Hw.proj("getKeysStoneEnable"))) Hw.proj("setKeysStoneEnable", "false"); Hw.proj(set, String.valueOf(v)); });
  }
  private void refresh(final List<Row> l) {
    bg.post(() -> {
      for (Row r : l) if (r.read != null) { String s; try { s = r.read.get(); } catch (Throwable t) { Log.e(TAG, "read " + r.name, t); s = "нет данных"; } final String x = s; ui.post(() -> { r.value = x; view.invalidate(); }); }
    });
  }
  private int pending;
  private void change(final Row r, final int d, final List<Row> l) {
    if (r.change == null || pending > 2) return; pending++; final boolean tabProj = view.tab == 1;   // this service answers with the old value at first
      // a held arrow must not build a queue
    bg.post(() -> { try { r.change.to(d); if (tabProj) SystemClock.sleep(200); r.value = r.read.get(); Log.i(TAG, "set " + r.name + " = " + r.value); } catch (Throwable t) { Log.e(TAG, "set " + r.name, t); ui.post(() -> view.say("Не удалось изменить")); } ui.post(() -> { pending--; view.invalidate(); if (pending == 0) refresh(l); }); });
  }
  // ---- drawing and remote control. Coordinates are for a 1920x1080 screen and are scaled to the real one.

  private class Screen extends View {
    static final int MAIN = 0, ALL = 1, AUDIO = 2, SET = 3; int tab, item; boolean inside; List<Row> set = new ArrayList<>();
    final int[] TOP = {468, 858}, HEIGHT = {250, 157}, SPACE = {25, 8};
    final int L = 96, W = 1728, GAP = 25, ALL_TOP = 170, ALL_H = 212;
    final List<List<Tile>> rows = new ArrayList<>();
    final TextPaint text = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), line = new Paint(Paint.ANTI_ALIAS_FLAG), pic = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    final Typeface medium = Typeface.create("sans-serif-medium", 0), normal = Typeface.create("sans-serif", 0), thin = Typeface.create("sans-serif-light", 0);
    final RectF box = new RectF(), tmp = new RectF();
    final PorterDuffColorFilter dark = new PorterDuffColorFilter(INK, PorterDuff.Mode.SRC_IN);
    final Bitmap wifi, old, clean, logo, plus; boolean corner, cleaning; int spot;   // corner = a small button at the top has the focus; spot 0 = clean the memory, 1 = stock menu
    int page = MAIN, r, c, all, scroll, audio, band = -1; int[] level = new int[12];
    private int minute = -1; private String clock, date;
    final Shader neon = new LinearGradient(L + 290, 0, L + 425, 0, new int[]{0xFF4AA3F0, 0xFF9A7CF0, 0xFFE05CE6}, null, Shader.TileMode.CLAMP);   // colours of the logo
    Backdrop back;
    boolean moving, down, held; String msg; float zoom = 1; long zoomFrom;

    final Runnable hold = new Runnable() { public void run() { held = true; onHold(); } };
    final Runnable hide = new Runnable() { public void run() { msg = null; invalidate(); } };

    Screen(Context x) {
      super(x); setFocusable(true); setFocusableInTouchMode(true);
      line.setStyle(Paint.Style.STROKE); line.setStrokeWidth(8); line.setColor(LIGHT);
      wifi = icon(R.drawable.wifi, 44); plus = icon(R.drawable.plus, 96); old = icon(R.drawable.old, 40); clean = icon(R.drawable.clean, 44); logo = stockLogo();
      for (int i = 0; i < 2; i++) rows.add(new ArrayList<Tile>());
      add(1, "HDMI", R.drawable.hdmi, () -> source(HDMI));
      add(1, "USB-C", R.drawable.usbc, () -> source(USB_C));
      add(1, "USB-флешка", R.drawable.usb, Home.this::usb);
      add(1, "Файлы", R.drawable.dir, () -> files(false));
      final Intent phone = new Intent().setClassName("local.x300.screen", "local.x300.screen.Cast"); if (phone.resolveActivity(getPackageManager()) != null) add(1, "Повтор экрана", R.drawable.mirror, () -> open(phone, "Экран телефона не открылся"));
      add(1, "Звук", R.drawable.snd, this::audio);
      add(1, "Картинка", R.drawable.pic, () -> settings(0));
      add(1, "Wi-Fi", R.drawable.wifi, () -> open(new Intent(Home.this, Net.class), "Wi-Fi не открылся"));
      add(1, "Bluetooth", R.drawable.bt, () -> open(new Intent(Home.this, Net.class).putExtra("bt", true), "Bluetooth не открылся"));
      add(1, "Настройки", R.drawable.gear, () -> settings(-1));
      rebuild();
    }
    void audio() { page = AUDIO; audio = Math.max(0, playing); band = -1; level = new int[12]; loadEq(); readSound(); invalidate(); }
    /** -1: the list of sections, none is entered yet. */
    void settings(int t) { page = SET; tab = Math.max(0, t); item = 0; inside = t >= 0; set = rows(tab); refresh(set); focus(); }
    // Equalizer of the preset in focus. The view keeps the levels, the worker thread saves the latest ones.
    void loadEq() {
      final int p = audio;
      bg.post(() -> { int[] v = new int[12]; try { v = Sound.eq(Home.this, p); } catch (Throwable t) { Log.e(TAG, "eq", t); } final int[] q = v; ui.post(() -> { if (p == audio) { level = q; invalidate(); } }); });
    }
    final Runnable save = new Runnable() { public void run() {
      try { Sound.eq(Home.this, audio, level.clone()); Log.i(TAG, "eq " + Sound.NAMES[audio] + " " + Arrays.toString(level)); } catch (Throwable t) { Log.e(TAG, "eq", t); ui.post(() -> say("Не удалось изменить")); }
    }};
    void saveEq(int[] v) { level = v; bg.removeCallbacks(save); bg.postDelayed(save, 350);   // the amplifier is silent for a moment while it takes new numbers
       invalidate(); }
    void leave() { if (page == ALL) { apps.clear(); bg.post(Home.this::loadFav); } page = MAIN; set = new ArrayList<>(); }
    /** The logo belongs to the maker of the projector, so it is not in our file: it is read from the stock application of this very projector. */
    Bitmap stockLogo() {
      try { android.content.res.Resources o = getPackageManager().getResourcesForApplication("com.proj.hobby"); BitmapFactory.Options f = new BitmapFactory.Options(); f.inScaled = false; return BitmapFactory.decodeResource(o, o.getIdentifier("nomvdic_logo", "mipmap", "com.proj.hobby"), f); } catch (Throwable t) { Log.w(TAG, "logo", t); return null; }
    }
    Bitmap icon(int id, int px) { return bitmap(getContext().getDrawable(id), px); }
    void add(int row, String name, int id, Runnable run) {
      Tile t = new Tile(); t.name = name; t.icon = id; t.bmp = icon(id, 48); t.run = run; rows.get(row).add(t);
    }
    /** First row: favourites that are installed, then "All". */
    void rebuild() {
      List<Tile> a = rows.get(0); String sel = r == 0 && c < a.size() ? a.get(c).pkg : null; boolean onAll = r == 0 && c > 0 && c == a.size() - 1;
      Tile every = a.isEmpty() ? null : a.get(a.size() - 1);
      final Runnable open = () -> { page = ALL; all = 0; scroll = 0; loadAll(); focus(); };
      if (every == null) { every = new Tile(); every.name = "Все"; every.color = 0xFF3A3E42; every.bmp = icon(R.drawable.grid, 96); every.run = open; }
      a.clear();
      for (String p : fav) for (Tile t : favTiles) if (p.equals(t.pkg)) a.add(t);
      if (two()) while (a.size() < favMax()) { Tile t = new Tile(); t.name = "Добавить"; t.empty = true; t.color = 0xFF3A3E42; t.bmp = plus; t.run = open; a.add(t); }   // free places are shown
      a.add(every);
      if (r == 0) { if (onAll) c = a.size() - 1; else if (sel != null) for (int i = 0; i < a.size(); i++) if (sel.equals(a.get(i).pkg)) c = i; c = Math.min(c, a.size() - 1); }
      all = Math.max(0, Math.min(all, apps.size() - 1));
      invalidate();
    }
    void reset() { down = false; ui.removeCallbacks(hold); if (moving) { moving = false; } msg = null; ui.removeCallbacks(hide); }
    void home() { reset(); leave(); corner = false; r = 0; c = 0; invalidate(); }
    void say(String s) { say(s, 2500); }
    void say(String s, int ms) { msg = T.t(s); ui.removeCallbacks(hide); ui.postDelayed(hide, ms); invalidate(); }
    void focus() { zoomFrom = SystemClock.uptimeMillis(); invalidate(); }
    void soundRead() { if (page == AUDIO && band < 0 && playing >= 0) { audio = playing; level = new int[12]; loadEq(); } invalidate(); }

    boolean current(int i) { return i == playing; }

    // -- layout

    float rowW(int row) { int n = row == 1 ? rows.get(1).size() : COLS; return (W - SPACE[row] * (n - 1)) / (float) n; }
    void place(int row, int i, RectF o) {
      if (row == 0 && two()) { float w = rowW(0), x = L + i % COLS * (w + SPACE[0]), y = 404 + i / COLS * 218; o.set(x, y, x + w, y + 196); return; }
      float w = rowW(row), x = L + i * (w + SPACE[row]); o.set(x, TOP[row], x + w, TOP[row] + HEIGHT[row]);
    }
    void placeCorner(int i, RectF o) { float x = L + W - 68 - (1 - i) * 80; o.set(x, 64, x + 68, 132); }
    /** The same as "close everything in the background" of the panel. */
    void clean() {
      if (cleaning) return; cleaning = true; say("Закрываю…");
      bg.post(() -> {
        int got = 0; try { int was = Running.freeMb(Home.this); Running.closeAll(Home.this, Running.list(Home.this)); SystemClock.sleep(1500); got = Math.max(0, Running.freeMb(Home.this) - was); } catch (Throwable t) { Log.e(TAG, "clean", t); }
        final String s = T.t("Освобождено ") + got + T.t(" МБ") + ".  " + T.t("Свободно ") + Running.freeMb(Home.this) + T.t(" МБ"); load.read(Home.this); final String b = load.mem() + "%";
        ui.post(() -> { cleaning = false; ram = b; say(s); });
      });
    }
    void placeAll(int i, RectF o) { float w = rowW(0), x = L + i % COLS * (w + GAP), y = ALL_TOP + (i / COLS - scroll) * (ALL_H + GAP); o.set(x, y, x + w, y + ALL_H); }
    // The list of presets at the left, the curve of the chosen one at the right.
    static final float EX = 610, EW = 1214, ETOP = 470, EH = 400; final Path path = new Path(); final float[] py = new float[14], px = new float[14];
    final Shader rainbow = new LinearGradient(EX, 0, EX + EW, 0, new int[]{0xFF5C8CEB, 0xFF8C68E8, 0xFFE278AA}, null, Shader.TileMode.CLAMP);
    int hue(float t) { int[] a = {0x5C, 0x8C, 0xEB}, b = {0x8C, 0x68, 0xE8}, c = {0xE2, 0x78, 0xAA}; int r = 0xFF; for (int i = 0; i < 3; i++) { float v = t < .5f ? a[i] + (b[i] - a[i]) * t * 2 : b[i] + (c[i] - b[i]) * (t * 2 - 1); r = r << 8 | Math.round(v); } return r; }
    void placeAudio(int i, RectF o) { float y = 210 + i / 3 * 280 + i % 3 * 78; o.set(L, y, L + 400, y + 70); }
    void placeBand(int i, RectF o) { float w = EW / 12; o.set(EX + i * w + 3, 440, EX + (i + 1) * w - 3, 970); }
    float levelY(float v) { return ETOP + (Sound.TOP - v) * EH / (Sound.TOP - Sound.LOW); }
    void write(Canvas k, String s, float x, float base, float size, int color, Typeface f, float max) {
      s = T.t(s); text.setTypeface(f); text.setTextSize(size); text.setColor(color);
      if (max > 0 && text.measureText(s) > max) s = TextUtils.ellipsize(s, text, max, TextUtils.TruncateAt.END).toString();
      k.drawText(s, x, base, text);
    }
    /** Applications: dark tile with the icon, the colour lights up only in focus. */
    void tile(Canvas k, Tile t, boolean big, boolean on) {
      if (!big) { small(k, t, on); return; }
      if (on) { k.save(); k.scale(zoom, zoom, box.centerX(), box.centerY()); }
      fill.setColor(on ? t.color : DARK); k.drawRoundRect(box, 14, 14, fill);
      float top = box.height() < 200 ? 22 : 28, side = box.height() < 200 ? 88 : 96;
      if (t.bmp != null) { tmp.set(box.left + 30, box.top + top, box.left + 30 + side, box.top + top + side); if (t.empty && !on) pic.setAlpha(90); k.drawBitmap(t.bmp, null, tmp, pic); pic.setAlpha(255); }
      write(k, t.name, box.left + 30, box.bottom - 32, 36, on ? LIGHT : t.empty ? 0xFF77746E : SOFT, medium, box.width() - 54);
      if (on) { tmp.set(box); tmp.inset(-9, -9); k.drawRoundRect(tmp, 21, 21, line); k.restore(); }
    }
    void small(Canvas k, Tile t, boolean on) {
      if (on) { fill.setColor(LIGHT); k.drawRoundRect(box, 14, 14, fill); pic.setColorFilter(dark); }
      k.drawBitmap(t.bmp, box.centerX() - 24, box.top + 30, pic); pic.setColorFilter(null);
      String s = T.t(t.name); text.setTypeface(medium); float max = box.width() - 6, size = 27; text.setTextSize(size);
      float w = text.measureText(s); if (w > max) { size *= max / w; w = max; }   // a long word gets smaller, not cut
      write(k, s, box.centerX() - w / 2, box.bottom - 30, size, on ? INK : SOFT, medium, 0);
    }
    @Override protected void onDraw(Canvas k) {
      k.drawColor(0xFF060607);
      k.scale(getWidth() / 1920f, getHeight() / 1080f);
      if (back != null) back.draw(k, 1);
      float p = Math.min(1, (SystemClock.uptimeMillis() - zoomFrom) / 90f); zoom = 1 + .04f * p;
      if (page == ALL) drawAll(k); else if (page == SET) drawSet(k); else if (page == AUDIO) drawAudio(k); else drawMain(k);
      if (msg != null) {
        text.setTypeface(medium); text.setTextSize(32); float w = text.measureText(msg);
        box.set(960 - w / 2 - 36, 948, 960 + w / 2 + 36, 1022); fill.setColor(LIGHT); k.drawRoundRect(box, 15, 15, fill);
        write(k, msg, 960 - w / 2, 996, 32, INK, medium, 0);
      }
      if (p < 1) postInvalidateOnAnimation();
    }
    void drawMain(Canvas k) {
      Calendar n = Calendar.getInstance(); int now = n.get(Calendar.DAY_OF_YEAR) * 1440 + n.get(Calendar.HOUR_OF_DAY) * 60 + n.get(Calendar.MINUTE);
      if (now != minute) {
        minute = now; clock = String.format(Locale.US, "%d:%02d", n.get(Calendar.HOUR_OF_DAY), n.get(Calendar.MINUTE));
        date = new java.text.SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(n.getTime());
      }
      if (logo != null) { tmp.set(L, 80, L + 177, 116); k.drawBitmap(logo, null, tmp, pic); } else write(k, "NOMVDIC", L, 115, 36, LIGHT, medium, 177);   // original size, stays sharp
      write(k, "X300", L + 199, 115, 32, LIGHT, medium, 0); text.setLetterSpacing(.16f); text.setShader(neon); write(k, "NEXT GEN", L + 290, 115, 23, LIGHT, medium, 0); text.setShader(null); text.setLetterSpacing(0); write(k, "GitHub by fenn1ks", L, 146, 21, 0xFF8A8780, normal, 0);
      write(k, clock, L - 6, 303, 180, LIGHT, thin, 0); write(k, date, L, 372, 36, GREY, normal, 0);
      for (int i = 0; i < 2; i++) {
        placeCorner(i, box); if (corner && spot == i) { fill.setColor(LIGHT); k.drawRoundRect(box, 14, 14, fill); pic.setColorFilter(dark); }
        Bitmap b = i == 0 ? clean : old; k.drawBitmap(b, box.centerX() - b.getWidth() / 2f, box.centerY() - b.getHeight() / 2f, pic); pic.setColorFilter(null);
      }
      if (corner) right(k, spot == 0 ? "OK: очистить память" : "OK: заводское меню", L + W, 180, 28, GREY, normal);
      float x = L + W - 172; text.setTypeface(normal); text.setTextSize(32);
      if (wired) { String v = T.t("От сети"); float w = text.measureText(v); write(k, v, x - w, 109, 32, LIGHT, normal, 0); x -= w + 44; }
      else if (PowerReceiver.battery >= 0) { x -= 66; charge(k, x, 84); x -= 40; }
      String s = T.t(online ? "Wi-Fi" : "Нет сети"); text.setTextSize(32); float w = text.measureText(s);
      write(k, s, x - w, 109, 32, online ? LIGHT : 0xFFFFB4A8, normal, 0);
      x -= w; if (online) { x -= 58; k.drawBitmap(wifi, x, 76, pic); }
      if (!cpu.isEmpty()) { s = T.t("ЦП ") + cpu + "    " + T.t("ОЗУ ") + ram; right(k, s, x - 44, 109, 32, GREY, normal); }
      for (int y = 0; y < 2; y++)
        for (int i = 0; i < rows.get(y).size(); i++) if (y != r || i != c || corner) { place(y, i, box); tile(k, rows.get(y).get(i), y == 0, false); }
      if (!corner) { place(r, c, box); tile(k, rows.get(r).get(c), r == 0, true); }
      if (moving) right(k, two() ? "Стрелки: переставить.  OK: готово" : "Влево и вправо: переставить.  OK: готово", L + W, 372, 28, LIGHT, normal);
      else if (!corner && r == 0 && rows.get(0).get(c).pkg != null) right(k, "Удерживать OK: переставить", L + W, 372, 28, GREY, normal);
    }
    void hint(Canvas k, String s) { write(k, s, L, 1035, 26, GREY, normal, 0); }
    /** The projector reports the charge in five steps, not in percent. */
    void charge(Canvas k, float x, float y) {
      int n = Math.max(1, Math.min(5, PowerReceiver.battery)); float old = line.getStrokeWidth(); int col = n == 1 ? 0xFFFF8A7A : LIGHT;
      line.setStrokeWidth(3); line.setColor(col); tmp.set(x, y, x + 60, y + 30); k.drawRoundRect(tmp, 6, 6, line);
      fill.setColor(col); k.drawRect(x + 61, y + 9, x + 66, y + 21, fill);
      for (int i = 0; i < n; i++) k.drawRect(x + 6 + i * 10, y + 6, x + 14 + i * 10, y + 24, fill);
      line.setStrokeWidth(old); line.setColor(LIGHT);
    }
    void drawAll(Canvas k) {
      write(k, "Все приложения", L, 110, 52, LIGHT, medium, 0);
      if (apps.isEmpty()) write(k, "Загружаю…", L, 240, 34, GREY, normal, 0);
      k.save(); k.clipRect(0, 135, 1920, 985);
      for (int i = scroll * COLS; i < Math.min(apps.size(), (scroll + 4) * COLS); i++) if (i != all) { placeAll(i, box); tile(k, apps.get(i), true, false); }
      if (all < apps.size()) { placeAll(all, box); tile(k, apps.get(all), true, true); }
      k.restore();
      if (msg == null && all < apps.size()) hint(k, fav.contains(apps.get(all).pkg) ? "OK: открыть.  Удерживать OK: убрать с главного экрана" : "OK: открыть.  Удерживать OK: добавить на главный экран");
    }
    void drawAudio(Canvas k) {
      write(k, "Звук", L, 122, 52, LIGHT, medium, 0);
      for (int i = 0; i < Sound.N; i++) {
        placeAudio(i, box); boolean on = i == audio && band < 0, active = current(i); if (i % 3 == 0) write(k, Sound.GROUPS[i / 3], L, box.top - 16, 25, GREY, normal, 0);
        if (on) frame(k, fill, box, 13); else { fill.setColor(active || i == audio ? 0xFF3B3D40 : DARK); k.drawRoundRect(box, 13, 13, fill); }
        if (active) { fill.setColor(LIGHT); tmp.set(L + 12, box.top + 16, L + 18, box.bottom - 16); k.drawRoundRect(tmp, 3, 3, fill); }
        write(k, Sound.NAMES[i], L + 34, box.centerY() + 11, 30, LIGHT, medium, 350);
      }
      int n = 12; boolean stock = Sound.fixed(audio);
      fill.setColor(DARK); tmp.set(EX - 70, 178, EX + EW, 408); k.drawRoundRect(tmp, 16, 16, fill);
      tmp.set(EX - 70, 424, EX + EW, 956); k.drawRoundRect(tmp, 16, 16, fill);   // the lines of the background crossed the curve
      if (band < 0) {
        write(k, current(audio) ? "Сейчас играет" : "OK: включить", EX - 34, 250, 30, GREY, medium, 0); write(k, Sound.NAMES[audio], EX - 34, 318, 50, LIGHT, medium, 0); write(k, Sound.ABOUT[audio], EX - 34, 370, 29, SOFT, normal, EW);
      } else {
        write(k, T.t(Sound.HZ[band]).replaceAll("([кk])", " $1") + T.t(band > 5 ? "Гц" : " Гц"), EX - 34, 262, 34, GREY, medium, 0); write(k, Sound.MEANS[band], EX - 34, 340, 48, LIGHT, medium, 850);
        right(k, Sound.text(Sound.base(audio, band) + level[band]) + T.t(" дБ"), EX + EW - 40, 336, 80, LIGHT, medium);
        if (level[band] != 0) right(k, T.t("в пресете ") + Sound.text(Sound.base(audio, band)), EX + EW - 40, 384, 27, GREY, normal);
        placeBand(band, box); fill.setColor(0x1EF1EEE6); k.drawRoundRect(box, 14, 14, fill);
      }
      if (stock) { middle(k, "Заводской звук не меняется", EX + EW / 2, 700, 32, GREY, normal); if (msg == null) hint(k, "Вверх и вниз: выбрать.  OK: включить"); return; }
      for (int v = -12; v <= 12; v += 6) { fill.setColor(v == 0 ? 0x40F1EEE6 : 0x12F1EEE6); k.drawRect(EX, levelY(v) - 1, EX + EW, levelY(v) + 1, fill); right(k, (v > 0 ? "+" : "") + v, EX - 16, levelY(v) + 8, 22, GREY, normal); }
      float w = EW / n; for (int i = 0; i < n; i++) { px[i + 1] = EX + w * (i + .5f); py[i + 1] = levelY(Sound.base(audio, i) + level[i]); } px[0] = EX; py[0] = py[1]; px[n + 1] = EX + EW; py[n + 1] = py[n];
      path.rewind(); path.moveTo(px[0], py[0]);
      for (int i = 0; i <= n; i++) { int a = Math.max(0, i - 1), d = Math.min(n + 1, i + 2); path.cubicTo(px[i] + (px[i + 1] - px[a]) / 6, py[i] + (py[i + 1] - py[a]) / 6, px[i + 1] - (px[d] - px[i]) / 6, py[i + 1] - (py[d] - py[i]) / 6, px[i + 1], py[i + 1]); }
      line.setShader(rainbow); line.setStrokeWidth(6); k.drawPath(path, line); line.setShader(null); line.setStrokeWidth(8);
      path.lineTo(EX + EW, levelY(0)); path.lineTo(EX, levelY(0)); path.close(); fill.setShader(rainbow); fill.setAlpha(70); k.drawPath(path, fill); fill.setShader(null); fill.setAlpha(255);
      for (int i = 0; i < n; i++) {
        float x = px[i + 1], y = py[i + 1]; boolean on = i == band; int c = on ? LIGHT : hue(i / (n - 1f)); fill.setColor(c);
        k.drawRect(x - 3, Math.min(y, levelY(0)), x + 3, Math.max(y, levelY(0)), fill); tmp.set(x - (on ? 30 : 22), y - (on ? 11 : 8), x + (on ? 30 : 22), y + (on ? 11 : 8)); k.drawRoundRect(tmp, 11, 11, fill);
        middle(k, Sound.HZ[i], x, 930, on ? 31 : 27, on ? LIGHT : GREY, medium);
      }
      if (msg == null) hint(k, band >= 0 ? "Вверх и вниз: громче или тише.  Удерживать OK: вернуть исходные.  Назад: пресеты" : "Вверх и вниз: выбрать.  OK: включить.  Вправо: настроить полосы");
    }
    void middle(Canvas k, String s, float x, float base, float size, int ink, Typeface f) { s = T.t(s); text.setTypeface(f); text.setTextSize(size); write(k, s, x - text.measureText(s) / 2, base, size, ink, f, 0); }
    void right(Canvas k, String s, float x, float base, float size, int ink, Typeface f) { s = T.t(s); text.setTypeface(f); text.setTextSize(size); write(k, s, x - text.measureText(s), base, size, ink, f, 0); }
    void placeTab(int i, RectF o) { float y = 200 + i * 112; o.set(L, y, 500, y + 96); }
    void placeRow(int i, RectF o) { int n = set.size(), step = n > 10 ? 73 : n > 9 ? 80 : n > 8 ? 88 : n > 7 ? 98 : 112; float y = 200 + i * step; o.set(560, y, L + W, y + step - (n > 7 ? 13 : 16)); }
    void drawSet(Canvas k) {
      write(k, "Настройки", L, 122, 52, LIGHT, medium, 0);
      for (int i = 0; i < TABS.length; i++) {
        placeTab(i, box); boolean on = !inside && i == tab;
        if (on) frame(k, fill, box, 15); else { fill.setColor(i == tab ? 0xFF3A3E42 : DARK); k.drawRoundRect(box, 15, 15, fill); }
        write(k, TABS[i], box.left + 32, box.centerY() + 12, 34, LIGHT, medium, 0);
      }
      for (int i = 0; i < set.size(); i++) {
        Row w = set.get(i); placeRow(i, box); boolean on = inside && i == item; int ink = LIGHT;
        if (on) frame(k, fill, box, 15); else { fill.setColor(DARK); k.drawRoundRect(box, 15, 15, fill); }
        write(k, w.name, box.left + 36, box.centerY() + 12, 34, ink, medium, 0);
        float right = box.right - 36, y = box.centerY();
        if (w.bar) {
          int v = Math.max(0, Math.min(100, Hw.num(w.value, 0))); float a = box.left + 420, b = right - 110;
          fill.setColor(on ? 0xFF6A6D71 : 0xFF4A4C4F); tmp.set(a, y - 6, b, y + 6); k.drawRoundRect(tmp, 6, 6, fill);
          fill.setColor(ink); tmp.set(a, y - 6, a + (b - a) * v / 100, y + 6); k.drawRoundRect(tmp, 6, 6, fill); k.drawCircle(a + (b - a) * v / 100, y, 14, fill);
          right(k, w.value, right, y + 12, 34, ink, normal);
        } else if ("Да".equals(w.value) || "Нет".equals(w.value)) {
          boolean yes = "Да".equals(w.value); fill.setColor(yes ? ink : on ? 0xFF6A6D71 : 0xFF4A4C4F); tmp.set(right - 84, y - 22, right, y + 22); k.drawRoundRect(tmp, 22, 22, fill);
          fill.setColor(yes ? DARK : SOFT); k.drawCircle(yes ? right - 22 : right - 62, y, 16, fill);
        } else right(k, w.press != null ? (w.value.isEmpty() ? "" : T.t(w.value) + "   ") + "›" : on && w.change != null ? "‹  " + T.t(w.value) + "  ›" : w.value, right, y + 12, 34, ink, normal);
      }
      if (tab == 0) { String s = T.t("Ползунки и оттенок действуют только на видео"); text.setTypeface(normal); text.setTextSize(30); write(k, s, L + W - text.measureText(s), 120, 30, GREY, normal, 0); }
      if (tab == 0) {   // grey steps and colours, to see the change at once
        for (int i = 0; i < 16; i++) { int g = i * 17; fill.setColor(Color.rgb(g, g, g)); k.drawRect(560 + i * 79, 886, 639 + i * 79, 936, fill); }
        for (int i = 0; i < 8; i++) { fill.setColor(TEST[i]); k.drawRect(560 + i * 158, 936, 718 + i * 158, 986, fill); }
      }
      if (msg == null) { Row w = inside && item < set.size() ? set.get(item) : null; hint(k, w == null ? "OK или вправо: войти в раздел.  Назад: главный экран" : w.press != null ? "OK: открыть.  Назад: разделы" : w.change != null ? "Влево и вправо: изменить.  Назад: разделы" : "Назад: разделы"); }
    }
    // -- remote control

    void act() {
      if (moving) { moving = false; saveFav(); invalidate(); return; }
      if (page == AUDIO) { if (band < 0) setSound(audio); return; }
      if (page == SET) { if (!inside) { inside = true; item = 0; focus(); } else { Row w = set.get(item); if (w.press != null) w.press.run(); else change(w, 1, set); } return; }
      if (page == ALL) { if (all < apps.size()) apps.get(all).run.run(); return; }
      if (corner) { if (spot == 0) clean(); else factory(); } else rows.get(r).get(c).run.run();
    }
    void onHold() {
      if (page == AUDIO && band >= 0) { saveEq(new int[12]); say("Вернул исходные"); }
      else if (page == ALL && all < apps.size()) {
        String p = apps.get(all).pkg;
        if (fav.remove(p)) say("Убрано с главного экрана");
        else {
          // Forget removed apps first, so that they do not take a place.
          for (Iterator<String> i = fav.iterator(); i.hasNext(); ) { String f = i.next(); boolean has = false; for (Tile t : apps) has |= f.equals(t.pkg); if (!has) i.remove(); }
          if (fav.size() >= favMax()) { say(two() ? "На главном экране уже 9 приложений. Сначала уберите одно" : "На главном экране уже 4 приложения. Уберите одно или включите второй ряд: Настройки, Система"); return; }
          fav.add(p); say("Добавлено на главный экран");
        }
        saveFav(); bg.post(Home.this::loadFav); invalidate();
      } else if (page == MAIN && !corner && r == 0 && !moving && rows.get(0).get(c).pkg != null) { moving = true; invalidate(); }
      else held = false;   // nothing to do on hold: a release still counts as a press
    }
    boolean go(int key) {
      if (key == KeyEvent.KEYCODE_BACK) {
        if (moving) { moving = false; saveFav(); }
        else if (page == AUDIO && band >= 0) band = -1;
        else if (page == SET && inside) inside = false;
        else if (page != MAIN) leave();
        else if (corner) corner = false;
        else if (r != 0 || c != 0) { r = 0; c = 0; }
        else if (!getIntent().hasCategory(Intent.CATEGORY_HOME)) { finish(); return true; }
        focus(); return true;
      }
      int dx = key == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : key == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 0;
      int dy = key == KeyEvent.KEYCODE_DPAD_DOWN ? 1 : key == KeyEvent.KEYCODE_DPAD_UP ? -1 : 0;
      if (dx == 0 && dy == 0) return false;
      if (msg != null) { msg = null; ui.removeCallbacks(hide); }
      if (page == AUDIO) {
        if (band >= 0) { if (dx != 0) band = Math.min(11, band + dx); else { int[] v = level.clone(); v[band] = Math.max(Sound.min(audio, band), Math.min(Sound.max(audio, band), v[band] - dy)); if (v[band] != level[band]) saveEq(v); else say(dy < 0 ? "Выше нельзя: бережём динамики" : "Ниже нельзя", 1500); } }
        else if (dy != 0) { int n = Math.max(0, Math.min(Sound.N - 1, audio + dy)); if (n != audio) { audio = n; level = new int[12]; loadEq(); } }
        else if (dx > 0) { if (Sound.fixed(audio)) say("Заводской звук не меняется"); else { if (!current(audio)) setSound(audio); band = 0; } }
      }
      else if (page == SET) {
        if (!inside) { if (dx > 0) { inside = true; item = 0; } else if (dy != 0) { int n = Math.max(0, Math.min(TABS.length - 1, tab + dy)); if (n != tab) { tab = n; item = 0; set = rows(tab); refresh(set); } } }
        else if (dy != 0) item = Math.max(0, Math.min(set.size() - 1, item + dy));
        else { Row w = set.get(item); if (w.change != null) change(w, dx, set); else if (dx < 0) inside = false; }
      }
      else if (page == ALL) {
        int n = all + dx + dy * COLS, last = apps.size() - 1;
        if (dy > 0 && n > last && all / COLS < last / COLS) n = last;
        if (n >= 0 && n <= last) all = n;
        int row = all / COLS; if (row < scroll) scroll = row; if (row > scroll + 2) scroll = row - 2;
      } else if (moving) {
        int n = c + dx + dy * COLS; List<Tile> a = rows.get(0);
        if (n != c && n >= 0 && n < a.size() - 1 && a.get(n).pkg != null) { Collections.swap(fav, fav.indexOf(a.get(c).pkg), fav.indexOf(a.get(n).pkg)); Collections.swap(a, c, n); c = n; }
      } else if (corner) { if (dy > 0) corner = false; else if (dx != 0) spot = dx > 0 ? 1 : 0; }
      else if (r == 0 && two() && c / COLS == (dy > 0 ? 0 : 1) && dy != 0) c = c + dy * COLS;
      else if (dy < 0 && r == 0) { corner = true; spot = 0; }
      else if (dx != 0) { int n = c + dx; if (n >= 0 && n < rows.get(r).size() && (r == 1 || n / COLS == c / COLS)) c = n; }
      else if (r + dy >= 0 && r + dy < 2) {
        float mid = L + ((r == 0 ? c % COLS : c) + .5f) * (rowW(r) + SPACE[r]); r += dy;
        c = Math.max(0, Math.min(rows.get(r).size() - 1, (int) ((mid - L) / (rowW(r) + SPACE[r])))); if (r == 0 && two()) c += COLS;
      }
      focus(); return true;
    }
    boolean ok(int k) { return k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_ENTER || k == KeyEvent.KEYCODE_NUMPAD_ENTER; }
    @Override public boolean onKeyDown(int k, KeyEvent e) {
      if (stay()) { msg = null; invalidate(); return true; }
      if (ok(k)) { if (e.getRepeatCount() == 0) { down = true; held = false; ui.postDelayed(hold, HOLD_MS); } else if (e.isLongPress() && down && !held) { ui.removeCallbacks(hold); hold.run(); } return true; }
      if (down) return true;   // ignore arrows while OK is held
      return go(k) || super.onKeyDown(k, e);
    }
    @Override public boolean onKeyUp(int k, KeyEvent e) {
      if (!ok(k)) return super.onKeyUp(k, e);
      ui.removeCallbacks(hold); boolean press = down && !held; down = false; if (press) act(); return true;
    }
    /** Mouse or air remote. */
    @Override public boolean onTouchEvent(MotionEvent e) {
      if (e.getAction() == MotionEvent.ACTION_DOWN) return true;
      if (e.getAction() != MotionEvent.ACTION_UP) return super.onTouchEvent(e);
      float x = e.getX() * 1920 / getWidth(), y = e.getY() * 1080 / getHeight();
      if (page == AUDIO) { for (int i = 0; i < Sound.N; i++) { placeAudio(i, box); if (box.contains(x, y)) { audio = i; band = -1; level = new int[12]; loadEq(); act(); return true; } }
        for (int i = 0; i < 12 && !Sound.fixed(audio); i++) { placeBand(i, box); if (box.contains(x, y)) { if (!current(audio)) setSound(audio); band = i; int[] v = level.clone(); v[i] = Math.max(Sound.min(audio, i), Math.min(Sound.max(audio, i), Math.round((levelY(0) - y) * (Sound.TOP - Sound.LOW) / EH - Sound.base(audio, i)))); saveEq(v); return true; } } return true; }
      if (page == SET) {
        for (int i = 0; i < TABS.length; i++) { placeTab(i, box); if (box.contains(x, y)) { settings(i); return true; } }
        for (int i = 0; i < set.size(); i++) { placeRow(i, box); if (box.contains(x, y)) { inside = true; item = i; Row w = set.get(i); if (w.press != null) w.press.run(); else change(w, x > (box.left + box.right) / 2 ? 1 : -1, set); invalidate(); return true; } }
        return true;
      }
      if (page == ALL) { for (int i = 0; i < apps.size(); i++) { placeAll(i, box); if (box.contains(x, y)) { all = i; focus(); act(); return true; } } return true; }
      for (int i = 0; i < 2; i++) { placeCorner(i, box); if (box.contains(x, y)) { if (i == 0) clean(); else factory(); return true; } }
      for (int a = 0; a < 2; a++) for (int i = 0; i < rows.get(a).size(); i++) { place(a, i, box); if (box.contains(x, y)) { moving = corner = false; r = a; c = i; focus(); act(); return true; } }
      return true;
    }
  }
}
