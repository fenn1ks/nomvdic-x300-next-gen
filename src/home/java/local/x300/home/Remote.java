package local.x300.home;

import android.Manifest;
import android.app.Activity;
import android.bluetooth.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.os.*;
import android.util.Log;
import android.view.*;

/** Connects the remote control by Bluetooth. The same steps as in the stock screen: find a device named NOMVDIC or ViewSonic, bond, connect as an input device. */
public class Remote extends Activity {
  private static final int INPUT = 4;   // BluetoothProfile.INPUT_DEVICE, hidden in the SDK
  private static final String INPUT_STATE = "android.bluetooth.input.profile.action.CONNECTION_STATE_CHANGED";
  private static final int SEARCH = 0, BOND = 1, CONNECT = 2, DONE = 3, NONE = 4, FAIL = 5, NO_BT = 6;
  private static final String[] TITLE = {"Ищу пульт…", "Пульт найден, сопрягаю…", "Подключаю…", "Пульт подключён", "Пульт не найден", "Пульт не подключился", "Bluetooth не включился"};
  private final Handler ui = new Handler(Looper.getMainLooper());
  private BluetoothAdapter bt; private BluetoothProfile input; private BluetoothDevice device; private Screen view; private int state = SEARCH, tries; private boolean running, turnedOn; private long until;
  private final Runnable timeout = () -> finishWith(state == SEARCH ? NONE : FAIL);

  private final BroadcastReceiver events = new BroadcastReceiver() { @Override public void onReceive(Context c, Intent i) {
    if (!running) return; String a = i.getAction(); BluetoothDevice d = i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
    if (BluetoothAdapter.ACTION_STATE_CHANGED.equals(a)) { if (i.getIntExtra(BluetoothAdapter.EXTRA_STATE, 0) == BluetoothAdapter.STATE_ON) search(); }
    else if (BluetoothDevice.ACTION_FOUND.equals(a) || BluetoothDevice.ACTION_NAME_CHANGED.equals(a)) { String n = i.getStringExtra(BluetoothDevice.EXTRA_NAME); if (BluetoothDevice.ACTION_FOUND.equals(a)) Log.i("X300Home", "bluetooth device seen"); if (state == SEARCH && d != null && remote(n == null ? d.getName() : n)) found(d); }
    else if (BluetoothAdapter.ACTION_DISCOVERY_FINISHED.equals(a)) { if (state == SEARCH) { if (SystemClock.elapsedRealtime() < until) bt.startDiscovery(); else finishWith(NONE); } }
    else if (d == null || !d.equals(device)) return;
    else if (BluetoothDevice.ACTION_BOND_STATE_CHANGED.equals(a)) {
      int s = i.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, 0);
      if (s == BluetoothDevice.BOND_BONDED) connect(); else if (s == BluetoothDevice.BOND_NONE && state == BOND) { if (++tries < 4) ui.postDelayed(Remote.this::bond, 1500); else finishWith(FAIL); }
    } else if (INPUT_STATE.equals(a)) {
      int s = i.getIntExtra(BluetoothProfile.EXTRA_STATE, 0);
      if (s == BluetoothProfile.STATE_CONNECTED) finishWith(DONE); else if (s == BluetoothProfile.STATE_DISCONNECTED && state == CONNECT && ++tries < 6) ui.postDelayed(Remote.this::connect, 1500);
    }
  }};

  static boolean remote(String name) { return "NOMVDIC".equalsIgnoreCase(name) || "ViewSonic".equalsIgnoreCase(name); }

  @Override protected void onCreate(Bundle b) { super.onCreate(b); bt = BluetoothAdapter.getDefaultAdapter(); view = new Screen(this); setContentView(view); view.requestFocus(); }
  @Override protected void onStart() {
    super.onStart(); IntentFilter f = new IntentFilter();
    for (String s : new String[]{BluetoothAdapter.ACTION_STATE_CHANGED, BluetoothDevice.ACTION_FOUND, BluetoothDevice.ACTION_NAME_CHANGED, BluetoothAdapter.ACTION_DISCOVERY_FINISHED, BluetoothDevice.ACTION_BOND_STATE_CHANGED, INPUT_STATE}) f.addAction(s);
    registerReceiver(events, f);
    if (checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) requestPermissions(new String[]{Manifest.permission.ACCESS_COARSE_LOCATION}, 1); else begin();   // Android gives found devices only with this permission
  }
  @Override public void onRequestPermissionsResult(int r, String[] p, int[] g) { if (g.length > 0 && g[0] == PackageManager.PERMISSION_GRANTED) begin(); else finish(); }
  @Override protected void onStop() {
    boolean ok = state == DONE; stop(); unregisterReceiver(events); if (input != null && bt != null) bt.closeProfileProxy(INPUT, input); input = null;
    if (turnedOn && !ok && bt != null) bt.disable(); turnedOn = false; super.onStop();   // leave Bluetooth as it was
  }

  private void begin() {
    ui.removeCallbacksAndMessages(null); if (bt == null) { finishWith(NO_BT); return; }
    running = true; device = null; tries = 0;
    if (input == null) bt.getProfileProxy(this, new BluetoothProfile.ServiceListener() {
      @Override public void onServiceConnected(int p, BluetoothProfile x) { input = x; if (state == CONNECT) connect(); }
      @Override public void onServiceDisconnected(int p) { input = null; }
    }, INPUT);
    set(SEARCH); until = SystemClock.elapsedRealtime() + 60000; ui.postDelayed(timeout, 75000);
    if (bt.isEnabled()) search(); else { turnedOn = true; if (!bt.enable()) finishWith(NO_BT); }
  }
  private void search() { if (state == SEARCH && !bt.isDiscovering()) bt.startDiscovery(); }
  private void found(BluetoothDevice d) {
    device = d; tries = 0; bt.cancelDiscovery(); ui.removeCallbacks(timeout); ui.postDelayed(timeout, 45000); Log.i("X300Home", "remote found, bond " + d.getBondState());
    if (d.getBondState() == BluetoothDevice.BOND_BONDED) connect(); else { set(BOND); bond(); }
  }
  private void bond() { if (running && state == BOND && device.getBondState() == BluetoothDevice.BOND_NONE) device.createBond(); }
  private void connect() {
    if (!running) return; set(CONNECT); if (input == null) return;
    if (input.getConnectionState(device) == BluetoothProfile.STATE_CONNECTED) { finishWith(DONE); return; }
    try {
      input.getClass().getMethod("setPriority", BluetoothDevice.class, int.class).invoke(input, device, 100);   // PRIORITY_ON: the system connects it by itself later
      input.getClass().getMethod("connect", BluetoothDevice.class).invoke(input, device);
    } catch (Throwable t) { Log.e("X300Home", "remote connect", t); finishWith(FAIL); }
  }
  private void set(int s) { state = s; view.invalidate(); }
  private void stop() { running = false; ui.removeCallbacksAndMessages(null); if (bt != null && bt.isDiscovering()) bt.cancelDiscovery(); }   // the search slows Wi-Fi down
  private void finishWith(int s) { stop(); set(s); Log.i("X300Home", "remote: " + TITLE[s]); }

  private class Screen extends View {
    final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG); final Typeface medium = Typeface.create("sans-serif-medium", 0), normal = Typeface.create("sans-serif", 0);
    boolean held;
    Screen(Context c) { super(c); setFocusable(true); setFocusableInTouchMode(true); }
    void line(Canvas k, String s, float y, float size, int color, Typeface f) { s = T.t(s); text.setTypeface(f); text.setTextSize(size); text.setColor(color); k.drawText(s, 96, y, text); }
    @Override protected void onDraw(Canvas k) {
      k.drawColor(0xFF060607); k.scale(getWidth() / 1920f, getHeight() / 1080f);
      line(k, "Пульт по Bluetooth", 110, 52, Home.LIGHT, medium); line(k, TITLE[state], 420, 64, Home.LIGHT, medium);
      if (state == SEARCH) { line(k, "Включите на пульте режим сопряжения и держите пульт рядом с проектором.", 500, 34, Home.SOFT, normal); line(k, "Обычно для этого 3 секунды удерживают вместе «Настройки» и «Назад».", 550, 34, Home.SOFT, normal); }
      if (state == NONE || state == FAIL) line(k, "Без Bluetooth пульт продолжает работать по инфракрасному лучу.", 500, 34, Home.SOFT, normal);
      line(k, state >= NONE ? "OK: ещё раз.  Назад: настройки" : "Назад: настройки", 1035, 26, Home.GREY, normal);
    }
    // "Back" is a part of the pairing combination: only a short press closes the screen
    @Override public boolean onKeyDown(int c, KeyEvent e) { if (c != KeyEvent.KEYCODE_BACK) return super.onKeyDown(c, e); held = e.getRepeatCount() > 0; return true; }
    @Override public boolean onKeyUp(int c, KeyEvent e) {
      if (c == KeyEvent.KEYCODE_BACK) { if (!held && e.getEventTime() - e.getDownTime() < 700) finish(); return true; }
      if (c != KeyEvent.KEYCODE_DPAD_CENTER && c != KeyEvent.KEYCODE_ENTER && c != KeyEvent.KEYCODE_NUMPAD_ENTER) return super.onKeyUp(c, e);
      if (state >= NONE) begin(); else if (state == DONE) finish(); return true;
    }
    @Override public boolean onTouchEvent(MotionEvent e) { if (e.getAction() == MotionEvent.ACTION_UP && state >= NONE) begin(); return true; }
  }
}