package local.x300.screen;

import android.media.*;
import android.util.Log;
import android.view.Surface;
import java.nio.ByteBuffer;

/**
 * Hardware decoding of the phone screen. The phone changes the picture size when it is turned, and the decoder of this
 * projector then stretches the picture, so every new size gets a new decoder.
 */
final class Video {
  interface Host { void size(int w, int h); void first(); void renew(); }
  private final Host host; volatile boolean air;   /* AirPlay: movement is made even and wide pictures go through the graphics chip. Android and Windows need neither */ private boolean gl; private Surface out; private Gl pipe; private MediaCodec codec; private Thread drain; private volatile boolean run; private int w, h; private long lost; private final long[] stamp = new long[64], when = new long[64]; private int put;
  Video(Host host) { this.host = host; }

  static int[] fit(int w, int h, int bw, int bh) { return (long) w * bh > (long) h * bw ? new int[]{bw, (int) ((long) bw * h / w)} : new int[]{(int) ((long) bh * w / h), bh}; }
  synchronized void surface(Surface s) { stop(); if (pipe != null) { pipe.close(); pipe = null; } out = s; notifyAll(); }
  // ---- the picture waits here, before the decoder: a moment to make the movement even, longer if the sound has to be earlier
  private static final class Item { byte[] d; long ns, due; int w, h, gen; }
  private final java.util.ArrayDeque<Item> line = new java.util.ArrayDeque<>(); private Thread feeder; private volatile int gen;
  static final long EVEN = 40000000L; private long base = Long.MIN_VALUE;   // pictures come unevenly over Wi-Fi: a small store shows them by the clock of the phone
  private long due(long ns) {
    long now = System.nanoTime(), l = now - ns; if (base == Long.MIN_VALUE || l < base || l - base > 500000000L) base = l; else base += (l - base) / 1000;
    return Math.min(now + EVEN, Math.max(now, ns + base + EVEN));
  }
  private boolean later(byte[] d, long ns, int w, int h) {
    int wait = Math.max(0, -Cast.shift); synchronized (line) {
      if ((d == null || !air) && wait == 0 && line.isEmpty()) return false; Item i = new Item(); i.d = d; i.ns = ns; i.w = w; i.h = h; i.gen = gen; i.due = (d == null || !air ? System.nanoTime() : due(ns)) + wait * 1000000L; line.add(i);
      if (feeder == null) { feeder = new Thread(this::feed, "screen-wait"); feeder.start(); } line.notifyAll(); return true;
    }
  }
  private void feed() {
    android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_DISPLAY);
    try {
      while (true) {
        Item i; synchronized (line) { if (line.isEmpty()) line.wait(2000); i = line.peek(); if (i == null) { feeder = null; return; } long ms = (i.due - System.nanoTime()) / 1000000; if (ms > 0) { line.wait(ms); continue; } }
        synchronized (this) { if (i.gen == gen) { if (i.d == null) resize(i.w, i.h); else show(i.d, i.ns); } }
        synchronized (line) { if (line.peek() == i) line.poll(); }
      }
    } catch (InterruptedException e) { synchronized (line) { feeder = null; } }
  }
  void size(int w, int h) { if (!later(null, 0, w, h)) resize(w, h); }
  void frame(byte[] d, long ns) { if (!later(d, ns, 0, 0)) show(d, ns); }

  private synchronized void resize(int nw, int nh) { if (nw <= 0 || nh <= 0 || nw == w && nh == h) return; stop(); w = nw; h = nh; host.size(w, h); way(air && w > h && h < 1080); }
  /** The direct output of this firmware shakes a wide picture that is lower than the screen, so such a picture is drawn by the graphics chip. A surface cannot change hands, the other way gets a new one. */
  private void way(boolean want) {
    if (want == gl) return; gl = want; if (out == null) return; if (pipe != null) { pipe.close(); pipe = null; } out = null; host.renew(); long t = System.nanoTime();
    try { while (out == null && System.nanoTime() - t < 1000000000L) wait(100); } catch (InterruptedException e) { Thread.currentThread().interrupt(); } Log.i(Cast.TAG, "new surface " + (out != null) + " in " + (System.nanoTime() - t) / 1000000 + " ms");
  }

  /** One picture with start codes. The phone sends a full picture only at the start and after a turn. */
  private synchronized void show(byte[] d, long ns) {
    if (out == null || w == 0) return;
    try {
      if (codec == null) { if (!key(d)) return; start(); }
      int i = codec.dequeueInputBuffer(500000); if (i < 0) { if (++lost % 30 == 1) Log.w(Cast.TAG, "decoder is busy, lost " + lost); return; }
      ByteBuffer b = codec.getInputBuffer(i); b.clear(); if (d.length > b.capacity()) { Log.w(Cast.TAG, "picture too big " + d.length); codec.queueInputBuffer(i, 0, 0, 0, 0); return; }
      b.put(d); synchronized (stamp) { stamp[put & 63] = ns / 1000; when[put++ & 63] = System.nanoTime(); } codec.queueInputBuffer(i, 0, d.length, ns / 1000, 0);
    } catch (Exception e) { Log.e(Cast.TAG, "decoder", e); stop(); }
  }
  private void start() throws Exception {
    Surface to = out; if (gl) { if (pipe == null) pipe = new Gl(out); pipe.size(w, h); to = pipe.input; }
    MediaFormat f = MediaFormat.createVideoFormat("video/avc", w, h); f.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, Math.max(w * h * 3 / 4, 1 << 20)); f.setInteger(MediaFormat.KEY_FRAME_RATE, 60);
    f.setInteger("lowlatency", 1);   // a switch of this firmware: pictures are shown at once, not kept in store
    final MediaCodec c = MediaCodec.createDecoderByType("video/avc"); try { c.configure(f, to, null, 0); c.start(); } catch (RuntimeException e) { c.release(); throw e; }
    codec = c; run = true; drain = new Thread(() -> drain(c), "screen-video"); drain.start(); Log.i(Cast.TAG, "decoder " + c.getName() + " " + w + "x" + h + (gl ? " texture" : " direct"));
  }
  private void drain(MediaCodec c) {
    android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_DISPLAY); MediaCodec.BufferInfo b = new MediaCodec.BufferInfo(); boolean first = true; long sum = 0, max = 0; int n = 0; long last = 0; double credit = 1;
    try { while (run) { int i = c.dequeueOutputBuffer(b, 20000); if (i < 0) continue; boolean show = b.size > 0; if (gl && show) { long p = b.presentationTimeUs; credit = last == 0 || p <= last ? 1 : Math.min(2, credit + (p - last) / 33333.); last = p; if (credit >= .99) credit--; else show = false; }   // the graphics chip manages 36 pictures a second: of 60 every second one is shown, of 30 all of them, even if two come together
      c.releaseOutputBuffer(i, show); long in = 0; synchronized (stamp) { for (int k = 0; k < 64; k++) if (stamp[k] == b.presentationTimeUs) in = when[k]; }
      if (in != 0) { long t = (System.nanoTime() - in) / 1000000; sum += t; max = Math.max(max, t); if (++n == 300) { Log.i(Cast.TAG, "decoder delay " + sum / n + " ms, max " + max); n = 0; sum = max = 0; } } if (first && b.size > 0) { first = false; host.first(); } } } catch (IllegalStateException e) { if (run) Log.e(Cast.TAG, "drain", e); }
  }
  synchronized void stop() {
    run = false; if (drain != null) { try { drain.join(1000); } catch (InterruptedException e) { Thread.currentThread().interrupt(); } drain = null; }
    if (codec != null) { try { codec.stop(); } catch (Exception ignored) {} codec.release(); codec = null; }
  }
  /** Forget the size too: the next phone starts from the beginning. */
  synchronized void end() { gen++; synchronized (line) { line.clear(); base = Long.MIN_VALUE; line.notifyAll(); } stop(); w = h = 0; }
  private static boolean key(byte[] d) { for (int i = 0; i + 3 < d.length; i++) if (d[i] == 0 && d[i + 1] == 0 && d[i + 2] == 1) { int t = d[i + 3] & 31; if (t == 5) return true; if (t == 1) return false; } return false; }
}
