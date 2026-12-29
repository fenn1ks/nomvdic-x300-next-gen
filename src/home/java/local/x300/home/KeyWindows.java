package local.x300.home;

import android.content.*;
import android.graphics.*;
import android.os.*;
import android.util.Log;
import android.view.*;

/** Windows of two remote control buttons, instead of the stock ones: "source" (key 2336) and "focus" (key 282). The system only sends a broadcast. */
public class KeyWindows extends BroadcastReceiver {
  static final String SOURCE = "com.proj.hobby.source.select.view", FOCUS = "com.proj.hobby.focus.key", AUDIO = "com.proj.hobby.settingAudioMode";
  private static Panel open;

  @Override public void onReceive(Context c, Intent i) {
    boolean source = SOURCE.equals(i.getAction());
    if (open != null && open.source && source) { open.move(1); return; }   // the same button again: next source
    if (open != null) open.close();
    if (AUDIO.equals(i.getAction())) { QuickMenu.show(c, QuickMenu.SOUND); return; }   // "User" sound in the stock panel: ours, over the film
    if (source || FOCUS.equals(i.getAction())) new Panel(c.getApplicationContext(), source).show();
  }

  private static class Panel extends View {
    static final String[] NAME = {"HDMI", "USB-C", "USB-флешка", "Файлы"}; static final int[] ICON = {R.drawable.hdmi, R.drawable.usbc, R.drawable.usb, R.drawable.dir};
    final boolean source; int sel; final boolean[] on = {false, false, false, true}; final Bitmap[] icon = new Bitmap[4];
    final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), text = new Paint(Paint.ANTI_ALIAS_FLAG), pic = new Paint(Paint.FILTER_BITMAP_FLAG); final RectF box = new RectF();
    final PorterDuffColorFilter dark = new PorterDuffColorFilter(Home.INK, PorterDuff.Mode.SRC_IN);
    final Runnable timeout = this::close;
    final BroadcastReceiver away = new BroadcastReceiver() { @Override public void onReceive(Context c, Intent i) { close(); } };   // Home button and others

    Panel(Context c, boolean s) {
      super(c); source = s; text.setTypeface(Typeface.create("sans-serif-medium", 0)); setFocusable(true); setFocusableInTouchMode(true);
      if (s) for (int i = 0; i < 4; i++) icon[i] = Home.bitmap(c.getDrawable(ICON[i]), 64);
    }
    WindowManager wm() { return (WindowManager) getContext().getSystemService(Context.WINDOW_SERVICE); }
    void show() {
      WindowManager.LayoutParams p = new WindowManager.LayoutParams(-1, -1, WindowManager.LayoutParams.TYPE_SYSTEM_ALERT,
          WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | (source ? 0 : WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE), PixelFormat.TRANSLUCENT);
      p.setTitle("X300 keys");
      try { wm().addView(this, p); } catch (RuntimeException x) { Log.e("X300Home", "window", x); return; }
      open = this; getContext().registerReceiver(away, new IntentFilter(Intent.ACTION_CLOSE_SYSTEM_DIALOGS)); postDelayed(timeout, source ? 10000 : 3000);
      if (!source) return;
      requestFocus();
      new Thread(() -> {   // which inputs have a cable: the same two pins as in the stock window
        try { on[0] = Hw.call(Hw.tv(), "getGpioDeviceStatus", 80) == 1; on[1] = Hw.call(Hw.tv(), "getGpioDeviceStatus", 81) == 1; } catch (Throwable t) { Log.e("X300Home", "inputs", t); }
        on[2] = !Files.removable().isEmpty(); postInvalidate();
      }).start();
    }
    void close() {
      if (open == this) open = null; removeCallbacks(timeout); if (!isAttachedToWindow()) return;
      try { getContext().unregisterReceiver(away); } catch (IllegalArgumentException x) { /* closed already */ } wm().removeView(this);
    }
    void move(int d) { sel = (sel + d + 4) % 4; removeCallbacks(timeout); postDelayed(timeout, 10000); invalidate(); }
    void go() {
      Context c = getContext(); close();
      Intent i = sel < 2 ? new Intent("mstar.tvsetting.ui.intent.action.RootActivity").putExtra("inputSrc", sel == 0 ? Home.HDMI : Home.USB_C) : new Intent(c, Files.class).putExtra("usb", sel == 2);
      try { c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Throwable t) { Log.e("X300Home", "source", t); }
    }
    @Override public boolean onKeyDown(int k, KeyEvent e) {
      if (k == KeyEvent.KEYCODE_DPAD_LEFT) move(-1); else if (k == KeyEvent.KEYCODE_DPAD_RIGHT) move(1);
      else if (k == KeyEvent.KEYCODE_BACK || k == KeyEvent.KEYCODE_DPAD_UP) close();
      else if (k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_ENTER || k == KeyEvent.KEYCODE_NUMPAD_ENTER) { if (e.getRepeatCount() == 0) go(); }
      else return super.onKeyDown(k, e);
      return true;
    }
    void middle(Canvas k, String s, float x, float y, float size, int color) { s = T.t(s); text.setTextSize(size); text.setColor(color); k.drawText(s, x - text.measureText(s) / 2, y, text); }
    @Override protected void onDraw(Canvas k) {
      k.scale(getWidth() / 1920f, getHeight() / 1080f);
      if (!source) { String s = T.t("Фокусировка…"); text.setTextSize(36); float w = text.measureText(s); box.set(960 - w / 2 - 40, 920, 960 + w / 2 + 40, 1004); fill.setColor(Home.LIGHT); k.drawRoundRect(box, 16, 16, fill); middle(k, s, 960, 974, 36, Home.INK); return; }
      box.set(360, 60, 1560, 330); fill.setColor(0xF2151617); k.drawRoundRect(box, 24, 24, fill);
      for (int i = 0; i < 4; i++) {
        box.set(384 + i * 290, 84, 384 + i * 290 + 282, 306); boolean f = i == sel; if (f) { fill.setColor(Home.LIGHT); k.drawRoundRect(box, 16, 16, fill); pic.setColorFilter(dark); }
        k.drawBitmap(icon[i], box.centerX() - 32, 112, pic); pic.setColorFilter(null); middle(k, NAME[i], box.centerX(), 224, 32, f ? Home.INK : Home.LIGHT);
        if (i < 3) middle(k, on[i] ? "подключено" : "не подключено", box.centerX(), 270, 25, f ? Home.INK : Home.GREY);
      }
    }
  }
}
