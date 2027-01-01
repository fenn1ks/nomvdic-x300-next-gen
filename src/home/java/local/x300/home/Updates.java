package local.x300.home;

import android.app.Activity;
import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.*;
import android.text.*;
import android.util.Log;
import android.view.*;
import java.io.*;
import java.net.*;
import java.security.MessageDigest;
import java.util.*;
import org.json.*;

/**
 * New versions of the applications from the pages of their authors on GitHub. Asks the network only while the page is open.
 * The file is checked three times: SHA-256 published by GitHub, name of the package, the same signature as the installed application. Then the system installer asks the user.
 */
public class Updates extends Activity {
  private static final String TAG = "X300Home", API = "https://api.github.com/repos/"; private static final long FRESH = 600000;
  private static class App {
    final String pkg, name, about, path, tag, file; String have, news, url, sum, state = ""; long size; boolean bad; int part = -1; Drawable icon;
    /** path: page of the API; tag and file: patterns of the wanted release and of its file. */
    App(String p, String n, String a, String u, String t, String f) { pkg = p; name = n; about = a; path = u; tag = t; file = f; }
    boolean newer() { return url != null && (have == null || compare(news, have) > 0); }
  }
  /** The receiver of the phone screen needs settings that only the installer can make: until it is there, the installer is offered instead. */
  private static final String SETUP = "local.x300.setup", SCREEN = "local.x300.screen", SOUND = "local.x300.sound";
  // TV Bro 1.8.6 is the last one for Android 6. SmartTube publishes test versions in the same list, the usual ones end with "s".
  private static final App[] APPS = {
    new App("local.x300.home", "X300 Next Gen", "Этот экран, автор fenn1ks", "fenn1ks/nomvdic-x300-next-gen/releases/latest", ".*", "X300Home\\.apk"),
    new App(SOUND, "X300 Sound", "Пресеты звука и эквалайзер", "fenn1ks/nomvdic-x300-next-gen/releases/latest", ".*", "X300Sound-(\\d+(?:\\.\\d+)+)\\.apk"),
    new App(SETUP, "X300 Setup", "Добавит повтор экрана с телефона", "fenn1ks/nomvdic-x300-next-gen/releases/latest", ".*", "X300Setup\\.apk"),
    new App(SCREEN, "Повтор экрана", "Экран телефона на стене", "fenn1ks/nomvdic-x300-next-gen/releases/latest", ".*", "X300Screen-(\\d+(?:\\.\\d+)+)\\.apk"),
    new App("org.smarttube.stable", "SmartTube", "YouTube без рекламы", "yuliskov/SmartTube/releases?per_page=12", "\\d+\\.\\d+s", "(?i).*stable.*arm64-v8a\\.apk"),
    new App("top.rootu.lampa", "Lampa", "Фильмы и сериалы", "lampa-app/LAMPA/releases/latest", ".*", "app-lite-release\\.apk"),
    new App("top.rootu.dddplayer", "DDD Player", "Плеер для фильмов и файлов", "usmanec/dddplayer/releases/latest", ".*", "app-release\\.apk"),
    new App("com.justplus.player", "Just+ Player", "Запасной плеер", "just-plus-player/just-plus-player/releases/latest", ".*", "JustPlus\\.Player\\.apk"),
    new App("com.limelight", "Moonlight", "Игры с компьютера", "moonlight-stream/moonlight-android/releases/latest", ".*", "app-nonRoot-release\\.apk"),
    new App("org.jellyfin.androidtv", "Jellyfin", "Своя медиатека с компьютера", "jellyfin/jellyfin-androidtv/releases/latest", ".*", "jellyfin-androidtv-.*-release\\.apk"),
    // Kodi is not on GitHub: its own site gives a page with files and a checksum next to every file. Test versions have "_" in their names.
    new App("org.xbmc.kodi", "Kodi", "Фильмотека и плеер", "https://mirrors.kodi.tv/releases/android/arm64-v8a/", null, "href=\"(kodi-(\\d+(?:\\.\\d+)+)-[A-Za-z]+-arm64-v8a\\.apk)\""),
    new App("com.phlox.tvwebbrowser", "TV Bro", "Браузер для пульта", "truefedex/tv-bro/releases/tags/v1.8.6", ".*", "(?i)(?!.*gecko).*\\.apk"),
  };
  /** Updated here when they are installed, but never offered: two start together with the projector until the installer switches that off, the third is a spare player. */
  private static final Set<String> HEAVY = new HashSet<>(Arrays.asList("org.jellyfin.androidtv", "org.xbmc.kodi", "com.justplus.player"));
  private static volatile App[] list = APPS; private static long asked;
  private final Handler ui = new Handler(Looper.getMainLooper()); private Screen view; private volatile boolean checking, stop; private volatile App loading; private String msg = "";

  /** GitHub allows 60 questions an hour: the answers live in a file for 10 minutes, because the process does not. */
  private void keep() {
    try { JSONObject o = new JSONObject().put("time", SystemClock.elapsedRealtime()); for (App a : list) if (a.url != null) o.put(a.pkg, new JSONObject().put("news", a.news).put("url", a.url).put("sum", a.sum).put("size", a.size)); getSharedPreferences("updates", 0).edit().putString("last", o.toString()).apply(); } catch (JSONException e) { Log.w(TAG, "updates keep", e); }
  }
  private void recall() {
    try {
      JSONObject o = new JSONObject(getSharedPreferences("updates", 0).getString("last", "{}")); long t = o.optLong("time", 0), now = SystemClock.elapsedRealtime(); if (t == 0 || t > now || now - t > FRESH) return;
      for (App a : list) { JSONObject x = o.optJSONObject(a.pkg); if (x == null) return; a.news = x.getString("news"); a.url = x.getString("url"); a.sum = x.has("sum") ? x.getString("sum") : null; a.size = x.getLong("size"); } asked = t;
    } catch (JSONException e) { Log.w(TAG, "updates recall", e); }
  }
  @Override protected void onCreate(Bundle b) { super.onCreate(b); refresh(); recall(); view = new Screen(this); setContentView(view); view.requestFocus(); }
  @Override protected void onResume() {
    super.onResume(); ui.removeCallbacks(leave); refresh(); view.fit(); if (loading == null) file().delete(); view.invalidate();
    if (!checking && (asked == 0 || SystemClock.elapsedRealtime() - asked > FRESH)) check();
  }
  // This screen has its own process: when it closes, the memory of the network goes back at once and the home screen stays small.
  private final Runnable leave = () -> { if (loading == null) finish(); };
  @Override protected void onPause() { super.onPause(); ui.postDelayed(leave, 120000); }
  @Override protected void onDestroy() { stop = true; ui.removeCallbacks(leave); super.onDestroy(); if (isFinishing()) ui.postDelayed(() -> android.os.Process.killProcess(android.os.Process.myPid()), 700); }
  @Override public void onBackPressed() { if (loading != null) { stop = true; return; } super.onBackPressed(); }

  private static File file() { return new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "x300_update.apk"); }
  private void installed(App a) {
    try { a.have = getPackageManager().getPackageInfo(a.pkg, 0).versionName; a.icon = a.pkg.equals(SOUND) ? getDrawable(R.drawable.snd) : getPackageManager().getApplicationIcon(a.pkg); if (a.part < 0 && !a.newer()) a.state = ""; } catch (PackageManager.NameNotFoundException x) { a.have = null; a.icon = null; }
  }
  private void refresh() {
    List<App> l = new ArrayList<>(); for (App a : APPS) installed(a); boolean ready = false; for (App a : APPS) if (a.pkg.equals(SCREEN)) ready = a.have != null;
    for (App a : APPS) if (a.pkg.equals(SETUP) ? !ready : a.pkg.equals(SCREEN) ? ready : a.have != null || !HEAVY.contains(a.pkg)) l.add(a);
    for (App a : l) if (a.url == null) asked = 0; list = l.toArray(new App[0]);
  }
  /** Compares the numbers only: "32.99s" is 32 and 99. */
  static int compare(String a, String b) {
    String[] x = a.replaceAll("^\\D+", "").split("\\D+"), y = b.replaceAll("^\\D+", "").split("\\D+");
    for (int i = 0; i < Math.max(x.length, y.length); i++) { int p = i < x.length ? Hw.num(x[i], 0) : 0, q = i < y.length ? Hw.num(y[i], 0) : 0; if (p != q) return p - q; } return 0;
  }
  private static boolean setup(App a) { return a.pkg.equals(SETUP) && a.have != null; }
  private void show() { ui.post(() -> view.invalidate()); }
  private void say(String s) { ui.post(() -> { msg = s; view.invalidate(); }); }

  private static HttpURLConnection open(String u) throws IOException { HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection(); c.setConnectTimeout(12000); c.setReadTimeout(20000); c.setRequestProperty("User-Agent", "Android"); return c; }
  /** Android does not follow a redirect from https to http by itself, and the mirrors of Kodi may need that. The checksum protects the file. */
  private static HttpURLConnection follow(String u, boolean head) throws IOException {
    for (int i = 0; ; i++) {
      HttpURLConnection c = open(u); if (head) c.setRequestMethod("HEAD"); int r = c.getResponseCode(); String to = c.getHeaderField("Location"); if (r == 200) return c;
      URL was = c.getURL(); c.disconnect(); if (r / 100 != 3 || to == null || i == 5) throw new IOException("answer " + r); u = new URL(was, to).toString();
    }
  }
  private static String page(String u) throws IOException {
    HttpURLConnection c = follow(u, false); StringBuilder b = new StringBuilder(); try (Reader r = new InputStreamReader(c.getInputStream(), "UTF-8")) { char[] k = new char[8192]; for (int n; (n = r.read(k)) > 0; ) b.append(k, 0, n); } finally { c.disconnect(); } return b.toString();
  }
  /** The newest usual version from a page with files. */
  private static void site(App a) throws Exception {
    java.util.regex.Matcher m = java.util.regex.Pattern.compile(a.file).matcher(page(a.path)); String file = null, best = null; while (m.find()) if (best == null || compare(m.group(2), best) > 0) { file = m.group(1); best = m.group(2); }
    if (file == null) throw new IOException("no file"); String u = a.path + file, sum = page(u + ".sha256").trim().split("\\s+")[0]; if (!sum.matches("[0-9a-fA-F]{64}")) throw new IOException("no checksum");
    HttpURLConnection c = follow(u, true); long size = c.getContentLength(); c.disconnect(); if (size <= 0) throw new IOException("no size"); a.size = size; a.sum = sum; a.news = best; a.url = u;
  }
  private void check() {
    checking = true; say("Проверяю…");
    new Thread(() -> {
      last = null; int fail = 0; for (int i = 0; i < 20 && !ClockGuard.mark() && !isDestroyed(); i++) { ClockGuard.watch(this); SystemClock.sleep(1000); }
      for (App a : list) { if (isDestroyed()) break; try { ask(a); } catch (Throwable t) { fail++; Log.w(TAG, "updates " + a.name + ": " + t); } show(); }
      checking = false; if (fail == 0) { asked = SystemClock.elapsedRealtime(); keep(); } say(fail == 0 ? "" : fail == list.length ? "Нет связи с сервером. Проверьте интернет" : "Проверено не всё, откройте экран ещё раз");
    }).start();
  }
  private static String last, said;   // several files of one release: one question
  private static void ask(App a) throws Exception {
    if (a.path.startsWith("https://")) { site(a); return; }
    HttpURLConnection c = a.path.equals(last) ? null : open(API + a.path); StringBuilder b = new StringBuilder();
    if (c != null) try { if (c.getResponseCode() == 404 && a == APPS[0]) return; if (c.getResponseCode() != 200) throw new IOException("answer " + c.getResponseCode()); try (Reader r = new InputStreamReader(c.getInputStream(), "UTF-8")) { char[] k = new char[8192]; for (int n; (n = r.read(k)) > 0; ) b.append(k, 0, n); } } finally { c.disconnect(); }
    if (c != null) { said = b.toString(); last = a.path; } String s = said; JSONArray l = s.startsWith("[") ? new JSONArray(s) : new JSONArray().put(new JSONObject(s));
    for (int i = 0; i < l.length(); i++) {
      JSONObject r = l.getJSONObject(i); String t = r.getString("tag_name"); if (!t.matches(a.tag)) continue; JSONArray f = r.getJSONArray("assets");
      for (int k = 0; k < f.length(); k++) { JSONObject o = f.getJSONObject(k); if (!o.getString("name").matches(a.file)) continue; java.util.regex.Matcher v = java.util.regex.Pattern.compile(a.file).matcher(o.getString("name")); a.news = v.matches() && v.groupCount() > 0 ? v.group(1).replace('_', '.') : t.replaceAll("^[^0-9]+|s$", ""); a.size = o.getLong("size"); String d = o.optString("digest", ""); a.sum = d.startsWith("sha256:") ? d.substring(7) : null; a.url = o.getString("browser_download_url"); return; }
    }
    throw new IOException("no file");
  }

  private void load(final App a) {
    loading = a; stop = false; a.part = 0; a.state = ""; msg = ""; view.invalidate();
    new Thread(() -> {
      String bad = null; boolean ok = false; File f = file();
      try { fetch(a, f); if (!stop) { a.state = "Проверяю файл…"; show(); bad = wrong(a, f); ok = bad == null; } }
      catch (Throwable t) { Log.e(TAG, "update " + a.name, t); bad = f.getParentFile().getUsableSpace() < a.size * 4 ? "Мало места" : "Не скачалось"; }
      if (ok) { a.state = "Освобождаю память…"; show(); try { Running.closeAll(this, Running.list(this)); } catch (Throwable t) { Log.e(TAG, "update memory", t); } }
      final boolean go = ok && !stop; if (!go) f.delete(); a.state = bad == null ? "" : bad; a.part = -1; loading = null;
      ui.post(() -> { view.invalidate(); if (go && !isDestroyed()) try { startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(Uri.fromFile(f), "application/vnd.android.package-archive")); } catch (Throwable t) { Log.e(TAG, "installer", t); say("Экран не открылся"); } });
    }).start();
  }
  private void fetch(App a, File f) throws Exception {
    f.getParentFile().mkdirs(); MessageDigest h = MessageDigest.getInstance("SHA-256"); HttpURLConnection c = follow(a.url, false); long got = 0;
    try (InputStream in = c.getInputStream(); OutputStream out = new FileOutputStream(f)) {
      byte[] b = new byte[65536]; for (int n; !stop && (n = in.read(b)) > 0; ) { out.write(b, 0, n); h.update(b, 0, n); got += n; int p = (int) (got * 100 / Math.max(1, a.size)); if (p != a.part) { a.part = p; show(); } }
    } finally { c.disconnect(); }
    if (stop) return; StringBuilder s = new StringBuilder(); for (byte x : h.digest()) s.append(String.format("%02x", x)); Log.i(TAG, "update " + a.name + " " + a.news + " " + got + " " + s);
    if (got != a.size || (a.sum != null && !a.sum.equalsIgnoreCase(s.toString()))) throw new IOException("damaged file");
  }
  /** null = the file may be installed. */
  private String wrong(App a, File f) {
    PackageManager m = getPackageManager(); PackageInfo n = m.getPackageArchiveInfo(f.getPath(), PackageManager.GET_SIGNATURES);
    if (n == null) { a.bad = true; return "Не подходит для Android 6"; } if (!a.pkg.equals(n.packageName)) return "Чужой файл, не ставлю";
    try { Signature[] was = m.getPackageInfo(a.pkg, PackageManager.GET_SIGNATURES).signatures; if (n.signatures == null || !new HashSet<>(Arrays.asList(was)).equals(new HashSet<>(Arrays.asList(n.signatures)))) return "Чужая подпись, не ставлю"; } catch (PackageManager.NameNotFoundException x) { /* first installation */ }
    return null;
  }

  // ---- drawing, for a 1920x1080 screen

  private class Screen extends View {
    int sel; boolean down; final RectF box = new RectF(); final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG); final TextPaint text = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    Screen(Context c) { super(c); setFocusable(true); setFocusableInTouchMode(true); text.setTypeface(Typeface.create("sans-serif-medium", 0)); }
    void write(Canvas k, String s, float x, float y, float size, int color, float max) { s = T.t(s); text.setTextSize(size); text.setColor(color); if (max > 0) s = TextUtils.ellipsize(s, text, max, TextUtils.TruncateAt.END).toString(); k.drawText(s, x, y, text); }
    float width(String s, float size) { text.setTextSize(size); return text.measureText(T.t(s)); }
    void fit() { sel = Math.min(sel, list.length - 1); }
    void place(int i) { float s = Math.min(108, 864f / list.length), y = 150 + i * s; box.set(96, y, 1824, y + s - 8); }
    @Override protected void onDraw(Canvas k) {
      k.drawColor(0xFF060607); k.scale(getWidth() / 1920f, getHeight() / 1080f); write(k, "Обновления", 96, 112, 52, Home.LIGHT, 0); if (!msg.isEmpty()) write(k, msg, 480, 110, 32, Home.LIGHT, 1340);
      for (int i = 0; i < list.length; i++) {
        App a = list[i]; place(i); boolean f = i == sel; int ink = Home.LIGHT, soft = f ? Home.SOFT : Home.GREY; fill.setColor(f ? 0xFF34373A : Home.DARK); k.drawRoundRect(box, 18, 18, fill);
        if (a.part >= 0) { fill.setColor(f ? 0xFF50545A : 0xFF2C2F32); k.save(); k.clipRect(box.left, box.top, box.left + box.width() * a.part / 100, box.bottom); k.drawRoundRect(box, 18, 18, fill); k.restore(); }
        if (f) Home.edge(k, fill, box, 18);
        boolean tight = box.height() < 90; float y = box.centerY() - 50, name = tight ? y + 44 : y + 45, about = tight ? y + 75 : y + 83; int in = tight ? 17 : 10; if (a.icon != null) { a.icon.setBounds(114 + in, (int) y + in, 214 - in, (int) y + 100 - in); a.icon.draw(k); } else { fill.setColor(0xFF26282B); k.drawRoundRect(114 + in, y + in, 214 - in, y + 100 - in, 16, 16, fill); String c = a.name.substring(0, 1); write(k, c, 164 - width(c, 40) / 2, y + 64, 40, ink, 0); }
        write(k, a.name, 240, name, tight ? 32 : 36, ink, 0); write(k, a.about, 240, about, tight ? 24 : 27, soft, 760);
        String top, low; boolean call = false;
        if (a.part >= 0) { top = a.state.isEmpty() ? T.t("Скачиваю ") + a.part + "%" : a.state; low = "Назад: отменить"; }
        else if (!a.state.isEmpty()) { top = a.state; low = a.have == null ? "не установлено" : T.t("Стоит ") + a.have; }
        else if (a.newer()) { call = true; top = T.t(a.have == null ? "Установить " : "Обновить до ") + a.news; low = (a.have == null ? T.t("не установлено") : T.t("Стоит ") + a.have) + ",  " + (a.size + 524288 >> 20) + T.t(" МБ"); }
        else if (setup(a)) { call = true; top = "Открыть"; low = "нажмите в нём «Установить»"; }
        else { top = a.have == null ? "не установлено" : T.t("Стоит ") + a.have; low = a.url != null ? "Последняя версия" : checking ? "Проверяю…" : "Не проверено"; }
        float big = tight ? 29 : 32, little = tight ? 24 : 27; write(k, top, 1788 - width(top, big), name, big, call || a.part >= 0 ? ink : soft, 0); write(k, low, 1788 - width(low, little), about, little, soft, 0);
      }
      App a = list[sel]; write(k, loading != null ? "Назад: отменить" : a.newer() && !a.bad ? "OK: скачать и установить.  Назад: настройки" : setup(a) ? "OK: открыть.  Назад: настройки" : "OK: проверить ещё раз.  Назад: настройки", 96, 1040, 26, Home.GREY, 0);
    }
    void ok() { App a = list[sel]; if (loading != null) return; if (a.newer() && !a.bad) load(a); else if (setup(a)) startActivity(getPackageManager().getLaunchIntentForPackage(a.pkg)); else if (!checking) check(); }
    @Override public boolean onKeyDown(int k, KeyEvent e) {
      if (PowerMenu.ok(k)) { if (e.getRepeatCount() == 0) down = true; return true; } int d = k == KeyEvent.KEYCODE_DPAD_DOWN ? 1 : k == KeyEvent.KEYCODE_DPAD_UP ? -1 : 0; if (d == 0) return super.onKeyDown(k, e);
      sel = Math.max(0, Math.min(list.length - 1, sel + d)); invalidate(); return true;
    }
    @Override public boolean onKeyUp(int k, KeyEvent e) { if (!PowerMenu.ok(k)) return super.onKeyUp(k, e); if (down) { down = false; ok(); invalidate(); } return true; }
    @Override public boolean onTouchEvent(MotionEvent e) { if (e.getAction() != MotionEvent.ACTION_UP) return true; float x = e.getX() * 1920 / getWidth(), y = e.getY() * 1080 / getHeight(); for (int i = 0; i < list.length; i++) { place(i); if (box.contains(x, y)) { sel = i; ok(); invalidate(); } } return true; }
  }
}