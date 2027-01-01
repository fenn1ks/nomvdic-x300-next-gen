package local.x300.setup;

import android.content.*;
import android.content.pm.PackageManager;
import android.os.*;
import android.util.Log;
import java.io.*;
import java.net.SocketTimeoutException;
import java.util.*;

/** The installation itself: a list of steps, done one after another. Lives apart from the screen, so that nothing breaks when the screen is left. */
final class Work {
  static final int WAIT = 0, RUN = 1, OK = 2, SKIP = 3, FAIL = 4;
  static final class Step { final String id, name; volatile int state; volatile String note = ""; Step(String i, String n) { id = i; name = n; } }
  static volatile List<Step> steps = new ArrayList<>(); static volatile boolean busy, done, undo, good, danger;
  private static volatile Adb adb; private static final String TUBE = "org.smarttube.stable", JELLY = "org.jellyfin.androidtv", LAMPA = "top.rootu.lampa";

  static String t(String en, String uk, String ru) { return "uk".equals(lang) ? uk : "ru".equals(lang) ? ru : en; }
  static final String[][] LANGS = {{"en", "English", "en-US"}, {"uk", "Українська", "uk-UA"}, {"ru", "Русский", "ru-RU"}};
  static String lang = "en"; static boolean picked;   // picked: the user pressed a language, so the projector gets it too
  /** English at first. When the new home screen is already there, the language of the projector. */
  static void language(Context c) {
    String s = c.getSharedPreferences("setup", 0).getString("lang", null); if (s != null) { lang = s; picked = true; } else if (!picked) lang = has(c, "local.x300.home") ? Locale.getDefault().getLanguage() : "en";
  }
  static void pick(Context c, String l) { lang = l; picked = true; c.getSharedPreferences("setup", 0).edit().putString("lang", l).apply(); }
  static boolean has(Context c, String pkg) { try { c.getPackageManager().getPackageInfo(pkg, 0); return true; } catch (PackageManager.NameNotFoundException x) { return false; } }

  static void install(Context c, boolean system, Collection<Net.App> apps, boolean look) {
    List<Step> l = new ArrayList<>(); l.add(new Step("link", t("Access to the projector", "Доступ до проєктора", "Доступ к проектору"))); l.add(new Step("home", t("New home screen", "Новий головний екран", "Новый главный экран"))); l.add(new Step("mirror", t("Screen mirroring from a phone", "Показ екрана з телефона", "Повтор экрана с телефона")));
    if (picked && !lang.equals(Locale.getDefault().getLanguage())) for (String[] g : LANGS) if (g[0].equals(lang)) l.add(new Step("lang " + g[2], t("Language of the projector: ", "Мова проєктора: ", "Язык проектора: ") + g[1]));
    if (system) {
      l.add(new Step("certs", t("Fresh certificates", "Свіжі сертифікати", "Свежие сертификаты"))); l.add(new Step("zram", t("Compressed memory", "Стиснена пам’ять", "Сжатая память"))); l.add(new Step("eshare", t("Old EShare off", "Старий EShare вимкнено", "Старый EShare выключен")));
      l.add(new Step("webview", "WebView 96"));
    }
    for (Net.App a : apps) l.add(new Step(a.pkg, a.name));
    boolean work = has(c, TUBE) || has(c, JELLY); for (Net.App a : apps) work |= a.pkg.equals(TUBE) || a.pkg.equals(JELLY); if (work) l.add(new Step("quiet", t("Applications do not start by themselves", "Програми не запускаються самі", "Программы не запускаются сами")));
    boolean tube = has(c, TUBE); for (Net.App a : apps) tube |= a.pkg.equals(TUBE); if (tube) l.add(new Step("dial", t("YouTube from a phone", "YouTube з телефона", "YouTube с телефона")));
    boolean lampa = has(c, LAMPA); for (Net.App a : apps) lampa |= a.pkg.equals(LAMPA); if (lampa) l.add(new Step("lampa", t("Lampa: light mode, DDD Player", "Lampa: полегшений режим, DDD Player", "Lampa: облегчённый режим, DDD Player")));
    if (look) l.add(new Step("look", t("Look of the system windows", "Вигляд системних вікон", "Вид системных окон"))); start(c, l, false);
  }
  static void remove(Context c) {
    List<Step> l = new ArrayList<>(); l.add(new Step("link", t("Access to the projector", "Доступ до проєктора", "Доступ к проектору")));
    l.add(new Step("undo", t("Return the stock home screen and system files", "Повернути заводський екран і системні файли", "Вернуть заводской экран и системные файлы"))); start(c, l, true);
  }
  private static void start(Context x, List<Step> l, boolean back) {
    if (busy) return; busy = true; done = false; danger = false; undo = back; steps = l; Context c = x.getApplicationContext(); c.startService(new Intent(c, Keep.class));
    new Thread(() -> {
      boolean all = true;
      for (Step s : l) {
        s.state = RUN; try { one(c, s); } catch (Throwable e) { Log.e("X300Setup", s.id, e); s.state = FAIL; s.note = why(e); }
        if (s.state == FAIL) { all = false; if (s.id.equals("link") || s.id.equals("home")) break; }
      }
      try { if (adb != null) adb.shell("sh " + dir(c) + "/setup.sh bye", null); } catch (Throwable e) { Log.e("X300Setup", "bye", e); }
      // the projector may serve one connection only and a computer may want it
      close(); wipe(dir(c)); good = all; busy = false; done = true; c.stopService(new Intent(c, Keep.class));
    }).start();
  }
  private static String why(Throwable e) {
    if (e instanceof java.net.UnknownHostException) return t("no internet", "немає інтернету", "нет интернета"); String m = e.getMessage(); return m == null ? e.getClass().getSimpleName() : m;
  }
  private static File dir(Context c) { return new File(c.getFilesDir(), "x300"); }

  private static void one(Context c, Step s) throws Exception {
    File d = dir(c); Net.Part p = v -> s.note = t("downloading ", "завантаження ", "скачиваю ") + v + "%";
    if (s.id.equals("link")) { link(c, s); return; }
    if (s.id.equals("webview")) {
      if (!answer(s, "webview").equals("NEED")) return; clock(s); Net.webview(d, p); s.note = t("replacing, do not switch off", "заміна, не вимикайте", "заменяю, не выключайте"); answer(s, "webview files"); return;
    }
    for (Net.App a : Net.APPS) if (a.pkg.equals(s.id)) {
      if (has(c, a.pkg)) { s.state = OK; s.note = t("already there", "вже є", "уже есть"); return; }
      clock(s); File f = new File(d, a.pkg + ".apk"); try { Net.app(a, f, p); s.note = t("installing", "встановлення", "устанавливаю"); answer(s, "app " + f); } finally { f.delete(); } return;
    }
    if (s.id.equals("dial")) { if (!has(c, TUBE)) { s.state = SKIP; s.note = t("no SmartTube", "немає SmartTube", "нет SmartTube"); return; } clock(s); }
    answer(s, s.id); if (s.id.startsWith("lang ") && s.state == OK) c.getSharedPreferences("setup", 0).edit().remove("lang").apply();   // later the language is changed in the settings, another installation must not return it
    if (s.id.equals("lampa") && s.state == SKIP) s.note = !has(c, LAMPA) ? t("no Lampa", "немає Lampa", "нет Lampa") : s.note.contains("WebView") ? t("needs the new WebView", "потрібен новий WebView", "нужен новый WebView") : s.note.startsWith("close") ? t("close Lampa and install again", "закрийте Lampa і встановіть ще раз", "закройте Lampa и установите ещё раз") : t("turn it on in Lampa", "увімкніть у самій Lampa", "включите в самой Lampa");
  }
  /** Runs one step of setup.sh and reads its last line. */
  private static String answer(Step s, String cmd) throws IOException {
    String r = adb.shell("sh " + root + "/setup.sh " + cmd + " 2>&1", v -> Log.i("X300Setup", cmd + ": " + v)); if (r.equals("NEED")) return r;
    s.state = r.startsWith("OK") ? OK : r.startsWith("SKIP") ? SKIP : FAIL; s.note = r.replaceFirst("^(OK|SKIP|FAIL) ?", ""); if (r.contains("NOT restart") || s.id.equals("undo") && s.state == FAIL) danger = true;
    if (s.state == OK) s.note = s.note.contains("after a restart") ? t("after the restart", "після перезавантаження", "после перезагрузки") : ""; return r;
  }
  private static String root;
  private static void link(Context c, Step s) throws Exception {
    root = dir(c).getPath(); wipe(dir(c)); unpack(c, "x300", dir(c)); close();
    try { adb = new Adb(() -> s.note = t("allow debugging if Android asks", "дозвольте налагодження, якщо Android запитає", "разрешите отладку, если Android спросит")); }
    catch (SocketTimeoutException e) { throw new IOException(t("busy or not allowed: disconnect the computer or restart the projector", "зайнято або не дозволено: від’єднайте комп’ютер чи перезавантажте проєктор", "занято или не разрешено: отключите компьютер или перезагрузите проектор")); }
    catch (java.net.ConnectException e) { throw new IOException(t("debugging is off", "налагодження вимкнено", "отладка выключена")); }
    answer(s, "check"); Net.trust(new File(dir(c), "certs"));
  }
  /** With the date of the factory (2019 or 2021) no site is trusted. */
  private static void clock(Step s) throws Exception {
    for (int i = 0; i < 5 && bad(); i++) { s.note = t("setting the clock", "встановлення годинника", "ставлю часы"); adb.shell("sh " + root + "/setup.sh clock", null); for (int k = 0; k < 8 && bad(); k++) SystemClock.sleep(1000); }
    if (bad()) throw new IOException(t("the date is wrong, set it in the settings", "неправильна дата, виправте її в налаштуваннях", "неверная дата, исправьте её в настройках"));
  }
  private static boolean bad() { return System.currentTimeMillis() < 1798300000000L; }   // 26 December 2026

  private static void unpack(Context c, String from, File to) throws IOException {
    String[] l = c.getAssets().list(from); if (l.length == 0) { try (InputStream in = c.getAssets().open(from); OutputStream out = new FileOutputStream(to)) { Net.copy(in, out); } return; }
    to.mkdirs(); for (String n : l) unpack(c, from + "/" + n, new File(to, n));
  }
  private static void wipe(File f) { File[] l = f.listFiles(); if (l != null) for (File x : l) wipe(x); f.delete(); }
  static void restart() { new Thread(() -> { try (Adb a = new Adb(() -> { })) { a.shell("grep -v ' X300Setup$' /data/misc/adb/adb_keys > /data/local/tmp/x300_keys; busybox cat /data/local/tmp/x300_keys > /data/misc/adb/adb_keys; rm /data/local/tmp/x300_keys; sync; reboot", null); } catch (Throwable e) { Log.e("X300Setup", "restart", e); } }).start(); }
  static void close() { Adb a = adb; adb = null; if (a != null) a.close(); }

  /** Tells Android that this work must not be stopped when memory is short. */
  public static class Keep extends android.app.Service {
    @Override public IBinder onBind(Intent i) { return null; }
    @Override public int onStartCommand(Intent i, int f, int id) { startForeground(1, new android.app.Notification.Builder(this).setSmallIcon(R.drawable.app).setContentTitle("X300 Next Gen").build()); return START_NOT_STICKY; }
  }
}
