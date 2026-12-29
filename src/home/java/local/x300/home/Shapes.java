package local.x300.home;

import java.util.*;

/** Lines of the backgrounds, 1920x1080. No Android here: workspace/backgrounds/Back.java uses the same lines to draw the soft glow. */
public final class Shapes {
  public static final int COUNT = 10; public static final int BLUE = 0x4AA3F0, MID = 0x8A78E0, PINK = 0xD94FE0;
  public static class Set { public float[] p; public float a, w; public boolean dots; }   // segments x1 y1 x2 y2 or points x y; opacity, width
  public final List<Set> sets = new ArrayList<>(); public float from = 0, to = 600; public boolean white;   // the lines appear between these x: the clock is on the left

  private void add(float[] p, double a, double w, boolean dots) { if (p.length == 0) return; Set s = new Set(); s.p = p; s.a = (float) a; s.w = (float) w; s.dots = dots; sets.add(s); }
  private static class Pen { float[] v = new float[512]; int n; double x, y; void to(double a, double b) { x = a; y = b; } void line(double a, double b) { put(x, y); put(a, b); x = a; y = b; } void put(double a, double b) { if (n + 2 > v.length) v = Arrays.copyOf(v, n * 2); v[n++] = (float) a; v[n++] = (float) b; } float[] get() { return Arrays.copyOf(v, n); } }
  private static double cl(double x) { return x < 0 ? 0 : x > 1 ? 1 : x; }
  private static double sm(double x) { x = cl(x); return x * x * (3 - 2 * x); }

  public Shapes(int id) {
    switch (id) {
      case 1: waves(); break; case 2: stars(); break; case 3: facets(); break; case 4: beam(); break; case 5: orbits(); break;
      case 6: grid(); break; case 7: ridges(); break; case 8: globe(); break; case 9: net(); break; case 10: flower(); break;
    }
  }
  private void waves() {
    for (int i = 0; i < 28; i++) { double q = i / 27.0; Pen p = new Pen();
      for (int k = 0; k <= 40; k++) { double u = k / 40.0, y = 820 - 560 * sm((u - .1) / .9) + (q - .5) * (90 + 420 * Math.pow(Math.abs(u - .46) * 1.9, 1.5)) + 90 * Math.sin(u * 5.2 + q * 2.1) * (1 - .5 * u); if (k == 0) p.to(-40, y); else p.line(-40 + u * 2000, y); }
      add(p.get(), .07 + .19 * Math.pow(Math.sin(Math.PI * q), 2), 1.6, false); }
  }
  private void stars() { white = true; Random r = new Random(5); for (int i = 0; i < 5; i++) { float[] p = new float[(64 - i * 12) * 2]; for (int k = 0; k < p.length; k += 2) { p[k] = r.nextFloat() * 1920; p[k + 1] = r.nextFloat() * 1080; } add(p, .1 + i * .125, 1.4 + i * .3, true); } }
  private static void ring(Pen p, double cx, double cy, double rx, double ry, double rot, int n, double turn) { double c = Math.cos(rot), s = Math.sin(rot); for (int k = 0; k <= n; k++) { double a = turn + k * 2 * Math.PI / n, x = rx * Math.cos(a), y = ry * Math.sin(a), X = cx + x * c - y * s, Y = cy + x * s + y * c; if (k == 0) p.to(X, Y); else p.line(X, Y); } }
  private void facets() {
    from = 300; to = 620; for (int n = 0; n < 15; n++) { double s = 70 * Math.pow(1.235, n); Pen p = new Pen(); ring(p, 1370 - n * 6, 400 + n * 5, s, s, 0, 3, Math.PI / 2 + .055 * n - .1); add(p.get(), .32 * Math.pow(.95, n), 2, false); }
    add(new float[]{0, 400, 1920, 400}, .33, 2, false);
  }
  private void beam() {
    from = 420; to = 900; Random r = new Random(11); double cx = 1330, cy = 320;
    for (int g = 0; g < 4; g++) { Pen p = new Pen(); for (int i = 0; i < 70; i++) { double a = r.nextDouble() * 2 * Math.PI, d = 150 + 900 * Math.pow(r.nextDouble(), 1.3), l = d * (.05 + .16 * r.nextDouble()); p.to(cx + d * Math.cos(a), cy + d * Math.sin(a) * .8); p.line(cx + (d + l) * Math.cos(a), cy + (d + l) * Math.sin(a) * .8); } add(p.get(), .10 + g * .09, 1.4 + g * .3, false); }
    Pen t = new Pen(); ring(t, cx, cy, 104, 104, 0, 3, Math.PI / 2); add(t.get(), .75, 5, false); t = new Pen(); ring(t, cx, cy, 134, 134, 0, 3, Math.PI / 2); add(t.get(), .2, 1.6, false); add(new float[]{0, 300, 1920, 300}, .7, 3, false);
  }
  private void orbits() {
    from = 350; to = 900; Random r = new Random(3); Pen d = new Pen(); double rot = -.32;
    for (int n = 0; n < 15; n++) { double rx = 90 * Math.pow(1.2, n), ry = rx * .34; Pen p = new Pen(); ring(p, 1370, 400, rx, ry, rot, 72, 0); add(p.get(), .38 * Math.pow(.94, n), 1.7, false); if (n > 2) { double a = r.nextDouble() * 6.28, x = rx * Math.cos(a), y = ry * Math.sin(a); d.put(1370 + x * Math.cos(rot) - y * Math.sin(rot), 400 + x * Math.sin(rot) + y * Math.cos(rot)); } }
    add(d.get(), .75, 9, true); add(new float[]{1370, 400}, .6, 60, true);
  }
  private void grid() {
    from = 250; to = 850; double h = 405; Pen p = new Pen(); for (int i = -26; i <= 26; i++) { p.to(1330 + i * 46, h); p.line(1330 + i * 330, 1080); } add(p.get(), .17, 1.6, false);
    p = new Pen(); for (int i = 0; i <= 13; i++) { double y = h + 675 * Math.pow(i / 13.0, 2.1); p.to(0, y); p.line(1920, y); } add(p.get(), .24, 1.8, false);
    p = new Pen(); for (int i = 0; i < 26; i++) { double y = h - 6 - i * 9.4, w = Math.sqrt(Math.max(0, 250 * 250 - (h - y) * (h - y))); p.to(1330 - w, y); p.line(1330 + w, y); } add(p.get(), .34, 2.4, false);
  }
  private static double wave(Random r, double[][] m, double x) { double s = 0; for (double[] a : m) s += a[0] * Math.sin(x * a[1] + a[2]); return s; }
  private void ridges() {
    from = 150; to = 800; Random r = new Random(21); double[] top = new double[97]; Arrays.fill(top, 5000);
    for (int i = 17; i >= 0; i--) { double[][] m = new double[7][]; for (int k = 0; k < 7; k++) m[k] = new double[]{1.0 / (1 + k * .55), .004 + k * .0052 + r.nextDouble() * .002, r.nextDouble() * 6.28}; Pen p = new Pen(); boolean on = false;
      for (int k = 0; k <= 96; k++) { double x = k * 20, g = Math.exp(-Math.pow((x - 1330) / 430, 2)), y = 250 + i * 44 - g * (70 + 66 * Math.max(-.6, wave(r, m, x))) - 5 * wave(r, m, x * 1.7); boolean see = y < top[k]; if (see) { if (on) p.line(x, y); else p.to(x, y); top[k] = y; } on = see; }
      add(p.get(), .12 + .22 * (1 - Math.abs(i - 6) / 12.0), 1.7, false); }
  }
  private void globe() {
    from = 700; to = 1150; double R = 335, cx = 1420, cy = 420, ti = .42, tr = -.3; Pen f = new Pen(), b = new Pen();
    for (int n = 0; n < 23; n++) { double px = 0, py = 0, pz = 0; int s = n < 14 ? 36 : 60; for (int k = 0; k <= s; k++) { double la, lo; if (n < 14) { lo = n * Math.PI / 7; la = -Math.PI / 2 + k * Math.PI / s; } else { la = (n - 18) * Math.PI / 10; lo = k * 2 * Math.PI / s; }
        double x = Math.cos(la) * Math.cos(lo), y = Math.sin(la), z = Math.cos(la) * Math.sin(lo), Y = y * Math.cos(ti) - z * Math.sin(ti), Z = y * Math.sin(ti) + z * Math.cos(ti), X = x * Math.cos(tr) - Y * Math.sin(tr); Y = x * Math.sin(tr) + Y * Math.cos(tr);
        if (k > 0) { Pen p = (Z + pz) > 0 ? f : b; p.to(cx + R * px, cy + R * py); p.line(cx + R * X, cy + R * Y); } px = X; py = Y; pz = Z; } }
    add(b.get(), .10, 1.4, false); add(f.get(), .30, 1.8, false); for (int i = 0; i < 3; i++) { Pen p = new Pen(); ring(p, cx, cy, 400 + i * 46, 400 + i * 46, 0, 90, 0); add(p.get(), .16 - i * .045, 1.6, false); }
  }
  private void net() {
    from = 200; to = 1000; Random r = new Random(17); int n = 105; double[] x = new double[n], y = new double[n]; Pen d = new Pen(); Pen[] l = {new Pen(), new Pen(), new Pen()};
    for (int i = 0; i < n; i++) { double best = -1; for (int t = 0; t < 8; t++) { double a = 300 + 1660 * Math.pow(r.nextDouble(), .8), b = -20 + 1120 * r.nextDouble(), m = 1e9; for (int k = 0; k < i; k++) m = Math.min(m, Math.hypot(a - x[k], b - y[k])); if (m > best) { best = m; x[i] = a; y[i] = b; } } d.put(x[i], y[i]); for (int k = 0; k < i; k++) { double m = Math.hypot(x[i] - x[k], y[i] - y[k]); if (m < 185) { Pen p = l[m < 115 ? 2 : m < 150 ? 1 : 0]; p.to(x[i], y[i]); p.line(x[k], y[k]); } } }
    for (int i = 0; i < 3; i++) add(l[i].get(), .11 + i * .09, 1.5, false); add(d.get(), .6, 6, true);
  }
  private void flower() { from = 550; to = 1050; for (int n = 0; n < 20; n++) { Pen p = new Pen(); ring(p, 1400, 420, 520, 150, n * Math.PI / 20, 48, 0); add(p.get(), .17, 1.6, false); } }
}