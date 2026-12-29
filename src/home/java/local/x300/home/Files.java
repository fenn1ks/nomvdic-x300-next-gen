package local.x300.home;

import android.app.Activity;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.Log;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import android.webkit.MimeTypeMap;
import java.io.File;
import java.util.*;

/** Light file browser for the remote control. OK opens, hold OK shows the actions. Pictures are shown here, video and music in DDD Player. */
public class Files extends Activity {
  static final int ROWS = 8, HOLD_MS = 600;
  static final String PLAYER = "top.rootu.dddplayer";

  static class Entry { File file; String name, info = ""; boolean dir, root; }
  static class Action { String name; Runnable run; Action(String n, Runnable r) { name = n; run = r; } }

  private Screen view; private FrameLayout page; private View ask; private EditText field;
  private final Handler ui = new Handler(Looper.getMainLooper());
  private HandlerThread worker; private Handler bg;
  private File root, dir;                                  // null = list of storages
  private final Map<String, Integer> places = new HashMap<>();   // where the focus was in each folder
  private int request; private boolean choose;               // choose: only choose a picture for the background

  private final BroadcastReceiver media = new BroadcastReceiver() { @Override public void onReceive(Context c, Intent i) {
    if (root != null && !Pc.is(root) && !readable(root)) { root = dir = null; view.picture = null; view.menu = null; view.say("Накопитель отключён"); load(null); }
    else if (dir == null) load(null);
  }};
  private final Runnable work = this::changed;             // called by FileWork
  private void changed() { if (view.msgIsWork && !FileWork.busy()) { view.msgIsWork = false; view.say(FileWork.result); load(null); } view.invalidate(); }

  @Override protected void onCreate(Bundle b) {
    super.onCreate(b);
    worker = new HandlerThread("files", android.os.Process.THREAD_PRIORITY_BACKGROUND); worker.start(); bg = new Handler(worker.getLooper());
    view = new Screen(this); page = new FrameLayout(this); page.addView(view); setContentView(page); view.requestFocus();
    if (checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED)
      requestPermissions(new String[]{android.Manifest.permission.READ_EXTERNAL_STORAGE, android.Manifest.permission.WRITE_EXTERNAL_STORAGE}, 1);
    start(getIntent());
  }
  @Override public void onRequestPermissionsResult(int code, String[] p, int[] r) { load(null); }
  @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); start(i); }
  /** Extra "usb": open the flash drive at once. */
  private void start(Intent i) {
    closeAsk(); root = dir = null; view.picture = null; view.menu = null; choose = i.getBooleanExtra("pick", false);
    if (i.getBooleanExtra("usb", false)) { List<File> l = removable(); if (l.size() == 1 && readable(l.get(0))) root = dir = l.get(0); }
    load(null);
  }
  @Override protected void onStart() {
    super.onStart();
    IntentFilter f = new IntentFilter(Intent.ACTION_MEDIA_MOUNTED);
    for (String a : new String[]{Intent.ACTION_MEDIA_UNMOUNTED, Intent.ACTION_MEDIA_REMOVED, Intent.ACTION_MEDIA_BAD_REMOVAL, Intent.ACTION_MEDIA_EJECT}) f.addAction(a);
    f.addDataScheme("file"); registerReceiver(media, f);
    if (!copying) bg.post(() -> { if (apk().exists()) apk().delete(); });   // back from the installation
    FileWork.listener = work; view.msgIsWork = FileWork.busy(); load(null);
  }
  @Override protected void onStop() { unregisterReceiver(media); FileWork.listener = null; copying = false; super.onStop(); }
  @Override protected void onDestroy() { copying = false; worker.quit(); new Thread(Pc::closeAll).start(); super.onDestroy(); }

  // ---- storages and folders

  static boolean readable(File f) { return f != null && f.isDirectory() && f.canRead() && f.list() != null; }
  /** Flash drives and memory cards. The same places as in the stock file manager, then the standard one. */
  static List<File> removable() {
    List<File> l = new ArrayList<>(); Set<String> names = new HashSet<>();
    for (String p : new String[]{"/mnt/usb", "/mnt/other_sdcard", "/storage"}) {
      File[] a = new File(p).listFiles();
      if (a != null) for (File f : a) if (f.isDirectory() && f.canExecute() && !f.getName().equals("emulated") && !f.getName().equals("self") && names.add(f.getName())) l.add(f);
    }
    return l;
  }
  private String storage(File f) {
    if (f.equals(Pc.ROOT)) return T.t("Компьютеры в сети");
    if (f.equals(Environment.getExternalStorageDirectory())) return T.t("Память проектора");
    return T.t(f.getPath().startsWith("/mnt/usb") ? "USB-флешка" : "Карта памяти") + " " + f.getName();
  }
  static String size(long b) {
    if (b < 1024) return b + T.t(" Б");
    String[] u = {" КБ", " МБ", " ГБ", " ТБ"}; double v = b / 1024.0; int i = 0; while (v >= 1024 && i < 3) { v /= 1024; i++; }
    return String.format(Locale.getDefault(), v < 10 ? "%.1f" : "%.0f", v) + T.t(u[i]);
  }
  /** Reads the current folder on the worker thread. select = name to put the focus on. */
  private void load(final String select) {
    final File d = dir; final int id = ++request; if (Pc.is(d)) { loadPc(d, id, select); return; }
    bg.post(() -> {
      final List<Entry> l = new ArrayList<>();
      if (d == null) {
        List<File> all = new ArrayList<>(); all.add(Environment.getExternalStorageDirectory()); all.addAll(removable());
        all.add(Pc.ROOT);
        for (File f : all) {
          Entry e = new Entry(); e.file = f; e.dir = e.root = true; e.name = storage(f); long t = f.getTotalSpace();
          e.info = t > 0 ? T.t("свободно ") + size(f.getUsableSpace()) + T.t(" из ") + size(t) : ""; l.add(e);
        }
      } else {
        File[] a = d.listFiles(); java.text.DateFormat df = java.text.DateFormat.getDateInstance(java.text.DateFormat.SHORT);
        if (a != null) for (File f : a) {
          if (f.getName().startsWith(".")) continue;
          Entry e = new Entry(); e.file = f; e.name = f.getName(); e.dir = f.isDirectory(); if (choose && !e.dir && !mime(f).startsWith("image/")) continue;
          e.info = (e.dir ? "" : size(f.length()) + "    ") + df.format(new Date(f.lastModified())); l.add(e);
        }
        sort(l);
      }
      ui.post(() -> { if (id == request) view.show(l, select); });
    });
  }
  private static void sort(List<Entry> l) { Collections.sort(l, (x, y) -> x.dir != y.dir ? (x.dir ? -1 : 1) : natural(x.name, y.name)); }

  // ---- shared folders of the computers, see Pc

  private Entry computer(String name, String info) { Entry e = new Entry(); e.file = new File(Pc.ROOT, name); e.name = name; e.dir = true; e.info = T.t(info); return e; }
  private void loadPc(final File d, final int id, final String select) {
    if (view.shownDir != d) view.wait(d.equals(Pc.ROOT) ? "Ищу компьютеры…" : "Загружаю…");
    bg.post(() -> {
      if (id != request) return; final List<Entry> l = new ArrayList<>(); String error = null;
      try {
        if (d.equals(Pc.ROOT)) {
          Map<String, String> now = Pc.scan();
          for (Map.Entry<String, String> x : now.entrySet()) { if (Pc.known(this, x.getKey())) Pc.address(this, x.getKey(), x.getValue()); seen.put(x.getKey(), x.getValue()); l.add(computer(x.getKey(), Pc.known(this, x.getKey()) ? "" : "нужен вход")); }
          for (String n : Pc.saved(this)) if (!now.containsKey(n)) l.add(computer(n, "не виден"));
          if (l.isEmpty()) error = "Компьютеры не найдены. Включите компьютер и общий доступ к папке";
        } else {
          java.text.DateFormat df = java.text.DateFormat.getDateInstance(java.text.DateFormat.SHORT);
          for (Smb.Item i : Pc.list(this, d)) {
            Entry e = new Entry(); e.file = new File(d, i.name); e.name = i.name; e.dir = i.dir; if (i.name.startsWith(".") || choose && !e.dir && !mime(e.file).startsWith("image/")) continue;
            e.info = i.time == 0 ? "" : (e.dir ? "" : size(i.size) + "    ") + df.format(new Date(i.time)); l.add(e);
          }
          sort(l); if (l.isEmpty() && Pc.isComputer(d)) error = "На этом компьютере нет общих папок";
        }
      } catch (Pc.NeedLogin x) { ui.post(() -> { if (id == request) { up(); login(Pc.computer(d), x.wrong ? "Компьютер не принял имя или пароль" : null); } }); return; }
      catch (Smb.Err x) { Log.w("X300Home", "pc list " + x.getMessage()); error = x.status == Smb.DENIED ? "Компьютер не разрешает открыть эту папку" : x.status == Smb.NO_SHARE ? "Этой общей папки больше нет" : "Папка не открылась"; }
      catch (Exception x) { Log.w("X300Home", "pc list " + x); error = "Компьютер не отвечает. Проверьте, что он включён"; }
      final String say = error; ui.post(() -> { if (id != request) return; view.show(l, select); if (say != null) view.say(say); });
    });
  }
  private final Map<String, String> seen = new java.util.concurrent.ConcurrentHashMap<>();   // addresses from the last search

  /** Two questions, one after another: name, then password. */
  private void login(final String name, String why) {
    question(T.t("Вход на компьютер ") + name, why != null ? why : "Имя пользователя на компьютере", Pc.user(this, name), user -> {
      if (user.isEmpty()) return; question(T.t("Пароль пользователя ") + user, "Пароль от Windows, а не PIN-код", "", pass -> {
        String ip = seen.get(name); Pc.login(this, name, user, pass); if (ip != null) Pc.address(this, name, ip); places.put(place(Pc.ROOT), view.sel); root = Pc.ROOT; dir = new File(Pc.ROOT, name); load(null); }); });
  }
  interface Answer { void got(String s); }
  private void question(String title, String hint, String text, final Answer a) {
    closeAsk(); final float u = getResources().getDisplayMetrics().widthPixels / 1920f; LinearLayout v = new LinearLayout(this); v.setOrientation(LinearLayout.VERTICAL); v.setBackgroundColor(0xFF060607); int p = (int) (96 * u); v.setPadding(p, (int) (60 * u), p, 0);
    TextView t = new TextView(this); t.setText(title); t.setTextColor(Home.LIGHT); t.setTextSize(0, 48 * u); t.setTypeface(Typeface.create("sans-serif-medium", 0)); t.setSingleLine(); v.addView(t);
    final EditText f = field = new EditText(this); f.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD); f.setImeOptions(EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_EXTRACT_UI | EditorInfo.IME_FLAG_NO_FULLSCREEN); f.setSingleLine(); f.setText(text); f.setSelection(text.length()); f.setTextColor(Home.LIGHT); f.setTextSize(0, 44 * u);
    android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable(); g.setColor(Home.DARK); g.setCornerRadius(16 * u); g.setStroke((int) (4 * u), Home.LIGHT); f.setBackground(g); int q = (int) (28 * u); f.setPadding(q, q, q, q);
    LinearLayout.LayoutParams m = new LinearLayout.LayoutParams((int) (1200 * u), -2); m.topMargin = (int) (30 * u); v.addView(f, m);
    TextView h = new TextView(this); h.setText(T.t(hint) + ".  " + T.t("«Готово»: дальше.  Назад: отмена")); h.setTextColor(Home.GREY); h.setTextSize(0, 28 * u); LinearLayout.LayoutParams n = new LinearLayout.LayoutParams(-1, -2); n.topMargin = (int) (24 * u); v.addView(h, n);
    f.setOnEditorActionListener((x, k, e) -> { if (e != null && e.getAction() != KeyEvent.ACTION_DOWN) return true; String s = f.getText().toString(); closeAsk(); a.got(s); return true; });
    ask = v; view.setFocusable(false); page.addView(v, new FrameLayout.LayoutParams(-1, -1)); f.requestFocus(); f.postDelayed(() -> { if (field == f) ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).showSoftInput(f, 0); }, 200);
  }
  private void closeAsk() {
    if (ask == null) return; ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(field.getWindowToken(), 0);
    page.removeView(ask); ask = null; field = null; view.setFocusable(true); view.setFocusableInTouchMode(true); view.requestFocus();
  }
  @Override public void onBackPressed() { if (ask != null) closeAsk(); else super.onBackPressed(); }

  /** "Серия 2" goes before "Серия 10". */
  static int natural(String a, String b) {
    int i = 0, j = 0;
    while (i < a.length() && j < b.length()) {
      char x = a.charAt(i), y = b.charAt(j);
      if (Character.isDigit(x) && Character.isDigit(y)) {
        int p = i, q = j; while (p < a.length() && Character.isDigit(a.charAt(p))) p++; while (q < b.length() && Character.isDigit(b.charAt(q))) q++;
        int c = new java.math.BigInteger(a.substring(i, p)).compareTo(new java.math.BigInteger(b.substring(j, q))); if (c != 0) return c; i = p; j = q;
      } else { int c = Character.compare(Character.toLowerCase(x), Character.toLowerCase(y)); if (c != 0) return c; i++; j++; }
    }
    return (a.length() - i) - (b.length() - j);
  }
  private String place(File f) { return f == null ? "" : f.getPath(); }
  private void enter(Entry e) {
    places.put(place(dir), view.sel);
    if (e.root && !Pc.is(e.file) && !readable(e.file)) { stock(); return; }
    if (e.root) root = e.file; dir = e.file; load(null);
  }
  /** A drive that Android does not let ordinary applications read is opened by the stock file manager. */
  private void stock() {
    try { startActivity(new Intent("com.luckstar.android.intent.action.START_FILE_MANAGEMENT").putExtra("FilePath", "USB1")); } catch (Throwable t) { view.say("Накопитель не читается"); }
  }
  private void up() {
    if (dir == null) { finish(); return; }
    String from = dir.getName(); boolean top = dir.equals(root); dir = top ? null : dir.getParentFile(); if (top) root = null;
    load(top ? null : from);
  }

  // ---- opening

  static String mime(File f) {
    String n = f.getName(); int i = n.lastIndexOf('.'); String e = i < 0 ? "" : n.substring(i + 1).toLowerCase(Locale.US);
    switch (e) {
      case "mkv": case "ts": case "m2ts": case "avi": case "mov": case "flv": case "webm": case "vob": case "m4v": case "mpg": case "wmv": return "video/*";
      case "flac": case "ape": case "ogg": case "opus": case "m4a": case "aac": case "wma": case "ac3": case "dts": return "audio/*";
      case "apk": return "application/vnd.android.package-archive";
    }
    String m = MimeTypeMap.getSingleton().getMimeTypeFromExtension(e); return m == null ? "*/*" : m;
  }
  private void open(Entry e) {
    if (e.dir) { enter(e); return; }
    String m = mime(e.file);
    if (m.startsWith("image/")) { if (choose) background(e.file); else view.picture(e.file); return; }
    boolean pc = Pc.is(e.file), film = m.startsWith("video/") || m.startsWith("audio/"); if (pc && m.endsWith("package-archive")) { install(e.file); return; }
    if (pc && !film) { view.say("С компьютера открываются фильмы, музыка, картинки и APK"); return; }
    Uri uri; try { uri = pc ? PcPlay.start(this, e.file) : Uri.fromFile(e.file); } catch (java.io.IOException x) { Log.e("X300Home", "pc play", x); view.say("Файл не открылся"); return; }
    Intent i = new Intent(Intent.ACTION_VIEW).setDataAndType(uri, m).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
    if (film) { try { getPackageManager().getPackageInfo(PLAYER, 0); i.setPackage(PLAYER); if (m.startsWith("audio/")) i.setDataAndType(uri, "video/mpeg"); /* it plays music, but announces only video */ } catch (PackageManager.NameNotFoundException x) { /* any other player */ } }
    if (m.equals("*/*") || i.resolveActivity(getPackageManager()) == null) { view.say("Нет приложения для этого файла"); return; }
    try { startActivity(i); } catch (Throwable t) { Log.e("X300Home", "open file", t); view.say("Файл не открылся"); }
  }

  /** An application from a computer: copied here first, then the usual window of Android asks about the installation. */
  private volatile boolean copying;
  private static File apk() { return new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "x300_from_pc.apk"); }
  private void install(final File f) {
    if (copying) return; copying = true; view.job = T.t("Копирую ") + f.getName(); view.invalidate();
    bg.post(() -> {
      String error = null; boolean go = false; final File to = apk(); to.getParentFile().mkdirs();
      try {
        go = Pc.copy(this, f, to, to.getParentFile().getUsableSpace() / 3, p -> { ui.post(() -> { if (copying) { view.job = T.t("Копирую ") + f.getName() + "  " + p + "%"; view.invalidate(); } }); return copying; });
        if (go) Running.closeAll(this, Running.list(this));   // Android needs much memory to prepare a new application
      } catch (Throwable t) { Log.w("X300Home", "pc apk " + t); error = "too large".equals(t.getMessage()) ? "Не хватает места" : "Файл не открылся"; }
      final String say = error; final boolean open = go;
      ui.post(() -> { boolean still = copying; copying = false; view.job = null; view.invalidate(); if (say != null) view.say(say); else if (open && still && !isDestroyed()) try { startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(Uri.fromFile(to), "application/vnd.android.package-archive")); } catch (Throwable t) { view.say("Файл не открылся"); } });
    });
  }
  private void background(final File f) {
    view.say("Готовлю картинку…");
    bg.post(() -> { boolean ok = false; try { Bitmap b = decode(Pc.is(f) ? Pc.fetch(this, f) : f); if (b != null) { Backdrop.own(this, b); b.recycle(); ok = true; } } catch (Throwable t) { Log.e("X300Home", "background", t); } final boolean r = ok; ui.post(() -> { if (r) finish(); else view.say("Картинка не открылась"); }); });
  }

  // ---- actions

  private static File clip; private static boolean cut;

  private void menu() {
    if (choose) return;
    final Entry e = view.entry(); final List<Action> l = new ArrayList<>();
    if (Pc.is(dir)) { if (e == null || !dir.equals(Pc.ROOT)) return; l.add(new Action("Сменить имя и пароль", () -> login(e.name, null))); if (Pc.known(this, e.name)) l.add(new Action("Забыть компьютер", () -> { Pc.forget(this, e.name); load(null); })); }
    else if (FileWork.busy()) l.add(new Action("Остановить копирование", FileWork::cancel));
    else if (dir != null) {
      if (e != null) { l.add(new Action("Копировать", () -> take(e, false))); l.add(new Action("Переместить", () -> take(e, true))); }
      if (clip != null) l.add(new Action(T.t("Вставить сюда: ") + clip.getName(), this::paste));
      if (e != null) l.add(new Action("Удалить", () -> confirm(e)));
    }
    if (l.isEmpty()) return;
    l.add(new Action("Закрыть", () -> { })); view.menu(e == null ? "" : e.name, l);
  }
  private void take(Entry e, boolean move) { clip = e.file; cut = move; view.say("Откройте нужную папку и удерживайте OK, чтобы вставить"); }
  private void paste() {
    if (!clip.exists()) { clip = null; view.say("Файл не найден"); return; }
    final File from = clip; boolean move = cut; if (move) clip = null;
    view.msgIsWork = true; FileWork.copy(this, from, dir, move); view.invalidate();
  }
  /** The safe answer comes first and has the focus. */
  private void confirm(final Entry e) {
    List<Action> l = new ArrayList<>(); l.add(new Action("Не удалять", () -> { }));
    l.add(new Action(e.dir ? "Удалить папку со всем содержимым" : "Удалить навсегда", () -> { view.msgIsWork = true; FileWork.delete(this, e.file); view.invalidate(); }));
    view.menu(T.t("Удалить? ") + e.name, l);
  }

  // ---- drawing and remote control, 1920x1080

  /** Worker thread. Not larger than the screen needs, turned as the camera was held. */
  static Bitmap decode(File f) {
    BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true; BitmapFactory.decodeFile(f.getPath(), o);
    int n = 1; while (o.outWidth / (n * 2) >= 1920 || o.outHeight / (n * 2) >= 1080) n *= 2;
    o = new BitmapFactory.Options(); o.inSampleSize = n; Bitmap b = BitmapFactory.decodeFile(f.getPath(), o); int a = angle(f);
    if (b != null && a != 0) { Matrix m = new Matrix(); m.postRotate(a); b = Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), m, true); } return b;
  }
  static int angle(File f) {
    try { int o = new android.media.ExifInterface(f.getPath()).getAttributeInt("Orientation", 1); return o == 6 ? 90 : o == 3 ? 180 : o == 8 ? 270 : 0; } catch (Throwable t) { return 0; }
  }

  private class Screen extends View {
    final TextPaint text = new TextPaint(Paint.ANTI_ALIAS_FLAG); final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), pic = new Paint(Paint.FILTER_BITMAP_FLAG);
    final Typeface medium = Typeface.create("sans-serif-medium", 0), normal = Typeface.create("sans-serif", 0);
    final RectF box = new RectF(); final Bitmap folder, usb; final PorterDuffColorFilter dark = new PorterDuffColorFilter(Home.INK, PorterDuff.Mode.SRC_IN);
    List<Entry> list = new ArrayList<>(); int sel, top; boolean ready, down, held, msgIsWork; String msg, job;
    String title; List<Action> menu; int pick;
    Bitmap picture; File shown; boolean opening;
    final Runnable hide = () -> { msg = null; invalidate(); }, hold = () -> { held = true; if (picture == null && menu == null) Files.this.menu(); };

    Screen(Context c) { super(c); setFocusable(true); setFocusableInTouchMode(true); folder = Home.bitmap(c.getDrawable(R.drawable.dir), 44); usb = Home.bitmap(c.getDrawable(R.drawable.usb), 44); }
    Entry entry() { return sel < list.size() ? list.get(sel) : null; }
    void show(List<Entry> l, String select) {
      boolean same = ready && shownDir == dir; waiting = "Загружаю…"; int keep = sel; list = l; ready = true;
      if (!same) { Integer p = select == null ? null : places.get(place(dir)); keep = p == null ? 0 : p; top = 0; }
      if (select != null) for (int i = 0; i < l.size(); i++) if (l.get(i).name.equals(select)) keep = i;
      shownDir = dir; sel = Math.max(0, Math.min(l.size() - 1, keep)); scroll(); invalidate();
    }
    File shownDir; String waiting = "Загружаю…";
    void wait(String s) { waiting = s; ready = false; list = new ArrayList<>(); sel = top = 0; invalidate(); }
    void scroll() { if (sel < top) top = sel; if (sel >= top + ROWS) top = sel - ROWS + 1; top = Math.max(0, Math.min(top, Math.max(0, list.size() - ROWS))); }
    void say(String s) { msg = T.t(s); ui.removeCallbacks(hide); ui.postDelayed(hide, 3500); invalidate(); }
    void menu(String t, List<Action> l) { title = t; menu = l; pick = 0; invalidate(); }

    /** Decodes on the worker thread, not larger than the screen needs. */
    void picture(final File f) {
      if (opening) return; opening = true;
      bg.post(() -> {
        Bitmap b = null;
        try {
          b = decode(Pc.is(f) ? Pc.fetch(Files.this, f) : f);
        } catch (Throwable t) { Log.e("X300Home", "picture", t); b = null; }
        final Bitmap r = b; ui.post(() -> { opening = false; if (r == null) say("Картинка не открылась"); else { picture = r; shown = f; } invalidate(); });
      });
    }
    void nextPicture(int d) {
      int i = sel; do i += d; while (i >= 0 && i < list.size() && (list.get(i).dir || !mime(list.get(i).file).startsWith("image/")));
      if (i >= 0 && i < list.size() && !opening) { sel = i; scroll(); picture(list.get(i).file); }
    }

    void write(Canvas k, String s, float x, float y, float size, int color, Typeface f, float max) {
      s = T.t(s); text.setTypeface(f); text.setTextSize(size); text.setColor(color);
      if (max > 0 && text.measureText(s) > max) s = TextUtils.ellipsize(s, text, max, TextUtils.TruncateAt.MIDDLE).toString();
      k.drawText(s, x, y, text);
    }
    @Override protected void onDraw(Canvas k) {
      k.drawColor(picture != null ? Color.BLACK : 0xFF060607); k.scale(getWidth() / 1920f, getHeight() / 1080f);
      if (picture != null) {
        float z = Math.min(1920f / picture.getWidth(), 1080f / picture.getHeight()), w = picture.getWidth() * z, h = picture.getHeight() * z;
        box.set(960 - w / 2, 540 - h / 2, 960 + w / 2, 540 + h / 2); k.drawBitmap(picture, null, box, pic); badge(k); return;
      }
      write(k, dir == null ? "Файлы" : dir.equals(root) ? storage(root) : dir.getName(), 96, 110, 52, Home.LIGHT, medium, 1200);
      if (list.size() > 0 && dir != null) { String n = (sel + 1) + T.t(" из ") + list.size(); text.setTypeface(normal); text.setTextSize(30); write(k, n, 1824 - text.measureText(n), 108, 30, Home.GREY, normal, 0); }
      if (!ready) write(k, waiting, 96, 240, 34, Home.GREY, normal, 0); else if (list.isEmpty()) write(k, "Папка пуста", 96, 240, 34, Home.GREY, normal, 0);
      for (int i = top; i < Math.min(list.size(), top + ROWS); i++) {
        Entry e = list.get(i); boolean on = i == sel; float y = 150 + (i - top) * 104; box.set(96, y, 1824, y + 94); int ink = on ? Home.INK : Home.LIGHT;
        fill.setColor(on ? Home.LIGHT : Home.DARK); k.drawRoundRect(box, 14, 14, fill);
        text.setTypeface(normal); text.setTextSize(28); String s = e.info; float w = text.measureText(s); write(k, s, 1788 - w, y + 57, 28, on ? Home.INK : Home.GREY, normal, 0);
        float x = 132; if (e.dir) { pic.setColorFilter(on ? dark : null); k.drawBitmap(e.root && i > 0 && !Pc.is(e.file) ? usb : folder, 128, y + 25, pic); pic.setColorFilter(null); x = 200; }
        write(k, e.name, x, y + 59, 34, ink, medium, 1788 - w - 40 - x);
      }
      if (msg == null && job == null && !FileWork.busy()) write(k, choose ? "Выберите картинку для фона.  Назад: выше" : dir != null && dir.equals(Pc.ROOT) ? "OK: открыть.  Удерживать OK: имя и пароль.  Назад: выше" : Pc.is(dir) ? "OK: открыть.  Назад: выше" : dir == null ? "OK: открыть.  Назад: главный экран" : clip != null ? "OK: открыть.  Удерживать OK: вставить и другое.  Назад: выше" : "OK: открыть.  Удерживать OK: копировать, удалить.  Назад: выше", 96, 1035, 26, Home.GREY, normal, 0);
      if (menu != null) {
        fill.setColor(0xC0000000); k.drawRect(0, 0, 1920, 1080, fill); float h = 130 + menu.size() * 92, y = 540 - h / 2;
        box.set(480, y, 1440, y + h); fill.setColor(0xFF242629); k.drawRoundRect(box, 20, 20, fill); write(k, title, 520, y + 68, 34, Home.SOFT, medium, 880);
        for (int i = 0; i < menu.size(); i++) { float a = y + 104 + i * 92; box.set(500, a, 1420, a + 82); if (i == pick) { fill.setColor(Home.LIGHT); k.drawRoundRect(box, 14, 14, fill); } write(k, menu.get(i).name, 532, a + 52, 34, i == pick ? Home.INK : Home.LIGHT, medium, 860); }
      }
      badge(k);
    }
    void badge(Canvas k) {
      String s = msg != null ? msg : job != null ? job : FileWork.busy() ? FileWork.progress() : null; if (s == null) return;
      text.setTypeface(medium); text.setTextSize(32); float w = Math.min(1600, text.measureText(s)); box.set(960 - w / 2 - 36, 984, 960 + w / 2 + 36, 1056);
      fill.setColor(Home.LIGHT); k.drawRoundRect(box, 15, 15, fill); write(k, s, 960 - w / 2, 1031, 32, Home.INK, medium, 1600);
    }

    void act() {
      if (copying) return;
      if (picture != null) return;
      if (menu != null) { Action a = menu.get(pick); menu = null; a.run.run(); invalidate(); return; }
      Entry e = entry(); if (e != null) open(e);
    }
    boolean ok(int k) { return k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_ENTER || k == KeyEvent.KEYCODE_NUMPAD_ENTER; }
    @Override public boolean onKeyDown(int k, KeyEvent e) {
      if (ok(k)) { if (e.getRepeatCount() == 0) { down = true; held = false; ui.postDelayed(hold, HOLD_MS); } else if (e.isLongPress() && down && !held) { ui.removeCallbacks(hold); hold.run(); } return true; }
      if (down) return true;
      if (copying) { if (k == KeyEvent.KEYCODE_BACK) { copying = false; job = null; say("Остановлено"); } return true; }
      if (k == KeyEvent.KEYCODE_BACK) { if (picture != null) { picture = null; shown = null; invalidate(); } else if (menu != null) { menu = null; invalidate(); } else up(); return true; }
      if (k == KeyEvent.KEYCODE_MENU && picture == null && menu == null) { Files.this.menu(); return true; }
      int dy = k == KeyEvent.KEYCODE_DPAD_DOWN ? 1 : k == KeyEvent.KEYCODE_DPAD_UP ? -1 : 0, dx = k == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : k == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 0;
      if (dx == 0 && dy == 0) return super.onKeyDown(k, e);
      if (picture != null) nextPicture(dx + dy);
      else if (menu != null) pick = Math.max(0, Math.min(menu.size() - 1, pick + dy));
      else { sel = Math.max(0, Math.min(list.size() - 1, sel + dy + dx * ROWS)); scroll(); }   // left and right turn the page
      invalidate(); return true;
    }
    @Override public boolean onKeyUp(int k, KeyEvent e) {
      if (!ok(k)) return super.onKeyUp(k, e);
      ui.removeCallbacks(hold); boolean press = down && !held; down = false; if (press) act(); return true;
    }
    @Override public boolean onTouchEvent(MotionEvent e) {
      if (e.getAction() != MotionEvent.ACTION_UP) return true;
      float y = e.getY() * 1080 / getHeight();
      if (picture != null) return true;
      if (menu != null) { float t = 540 - (130 + menu.size() * 92) / 2f + 104; int i = (int) Math.floor((y - t) / 92); if (i >= 0 && i < menu.size()) { pick = i; act(); } return true; }
      int i = (int) Math.floor((y - 150) / 104); if (i >= 0 && i < ROWS && top + i < list.size()) { sel = top + i; act(); invalidate(); } return true;
    }
  }
}
