package local.x300.home;

import android.content.*;
import android.graphics.*;
import android.media.AudioManager;
import android.os.*;
import android.text.*;
import android.util.Log;
import android.view.*;
import java.util.*;

/**
 * Panel of the "settings" button, over the film: the player below stays open and visible. PowerMenu calls it, because the system
 * announces both stock windows with the same broadcast.
 */
final class QuickMenu extends View {
  static final String SHOWN = "is.mysignal.dialog.show"; static final int SOUND = 0, PICTURE = 1, MEMORY = 2, MORE = 3, HDMI = 4, USB_C = 5, USB = 6, FILES = 7, CAST = 8, WIFI = 9, BT = 10, SETTINGS = 11;
  // The column of icons at the right edge. From HDMI on: the same buttons as on the main screen, OK opens them at once.
  private static final String[] TABS = {"Звук", "Картинка", "Память", "Ещё", "HDMI", "USB-C", "USB-флешка", "Файлы", "Повтор экрана", "Wi-Fi", "Bluetooth", "Настройки"};
  private static final int[] ICONS = {R.drawable.snd, R.drawable.pic, R.drawable.clean, R.drawable.more, R.drawable.hdmi, R.drawable.usbc, R.drawable.usb, R.drawable.dir, R.drawable.mirror, R.drawable.wifi, R.drawable.bt, R.drawable.gear};
  private static QuickMenu open;
  private static final Intent MIRROR = new Intent().setClassName("local.x300.screen", "local.x300.screen.Cast"); private final boolean cast; private volatile boolean tune;   // the receiver of phone screens is installed

  static class Row {
    final String name; String value = ""; boolean mark, bar, dim; int min, max = 100, unit = 1; Home.Read read; Home.Change change; Runnable press;
    Row(String n) { name = n; }
  }
  interface Work { void run() throws Exception; }

  static void toggle(Context c, int tab) { if (open != null) open.close(); else new QuickMenu(c.getApplicationContext(), tab).show(); }
  static void show(Context c, int tab) { if (open != null) open.close(); new QuickMenu(c.getApplicationContext(), tab).show(); }
  static boolean isOpen() { return open != null; }
  static void shut() { if (open != null) open.close(); }

  private final Handler ui = new Handler(Looper.getMainLooper()); private final HandlerThread worker = new HandlerThread("quick"); private Handler bg;
  private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG); private final TextPaint text = new TextPaint(Paint.ANTI_ALIAS_FLAG); private final RectF box = new RectF(), tmp = new RectF();
  private final Bitmap[] icon = new Bitmap[ICONS.length]; private final Paint pic = new Paint(Paint.FILTER_BITMAP_FLAG);
  private volatile int tab; private int item = -1, pending; private List<Row> rows = new ArrayList<>(); private String note = "";
  // The tab before stays on the screen until the new one has been read: an empty panel in between looked like a flash
  private List<Row> old = new ArrayList<>(); private int oldTab; private String oldNote = ""; private long since; private static final int PATIENCE = 500;
  private boolean waiting() { return rows.isEmpty() && SystemClock.uptimeMillis() - since < PATIENCE; }
  private boolean down;   // item -1 = the icons have the focus
  private final Runnable timeout = this::close;
  private final BroadcastReceiver away = new BroadcastReceiver() { @Override public void onReceive(Context c, Intent i) { close(); } };   // Home button and others

  private QuickMenu(Context c, int t) { super(c); tab = t; cast = MIRROR.resolveActivity(c.getPackageManager()) != null; for (int i = 0; i < icon.length; i++) icon[i] = Home.bitmap(c.getDrawable(ICONS[i]), 46); text.setTypeface(Typeface.create("sans-serif-medium", 0)); setFocusable(true); setFocusableInTouchMode(true); }
  private WindowManager wm() { return (WindowManager) getContext().getSystemService(Context.WINDOW_SERVICE); }
  private void show() {
    WindowManager.LayoutParams p = new WindowManager.LayoutParams(-1, -1, WindowManager.LayoutParams.TYPE_SYSTEM_ALERT, WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT); p.setTitle("X300 quick");
    try { wm().addView(this, p); } catch (RuntimeException x) { Log.e("X300Home", "quick window", x); return; }
    open = this; worker.start(); bg = new Handler(worker.getLooper()); getContext().registerReceiver(away, new IntentFilter(Intent.ACTION_CLOSE_SYSTEM_DIALOGS)); requestFocus(); since = SystemClock.uptimeMillis(); oldTab = tab; postInvalidateDelayed(PATIENCE + 20); load(); wait_();
  }
  private void close() {
    if (open == this) open = null; removeCallbacks(timeout); if (!isAttachedToWindow()) return;
    try { getContext().unregisterReceiver(away); } catch (IllegalArgumentException x) { /* closed already */ } wm().removeView(this); if (bg != null) bg.post(Running::tidy); worker.quitSafely();
  }
  private void wait_() { removeCallbacks(timeout); postDelayed(timeout, tab == MEMORY ? 30000 : 15000); }

  // ---- contents

  private Row list(String name, final String[] names, final Home.IntGet g, final Home.IntSet s) {
    Row r = new Row(name); r.read = () -> { int v = g.get(); return v >= 0 && v < names.length ? names[v] : "другой"; };
    r.change = d -> { int v = g.get(), n = names.length; s.set(((v < 0 || v >= n ? 0 : v) + d + n) % n); }; return r;
  }
  private Row bar(String name, final int min, final int max, final Home.IntGet g, final Home.IntSet s) {
    Row r = new Row(name); r.bar = true; r.min = min; r.max = max; r.read = () -> String.valueOf(g.get());
    r.change = d -> { int v = g.get(), n = Math.max(min, Math.min(max, v + d)); if (n != v) s.set(n); }; return r;
  }
  private Row pic(String name, final int i) { return bar(name, 0, 100, () -> Hw.call(Hw.picture(), "getVideoItem", i), v -> { Hw.modeNow(); Hw.call(Hw.picture(), "setVideoItem", i, v); }); }

  /** Runs on the worker thread: rows of a tab with their values. */
  private List<Row> build(int t) throws Exception {
    final Context c = getContext(); List<Row> l = new ArrayList<>();
    if (t == SOUND) {
      final int now = Sound.current(c, Sound.mode(c)); final boolean old = !Sound.ready(c);
      for (int i = 0; i < Sound.N; i++) { if (old && !Sound.fixed(i)) continue; final int n = i; Row r = new Row(Sound.NAMES[i]); r.mark = i == now; r.press = () -> work(() -> Sound.set(c, n), true); l.add(r); }
      if (now >= 0 && !old && !Sound.fixed(now)) for (int i = 0; i < 4; i++) {
        final int z = i; Row r = new Row(Sound.ZONES[i]); r.bar = true; r.min = -6; r.max = 5; r.read = () -> String.valueOf(Sound.zone(Sound.eq(c, now), z)); r.change = d -> Sound.eq(c, now, Sound.zone(now, Sound.eq(c, now), z, d)); l.add(r);
      }

    } else if (t == PICTURE) {
      if (t == tab) note = "Ползунки и оттенок действуют только на видео";   // menus are drawn past the video block
      l.add(list("Режим", new String[]{"Яркий", "Стандартный", "Мягкий", "Пользователь"}, Hw::mode, v -> Hw.mode(v, () -> ui.post(() -> { if (tab == PICTURE) load(); }))));
      l.add(pic("Яркость", 0)); l.add(pic("Контраст", 1)); l.add(pic("Насыщенность", 2)); l.add(pic("Резкость", 3));
      l.add(list("Оттенок белого", new String[]{"Холодный", "Нейтральный", "Тёплый", "Свой"}, () -> Hw.call(Hw.picture(), "getColorTempratureIdx"), v -> { Hw.modeNow(); Hw.call(Hw.picture(), "setColorTempratureIdx", v); }));
      final String[] n = {"Полный", "Эко", "Экономия батареи"}; Row led = list("Свет лампы", n, Hw::led, null);
      led.change = d -> { int v = (Hw.led() + d + 3) % 3; if (v == Hw.LED_FULL && !Hw.wired()) v = d > 0 ? Hw.LED_ECO : Hw.LED_BATTERY; Hw.led(c, v); Hw.lampLabel(c); }; l.add(led);
      l.add(list("Формат кадра", Hw.FRAMES, Hw::frame, Hw::frame)); l.add(list("HDR", Hw.HDR, () -> Hw.hdr(c), v -> Hw.hdr(c, v))); l.add(list("3D", Hw.THREE, Hw::three, Hw::three));
      if (Hw.hdr(c) == 1 && Hw.hdrRuns()) l.add(l.size() - 1, list("Сила HDR", Hw.POWER, Hw::power, Hw::power));
      if (Hw.three() > 1) l.add(list("3D: поменять глаза", Hw.EYES, Hw::eyes, v -> Hw.eyes(c, v)));
    } else if (t == MEMORY) {
      final List<Running.App> a = Running.list(c);
      Row all = new Row("Закрыть всё в фоне"); all.press = () -> clean(() -> Running.closeAll(c, Running.list(c))); l.add(all);
      for (final Running.App p : a) {
        if (l.size() > 9) break; if (p.mb == 0) continue; Row r = new Row(p.name); r.value = p.mb + T.t(" МБ"); r.dim = p.busy; r.press = () -> launch(p.pkg);
        if (!p.busy) r.change = d -> { if (d < 0) ui.post(() -> clean(() -> Running.close(c, p.pkg))); }; l.add(r);
      }
      if (t == tab) note = T.t("Свободно ") + Running.freeMb(c) + T.t(" МБ");
    } else if (t == HDMI || t == USB_C) {
      Row r = new Row("Открыть"); r.press = () -> open(t); r.value = Hw.call(Hw.tv(), "getGpioDeviceStatus", t == HDMI ? 80 : 81) == 1 ? "подключено" : "не подключено"; l.add(r);
    } else if (t == USB || t == FILES) {
      Row r = new Row("Открыть"); r.press = () -> open(t); if (t == USB) r.value = Files.removable().isEmpty() ? "не подключено" : "подключено"; l.add(r);
    } else if (t == CAST) {
      Integer now = shift(null); tune = now != null;   // open now: the sound can be moved against the picture without leaving it
      if (now == null) { Row r = new Row("Открыть"); r.press = () -> open(t); l.add(r); note = T.t("Телефон, планшет, ноутбук"); }
      else {
        Row s = bar("Сдвиг звука", -15, 15, () -> { Integer v = shift(null); return v == null ? 0 : v / 20; }, v -> shift(v * 20)); s.unit = 20; l.add(s);
        Row z = new Row("Вернуть стандарт"); z.press = () -> work(() -> shift(0), true); l.add(z); note = T.t("Плюс: звук позже картинки.  Минус: раньше");
      }
    } else if (t == WIFI) {
      android.net.wifi.WifiInfo w = ((android.net.wifi.WifiManager) c.getSystemService(Context.WIFI_SERVICE)).getConnectionInfo(); boolean on = w != null && w.getNetworkId() >= 0;
      Row r = new Row(on ? w.getSSID().replace("\"", "") : "Нет сети"); if (on) r.value = android.net.wifi.WifiManager.calculateSignalLevel(w.getRssi(), 101) + "%"; r.press = () -> open(t); l.add(r);
      Row o = new Row("Другие сети"); o.press = () -> open(t); l.add(o);
      if (on) { Row z = new Row("Переподключиться"); z.press = () -> { close(); Net.restart(c); }; l.add(z); }
    } else if (t == BT) {
      android.bluetooth.BluetoothAdapter b = android.bluetooth.BluetoothAdapter.getDefaultAdapter();
      if (b != null && b.isEnabled()) for (android.bluetooth.BluetoothDevice d : b.getBondedDevices()) {
        if (l.size() > 6) break; Row r = new Row(d.getName() == null ? d.getAddress() : d.getName()); boolean on = false; try { on = (Boolean) d.getClass().getMethod("isConnected").invoke(d); } catch (ReflectiveOperationException x) { /* state unknown */ }
        r.value = on ? "подключено" : "не подключено"; r.dim = !on; r.press = () -> open(t); l.add(r);
      }
      Row o = new Row("Другие устройства"); o.press = () -> open(t); l.add(o);
      Row q = new Row("Подключить пульт по Bluetooth"); q.press = () -> start(new Intent(c, Remote.class)); l.add(q);
    } else if (t == SETTINGS) {
      for (int i = 0; i < Home.TABS.length; i++) { final int n = i; Row r = new Row(Home.TABS[i]); r.press = () -> start(new Intent(c, Home.class).putExtra("set", n)); l.add(r); }
    } else {
      Row s = new Row("Таймер сна"); s.read = () -> SleepTimer.text(c); s.change = d -> { int n = SleepTimer.NAMES.length; SleepTimer.set(c, (SleepTimer.mode(c) + d + n) % n); }; l.add(s);
      Row f = new Row("Настроить фокус"); f.press = () -> { close(); c.sendBroadcast(new Intent("intent.show.autofocus.dialog")); }; l.add(f);
      l.add(list("Монитор поверх всего", Monitor.CORNERS, () -> Monitor.corner, v -> Monitor.set(c, v)));
    }
    for (Row r : l) if (r.read != null) r.value = value(r);
    return l;
  }
  /** Asks the receiver of phone screens for its shift in milliseconds or changes it. null: the receiver is closed. */
  private Integer shift(Integer to) {
    final String[] got = {null}; final java.util.concurrent.CountDownLatch l = new java.util.concurrent.CountDownLatch(1); Intent i = new Intent("local.x300.screen.SHIFT").setPackage("local.x300.screen").addFlags(Intent.FLAG_RECEIVER_FOREGROUND | Intent.FLAG_RECEIVER_REGISTERED_ONLY); if (to != null) i.putExtra("set", (int) to);
    getContext().sendOrderedBroadcast(i, null, new BroadcastReceiver() { @Override public void onReceive(Context c, Intent x) { if (getResultCode() > 0) got[0] = getResultData(); l.countDown(); } }, ui, 0, null, null);
    try { l.await(1500, java.util.concurrent.TimeUnit.MILLISECONDS); } catch (InterruptedException e) { return null; } return got[0] == null ? null : Hw.num(got[0], 0);
  }
  private static String value(Row r) { try { return r.read.get(); } catch (Throwable t) { Log.e("X300Home", "read " + r.name, t); return "нет данных"; } }

  private void load() {
    final int t = tab;
    bg.post(() -> {
      if (t != tab) return;   // passed by already
      List<Row> l; try { l = build(t); } catch (Throwable x) { Log.e("X300Home", "quick " + t, x); l = new ArrayList<>(); }
      final List<Row> r = l; ui.post(() -> { if (t != tab) return; rows = r; item = Math.min(item, rows.size() - 1); invalidate(); });
    });
  }
  private void work(final Work w, final boolean again) {
    if (pending > 2) return; pending++;   // a held arrow must not build a queue
    bg.post(() -> { try { w.run(); } catch (Throwable t) { Log.e("X300Home", "quick", t); } ui.post(() -> { pending--; if (again) load(); invalidate(); }); });
  }
  private void change(final Row r, final int d) {
    work(() -> { r.change.to(d); if (r.read != null) { r.value = value(r); Log.i("X300Home", "quick " + r.name + " = " + r.value); } }, tab == PICTURE && ("3D".equals(r.name) || "HDR".equals(r.name)));   // a picture mode has its own values
  }
  private void clean(final Work w) {
    note = T.t("Закрываю…"); invalidate(); final int[] was = {0};
    work(() -> { was[0] = Running.freeMb(getContext()); w.run(); SystemClock.sleep(1500); }, false);
    bg.post(() -> { final int got = Running.freeMb(getContext()) - was[0]; ui.post(() -> { if (tab == MEMORY) { load(); bg.post(() -> { note = T.t("Освобождено ") + Math.max(0, got) + T.t(" МБ") + ".  " + note; postInvalidate(); }); } }); });
  }
  private void launch(String pkg) {
    Context c = getContext(); Dial.opened(pkg); android.content.pm.PackageManager pm = c.getPackageManager(); Intent i = pm.getLeanbackLaunchIntentForPackage(pkg); if (i == null) i = pm.getLaunchIntentForPackage(pkg);
    close(); try { if (i != null) c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Throwable t) { Log.e("X300Home", "launch " + pkg, t); }
  }

  private void start(Intent i) { close(); try { getContext().startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Throwable t) { Log.e("X300Home", "quick " + i, t); } }
  /** The same as the button of the main screen. */
  private void open(int t) {
    Context c = getContext();
    if (t == HDMI || t == USB_C) start(new Intent("mstar.tvsetting.ui.intent.action.RootActivity").putExtra("inputSrc", t == HDMI ? Home.HDMI : Home.USB_C));
    else if (t == USB && Files.removable().isEmpty()) { note = T.t("Флешка не подключена"); load(); }
    else if (t == USB || t == FILES) start(new Intent(c, Files.class).putExtra("usb", t == USB));
    else if (t == CAST) start(new Intent(MIRROR));
    else if (t == WIFI) start(new Intent(c, Net.class));
    else if (t == BT) start(new Intent(c, Net.class).putExtra("bt", true));
    else if (t == SETTINGS) start(new Intent(c, Home.class).putExtra("set", -1));
  }

  // ---- remote control

  private void select(int t) { int d = t < tab ? -1 : 1; t = (t + TABS.length) % TABS.length; if (t == CAST && !cast) t += d; if (t == tab) return; if (!rows.isEmpty()) { old = rows; oldTab = tab; oldNote = note; } since = SystemClock.uptimeMillis(); postInvalidateDelayed(PATIENCE + 20); tab = t; tune = false; rows = new ArrayList<>(); note = ""; load(); }
  private boolean go(int k, boolean repeat) {
    int dx = k == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : k == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 0, dy = k == KeyEvent.KEYCODE_DPAD_DOWN ? 1 : k == KeyEvent.KEYCODE_DPAD_UP ? -1 : 0;
    if (dx == 0 && dy == 0) return false;
    if (item < 0) { if (dy != 0) select(tab + dy); else if (dx < 0 && !rows.isEmpty()) item = 0; }
    else if (dy != 0) item = Math.max(0, Math.min(rows.size() - 1, item + dy));
    else { Row r = rows.get(item); if (r.change == null || (r.press != null && dx > 0)) { if (dx > 0) item = -1; } else if (!(repeat && !r.bar)) change(r, dx); }
    return true;
  }
  private void act() { if (item < 0) { if (tab >= HDMI && !(tab == CAST && tune)) open(tab); else if (!rows.isEmpty()) item = 0; } else { Row r = rows.get(item); if (r.press != null) r.press.run(); else if (r.change != null) change(r, 1); } }
  @Override public boolean onKeyDown(int k, KeyEvent e) {
    AudioManager a = (AudioManager) getContext().getSystemService(Context.AUDIO_SERVICE); boolean first = e.getRepeatCount() == 0; wait_();
    if (k == KeyEvent.KEYCODE_VOLUME_UP || k == KeyEvent.KEYCODE_VOLUME_DOWN) a.adjustStreamVolume(AudioManager.STREAM_MUSIC, k == KeyEvent.KEYCODE_VOLUME_UP ? 1 : -1, AudioManager.FLAG_SHOW_UI);
    else if (k == KeyEvent.KEYCODE_VOLUME_MUTE) { if (first) a.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_TOGGLE_MUTE, AudioManager.FLAG_SHOW_UI); }
    else if (PowerMenu.ok(k) || k == KeyEvent.KEYCODE_BACK) { if (first) down = true; }
    else if (!go(k, !first)) return super.onKeyDown(k, e);
    invalidate(); return true;
  }
  // On release: otherwise the end of the press would reach the player below
  @Override public boolean onKeyUp(int k, KeyEvent e) {
    if (!down) return super.onKeyUp(k, e);
    if (k == KeyEvent.KEYCODE_BACK) { down = false; if (item >= 0) { item = -1; invalidate(); } else close(); } else if (PowerMenu.ok(k)) { down = false; act(); invalidate(); }
    return true;
  }
  /** Mouse or air remote: outside the panel closes it. */
  @Override public boolean onTouchEvent(MotionEvent e) {
    if (e.getAction() != MotionEvent.ACTION_UP) return true;
    float x = e.getX() * 1920 / getWidth(), y = e.getY() * 1080 / getHeight(); wait_();
    if (x < X) { close(); return true; }
    for (int i = 0; i < TABS.length; i++) { place(-1 - i); if (box.contains(x, y)) { item = -1; if (i == tab) act(); else select(i); invalidate(); return true; } }
    for (int i = 0; i < rows.size(); i++) { place(i); if (box.contains(x, y)) { item = i; Row r = rows.get(i); if (r.change != null && (r.press == null || x > box.right - 90)) change(r, r.press == null && x > box.centerX() + 60 ? 1 : -1); else act(); invalidate(); return true; } }
    return true;
  }

  // ---- drawing, for a 1920x1080 screen

  private static final int X = 1060, W = 700;
  private void place(int i) { if (i < 0) { int n = -1 - i, step = cast ? 80 : 87; if (!cast && n >= CAST) { if (n == CAST) { box.setEmpty(); return; } n--; } float y = 54 + n * step + (n < HDMI ? 0 : 15); box.set(X + W + 30, y, X + W + 114, y + step - 7); } else { int n_ = (waiting() ? old : rows).size(), step = n_ > 13 ? 56 : n_ > 12 ? 60 : n_ > 11 ? 66 : n_ > 10 ? 71 : 78; float y = 154 + i * step; box.set(X + 20, y, X + W - 20, y + step - 6); } }
  private void write(Canvas k, String s, float x, float y, float size, int color, float max) {
    s = T.t(s); text.setTextSize(size); text.setColor(color); if (max > 0) s = TextUtils.ellipsize(s, text, max, TextUtils.TruncateAt.END).toString(); k.drawText(s, x, y, text);
  }
  private float width(String s, float size) { text.setTextSize(size); return text.measureText(T.t(s)); }
  private void select(Canvas k, float round, boolean focus) { if (focus) { Home.frame(k, fill, box, round); return; } fill.setColor(0xFF34373A); k.drawRoundRect(box, round, round, fill); }
  @Override protected void onDraw(Canvas k) {
    final boolean wait = waiting(); final List<Row> rows = wait ? old : this.rows; final String note = wait ? oldNote : this.note;
    k.scale(getWidth() / 1920f, getHeight() / 1080f);
    box.set(X, 16, 1904, 1064);   // hides the stock panel completely: 1272-1896 x 624-1056
    fill.setColor(0xFF101112); k.drawRoundRect(box, 28, 28, fill);
    for (int i = 0; i < TABS.length; i++) {
      if (i == CAST && !cast) continue; place(-1 - i); boolean on = i == tab, f = on && item < 0; if (on) select(k, 16, f);
      pic.setAlpha(on ? 255 : 170); k.drawBitmap(icon[i], box.centerX() - 23, box.centerY() - 23, pic);
    }
    fill.setColor(0xFF34373A); k.drawRect(X + W + 4, 64, X + W + 6, 1016, fill); float line = cast ? 378 : 408; k.drawRect(X + W + 44, line, X + W + 100, line + 2, fill);
    write(k, TABS[wait ? oldTab : tab], X + 48, 118, 42, Home.LIGHT, W - 80);
    if (rows.isEmpty() && !wait) write(k, "Загружаю…", X + 48, 204, 30, Home.GREY, 0);
    for (int i = 0; i < rows.size(); i++) {
      Row r = rows.get(i); place(i); boolean on = i == item; int ink = Home.LIGHT; float y = box.centerY(), right = box.right - 28;
      if (on) select(k, 14, true); else if (r.mark) { fill.setColor(0xFF26282B); k.drawRoundRect(box, 14, 14, fill); }
      if (r.bar) {
        int v = Hw.num(r.value, r.min), zero = Math.max(0, r.min); float a = box.left + 290, b = right - 82, u = (b - a) / (r.max - r.min), p = a + (v - r.min) * u, z = a + (zero - r.min) * u;
        write(k, r.name, box.left + 28, y + 11, 31, ink, 250);
        fill.setColor(on ? 0xFF6A6D71 : 0xFF4A4C4F); tmp.set(a, y - 5, b, y + 5); k.drawRoundRect(tmp, 5, 5, fill);
        fill.setColor(ink); k.drawRect(Math.min(p, z), y - 5, Math.max(p, z), y + 5, fill); k.drawCircle(p, y, 13, fill);
        String s = r.min < 0 && v > 0 ? "+" + v * r.unit : "" + v * r.unit; write(k, s, right - width(s, 31), y + 11, 31, ink, 0);
      } else {
        String s = r.mark ? "✓" : on && r.change != null && r.press == null ? "‹  " + T.t(r.value) + "  ›" : on && r.press != null && r.change != null ? T.t(r.value) + "   ×" : r.value;
        float w = width(s, 31); write(k, r.name, box.left + 28, y + 11, 31, ink, box.width() - 80 - w); write(k, s, right - w, y + 11, 31, r.dim && !on ? Home.GREY : ink, 0);
      }
    }
    if (!note.isEmpty()) write(k, note, X + 48, 966, 27, Home.LIGHT, W - 80);
    Row r = item >= 0 && item < rows.size() ? rows.get(item) : null;
    write(k, r == null ? tab >= HDMI && !(tab == CAST && tune) ? "Вверх и вниз: раздел.  OK: открыть" : "Вверх и вниз: раздел.  OK или влево: войти" : tab == MEMORY && item > 0 ? r.change != null ? "OK: перейти.  Влево: закрыть" : "Сейчас работает.  OK: перейти" : r.press != null ? "OK: выбрать.  Вправо: к значкам" : "Влево и вправо: изменить.  Назад: к значкам", X + 48, 1010, 25, Home.GREY, W - 80);
  }
}
