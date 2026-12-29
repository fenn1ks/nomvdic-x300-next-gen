package local.x300.home;

import android.content.*;
import android.graphics.*;
import android.util.Log;
import java.io.*;

/** Background of the home screen: a small glow picture (0.5 MB) and sharp lines in full resolution, or the user's own picture. */
final class Backdrop {
  static final String[] NAMES = {"Без фона", "Линии", "Туманность", "Грани", "Луч", "Орбиты", "Горизонт", "Горы", "Сфера", "Созвездие", "Цветок", "Своя картинка"}; static final int OWN = 11;
  static final String[] LIGHTS = {"Тусклее", "Обычная", "Ярче"};
  private static final int[] GLOW = {0, R.drawable.back1, R.drawable.back2, R.drawable.back3, R.drawable.back4, R.drawable.back5, R.drawable.back6, R.drawable.back7, R.drawable.back8, R.drawable.back9, R.drawable.back10};
  private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("home", 0); }
  static int id(Context c) { return prefs(c).getInt("back", 1); }
  static void id(Context c, int v) { prefs(c).edit().putInt("back", v).apply(); }
  static int light(Context c) { return prefs(c).getInt("backLight", 1); }
  static void light(Context c, int v) { prefs(c).edit().putInt("backLight", v).apply(); }
  /** Changes when the background has to be loaded again. */
  static String key(Context c) { return id(c) + "/" + light(c) + "/" + prefs(c).getInt("backOwn", 0); }
  static File own(Context c) { return new File(c.getFilesDir(), "back.jpg"); }

  /** Worker thread. Our own copy, cut to the screen: the flash drive may go away. */
  static void own(Context c, Bitmap b) throws IOException {
    float z = Math.max(1920f / b.getWidth(), 1080f / b.getHeight()), w = b.getWidth() * z, h = b.getHeight() * z; Bitmap s = Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888);
    new Canvas(s).drawBitmap(b, null, new RectF(960 - w / 2, 540 - h / 2, 960 + w / 2, 540 + h / 2), new Paint(Paint.FILTER_BITMAP_FLAG)); File t = new File(c.getFilesDir(), "back.tmp");
    try (FileOutputStream o = new FileOutputStream(t)) { if (!s.compress(Bitmap.CompressFormat.JPEG, 93, o)) throw new IOException("compress"); } s.recycle();
    if (!t.renameTo(own(c))) throw new IOException("rename"); prefs(c).edit().putInt("back", OWN).putInt("backOwn", prefs(c).getInt("backOwn", 0) + 1).apply();
  }

  final String key; private final int id, light; private final Bitmap glow; private final Shapes shapes; private final Shader neon;
  private final Paint pic = new Paint(Paint.FILTER_BITMAP_FLAG), more = new Paint(Paint.FILTER_BITMAP_FLAG), pen = new Paint(Paint.ANTI_ALIAS_FLAG); private final RectF all = new RectF(0, 0, 1920, 1080);

  /** Worker thread. */
  Backdrop(Context c, int n, int l, String k) {
    key = k; id = n; light = l; BitmapFactory.Options o = new BitmapFactory.Options(); o.inScaled = false; more.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.ADD)); pen.setStrokeCap(Paint.Cap.BUTT);
    if (n == OWN) { o.inPreferredConfig = Bitmap.Config.RGB_565; o.inDither = true; glow = BitmapFactory.decodeFile(own(c).getPath(), o); shapes = null; neon = null; if (glow == null) Log.w("X300Home", "no own picture"); return; }
    glow = n == 0 ? null : BitmapFactory.decodeResource(c.getResources(), GLOW[n], o); shapes = new Shapes(n); float a = shapes.from / 1920, b = shapes.to / 1920;
    neon = shapes.white ? null : new LinearGradient(0, 0, 1920, 0, new int[]{Shapes.BLUE, Shapes.BLUE | 0x80000000, mix(b) | 0xFF000000, Shapes.MID | 0xFF000000, Shapes.PINK | 0xFF000000}, new float[]{a, (a + b) / 2, b, Math.max(b, .55f), 1}, Shader.TileMode.CLAMP);
  }
  private static int mix(float k) { int r = 0; k = Math.min(1, k / .55f); for (int s = 16; s >= 0; s -= 8) { int a = Shapes.BLUE >> s & 255, b = Shapes.MID >> s & 255; r |= (int) (a + (b - a) * k) << s; } return r; }

  /** thick: wider lines for the small pictures of the choice page. */
  void draw(Canvas k, float thick) {
    if (glow != null) k.drawBitmap(glow, null, all, pic);
    if (id == OWN) { if (glow != null) k.drawColor(light == 0 ? 0xC4000000 : light == 1 ? 0x96000000 : 0x58000000); return; }
    if (light == 2 && glow != null) k.drawBitmap(glow, null, all, more);
    float m = (light == 0 ? .6f : light == 1 ? 1 : 1.7f) * 255; pen.setColor(0xFFE6E8FF); pen.setShader(neon);
    for (Shapes.Set s : shapes.sets) { pen.setAlpha(Math.min(255, (int) (s.a * m))); pen.setStrokeWidth(s.w * thick); pen.setStrokeCap(s.dots ? Paint.Cap.ROUND : Paint.Cap.BUTT); if (s.dots) k.drawPoints(s.p, pen); else k.drawLines(s.p, pen); }
    if (light == 0) k.drawColor(0x50060607);
  }
}