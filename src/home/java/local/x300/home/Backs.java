package local.x300.home;

import android.app.Activity;
import android.content.*;
import android.graphics.*;
import android.os.*;
import android.text.TextPaint;
import android.util.Log;
import android.view.*;
import java.util.Arrays;

/** Choice of the background: none, ten drawn ones, a picture of the user. */
public class Backs extends Activity {
  private final Handler ui = new Handler(Looper.getMainLooper()); private HandlerThread worker; private Handler bg; private Screen view;
  private static final int N = Backdrop.NAMES.length, COLS = 4;

  @Override protected void onCreate(Bundle b) {
    super.onCreate(b); worker = new HandlerThread("backs", android.os.Process.THREAD_PRIORITY_BACKGROUND); worker.start(); bg = new Handler(worker.getLooper());
    view = new Screen(this); setContentView(view); view.requestFocus();
  }
  @Override protected void onStart() { super.onStart(); view.sel = Backdrop.id(this); view.row = false; thumbs(); }
  @Override protected void onDestroy() { request++; worker.quit(); Arrays.fill(view.small, null); super.onDestroy(); Runtime.getRuntime().gc(); }   // gives the small pictures back at once
  private int request;
  private void thumbs() {
    final int r = ++request, light = Backdrop.light(this);
    for (int i = 1; i < N; i++) { final int n = i; bg.post(() -> {
      if (r != request || (n == Backdrop.OWN && !Backdrop.own(this).exists())) return;
      try { final Bitmap b = Bitmap.createBitmap(414, 233, Bitmap.Config.RGB_565); Canvas k = new Canvas(b); k.scale(414 / 1920f, 233 / 1080f); k.drawColor(0xFF060607); new Backdrop(this, n, light, "").draw(k, 2.6f); ui.post(() -> { if (r == request) { view.small[n] = b; view.invalidate(); } }); }
      catch (Throwable t) { Log.e("X300Home", "back " + n, t); }
    }); }
  }
  private void pick() { startActivity(new Intent(this, Files.class).putExtra("pick", true)); }
  private void choose(int n) { if (n == Backdrop.OWN && (Backdrop.id(this) == n || !Backdrop.own(this).exists())) pick(); else Backdrop.id(this, n); view.invalidate(); }   // OK on the chosen own picture: take another
  private void light(int d) { Backdrop.light(this, Math.max(0, Math.min(2, Backdrop.light(this) + d))); thumbs(); view.invalidate(); }

  private class Screen extends View {
    final Bitmap[] small = new Bitmap[N]; int sel; boolean row, down; final RectF box = new RectF(), in = new RectF(); final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), line = new Paint(Paint.ANTI_ALIAS_FLAG), pic = new Paint(Paint.FILTER_BITMAP_FLAG); final TextPaint text = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    Screen(Context c) { super(c); setFocusable(true); setFocusableInTouchMode(true); text.setTypeface(Typeface.create("sans-serif-medium", 0)); line.setStyle(Paint.Style.STROKE); line.setStrokeWidth(7); line.setColor(Home.LIGHT); }
    void place(int i) { if (i < 0) box.set(1254, 54, 1824, 134); else { float x = 96 + i % COLS * 438, y = 178 + i / COLS * 278; box.set(x, y, x + 414, y + 233); } }
    void write(Canvas k, String s, float x, float y, float size, int color) { s = T.t(s); text.setTextSize(size); text.setColor(color); k.drawText(s, x, y, text); }
    float width(String s, float size) { text.setTextSize(size); return text.measureText(T.t(s)); }
    @Override protected void onDraw(Canvas k) {
      k.drawColor(0xFF060607); k.scale(getWidth() / 1920f, getHeight() / 1080f); write(k, "Фон", 96, 112, 52, Home.LIGHT);
      int now = Backdrop.id(Backs.this), l = Backdrop.light(Backs.this); place(-1); if (row) Home.frame(k, fill, box, 14); else { fill.setColor(Home.DARK); k.drawRoundRect(box, 14, 14, fill); }
      write(k, "Яркость фона", box.left + 32, 105, 32, Home.LIGHT); String s = row ? "‹  " + T.t(Backdrop.LIGHTS[l]) + "  ›" : Backdrop.LIGHTS[l]; write(k, s, box.right - 32 - width(s, 32), 105, 32, row ? Home.LIGHT : Home.GREY);
      for (int i = 0; i < N; i++) {
        place(i); fill.setColor(Home.DARK); k.drawRect(box, fill); if (small[i] != null) k.drawBitmap(small[i], box.left, box.top, pic); boolean on = i == sel && !row;
        if (i == 0 || (i == Backdrop.OWN && small[i] == null)) { String n = i == 0 ? "—" : "+"; write(k, n, box.centerX() - width(n, 70) / 2, box.centerY() + 12, 70, Home.GREY); }
        String n = (i == now ? "✓  " : "") + T.t(Backdrop.NAMES[i]); float w = width(n, 27); in.set(box.left + 12, box.bottom - 54, box.left + 44 + w, box.bottom - 12); fill.setColor(on ? Home.LIGHT : 0xB0000000); k.drawRoundRect(in, 10, 10, fill); write(k, n, box.left + 28, box.bottom - 23, 27, on ? Home.INK : Home.LIGHT);
        if (on) { in.set(box); in.inset(-7, -7); k.drawRoundRect(in, 10, 10, line); }
      }
      write(k, row ? "Влево и вправо: изменить.  Назад: настройки" : sel == Backdrop.OWN ? "OK: выбрать картинку из памяти или с флешки" : "OK: поставить.  Вверх: яркость.  Назад: настройки", 96, 1040, 26, Home.GREY);
    }
    @Override public boolean onKeyDown(int k, KeyEvent e) {
      if (PowerMenu.ok(k)) { if (e.getRepeatCount() == 0) down = true; return true; }
      int dx = k == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : k == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 0, dy = k == KeyEvent.KEYCODE_DPAD_DOWN ? 1 : k == KeyEvent.KEYCODE_DPAD_UP ? -1 : 0; if (dx == 0 && dy == 0) return super.onKeyDown(k, e);
      if (row) { if (dy > 0) row = false; else if (dx != 0 && e.getRepeatCount() == 0) light(dx); } else if (dy < 0 && sel < COLS) row = true; else { int n = sel + dx + dy * COLS; if (n >= 0 && n < N) sel = n; }
      invalidate(); return true;
    }
    @Override public boolean onKeyUp(int k, KeyEvent e) { if (!PowerMenu.ok(k)) return super.onKeyUp(k, e); if (down) { down = false; if (!row) choose(sel); } return true; }
    @Override public boolean onTouchEvent(MotionEvent e) {
      if (e.getAction() != MotionEvent.ACTION_UP) return true; float x = e.getX() * 1920 / getWidth(), y = e.getY() * 1080 / getHeight();
      for (int i = -1; i < N; i++) { place(i); if (box.contains(x, y)) { row = i < 0; if (row) light(x > box.centerX() ? 1 : -1); else { sel = i; choose(i); } invalidate(); return true; } } return true;
    }
  }
}