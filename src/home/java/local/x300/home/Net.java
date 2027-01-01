package local.x300.home;

import android.app.Activity;
import android.bluetooth.*;
import android.content.*;
import android.graphics.*;
import android.net.*;
import android.net.wifi.*;
import android.os.*;
import android.provider.Settings;
import android.text.*;
import android.util.Log;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import java.util.*;

/**
 * Wi-Fi and Bluetooth pages in our style (extra "bt" = Bluetooth). Android 6 lets an ordinary application connect to any saved network and add new ones,
 * but delete only its own: networks saved by the Android settings are deleted there.
 */
public class Net extends Activity {
  private static final String TAG = "X300Home"; private static final String[] NONE = {};
  private static final int INPUT = 4;   // BluetoothProfile.INPUT_DEVICE, hidden in the SDK
  private static class Row { final String key, name; String value = ""; boolean mark, dim, lock; int level = -1; String[] info = NONE, acts = NONE; Runnable[] run; Runnable press; Row(String k, String n) { key = k; name = n; } }

  private final Handler ui = new Handler(Looper.getMainLooper()); private boolean bt, shown; private Screen view; private FrameLayout root; private View ask; private EditText pass;
  private List<Row> rows = new ArrayList<>(); private String msg = "";
  private WifiManager wifi; private String joining, joinName; private int joinId = -1; private boolean added, locationOn;
  private BluetoothAdapter blue; private final BluetoothProfile[] prof = new BluetoothProfile[2]; private final Map<String, BluetoothDevice> found = new LinkedHashMap<>(); private BluetoothDevice bonding;

  private final BroadcastReceiver events = new BroadcastReceiver() { @Override public void onReceive(Context c, Intent i) {
    String a = i.getAction(); BluetoothDevice d = i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
    if (WifiManager.SUPPLICANT_STATE_CHANGED_ACTION.equals(a) && joining != null && i.getIntExtra(WifiManager.EXTRA_SUPPLICANT_ERROR, 0) == WifiManager.ERROR_AUTHENTICATING) joined(false, "Пароль не подошёл");
    else if (WifiManager.NETWORK_STATE_CHANGED_ACTION.equals(a) && joining != null) { NetworkInfo n = i.getParcelableExtra(WifiManager.EXTRA_NETWORK_INFO); WifiInfo w = wifi.getConnectionInfo(); if (n != null && n.isConnected() && w != null && joining.equals(plain(w.getSSID()))) joined(true, "Подключено"); }
    else if (BluetoothDevice.ACTION_FOUND.equals(a) || BluetoothDevice.ACTION_NAME_CHANGED.equals(a)) { if (d != null && d.getBondState() == BluetoothDevice.BOND_NONE && d.getName() != null) found.put(d.getAddress(), d); }
    else if (BluetoothDevice.ACTION_BOND_STATE_CHANGED.equals(a) && d != null && d.equals(bonding)) {
      int s = i.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, 0);
      if (s == BluetoothDevice.BOND_BONDED) { found.remove(d.getAddress()); bonding = null; say("Сопряжено, подключаю…"); connect(d, true); } else if (s == BluetoothDevice.BOND_NONE) { bonding = null; say("Не получилось. Включите на устройстве режим сопряжения"); }
    }
    build();
  }};
  private final Runnable tick = new Runnable() { @Override public void run() { if (bt) build(); else if (wifi.isWifiEnabled() && joining == null) { wifi.startScan(); build(); } ui.postDelayed(this, bt ? 3000 : 10000); } };
  private final Runnable late = () -> joined(false, "Сеть не ответила"), quiet = () -> { msg = ""; view.invalidate(); };

  @Override protected void onCreate(Bundle b) {
    super.onCreate(b); bt = getIntent().getBooleanExtra("bt", false); wifi = (WifiManager) getApplicationContext().getSystemService(WIFI_SERVICE); blue = BluetoothAdapter.getDefaultAdapter();
    root = new FrameLayout(this); view = new Screen(this); root.addView(view); setContentView(root); view.requestFocus();
  }
  @Override protected void onStart() {
    super.onStart(); shown = true; IntentFilter f = new IntentFilter();
    if (bt) {
      for (String s : new String[]{BluetoothAdapter.ACTION_STATE_CHANGED, BluetoothDevice.ACTION_FOUND, BluetoothDevice.ACTION_NAME_CHANGED, BluetoothAdapter.ACTION_DISCOVERY_STARTED, BluetoothAdapter.ACTION_DISCOVERY_FINISHED, BluetoothDevice.ACTION_BOND_STATE_CHANGED, BluetoothDevice.ACTION_ACL_CONNECTED, BluetoothDevice.ACTION_ACL_DISCONNECTED}) f.addAction(s);
      if (blue != null) for (int i = 0; i < 2; i++) { final int n = i; blue.getProfileProxy(this, new BluetoothProfile.ServiceListener() { @Override public void onServiceConnected(int p, BluetoothProfile x) { prof[n] = x; build(); } @Override public void onServiceDisconnected(int p) { prof[n] = null; } }, n == 0 ? INPUT : BluetoothProfile.A2DP); }
    } else {
      for (String s : new String[]{WifiManager.WIFI_STATE_CHANGED_ACTION, WifiManager.SCAN_RESULTS_AVAILABLE_ACTION, WifiManager.NETWORK_STATE_CHANGED_ACTION, WifiManager.SUPPLICANT_STATE_CHANGED_ACTION}) f.addAction(s);
      location(true);
    }
    registerReceiver(events, f); build(); ui.post(tick);
  }
  @Override protected void onStop() {
    shown = false; unregisterReceiver(events); ui.removeCallbacksAndMessages(null);
    if (bt) { if (blue != null) { if (blue.isDiscovering()) blue.cancelDiscovery(); for (int i = 0; i < 2; i++) if (prof[i] != null) { blue.closeProfileProxy(i == 0 ? INPUT : BluetoothProfile.A2DP, prof[i]); prof[i] = null; } } }
    else { if (joining != null) { joining = null; others(); } location(false); }
    super.onStop();
  }
  @Override public void onBackPressed() { if (ask != null) { closeAsk(); return; } if (view.act >= 0) { view.act = -1; view.sure = null; view.invalidate(); } else super.onBackPressed(); }

  /** Android 6 gives the list of networks to applications only while location is on. Without GPS it changes nothing else; put back when the page closes. */
  private void location(boolean on) {
    try {
      ContentResolver r = getContentResolver();
      if (on) { if (Settings.Secure.getInt(r, Settings.Secure.LOCATION_MODE, 0) == 0) { locationOn = true; Settings.Secure.putInt(r, Settings.Secure.LOCATION_MODE, Settings.Secure.LOCATION_MODE_SENSORS_ONLY); } }
      else if (locationOn) { locationOn = false; Settings.Secure.putInt(r, Settings.Secure.LOCATION_MODE, 0); }
    } catch (Throwable t) { Log.e(TAG, "location", t); }
  }
  private void say(String s) { msg = s; view.invalidate(); ui.removeCallbacks(quiet); ui.postDelayed(quiet, 8000); }
  private void open(Intent i) { try { startActivity(i); } catch (Throwable t) { Log.e(TAG, "net " + i, t); say("Экран не открылся"); } }
  private static String plain(String s) { return s == null ? "" : s.length() > 1 && s.startsWith("\"") && s.endsWith("\"") ? s.substring(1, s.length() - 1) : s; }

  private void build() {
    if (!shown) return; List<Row> l;
    try { l = bt ? blueRows() : wifiRows(); } catch (Throwable t) { Log.e(TAG, "net rows", t); return; }
    String key = view.sel < rows.size() ? rows.get(view.sel).key : ""; rows = l; int n = -1; for (int i = 0; i < l.size(); i++) if (l.get(i).key.equals(key)) n = i;
    if (n < 0) { view.act = -1; view.sure = null; n = Math.min(view.sel, l.size() - 1); } view.sel = Math.max(0, n); if (view.act >= l.get(view.sel).acts.length) view.act = -1; view.invalidate();
  }

  // ---- Wi-Fi

  private List<Row> wifiRows() {
    List<Row> l = new ArrayList<>(); final int st = wifi.getWifiState(); final boolean on = st == WifiManager.WIFI_STATE_ENABLED;
    Row t = new Row("#on", "Wi-Fi"); t.value = on ? "Включён" : st == WifiManager.WIFI_STATE_ENABLING ? "Включаю…" : st == WifiManager.WIFI_STATE_DISABLING ? "Выключаю…" : "Выключен"; t.press = () -> { if (!wifi.setWifiEnabled(!on)) say("Не удалось изменить"); }; l.add(t);
    if (on) {
      WifiInfo w = wifi.getConnectionInfo(); boolean up = w != null && w.getNetworkId() >= 0 && w.getSupplicantState() == SupplicantState.COMPLETED && w.getIpAddress() != 0; String now = up ? plain(w.getSSID()) : null;
      Map<String, Integer> saved = new HashMap<>(); List<WifiConfiguration> conf = wifi.getConfiguredNetworks(); if (conf != null) for (WifiConfiguration c : conf) saved.put(plain(c.SSID), c.networkId);
      Map<String, ScanResult> seen = new HashMap<>(); List<ScanResult> scan = wifi.getScanResults(); if (scan != null) for (ScanResult r : scan) { if (r.SSID == null || r.SSID.isEmpty()) continue; ScanResult o = seen.get(r.SSID); if (o == null || o.level < r.level) seen.put(r.SSID, r); }
      List<String> names = new ArrayList<>(seen.keySet()); for (String s : saved.keySet()) if (!names.contains(s)) names.add(s); if (now != null && !names.contains(now)) names.add(now);
      Collections.sort(names, (a, b) -> { int d = rank(b, now, saved, seen) - rank(a, now, saved, seen); return d != 0 ? d : a.compareTo(b); });
      for (final String n : names) {
        final ScanResult r = seen.get(n); final Integer id = saved.get(n); final boolean cur = n.equals(now); Row q = new Row(n, n); q.mark = cur; q.dim = r == null && !cur;
        int dbm = cur ? w.getRssi() : r == null ? -100 : r.level; q.level = r == null && !cur ? -1 : WifiManager.calculateSignalLevel(dbm, 101); String safe = r == null ? null : safety(r.capabilities); q.lock = safe != null && !safe.equals("Без пароля");
        q.value = n.equals(joining) ? "Подключаю…" : cur ? "Подключено" : r == null ? "не видна" : id != null ? "Сохранена" : "";
        List<String> f = new ArrayList<>(); if (q.level >= 0) { f.add("Сигнал"); f.add(q.level + "%"); }
        if (cur) { f.add("Скорость связи"); f.add(w.getLinkSpeed() + T.t(" Мбит/с")); f.add("Частота"); f.add(w.getFrequency() > 4000 ? T.t("5 ГГц") : T.t("2,4 ГГц")); f.add("Адрес"); f.add(ip(w.getIpAddress())); } else if (r != null) { f.add("Частота"); f.add(r.frequency > 4000 ? T.t("5 ГГц") : T.t("2,4 ГГц")); }
        if (safe != null) { f.add("Защита"); f.add(T.t(safe)); } q.info = f.toArray(NONE);
        Runnable forget = () -> { if (id != null && wifi.removeNetwork(id)) { wifi.saveConfiguration(); say("Сеть забыта"); } else say("Эту сеть сохранили настройки Android, удалить её можно только там"); build(); };
        if (cur) acts(q, "Переподключиться", (Runnable) this::again, "Забыть сеть", forget);
        else if (id != null) { if (r == null) acts(q, "Забыть сеть", forget); else acts(q, "Подключить", (Runnable) () -> join(n, id, false), "Забыть сеть", forget); }
        else acts(q, "Подключить", (Runnable) () -> fresh(r));
        l.add(q);
      }
    }
    Row a = new Row("#android", "Настройки Wi-Fi в Android"); a.press = () -> open(new Intent(Settings.ACTION_WIFI_SETTINGS)); l.add(a); return l;
  }
  private static int rank(String n, String now, Map<String, Integer> saved, Map<String, ScanResult> seen) { ScanResult r = seen.get(n); return n.equals(now) ? 100000 : r == null ? -1000 : (saved.containsKey(n) ? 1000 : 0) + r.level; }
  private static String safety(String c) { return c.contains("EAP") ? "Корпоративная" : c.contains("PSK") ? c.contains("WPA2") ? "WPA2" : "WPA" : c.contains("WEP") ? "WEP" : "Без пароля"; }
  private static String ip(int a) { return (a & 255) + "." + (a >> 8 & 255) + "." + (a >> 16 & 255) + "." + (a >> 24 & 255); }
  private static void acts(Row r, Object... a) { r.acts = new String[a.length / 2]; r.run = new Runnable[a.length / 2]; for (int i = 0; i < r.acts.length; i++) { r.acts[i] = (String) a[2 * i]; r.run[i] = (Runnable) a[2 * i + 1]; } }

  /** Off and on: what helped every time the projector lost the network. */
  private void again() { say("Переподключаю…"); restart(this); }
  static void restart(Context c) { final WifiManager w = (WifiManager) c.getApplicationContext().getSystemService(WIFI_SERVICE); w.setWifiEnabled(false); new Handler(Looper.getMainLooper()).postDelayed(() -> w.setWifiEnabled(true), 2500); }
  private void fresh(ScanResult r) {
    String s = safety(r.capabilities);
    if (s.equals("Корпоративная")) open(new Intent(Settings.ACTION_WIFI_SETTINGS)); else if (s.equals("Без пароля")) add(r.SSID, s, null); else openAsk(r.SSID, s);
  }
  private void add(String name, String safe, String key) {
    WifiConfiguration c = new WifiConfiguration(); c.SSID = "\"" + name + "\"";
    if (key == null) c.allowedKeyManagement.set(WifiConfiguration.KeyMgmt.NONE);
    else if (safe.equals("WEP")) { c.allowedKeyManagement.set(WifiConfiguration.KeyMgmt.NONE); c.allowedAuthAlgorithms.set(WifiConfiguration.AuthAlgorithm.OPEN); c.allowedAuthAlgorithms.set(WifiConfiguration.AuthAlgorithm.SHARED); c.wepKeys[0] = key.matches("[0-9A-Fa-f]{10}|[0-9A-Fa-f]{26}") ? key : "\"" + key + "\""; c.wepTxKeyIndex = 0; }
    else c.preSharedKey = key.matches("[0-9A-Fa-f]{64}") ? key : "\"" + key + "\"";
    int id = wifi.addNetwork(c); if (id < 0) say("Сеть не добавилась"); else join(name, id, true);
  }
  private void join(String name, int id, boolean isNew) { joining = joinName = name; joinId = id; added = isNew; say("Подключаю…"); wifi.disconnect(); wifi.enableNetwork(id, true); wifi.reconnect(); ui.removeCallbacks(late); ui.postDelayed(late, 30000); build(); }
  private void joined(boolean ok, String text) {
    if (joining == null) return; joining = null; ui.removeCallbacks(late); Log.i(TAG, "wifi join: " + ok); if (!ok && added) wifi.removeNetwork(joinId); others(); if (!ok) wifi.reconnect(); say(text); build();
  }
  /** Choosing one network switches the other saved ones off: switch them on again, or the projector would not return to them. */
  private void others() { List<WifiConfiguration> l = wifi.getConfiguredNetworks(); if (l != null) for (WifiConfiguration c : l) wifi.enableNetwork(c.networkId, false); wifi.saveConfiguration(); }

  private void openAsk(final String name, final String safe) {
    final float u = getResources().getDisplayMetrics().widthPixels / 1920f; LinearLayout v = new LinearLayout(this); v.setOrientation(LinearLayout.VERTICAL); v.setBackgroundColor(0xFF060607); int p = (int) (96 * u); v.setPadding(p, (int) (60 * u), p, 0);
    TextView t = new TextView(this); t.setText(T.t("Пароль сети ") + name); t.setTextColor(Home.LIGHT); t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, 48 * u); t.setTypeface(Typeface.create("sans-serif-medium", 0)); t.setSingleLine(); v.addView(t);
    pass = new EditText(this); pass.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD); pass.setImeOptions(EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_EXTRACT_UI | EditorInfo.IME_FLAG_NO_FULLSCREEN); pass.setSingleLine(); pass.setTextColor(Home.LIGHT); pass.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, 44 * u);
    android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable(); g.setColor(Home.DARK); g.setCornerRadius(16 * u); g.setStroke((int) (4 * u), Home.LIGHT); pass.setBackground(g); int q = (int) (28 * u); pass.setPadding(q, q, q, q);
    LinearLayout.LayoutParams m = new LinearLayout.LayoutParams((int) (1200 * u), -2); m.topMargin = (int) (30 * u); v.addView(pass, m);
    final TextView h = new TextView(this); h.setText(T.t("Наберите пароль и нажмите «Готово».  Назад: к списку")); h.setTextColor(Home.GREY); h.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, 28 * u); LinearLayout.LayoutParams n = new LinearLayout.LayoutParams(-1, -2); n.topMargin = (int) (24 * u); v.addView(h, n);
    pass.setOnEditorActionListener((x, a, e) -> { if (e != null && e.getAction() != KeyEvent.ACTION_DOWN) return true; String s = pass.getText().toString(); if (!safe.equals("WEP") && s.length() < 8) { h.setText(T.t("Пароль короче 8 знаков")); return true; } closeAsk(); add(name, safe, s); return true; });
    ask = v; view.setFocusable(false); root.addView(v, new FrameLayout.LayoutParams(-1, -1)); pass.requestFocus(); pass.postDelayed(() -> { if (ask != null) ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).showSoftInput(pass, 0); }, 200);
  }
  private void closeAsk() { ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(pass.getWindowToken(), 0); root.removeView(ask); ask = null; pass = null; view.setFocusable(true); view.setFocusableInTouchMode(true); view.requestFocus(); }

  // ---- Bluetooth

  private List<Row> blueRows() {
    List<Row> l = new ArrayList<>(); final int st = blue == null ? BluetoothAdapter.STATE_OFF : blue.getState(); final boolean on = st == BluetoothAdapter.STATE_ON;
    Row t = new Row("#on", "Bluetooth"); t.value = on ? "Включён" : st == BluetoothAdapter.STATE_TURNING_ON ? "Включаю…" : st == BluetoothAdapter.STATE_TURNING_OFF ? "Выключаю…" : "Выключен"; t.press = () -> { if (blue == null || !(on ? blue.disable() : blue.enable())) say("Не удалось изменить"); }; l.add(t);
    if (on) {
      List<BluetoothDevice> own = new ArrayList<>(blue.getBondedDevices()); Collections.sort(own, (a, b) -> (linked(b) ? 1 : 0) - (linked(a) ? 1 : 0));
      for (final BluetoothDevice d : own) {
        final boolean up = linked(d); Row r = device(d); r.mark = up; r.dim = !up; r.value = up ? "Подключено" : "не подключено";
        acts(r, up ? "Отключить" : "Подключить", (Runnable) () -> { say(up ? "Отключаю…" : "Подключаю…"); connect(d, !up); }, "Забыть устройство", (Runnable) () -> { try { d.getClass().getMethod("removeBond").invoke(d); say("Устройство забыто"); } catch (Throwable x) { Log.e(TAG, "unbond", x); say("Не удалось изменить"); } }); l.add(r);
      }
      final boolean busy = blue.isDiscovering(); Row s = new Row("#find", busy ? "Ищу устройства…" : "Искать новые устройства"); s.press = () -> { if (busy) blue.cancelDiscovery(); else { found.clear(); if (!blue.startDiscovery()) say("Не удалось изменить"); } }; l.add(s);
      for (final BluetoothDevice d : found.values()) { if (d.getBondState() == BluetoothDevice.BOND_BONDED) continue; Row r = device(d); r.value = d.equals(bonding) ? "Подключаю…" : ""; acts(r, "Подключить", (Runnable) () -> { blue.cancelDiscovery(); bonding = d; say("Подключаю…"); if (!d.createBond()) { bonding = null; say("Не удалось изменить"); } build(); }); l.add(r); }
      Row p = new Row("#remote", "Подключить пульт по Bluetooth"); p.press = () -> open(new Intent(this, Remote.class)); l.add(p);
    }
    Row a = new Row("#android", "Настройки Bluetooth в Android"); a.press = () -> open(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS)); l.add(a); return l;
  }
  private Row device(BluetoothDevice d) { Row r = new Row(d.getAddress(), d.getName() == null ? d.getAddress() : d.getName()); r.info = new String[]{"Тип", T.t(kind(d)), "Адрес", d.getAddress()}; return r; }
  private static int major(BluetoothDevice d) { BluetoothClass c = d.getBluetoothClass(); return c == null ? 0 : c.getMajorDeviceClass(); }
  private static String kind(BluetoothDevice d) {
    int m = major(d); return Remote.remote(d.getName()) ? "Пульт" : m == BluetoothClass.Device.Major.AUDIO_VIDEO ? "Звук" : m == BluetoothClass.Device.Major.PHONE ? "Телефон" : m == BluetoothClass.Device.Major.COMPUTER ? "Компьютер" : m == BluetoothClass.Device.Major.PERIPHERAL ? "Клавиатура, мышь, пульт" : "Другое";
  }
  private static boolean linked(BluetoothDevice d) { try { return (Boolean) d.getClass().getMethod("isConnected").invoke(d); } catch (Throwable t) { return false; } }
  private void connect(BluetoothDevice d, boolean on) {
    boolean sound = major(d) == BluetoothClass.Device.Major.AUDIO_VIDEO, tried = false;
    for (int i = 0; i < 2; i++) if (prof[i] != null && (!on || sound == (i == 1))) try {
      if (on) prof[i].getClass().getMethod("setPriority", BluetoothDevice.class, int.class).invoke(prof[i], d, 100);   // PRIORITY_ON: the system connects it by itself later
      if (on || prof[i].getConnectionState(d) != BluetoothProfile.STATE_DISCONNECTED) tried |= (Boolean) prof[i].getClass().getMethod(on ? "connect" : "disconnect", BluetoothDevice.class).invoke(prof[i], d);
    } catch (Throwable t) { Log.e(TAG, "bluetooth connect", t); }
    if (!tried) say(on ? "Подключите проектор с самого устройства" : "Не удалось изменить");   // a phone connects itself
  }

  // ---- drawing, for a 1920x1080 screen

  private class Screen extends View {
    static final int SHOW = 9; int sel, act = -1, top; String sure; boolean down; final RectF box = new RectF(), tmp = new RectF(); final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG); final TextPaint text = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    Screen(Context c) { super(c); setFocusable(true); setFocusableInTouchMode(true); text.setTypeface(Typeface.create("sans-serif-medium", 0)); }
    void write(Canvas k, String s, float x, float y, float size, int color, float max) { s = T.t(s); text.setTextSize(size); text.setColor(color); if (max > 0) s = TextUtils.ellipsize(s, text, max, TextUtils.TruncateAt.END).toString(); k.drawText(s, x, y, text); }
    float width(String s, float size) { text.setTextSize(size); return text.measureText(T.t(s)); }
    void place(int i) { float y = 166 + (i - top) * 92; box.set(96, y, 1130, y + 84); }
    void button(int i, int n) { float y = 946 - (n - i) * 88; box.set(1204, y, 1800, y + 78); }
    void bars(Canvas k, float x, float y, int level, int ink) { for (int i = 0; i < 4; i++) { fill.setColor(level > i * 25 ? ink : (ink & 0xFFFFFF) | 0x40000000); tmp.set(x + i * 11, y - 8 - i * 7, x + i * 11 + 7, y); k.drawRoundRect(tmp, 2, 2, fill); } }
    void lock(Canvas k, float x, float y, int ink) { fill.setColor(ink); tmp.set(x, y - 15, x + 20, y); k.drawRoundRect(tmp, 3, 3, fill); fill.setStyle(Paint.Style.STROKE); fill.setStrokeWidth(3); tmp.set(x + 4, y - 27, x + 16, y - 15); k.drawArc(tmp, 180, 180, false, fill); k.drawLine(x + 4, y - 21, x + 4, y - 14, fill); k.drawLine(x + 16, y - 21, x + 16, y - 14, fill); fill.setStyle(Paint.Style.FILL); }
    @Override protected void onDraw(Canvas k) {
      k.drawColor(0xFF060607); k.scale(getWidth() / 1920f, getHeight() / 1080f); write(k, bt ? "Bluetooth" : "Wi-Fi", 96, 112, 52, Home.LIGHT, 0); if (rows.isEmpty()) return;
      top = Math.max(Math.min(top, sel), sel - SHOW + 1); top = Math.max(0, Math.min(top, Math.max(0, rows.size() - SHOW)));
      for (int i = top; i < Math.min(rows.size(), top + SHOW); i++) {
        Row r = rows.get(i); place(i); boolean on = i == sel, f = on && act < 0; int ink = r.dim && !f ? Home.GREY : Home.LIGHT; if (f) Home.frame(k, fill, box, 14); else { fill.setColor(on ? 0xFF34373A : Home.DARK); k.drawRoundRect(box, 14, 14, fill); }
        float y = box.centerY() + 11, right = box.right - 30; if (r.level >= 0) { right -= 40; bars(k, right, y + 2, r.level, ink); right -= 20; if (r.lock) { right -= 20; lock(k, right, y + 1, ink); right -= 20; } }
        float w = width(r.value, 30); write(k, r.value, right - w, y, 30, r.mark ? Home.LIGHT : f ? Home.SOFT : Home.GREY, 0); float x = box.left + 32; if (r.mark) { write(k, "✓", x, y, 30, ink, 0); x += 42; } write(k, r.name, x, y, 32, ink, right - w - 24 - x);
      }
      if (rows.size() > SHOW) { fill.setColor(0xFF34373A); k.drawRect(1148, 166, 1152, 986, fill); fill.setColor(Home.GREY); float h = 820f / rows.size(); k.drawRect(1148, 166 + top * h, 1152, 166 + (top + SHOW) * h, fill); }
      Row r = rows.get(sel);
      if (r.acts.length > 0) {
        box.set(1180, 166, 1824, 986); fill.setColor(Home.DARK); k.drawRoundRect(box, 20, 20, fill); write(k, r.name, 1216, 232, 40, Home.LIGHT, 580);
        for (int i = 0; i < r.info.length; i += 2) { float y = 300 + i * 31; write(k, r.info[i], 1216, y, 28, Home.GREY, 260); write(k, r.info[i + 1], 1786 - Math.min(330, width(r.info[i + 1], 28)), y, 28, Home.LIGHT, 332); }
        for (int i = 0; i < r.acts.length; i++) { button(i, r.acts.length); boolean f = i == act; if (f) Home.frame(k, fill, box, 14); else { fill.setColor(0xFF26282B); k.drawRoundRect(box, 14, 14, fill); } write(k, f && r.acts[i].equals(sure) ? "Точно забыть? OK" : r.acts[i], box.left + 30, box.centerY() + 11, 31, Home.LIGHT, 540); }
      }
      if (!msg.isEmpty()) write(k, msg, 480, 110, 32, Home.LIGHT, 1340);
      write(k, act >= 0 ? "OK: выполнить.  Влево: к списку" : r.press != null ? r.key.equals("#on") ? "OK: включить или выключить.  Назад: главный экран" : "OK: открыть.  Назад: главный экран" : "OK или вправо: действия.  Назад: главный экран", 96, 1040, 26, Home.GREY, 0);
    }
    void ok() {
      Row r = rows.get(sel); if (act < 0) { if (r.press != null) r.press.run(); else if (r.acts.length == 1) r.run[0].run(); else if (r.acts.length > 1) act = 0; return; }
      if (r.acts[act].startsWith("Забыть") && !r.acts[act].equals(sure)) { sure = r.acts[act]; return; }
      sure = null; Runnable x = r.run[act]; act = -1; x.run();
    }
    @Override public boolean onKeyDown(int k, KeyEvent e) {
      if (rows.isEmpty()) return super.onKeyDown(k, e); if (PowerMenu.ok(k)) { if (e.getRepeatCount() == 0) down = true; return true; }
      int dx = k == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : k == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 0, dy = k == KeyEvent.KEYCODE_DPAD_DOWN ? 1 : k == KeyEvent.KEYCODE_DPAD_UP ? -1 : 0; if (dx == 0 && dy == 0) return super.onKeyDown(k, e);
      int n = rows.get(sel).acts.length; sure = null;
      if (act >= 0) { if (dx < 0) act = -1; else if (dy != 0) act = Math.max(0, Math.min(n - 1, act + dy)); } else if (dy != 0) sel = Math.max(0, Math.min(rows.size() - 1, sel + dy)); else if (dx > 0 && n > 0) act = 0;
      invalidate(); return true;
    }
    @Override public boolean onKeyUp(int k, KeyEvent e) { if (!PowerMenu.ok(k)) return super.onKeyUp(k, e); if (down) { down = false; ok(); invalidate(); } return true; }
    @Override public boolean onTouchEvent(MotionEvent e) {
      if (e.getAction() != MotionEvent.ACTION_UP || rows.isEmpty()) return true; float x = e.getX() * 1920 / getWidth(), y = e.getY() * 1080 / getHeight();
      for (int i = top; i < Math.min(rows.size(), top + SHOW); i++) { place(i); if (box.contains(x, y)) { boolean same = i == sel; sel = i; act = -1; sure = null; if (same || rows.get(i).press != null) ok(); invalidate(); return true; } }
      int n = rows.get(sel).acts.length; for (int i = 0; i < n; i++) { button(i, n); if (box.contains(x, y)) { if (act != i) sure = null; act = i; ok(); invalidate(); return true; } } return true;
    }
  }
}
