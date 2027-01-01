package local.x300.home;

import android.content.*;
import android.graphics.*;
import android.os.*;
import android.util.Log;
import android.view.*;

/**
 * Our menu of the power button. The system itself opens the menu of SystemUI on this button and cannot be told otherwise,
 * so we wait for that menu, cover it with ours and close it. Before opening it the system sends com.proj.Finish; others send it too,
 * therefore the property mstar.PowerDialogisShowed decides. The "settings" button starts a service of SystemUI that sends the same broadcast about 0.3 s
 * before its panel appears: ours opens at once, above that place, so the stock panel is never seen.
 */
public class PowerMenu extends BroadcastReceiver {
  static final String FINISH = "com.proj.Finish", SHOWN = "mstar.PowerDialogisShowed", OURS = "x300";
  private static final Handler ui = new Handler(Looper.getMainLooper());
  private static Panel open; private static int left; private static long handled; static volatile boolean masked;

  @Override public void onReceive(Context context, Intent i) {
    if (i.hasExtra(OURS)) return;
    final Context c = context.getApplicationContext(); if (settingsKey(c)) { quick(c); return; } boolean waiting = left > 0; left = 150;
    if (!waiting) ui.post(new Runnable() { public void run() {
      if ("true".equals(Hw.prop(SHOWN))) { left = 0; if (open != null) open.close(); else new Panel(c).show(); closeStock(c, SHOWN, 5); }
      else if (--left > 0) ui.postDelayed(this, 10);
    } });
  }
  /** True once per press: the service behind the "settings" button has just started. */
  private static boolean settingsKey(Context c) {
    for (android.app.ActivityManager.RunningServiceInfo s : ((android.app.ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE)).getRunningServices(200))
      if (s.service.getClassName().endsWith(".StartMySingalService") && s.activeSince != handled) { handled = s.activeSince; return true; }
    return false;
  }
  private static void quick(final Context c) {
    final boolean shut = QuickMenu.isOpen(); if (!shut) QuickMenu.show(c, QuickMenu.SOUND);
    new Thread(() -> {   // The stock panel also sets the lamp to full or Eco by itself: keep the user's choice
      int led = -1; try { led = Hw.led(); } catch (Throwable t) { Log.e("X300Home", "lamp", t); }
      if (led > Hw.LED_FULL) { masked = true; Hw.mask(true); }
      boolean seen = false;
      for (int n = 0; n < 100; n++) {
        boolean on = "true".equals(Hw.prop(QuickMenu.SHOWN)); if (on) { seen = true; if (n % 5 == 0) c.sendBroadcast(new Intent(FINISH).putExtra(OURS, true)); } else if (seen) break;
        SystemClock.sleep(20);
      }
      Hw.mask(false); masked = false;
      if (shut) ui.postDelayed(QuickMenu::shut, 60);
      try { int now = Hw.led(); Log.i("X300Home", "settings button, stock panel " + (seen ? "closed" : "did not come") + ", lamp " + led + " -> " + now); if (led >= 0 && now != led) Hw.led(c, led); } catch (Throwable t) { Log.e("X300Home", "lamp", t); }
    }).start();
  }
  /** The stock menu may not be listening yet, so repeat. */
  private static void closeStock(final Context c, final String shown, final int tries) {
    if (tries == 0 || !"true".equals(Hw.prop(shown))) return;
    c.sendBroadcast(new Intent(FINISH).putExtra(OURS, true)); ui.postDelayed(() -> closeStock(c, shown, tries - 1), 200);
  }
  /** Sleep timer: switches off at once. */
  static void off(Context c) { if (open == null) new Panel(c).show(); if (open != null) open.run(0); else new Thread(() -> work(c, 0)).start(); }

  private static void work(Context c, int what) {
    Log.i("X300Home", "power menu: " + what);
    try { if (what == 0) Hw.powerOff(c); else if (what == 1) Hw.lightOff(); else Hw.restart(); } catch (Throwable t) { Log.e("X300Home", "power", t); }
  }

  static boolean ok(int k) { return k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_ENTER || k == KeyEvent.KEYCODE_NUMPAD_ENTER; }

  private static class Panel extends View {
    static final String[] NAME = {"Выключить полностью", "Погасить экран", "Перезапустить", "Bluetooth-колонка"};
    static final String[] NOTE = {"Включить снова: кнопкой питания на пульте", "Звук останется. Любая кнопка включит экран", "Займёт около минуты", "Музыка с телефона через динамики проектора"};
    final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), text = new Paint(Paint.ANTI_ALIAS_FLAG); final RectF box = new RectF(); int sel; boolean down; String busy;
    final Runnable timeout = this::close;
    final BroadcastReceiver away = new BroadcastReceiver() { @Override public void onReceive(Context c, Intent i) { if ("homekey".equals(i.getStringExtra("reason"))) close(); } };
    Panel(Context c) { super(c); text.setTypeface(Typeface.create("sans-serif-medium", 0)); setFocusable(true); setFocusableInTouchMode(true); }
    WindowManager wm() { return (WindowManager) getContext().getSystemService(Context.WINDOW_SERVICE); }
    void show() {
      WindowManager.LayoutParams p = new WindowManager.LayoutParams(-1, -1, WindowManager.LayoutParams.TYPE_SYSTEM_ALERT, WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT); p.setTitle("X300 power");
      try { wm().addView(this, p); } catch (RuntimeException x) { Log.e("X300Home", "power window", x); return; }
      open = this; getContext().registerReceiver(away, new IntentFilter(Intent.ACTION_CLOSE_SYSTEM_DIALOGS)); requestFocus(); postDelayed(timeout, 20000);
    }
    void close() {
      if (busy != null) return; if (open == this) open = null; removeCallbacks(timeout); if (!isAttachedToWindow()) return;
      try { getContext().unregisterReceiver(away); } catch (IllegalArgumentException x) { /* closed already */ } wm().removeView(this);
    }
    void run(final int what) {
      if (busy != null) return; removeCallbacks(timeout);
      if (what == 0 || what == 2) {
        busy = what == 0 ? "Выключаю…" : "Перезапускаю…"; invalidate();
        postDelayed(() -> { busy = null; close(); }, 30000);   // it did not work: do not leave a dead screen
      } else { close(); if (what == 3) { getContext().startActivity(new Intent(getContext(), Speaker.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return; } }
      ui.postDelayed(() -> new Thread(() -> work(getContext(), what)).start(), 400);   // the text must reach the screen first
    }
    void move(int d) { sel = (sel + d + 4) % 4; removeCallbacks(timeout); postDelayed(timeout, 20000); invalidate(); }
    @Override public boolean onKeyDown(int k, KeyEvent e) {
      if (busy != null) return true;
      if (k == KeyEvent.KEYCODE_DPAD_UP) move(-1); else if (k == KeyEvent.KEYCODE_DPAD_DOWN) move(1);
      else if (ok(k) || k == KeyEvent.KEYCODE_BACK) { if (e.getRepeatCount() == 0) down = true; } else return super.onKeyDown(k, e);
      return true;
    }
    // On release: otherwise the end of the press would switch the light on again or reach the application below
    @Override public boolean onKeyUp(int k, KeyEvent e) {
      if (busy == null && down) { if (ok(k)) { down = false; run(sel); } else if (k == KeyEvent.KEYCODE_BACK) { down = false; close(); } }
      return true;
    }
    @Override protected void onDraw(Canvas k) {
      k.scale(getWidth() / 1920f, getHeight() / 1080f); k.drawColor(busy != null ? 0xFF0B0B0C : 0xB3000000);
      if (busy != null) { String s = T.t(busy); text.setTextSize(46); text.setColor(Home.LIGHT); k.drawText(s, 960 - text.measureText(s) / 2, 556, text); return; }
      box.set(560, 244, 1360, 836); fill.setColor(0xF2151617); k.drawRoundRect(box, 24, 24, fill);
      for (int i = 0; i < 4; i++) {
        float y = 268 + i * 138; boolean f = i == sel; if (f) { box.set(584, y, 1336, y + 130); Home.frame(k, fill, box, 16); }
        text.setTextSize(38); text.setColor(Home.LIGHT); k.drawText(T.t(NAME[i]), 624, y + 58, text);
        text.setTextSize(26); text.setColor(f ? Home.SOFT : Home.GREY); k.drawText(T.t(NOTE[i]), 624, y + 100, text);
      }
    }
  }
}
