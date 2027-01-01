package local.x300.home;

import android.app.Activity;
import android.bluetooth.*;
import android.content.*;
import android.graphics.*;
import android.os.*;
import android.util.Log;
import android.view.*;

/**
 * The projector as a Bluetooth speaker for a phone. The Bluetooth application of this firmware has two modes: 0 = sends sound to headphones, 1 = receives it;
 * the change needs a restart of Bluetooth. Unlike the stock screen we do not remove the pairing of connected devices (the remote control is one of them).
 */
public class Speaker extends Activity {
  private static final int SINK = 11; private static final String READY = "btModeSet", SINK_STATE = "android.bluetooth.a2dp-sink.profile.action.CONNECTION_STATE_CHANGED";
  private static final Object LOCK = new Object(); private static volatile Speaker shown;
  private final Handler ui = new Handler(Looper.getMainLooper()); private final BluetoothAdapter bt = BluetoothAdapter.getDefaultAdapter();
  private Screen view; private String state = "Включаю режим колонки…"; private BluetoothDevice phone; private BluetoothProfile sink; private boolean ready;
  /** Our own sound for this mode: a start point to be tuned by ear, not a measured result. */
  static final int[] DEF = {2, -3, 1, 3, 5}; private int[] level; private int band; private boolean held;
  static boolean open() { return shown != null; }
  static int[] saved(Context c) { int[] v = DEF.clone(); String[] q = c.getSharedPreferences("speaker", 0).getString("eq", "").split(","); if (q.length == 5) for (int k = 0; k < 5; k++) v[k] = Hw.num(q[k], DEF[k]); return v; }
  static void sound(Context c, int[] v) { c.startService(new Intent().setClassName("local.x300.sound", "local.x300.sound.SoundService").putExtra("temp", v).putExtra("delay", 50)); }
  private void level(int[] v) { level = v; String s = ""; for (int x : v) s += (s.isEmpty() ? "" : ",") + x; getSharedPreferences("speaker", 0).edit().putString("eq", s).apply(); sound(this, v); view.invalidate(); }
  static void soundBack(Context c) {
    try {
      int m = Hw.db(c, Hw.SOUND, "SoundMode"); if (m >= 0) Hw.sound(m);
      if (m == 1) for (int hz : Sound.HZ5) Hw.call(Hw.tv(), "SendCmdToTVOS", Hw.CMD_BAND, Hw.db(c, Hw.SYSTEM, "u8EQ" + hz), hz, 0);
    } catch (Throwable t) { Log.e("X300Home", "speaker sound", t); }
    c.startService(new Intent().setClassName("local.x300.sound", "local.x300.sound.SoundService").putExtra("temp", new int[0]).putExtra("delay", 400));
  }
  private final Runnable dark = () -> new Thread(() -> { try { Hw.lightOff(); } catch (Throwable t) { Log.e("X300Home", "speaker light", t); } }).start();
  private final BroadcastReceiver events = new BroadcastReceiver() { @Override public void onReceive(Context c, Intent i) {
    BluetoothDevice d = i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE); int s = i.getIntExtra(BluetoothProfile.EXTRA_STATE, 0); if (d == null || !ready) return;
    if (s == BluetoothProfile.STATE_CONNECTED) connected(d);
    else if (s == BluetoothProfile.STATE_DISCONNECTED && (phone == null || d.equals(phone))) { phone = null; ui.removeCallbacks(dark); say("Готово к подключению"); }
  } };

  @Override protected void onCreate(Bundle b) {
    super.onCreate(b); level = saved(this); getSharedPreferences("speaker", 0).edit().putBoolean("auto", false).apply();
    view = new Screen(this); setContentView(view); getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); shown = this;
    registerReceiver(events, new IntentFilter(SINK_STATE));
    if (bt == null) { say("Bluetooth не включился"); return; }
    final Context c = getApplicationContext();
    new Thread(() -> { boolean ok = change(c, 1, true); if (shown == this) ui.post(() -> started(ok)); }).start();
  }
  private void say(String s) { state = s; view.invalidate(); }
  private void connected(BluetoothDevice d) {
    phone = d; getSharedPreferences("speaker", 0).edit().putString("last", d.getAddress()).apply(); say("Подключён"); ui.removeCallbacks(dark); ui.postDelayed(dark, 8000);
  }
  private void started(boolean ok) {
    if (shown != this) return; if (!ok) { say("Bluetooth не включился"); return; }
    ready = true; say("Готово к подключению"); visible(); sound(this, level);
    new Thread(() -> { try { Hw.proj("setAudioPath", "0"); Hw.proj("setLedState", "6,1,0"); } catch (Throwable t) { Log.e("X300Home", "speaker led", t); } }).start();
    bt.getProfileProxy(this, new BluetoothProfile.ServiceListener() {
      public void onServiceConnected(int p, BluetoothProfile x) {
        if (shown != Speaker.this) { bt.closeProfileProxy(SINK, x); return; }
        sink = x; if (!x.getConnectedDevices().isEmpty()) { connected(x.getConnectedDevices().get(0)); return; }
        String last = getSharedPreferences("speaker", 0).getString("last", "");
        for (BluetoothDevice d : bt.getBondedDevices()) if (d.getAddress().equals(last)) call(x, "connect", d);
      }
      public void onServiceDisconnected(int p) { sink = null; }
    }, SINK);
  }
  private void visible() { try { BluetoothAdapter.class.getMethod("setScanMode", int.class, int.class).invoke(bt, BluetoothAdapter.SCAN_MODE_CONNECTABLE_DISCOVERABLE, 300); } catch (Throwable t) { Log.e("X300Home", "speaker visible", t); } }
  private static void call(BluetoothProfile p, String m, BluetoothDevice d) { try { p.getClass().getMethod(m, BluetoothDevice.class).invoke(p, d); } catch (Throwable t) { Log.e("X300Home", "speaker " + m, t); } }

  @Override protected void onStop() { super.onStop(); leave(); if (!isFinishing()) finish(); }   // the Home button too
  @Override protected void onDestroy() { super.onDestroy(); leave(); }
  private void leave() {
    if (shown != this) return; final boolean wasReady = ready; shown = null; ready = false; ui.removeCallbacks(dark); unregisterReceiver(events);
    if (bt == null) return;
    if (sink != null) { if (phone != null) call(sink, "disconnect", phone); bt.closeProfileProxy(SINK, sink); }
    final Context c = getApplicationContext();
    final boolean tuned = wasReady;
    new Thread(() -> {
      if (tuned) soundBack(c);
      try { Hw.proj("setLedState", "6,0,0"); } catch (Throwable t) { Log.e("X300Home", "speaker led", t); }
      SharedPreferences p = c.getSharedPreferences("speaker", 0); if (shown == null && p.getBoolean("back", false) && change(c, 0, false)) p.edit().remove("back").apply();
    }).start();
  }

  static int mode(Context c) { return android.provider.Settings.Global.getInt(c.getContentResolver(), "bt_svcst_TV_mode", 1) == 0 ? 1 : 0; }
  /** Changes the mode and restarts Bluetooth, about ten seconds. Remembers that the old mode must come back. */
  private static boolean change(Context c, int mode, boolean remember) {
    synchronized (LOCK) {
      try {
        BluetoothAdapter a = BluetoothAdapter.getDefaultAdapter(); if (!on(a)) return false;
        if (mode(c) == mode) return true;
        if (remember) c.getSharedPreferences("speaker", 0).edit().putBoolean("back", true).commit();
        Hw.prop(READY, "0"); c.sendBroadcast(new Intent("com.proj.action.BTmodeSet").putExtra("BTmode", mode));
        for (int i = 0; i < 50 && !"1".equals(Hw.prop(READY)); i++) Thread.sleep(200);
        Log.i("X300Home", "bluetooth mode " + mode + ", ready " + Hw.prop(READY));
        a.disable(); for (int i = 0; i < 75 && a.getState() != BluetoothAdapter.STATE_OFF; i++) Thread.sleep(200);
        return on(a) && mode(c) == mode;
      } catch (InterruptedException e) { return false; }
    }
  }
  private static boolean on(BluetoothAdapter a) throws InterruptedException {
    if (a.getState() == BluetoothAdapter.STATE_ON) return true;
    a.enable(); for (int i = 0; i < 100 && a.getState() != BluetoothAdapter.STATE_ON; i++) Thread.sleep(200); return a.getState() == BluetoothAdapter.STATE_ON;
  }

  private class Screen extends View {
    final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG); final Bitmap icon; final RectF box = new RectF(); boolean down;
    Screen(Context c) { super(c); text.setTypeface(Typeface.create("sans-serif-medium", 0)); icon = Home.bitmap(c.getDrawable(R.drawable.bt), 120); setFocusable(true); setFocusableInTouchMode(true); requestFocus(); }
    @Override public boolean onKeyDown(int k, KeyEvent e) {
      if (PowerMenu.ok(k)) { if (e.getRepeatCount() == 0) { down = true; held = false; e.startTracking(); } else if (e.isLongPress() && ready) { held = true; level(DEF.clone()); } return true; }
      if (ready && (k == KeyEvent.KEYCODE_DPAD_LEFT || k == KeyEvent.KEYCODE_DPAD_RIGHT)) { band = Math.max(0, Math.min(4, band + (k == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 1))); wait8(); invalidate(); return true; }
      if (ready && (k == KeyEvent.KEYCODE_DPAD_UP || k == KeyEvent.KEYCODE_DPAD_DOWN)) { int[] v = level.clone(); v[band] = Math.max(-5, Math.min(5, v[band] + (k == KeyEvent.KEYCODE_DPAD_UP ? 1 : -1))); if (v[band] != level[band]) level(v); wait8(); return true; }
      return super.onKeyDown(k, e);
    }
    /** While the bands are being changed the screen stays on. */
    void wait8() { ui.removeCallbacks(dark); if (phone != null) ui.postDelayed(dark, 20000); }
    @Override public boolean onKeyUp(int k, KeyEvent e) { if (!PowerMenu.ok(k)) return super.onKeyUp(k, e); if (down && !held) { ui.removeCallbacks(dark); ui.postDelayed(dark, 300); } down = false; return true; }
    void line(Canvas k, String s, float y, float size, int color) { text.setTextSize(size); text.setColor(color); k.drawText(s, 960 - text.measureText(s) / 2, y, text); }
    @Override protected void onDraw(Canvas k) {
      k.scale(getWidth() / 1920f, getHeight() / 1080f); k.drawColor(0xFF0B0B0C); k.drawBitmap(icon, 900, 70, text);
      line(k, T.t("Bluetooth-колонка"), 262, 54, Home.LIGHT); line(k, T.t(state) + (phone != null && phone.getName() != null ? ": " + phone.getName() : ""), 330, 38, Home.LIGHT);
      if (ready && phone == null) line(k, T.t("На телефоне откройте Bluetooth и выберите ") + bt.getName(), 386, 32, Home.GREY);
      if (ready && phone != null) line(k, T.t("Экран погаснет сам, музыка продолжит играть"), 386, 32, Home.GREY);
      if (ready) for (int i = 0; i < 5; i++) {
        float x = 360 + i * 300, top = 540, h = 260, zero = top + h / 2, y = zero - level[i] * h / 10; boolean f = i == band; int ink = f ? Home.INK : Home.LIGHT;
        if (f) { box.set(x - 140, 456, x + 140, 936); text.setColor(Home.LIGHT); k.drawRoundRect(box, 16, 16, text); }
        middle(k, (level[i] > 0 ? "+" : "") + level[i] + T.t(" дБ"), x, 510, 34, ink);
        text.setColor(f ? 0xFFC9C5BB : 0xFF2A2B2D); k.drawRect(x - 5, top, x + 5, top + h, text); text.setColor(ink); k.drawRect(x - 5, Math.min(y, zero), x + 5, Math.max(y, zero), text); k.drawCircle(x, y, 16, text);
        String[] s = T.t(Home.BAND[i]).split(", "); middle(k, s[0], x, 866, 27, ink); middle(k, s[1], x, 908, 26, f ? Home.INK : Home.GREY);
      }
      line(k, T.t(ready ? "Стрелки: настроить звук.  OK: погасить экран.  Удерживать OK: вернуть исходные.  Назад: выйти" : "Назад: выйти"), 1010, 28, Home.GREY);
    }
    void middle(Canvas k, String s, float x, float y, float size, int color) { text.setTextSize(size); text.setColor(color); k.drawText(s, x - text.measureText(s) / 2, y, text); }
  }
}
