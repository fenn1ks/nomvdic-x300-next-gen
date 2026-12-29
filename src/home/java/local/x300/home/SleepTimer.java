package local.x300.home;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.os.*;
import android.util.Log;
import android.view.*;

/**
 * Sleep timer. Android wakes this receiver twice: a minute before the end (warning, any button cancels) and at the end (power off).
 * Counts from the start of the system, so a jump of the clock does not matter; nothing stays in memory while it waits.
 */
public class SleepTimer extends BroadcastReceiver {
  static final int[] MINUTES = {0, 30, 60, 120, 180, 240, 480, 720};
  static final String[] NAMES = {"Выключен", "30 минут", "1 час", "2 часа", "3 часа", "4 часа", "8 часов", "12 часов"};
  private static final String WARN = "warn", OFF = "off", SET = "set"; private static final long WARNING = 60000, LATE = 30000;
  private static Panel open;

  private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("sleep", 0); }
  private static String boot() { try (java.io.BufferedReader r = new java.io.BufferedReader(new java.io.FileReader("/proc/sys/kernel/random/boot_id"))) { return r.readLine(); } catch (java.io.IOException e) { return ""; } }
  /** Milliseconds to the end, 0 = the timer is off. */
  static long left(Context c) { SharedPreferences p = prefs(c); return boot().equals(p.getString("boot", "")) ? Math.max(0, p.getLong("at", 0) - SystemClock.elapsedRealtime()) : 0; }
  static int mode(Context c) { return left(c) == 0 ? 0 : prefs(c).getInt("mode", 0); }
  static String text(Context c) {
    int m = mode(c); if (m == 0) return NAMES[0]; long min = (left(c) + 59999) / 60000;
    return T.t(NAMES[m]) + T.t(", осталось ") + (min >= 60 ? min / 60 + T.t(" ч ") : "") + min % 60 + T.t(" мин");
  }
  static void set(Context c, int mode) { start(c, mode, MINUTES[mode] * 60000L); }

  private static PendingIntent alarm(Context c, String action) { return PendingIntent.getBroadcast(c, 0, new Intent(c, SleepTimer.class).setAction(action), PendingIntent.FLAG_UPDATE_CURRENT); }
  private static void start(Context c, int mode, long ms) {
    AlarmManager a = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE); a.cancel(alarm(c, WARN)); a.cancel(alarm(c, OFF));
    if (ms <= 0) { prefs(c).edit().clear().apply(); return; }
    long at = SystemClock.elapsedRealtime() + ms; prefs(c).edit().putInt("mode", mode).putLong("at", at).putString("boot", boot()).commit();
    a.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at - WARNING, alarm(c, WARN));
    a.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, alarm(c, OFF));
  }

  @Override public void onReceive(Context context, Intent i) {
    final Context c = context.getApplicationContext(); String s = i.getAction();
    if (SET.equals(s)) { start(c, 1, i.getIntExtra("sec", 0) * 1000L); return; }   // for tests through ADB: the receiver is closed to other applications
    SharedPreferences p = prefs(c); long late = SystemClock.elapsedRealtime() - p.getLong("at", 0) + (WARN.equals(s) ? WARNING : 0);
    // The projector was switched off and on again meanwhile, or the timer was cancelled: do not switch it off now
    if (!boot().equals(p.getString("boot", "")) || late > LATE || late < -5000) { Log.i("X300Home", "sleep timer: too late, ignored"); start(c, 0, 0); if (open != null) open.close(); return; }
    if (WARN.equals(s)) { if (open == null) new Panel(c).show(); return; }
    if (!OFF.equals(s)) return;
    if (open != null) open.close(); start(c, 0, 0); Log.i("X300Home", "sleep timer: power off");
    PowerMenu.off(c);
  }

  private static class Panel extends View {
    final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), text = new Paint(Paint.ANTI_ALIAS_FLAG); final RectF box = new RectF();
    final Runnable tick = new Runnable() { public void run() { invalidate(); postDelayed(this, 1000); } };
    final BroadcastReceiver home = new BroadcastReceiver() { @Override public void onReceive(Context c, Intent i) { stay(); } };
    Panel(Context c) { super(c); text.setTypeface(Typeface.create("sans-serif-medium", 0)); setFocusable(true); setFocusableInTouchMode(true); }
    WindowManager wm() { return (WindowManager) getContext().getSystemService(Context.WINDOW_SERVICE); }
    void show() {
      WindowManager.LayoutParams p = new WindowManager.LayoutParams(-1, -1, WindowManager.LayoutParams.TYPE_SYSTEM_ALERT, WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT); p.setTitle("X300 sleep");
      try { wm().addView(this, p); } catch (RuntimeException x) { Log.e("X300Home", "sleep window", x); return; }
      open = this; getContext().registerReceiver(home, new IntentFilter(Intent.ACTION_CLOSE_SYSTEM_DIALOGS)); requestFocus(); post(tick);
    }
    void close() { if (open == this) open = null; removeCallbacks(tick); if (!isAttachedToWindow()) return; try { getContext().unregisterReceiver(home); } catch (IllegalArgumentException x) { /* closed already */ } wm().removeView(this); }
    void stay() { if (open != this) return; start(getContext(), 0, 0); Log.i("X300Home", "sleep timer: cancelled"); close(); }
    @Override public boolean onKeyDown(int k, KeyEvent e) { return true; }
    @Override public boolean onKeyUp(int k, KeyEvent e) { stay(); return true; }   // on release, so that the application below does not get the end of this press
    @Override public boolean onTouchEvent(MotionEvent e) { if (e.getAction() == MotionEvent.ACTION_UP) stay(); return true; }
    @Override protected void onDraw(Canvas k) {
      k.scale(getWidth() / 1920f, getHeight() / 1080f); box.set(560, 800, 1360, 980); fill.setColor(0xF2151617); k.drawRoundRect(box, 24, 24, fill);
      line(k, T.t("Выключение через ") + (left(getContext()) + 999) / 1000 + T.t(" с"), 880, 46, Home.LIGHT); line(k, T.t("Любая кнопка: не выключать"), 940, 30, Home.GREY);
    }
    void line(Canvas k, String s, float y, float size, int color) { text.setTextSize(size); text.setColor(color); k.drawText(s, 960 - text.measureText(s) / 2, y, text); }
  }
}