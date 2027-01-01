package local.x300.setup;

import android.app.Activity;
import android.content.*;
import android.content.res.ColorStateList;
import android.graphics.drawable.*;
import android.net.*;
import android.os.*;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.*;
import android.widget.*;
import java.net.Inet4Address;
import java.util.*;

/** The screen of the installer. Three views: how to turn on debugging, what to install, how it goes. */
public class Main extends Activity {
  private static final int LIGHT = 0xFFF1EEE6, GREY = 0xFFA9A69F, GREEN = 0xFF9BE3A8, RED = 0xFFFFA59B, INK = 0xFF121212;
  private final Handler ui = new Handler(Looper.getMainLooper()); private final Runnable tick = new Runnable() { public void run() { show(); ui.postDelayed(this, 500); } };
  private LinearLayout box; private TextView state; private String now = ""; private boolean system = true, look = true, sure; private final Set<Net.App> apps = new LinkedHashSet<>(Arrays.asList(Net.APPS));
  private static String t(String en, String uk, String ru) { return Work.t(en, uk, ru); }

  @Override protected void onCreate(Bundle b) {
    super.onCreate(b); Work.language(this); if (Work.has(this, "local.x300.home")) apps.clear(); for (Net.App a : Net.APPS) if (a.pkg.equals(Net.EXTRA)) apps.remove(a);   /* an update: nothing extra unless the user asks */ getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    box = new LinearLayout(this); box.setOrientation(LinearLayout.VERTICAL); box.setPadding(96, 48, 96, 32); box.setBackgroundColor(0xFF060607); setContentView(box);
  }
  @Override protected void onResume() { super.onResume(); watch(false); tick.run(); }
  @Override protected void onPause() { ui.removeCallbacks(tick); super.onPause(); }
  @Override protected void onDestroy() { watch(false); if (!Work.busy) Work.close(); super.onDestroy(); }
  @Override public void onBackPressed() { if (Work.busy) return; if (Work.done) { Work.done = false; Work.close(); return; } super.onBackPressed(); }

  private boolean adb() { return Settings.Global.getInt(getContentResolver(), Settings.Global.ADB_ENABLED, 0) == 1; }
  /** Draws another view only when it is time for it, otherwise just refreshes the texts. */
  private void show() {
    String want = Work.busy ? "run" : Work.done ? "end" : adb() ? "choose" : "debug";
    if (!want.equals(now)) { now = want; sure = false; box.removeAllViews(); add(text("X300 Next Gen", 48, LIGHT), 0); state = text("", 28, GREY); add(state, 14); if (want.equals("debug")) debug(); else if (want.equals("choose")) choose(); else steps(); }
    if (want.equals("debug") || want.equals("choose")) {
      String a = address(); boolean on = adb(); state.setTextColor(on && a != null ? GREEN : 0xFFFF5B4F);
      state.setText(t("Debugging: ", "Налагодження: ", "Отладка: ") + (on ? t("ON", "УВІМКНЕНО", "ВКЛЮЧЕНА") : t("OFF", "ВИМКНЕНО", "ВЫКЛЮЧЕНА")) + "     " + (a == null ? t("no network, connect to Wi-Fi", "немає мережі, під’єднайтеся до Wi-Fi", "нет сети, подключитесь к Wi-Fi") : !on ? "" : t("address for a computer: ", "адреса для комп’ютера: ", "адрес для компьютера: ") + a));
    } else progress();
  }

  private void languages() {
    LinearLayout row = new LinearLayout(this); add(row, 16); boolean first = true;
    for (String[] g : Work.LANGS) {
      TextView v = button(row, (g[0].equals(Work.lang) ? "●  " : "○  ") + g[1], () -> { Work.pick(this, g[0]); now = ""; show(); View f = box.findViewWithTag(g[0]); if (f != null) f.requestFocus(); });
      v.setTag(g[0]); v.setTextSize(TypedValue.COMPLEX_UNIT_PX, 28); v.setPadding(24, 14, 24, 14); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1); if (!first) p.leftMargin = 12; v.setLayoutParams(p); first = false;
    }
  }
  private void debug() {
    languages();
    note(t("One switch has to be turned on first: debugging (ADB). Without it Android does not let anyone replace the home screen.", "Спершу треба ввімкнути один перемикач: налагодження (ADB). Без нього Android не дає замінити головний екран.", "Сначала нужно включить один переключатель: отладку (ADB). Без него Android не даёт заменить главный экран."));
    View first = button(box, t("Open the switch", "Відкрити перемикач", "Открыть переключатель"), () -> { watch(true); open(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS); });
    add(text(t("There, press OK three times:\n1.  second line: Debugging\n2.  first line: USB debugging\n3.  On", "Там натисніть OK тричі:\n1.  другий рядок: «Налагодження»\n2.  перший рядок: «Налагодження USB»\n3.  «Увімк.»", "Там нажмите OK три раза:\n1.  вторая строка: «Отладка»\n2.  первая строка: «Отладка USB»\n3.  «Вкл»"), 32, LIGHT), 28);
    note(t("The installer comes back by itself as soon as debugging is on.", "Щойно налагодження ввімкнеться, встановлювач повернеться сам.", "Как только отладка включится, установщик вернётся сам.")); first.requestFocus();
  }
  /** Waits for the switch while the settings are on the screen, then shows this screen again. */
  private android.database.ContentObserver eye;
  private void watch(boolean on) {
    if (eye != null) { getContentResolver().unregisterContentObserver(eye); eye = null; } if (!on) return;
    eye = new android.database.ContentObserver(ui) { @Override public void onChange(boolean self) {
      if (!adb() || eye == null) return; watch(false); startActivity(new Intent(Main.this, Main.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT));
    } };
    getContentResolver().registerContentObserver(Settings.Global.getUriFor(Settings.Global.ADB_ENABLED), false, eye);
  }
  private void open(String a) { try { startActivity(new Intent(a)); } catch (Exception e) { Toast.makeText(this, t("This screen did not open", "Цей екран не відкрився", "Этот экран не открылся"), Toast.LENGTH_LONG).show(); } }

  private void choose() {
    languages();
    note(t("Unofficial, at your own risk. Keep the projector on mains power. OK turns an item on or off.", "Неофіційно, на власний ризик. Тримайте проєктор увімкненим у розетку. OK вмикає або вимикає пункт.", "Неофициально, на свой риск. Держите проектор включённым в розетку. OK включает или выключает пункт."));
    TextView[] s = new TextView[2];
    s[0] = button(box, "", () -> { system = !system; s[0].setText(mark(system) + sys()); }); s[0].setText(mark(system) + sys());
    s[1] = button(box, "", () -> { look = !look; s[1].setText(mark(look) + win()); }); s[1].setText(mark(look) + win());
    LinearLayout row = null; int i = 0;
    for (Net.App a : Net.APPS) {
      if (i++ == 0) { row = new LinearLayout(this); add(row, 12); }
      TextView[] v = new TextView[1]; v[0] = button(row, "", () -> { if (Work.has(this, a.pkg)) return; if (!apps.remove(a)) apps.add(a); v[0].setText(mark(apps.contains(a)) + a.name + tip(a)); });
      boolean has = Work.has(this, a.pkg); v[0].setText(has ? a.name + t("\nalready there", "\nвже є", "\nуже есть") : mark(apps.contains(a)) + a.name + tip(a)); if (Net.MAIN.contains(a.pkg)) outline(v[0]); v[0].setPadding(14, 18, 14, 18); v[0].setGravity(android.view.Gravity.CENTER); v[0].setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, 27); v[0].setMinLines(2); v[0].setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1)); if (i != 1) ((LinearLayout.LayoutParams) v[0].getLayoutParams()).leftMargin = 12;
    }
    add(text(t("Green frame: part of the system, recommended. SmartTube plays YouTube, also from a phone. DDD Player opens films from Lampa and Files. It suits this projector best: it plays AC3, E-AC3 and DTS sound and gets the whole list of episodes from Lampa. Just+ Player is there if you do not like it. Lampa is a film catalogue, TV Bro is the browser. Without SmartTube, YouTube from a phone does not work.",
      "Зелена рамка: частина системи, рекомендуємо. SmartTube показує YouTube, зокрема з телефона. DDD Player відкриває фільми з Lampa та «Файлів». Він найкраще підходить цьому проєктору: відтворює звук AC3, E-AC3 і DTS та отримує з Lampa весь список серій. Just+ Player: заміна, якщо DDD не сподобається. Lampa: каталог фільмів, TV Bro: браузер. Без SmartTube не працює YouTube з телефона.",
      "Зелёная рамка: часть системы, рекомендуем. SmartTube показывает YouTube, в том числе с телефона. DDD Player открывает фильмы из Lampa и «Файлов». Он лучше всего подходит этому проектору: играет звук AC3, E-AC3 и DTS и получает из Lampa весь список серий. Just+ Player: замена, если DDD не понравится. Lampa: каталог фильмов, TV Bro: браузер. Без SmartTube не работает YouTube с телефона."), 24, GREEN), 12);
    add(text(t("Chrome can be installed separately, we may not include it. The last version for this projector (Android 6): ", "Chrome можна встановити окремо, додати його сюди ми не маємо права. Остання версія для цього проєктора (Android 6): ", "Chrome можно поставить отдельно, включить его сюда мы не имеем права. Последняя версия для этого проектора (Android 6): ") + "106.0.5249.126.", 24, GREY), 8);
    View go = button(box, t("INSTALL", "ВСТАНОВИТИ", "УСТАНОВИТЬ"), () -> { List<Net.App> l = new ArrayList<>(); for (Net.App a : Net.APPS) if (apps.contains(a) && !Work.has(this, a.pkg)) l.add(a); Work.install(this, system, l, look); show(); });
    TextView[] u = new TextView[1];
    u[0] = button(box, t("Remove everything and return the stock screen", "Видалити все й повернути заводський екран", "Удалить всё и вернуть заводской экран"), () -> { if (sure) { Work.remove(this); show(); } else { sure = true; u[0].setText(t("Press OK again to remove", "Натисніть OK ще раз, щоб видалити", "Нажмите OK ещё раз, чтобы удалить")); } });
    note(t("Applications are downloaded from the official pages of their authors. Stock files are kept, so everything can be returned.", "Застосунки завантажуються з офіційних сторінок авторів. Заводські файли зберігаються, тож усе можна повернути.", "Приложения скачиваются с официальных страниц авторов. Заводские файлы сохраняются, всё можно вернуть.")); go.requestFocus();
  }
  private static String tip(Net.App a) { return Net.MAIN.contains(a.pkg) ? t("\nrecommended", "\nрадимо", "\nрекомендуем") : ""; }
  private static void outline(View v) {
    StateListDrawable d = new StateListDrawable(); int[][] s = {{android.R.attr.state_focused}, {}};
    for (int i = 0; i < 2; i++) { GradientDrawable g = (GradientDrawable) plate(i == 0 ? LIGHT : 0xFF132019); g.setStroke(3, GREEN); d.addState(s[i], g); } v.setBackground(d);
  }
  private static String mark(boolean on) { return on ? "☑  " : "☐  "; }
  private static String sys() { return t("Fresh certificates, WebView and memory (recommended, up to 90 MB)", "Свіжі сертифікати, WebView і пам’ять (рекомендовано, до 90 МБ)", "Свежие сертификаты, WebView и память (рекомендуется, до 90 МБ)"); }
  private static String win() { return t("Volume bar, install window, \"no signal\" plate", "Шкала гучності, вікно встановлення, «Немає сигналу»", "Шкала громкости, окно установки, «Нет сигнала»"); }

  private TextView[] lines;
  private void steps() {
    List<Work.Step> l = Work.steps; lines = new TextView[l.size()]; boolean many = l.size() > 10; for (int i = 0; i < lines.length; i++) add(lines[i] = text("", many ? 24 : 30, LIGHT), many ? 5 : 12); if (!Work.done) return;
    LinearLayout row = new LinearLayout(this); add(row, 12);   // side by side: a full installation has up to 19 lines above
    TextView first = null; if (!Work.danger && l.get(1).state == Work.OK) { first = button(row, t("Restart the projector", "Перезавантажити проєктор", "Перезагрузить проектор"), Work::restart); first.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 2)); }
    TextView back = button(row, t("Back", "Назад", "Назад"), this::onBackPressed); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1); if (first != null) p.leftMargin = 12; back.setLayoutParams(p); (first == null ? back : first).requestFocus();
  }
  private void progress() {
    List<Work.Step> l = Work.steps; if (lines == null || lines.length != l.size()) return;
    for (int i = 0; i < lines.length; i++) { Work.Step s = l.get(i); int c = s.state; lines[i].setText((c == Work.OK ? "✓  " : c == Work.FAIL ? "✕  " : c == Work.SKIP ? "–  " : c == Work.RUN ? "▸  " : "·  ") + s.name + (s.note.isEmpty() ? "" : ":  " + s.note)); lines[i].setTextColor(c == Work.OK ? GREEN : c == Work.FAIL ? RED : c == Work.RUN ? LIGHT : GREY); }
    state.setTextColor(LIGHT);
    state.setText(!Work.done ? t("Working, up to 15 minutes. Do not switch the projector off.", "Триває робота, до 15 хвилин. Не вимикайте проєктор.", "Идёт работа, до 15 минут. Не выключайте проектор.")
      : Work.danger ? t("The stock system files were not fully returned. Do NOT restart: go back and choose removal again.", "Заводські файли повернуто не повністю. НЕ перезавантажуйте: поверніться й запустіть видалення ще раз.", "Заводские файлы возвращены не полностью. НЕ перезагружайте: вернитесь и запустите удаление ещё раз.")
      : Work.good ? t("Done. Restart the projector to finish. This application can be removed afterwards.", "Готово. Перезавантажте проєктор, щоб завершити. Потім цей застосунок можна видалити.", "Готово. Перезагрузите проектор, чтобы закончить. Потом это приложение можно удалить.")
      : t("Not everything was done, see the lines with ✕. You can start again.", "Зроблено не все, дивіться рядки з ✕. Можна запустити ще раз.", "Сделано не всё, смотрите строки с ✕. Можно запустить ещё раз."));
  }

  private String address() {
    ConnectivityManager m = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE); LinkProperties p = m.getActiveNetwork() == null ? null : m.getLinkProperties(m.getActiveNetwork());
    if (p != null) for (LinkAddress l : p.getLinkAddresses()) if (l.getAddress() instanceof Inet4Address) return l.getAddress().getHostAddress(); return null;
  }
  private TextView text(String s, int px, int color) { TextView v = new TextView(this); v.setText(s); v.setTextSize(TypedValue.COMPLEX_UNIT_PX, px); v.setTextColor(color); v.setLineSpacing(6, 1); return v; }
  private void add(View v, int top) { LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2); p.topMargin = top; box.addView(v, p); }
  private void note(String s) { add(text(s, 26, GREY), 22); }
  private static Drawable plate(int c) { GradientDrawable d = new GradientDrawable(); d.setColor(c); d.setCornerRadius(16); return d; }
  private TextView button(LinearLayout to, String s, Runnable r) {
    TextView v = text(s, 32, 0); v.setTextColor(new ColorStateList(new int[][]{{android.R.attr.state_focused}, {}}, new int[]{INK, LIGHT}));
    StateListDrawable d = new StateListDrawable(); d.addState(new int[]{android.R.attr.state_focused}, plate(LIGHT)); d.addState(new int[0], plate(0xFF151617)); v.setBackground(d);
    v.setPadding(32, 22, 32, 22); v.setFocusable(true); v.setClickable(true); v.setOnClickListener(x -> r.run()); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2); p.topMargin = to == box ? 12 : 0; to.addView(v, p); return v;
  }
}
