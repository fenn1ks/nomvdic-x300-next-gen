package local.x300.home;

import android.app.Service;
import android.content.*;
import android.graphics.PixelFormat;
import android.os.*;
import android.util.Log;
import android.view.*;
import android.widget.TextView;

/** Optional small line over everything: processor, its temperature, memory. Works only while switched on in the settings. */
public class Monitor extends Service {
  static final String[] CORNERS = {"Выключен", "Слева вверху", "Справа вверху", "Слева внизу", "Справа внизу"};
  private static final int[] GRAVITY = {0, Gravity.TOP | Gravity.LEFT, Gravity.TOP | Gravity.RIGHT, Gravity.BOTTOM | Gravity.LEFT, Gravity.BOTTOM | Gravity.RIGHT};
  static volatile int corner;   // 0 = off
  private final Handler ui = new Handler(); private final Load load = new Load(); private TextView text;

  static void set(Context c, int v) {
    corner = v; c.getSharedPreferences("home", 0).edit().putInt("monitor", v).apply();
    Intent i = new Intent(c, Monitor.class); if (v == 0) c.stopService(i); else c.startService(i);
  }
  private final Runnable tick = new Runnable() { public void run() {
    load.read(Monitor.this);
    text.setText(T.t("ЦП ") + (load.cpu < 0 ? "–" : load.cpu + "%") + (load.temp < 0 ? "" : "  " + load.temp + "°") + "   " + T.t("ОЗУ ") + load.used + T.t(" из ") + load.total + T.t(" МБ"));
    ui.postDelayed(this, load.cpu < 0 ? 1000 : 5000);
  }};
  @Override public int onStartCommand(Intent i, int flags, int id) {
    corner = getSharedPreferences("home", 0).getInt("monitor", 0);
    if (corner <= 0 || corner >= GRAVITY.length) { corner = 0; stopSelf(); return START_NOT_STICKY; }
    WindowManager w = (WindowManager) getSystemService(WINDOW_SERVICE);
    WindowManager.LayoutParams p = new WindowManager.LayoutParams(-2, -2, WindowManager.LayoutParams.TYPE_SYSTEM_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT);
    p.gravity = GRAVITY[corner]; p.setTitle("X300 monitor");
    try {
      if (text == null) {
        TextView t = new TextView(this); t.setTextColor(Home.LIGHT); t.setBackgroundColor(0xB0000000); t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, getResources().getDisplayMetrics().heightPixels * 26 / 1080f); t.setPadding(16, 6, 16, 6);
        w.addView(t, p); text = t; tick.run();
      } else w.updateViewLayout(text, p);
    } catch (RuntimeException x) { Log.e("X300Home", "monitor", x); corner = 0; stopSelf(); return START_NOT_STICKY; }   // no permission to draw over other apps
    return START_STICKY;
  }
  @Override public void onDestroy() { ui.removeCallbacks(tick); if (text != null) ((WindowManager) getSystemService(WINDOW_SERVICE)).removeView(text); text = null; }
  @Override public IBinder onBind(Intent i) { return null; }
}