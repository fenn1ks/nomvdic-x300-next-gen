package local.x300.home;

import android.app.Activity;
import android.content.*;
import android.graphics.*;
import android.os.*;
import android.text.*;
import android.util.Log;
import android.view.*;
import java.util.*;

/** A page with a list on the left and details with buttons on the right. Works only while it is open, then gives everything back. */
abstract class Page extends Activity {
  static class Item { final String key, name; String value = ""; Bitmap icon; boolean mark; String[] info = {}, acts = {}; Runnable[] run = {}; Runnable press; Item(String k, String n) { key = k; name = n; } }
  final Handler ui = new Handler(Looper.getMainLooper()); private HandlerThread worker; Handler bg; Screen view; List<Item> items = new ArrayList<>(); private String msg = ""; private final Runnable quiet = () -> { msg = ""; view.invalidate(); };

  abstract String title(); abstract String hint(Item i);
  /** Right side for rows without buttons. */
  void side(Canvas k, Item i) {}

  @Override protected void onCreate(Bundle b) {
    super.onCreate(b); worker = new HandlerThread("page", android.os.Process.THREAD_PRIORITY_BACKGROUND); worker.start(); bg = new Handler(worker.getLooper()); view = new Screen(this); setContentView(view); view.requestFocus();
  }
  @Override protected void onDestroy() { ui.removeCallbacksAndMessages(null); bg.removeCallbacksAndMessages(null); worker.quit(); items = new ArrayList<>(); super.onDestroy(); }
  @Override public void onBackPressed() { if (view.act >= 0) { view.act = -1; view.invalidate(); } else super.onBackPressed(); }
  /** Keeps the selected row when the list is built again. */
  void show(List<Item> l) { String k = view.sel < items.size() ? items.get(view.sel).key : null; items = l; int n = -1; for (int i = 0; i < l.size(); i++) if (l.get(i).key.equals(k)) n = i; if (n < 0) view.act = -1; view.sel = Math.max(0, n < 0 ? Math.min(view.sel, l.size() - 1) : n); view.invalidate(); }
  void say(String s) { msg = s; view.invalidate(); ui.removeCallbacks(quiet); ui.postDelayed(quiet, 6000); }
  void open(Intent i) { try { startActivity(i); } catch (Throwable t) { Log.e("X300Home", "page " + i, t); say("Экран не открылся"); } }

  class Screen extends View {
    static final int SHOW = 9; int sel, act = -1, top; boolean down; final RectF box = new RectF(); final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), pic = new Paint(Paint.FILTER_BITMAP_FLAG); final TextPaint text = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    Screen(Context c) { super(c); setFocusable(true); setFocusableInTouchMode(true); text.setTypeface(Typeface.create("sans-serif-medium", 0)); }
    void write(Canvas k, String s, float x, float y, float size, int color, float max) { s = T.t(s); text.setTextSize(size); text.setColor(color); if (max > 0) s = TextUtils.ellipsize(s, text, max, TextUtils.TruncateAt.END).toString(); k.drawText(s, x, y, text); }
    float width(String s, float size) { text.setTextSize(size); return text.measureText(T.t(s)); }
    void place(int i) { float y = 166 + (i - top) * 92; box.set(96, y, 1130, y + 84); }
    void button(int i, int n) { float y = 946 - (n - i) * 88; box.set(1204, y, 1800, y + 78); }
    @Override protected void onDraw(Canvas k) {
      k.drawColor(0xFF060607); k.scale(getWidth() / 1920f, getHeight() / 1080f); write(k, title(), 96, 112, 52, Home.LIGHT, 0);
      if (!msg.isEmpty()) write(k, msg, 560, 110, 32, Home.LIGHT, 1260); if (items.isEmpty()) return;
      top = Math.max(Math.min(top, sel), sel - SHOW + 1); top = Math.max(0, Math.min(top, Math.max(0, items.size() - SHOW)));
      for (int i = top; i < Math.min(items.size(), top + SHOW); i++) {
        Item r = items.get(i); place(i); boolean on = i == sel, f = on && act < 0; int ink = Home.LIGHT; if (f) Home.frame(k, fill, box, 14); else { fill.setColor(on ? 0xFF34373A : Home.DARK); k.drawRoundRect(box, 14, 14, fill); }
        float y = box.centerY() + 11, right = box.right - 30, w = width(r.value, 30), x = box.left + 32; write(k, r.value, right - w, y, 30, f ? Home.SOFT : Home.GREY, 0);
        if (r.icon != null) { k.drawBitmap(r.icon, box.left + 20, box.top + 12, pic); x = box.left + 102; } if (r.mark) { write(k, "✓", x, y, 30, ink, 0); x += 42; } write(k, r.name, x, y, 32, ink, right - w - 24 - x);
      }
      if (items.size() > SHOW) { fill.setColor(0xFF34373A); k.drawRect(1148, 166, 1152, 986, fill); fill.setColor(Home.GREY); float h = 820f / items.size(); k.drawRect(1148, 166 + top * h, 1152, 166 + (top + SHOW) * h, fill); }
      Item r = items.get(sel);
      if (r.acts.length > 0) {
        box.set(1180, 166, 1824, 986); fill.setColor(Home.DARK); k.drawRoundRect(box, 20, 20, fill); write(k, r.name, 1216, 232, 40, Home.LIGHT, 580);
        for (int i = 0; i < r.info.length; i += 2) { float y = 300 + i * 26; write(k, r.info[i], 1216, y, 28, Home.GREY, 260); write(k, r.info[i + 1], 1786 - Math.min(330, width(r.info[i + 1], 28)), y, 28, Home.LIGHT, 332); }
        for (int i = 0; i < r.acts.length; i++) { button(i, r.acts.length); boolean f = i == act; if (f) Home.frame(k, fill, box, 14); else { fill.setColor(0xFF26282B); k.drawRoundRect(box, 14, 14, fill); } write(k, r.acts[i], box.left + 30, box.centerY() + 11, 31, Home.LIGHT, 540); }
      } else side(k, r);
      write(k, act >= 0 ? "OK: выполнить.  Влево: к списку" : hint(r), 96, 1040, 26, Home.GREY, 0);
    }
    void ok() { if (items.isEmpty()) return; Item r = items.get(sel); if (act < 0) { if (r.press != null) r.press.run(); else if (r.acts.length > 0) act = 0; return; } r.run[act].run(); }
    @Override public boolean onKeyDown(int k, KeyEvent e) {
      if (PowerMenu.ok(k)) { if (e.getRepeatCount() == 0) down = true; return true; } if (items.isEmpty()) return super.onKeyDown(k, e); int n = items.get(sel).acts.length;
      switch (k) {
        case KeyEvent.KEYCODE_DPAD_DOWN: if (act >= 0) act = Math.min(n - 1, act + 1); else sel = Math.min(items.size() - 1, sel + 1); break;
        case KeyEvent.KEYCODE_DPAD_UP: if (act >= 0) act = Math.max(0, act - 1); else sel = Math.max(0, sel - 1); break;
        case KeyEvent.KEYCODE_DPAD_RIGHT: if (act < 0 && n > 0) act = 0; break;
        case KeyEvent.KEYCODE_DPAD_LEFT: act = -1; break;
        default: return super.onKeyDown(k, e);
      }
      invalidate(); return true;
    }
    @Override public boolean onKeyUp(int k, KeyEvent e) { if (!PowerMenu.ok(k)) return super.onKeyUp(k, e); if (down) { down = false; ok(); invalidate(); } return true; }
    @Override public boolean onTouchEvent(MotionEvent e) {
      if (e.getAction() != MotionEvent.ACTION_UP || items.isEmpty()) return true; float x = e.getX() * 1920 / getWidth(), y = e.getY() * 1080 / getHeight(); int n = items.get(sel).acts.length;
      for (int i = 0; i < n; i++) { button(i, n); if (box.contains(x, y)) { act = i; ok(); invalidate(); return true; } }
      for (int i = top; i < Math.min(items.size(), top + SHOW); i++) { place(i); if (box.contains(x, y)) { act = -1; if (sel == i || items.get(i).press != null) { sel = i; ok(); } else sel = i; invalidate(); return true; } } return true;
    }
  }
}
