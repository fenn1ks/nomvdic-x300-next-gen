package local.x300.home;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.util.Log;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * Gives the film from a computer to the player: the player understands only web addresses, so this is a tiny web server inside the projector.
 * It listens on 127.0.0.1 only, knows only the file that was opened, and stops 30 minutes after the last request.
 */
public class PcPlay extends Service {
  private static final String TAG = "X300Home"; private static final long IDLE = 30 * 60000;
  private static ServerSocket server; private static File file; private static String secret; private static int open; private static long last;
  private final Handler ui = new Handler(Looper.getMainLooper());
  private final Runnable check = new Runnable() { @Override public void run() { if (idle()) stopSelf(); else ui.postDelayed(this, 60000); } };
  private static synchronized boolean idle() { return open == 0 && SystemClock.elapsedRealtime() - last > IDLE; }
  private static synchronized void count(int d) { open += d; last = SystemClock.elapsedRealtime(); }

  /** Address for the player. */
  static synchronized Uri start(Context c, File f) throws IOException {
    if (server == null) server = new ServerSocket(0, 16, InetAddress.getByAddress(new byte[]{127, 0, 0, 1}));
    file = f; secret = UUID.randomUUID().toString(); last = SystemClock.elapsedRealtime(); c.startService(new Intent(c, PcPlay.class));
    return Uri.parse("http://127.0.0.1:" + server.getLocalPort() + "/" + secret + "/" + Uri.encode(f.getName()));
  }
  @Override public IBinder onBind(Intent i) { return null; }
  @Override public void onCreate() {
    // In the foreground, so that Android does not close it during the film when memory is short
    startForeground(7, new Notification.Builder(this).setSmallIcon(R.drawable.dir).setContentTitle(T.t("Фильм с компьютера")).build());
    final ServerSocket s; synchronized (PcPlay.class) { s = server; } if (s == null) { stopSelf(); return; }
    new Thread(() -> { while (!s.isClosed()) try { final Socket k = s.accept(); new Thread(() -> serve(k), "pc-play").start(); } catch (IOException x) { /* closed */ } }, "pc-accept").start(); ui.postDelayed(check, 60000);
  }
  @Override public int onStartCommand(Intent i, int f, int id) { return START_NOT_STICKY; }
  @Override public void onDestroy() { ui.removeCallbacks(check); synchronized (PcPlay.class) { if (server != null) try { server.close(); } catch (IOException x) { /* closed */ } server = null; file = null; } new Thread(Pc::closeAll).start(); super.onDestroy(); }

  private void serve(Socket k) {
    count(1);
    try (Socket c = k) {
      c.setSoTimeout(15000); c.setTcpNoDelay(true); BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream(), StandardCharsets.ISO_8859_1)); OutputStream o = c.getOutputStream();
      while (true) {
        String line = r.readLine(), range = null, h; if (line == null) return; while ((h = r.readLine()) != null && !h.isEmpty()) if (h.toLowerCase(Locale.US).startsWith("range: bytes=")) range = h.substring(13).trim();
        String[] q = line.split(" "); File f; synchronized (PcPlay.class) { f = q.length > 1 && q[1].startsWith("/" + secret + "/") ? file : null; }
        if (f == null || !q[0].equals("GET") && !q[0].equals("HEAD")) { o.write("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".getBytes()); return; }
        Pc.Source s; try { s = new Pc.Source(this, f); } catch (IOException x) { Log.e(TAG, "pc open", x); o.write("HTTP/1.1 503 Unavailable\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".getBytes()); return; }
        try {
          long size = s.h.size, from = 0, to = size - 1; boolean part = range != null;
          if (part) { String[] p = range.split(",")[0].split("-", 2); if (p[0].isEmpty()) from = Math.max(0, size - Long.parseLong(p[1])); else { from = Long.parseLong(p[0]); if (!p[1].isEmpty()) to = Math.min(to, Long.parseLong(p[1])); } }
          if (from > to && size > 0) { o.write(("HTTP/1.1 416 Range Not Satisfiable\r\nContent-Range: bytes */" + size + "\r\nContent-Length: 0\r\n\r\n").getBytes()); continue; }
          String type = Files.mime(f); if (type.endsWith("*")) type = "application/octet-stream";
          o.write(("HTTP/1.1 " + (part ? "206 Partial Content" : "200 OK") + "\r\nContent-Type: " + type + "\r\nAccept-Ranges: bytes\r\nContent-Length: " + (to - from + 1) + (part ? "\r\nContent-Range: bytes " + from + "-" + to + "/" + size : "") + "\r\n\r\n").getBytes());
          if (q[0].equals("HEAD")) continue;
          byte[] b = new byte[s.s.block()]; int again = 0;
          while (from <= to) {
            int n; try { n = s.s.read(s.h, from, b, (int) Math.min(b.length, to - from + 1)); again = 0; }
            catch (IOException x) {   // Wi-Fi blinked: the film waits a little and goes on from the same place
              if (++again > 5) throw x; Log.w(TAG, "pc read, again " + again + ": " + x); s.s.close(); SystemClock.sleep(1000L * again); try { s = new Pc.Source(this, f); } catch (IOException y) { Log.w(TAG, "pc reopen: " + y); } continue; }
            if (n <= 0) return; o.write(b, 0, n); from += n; synchronized (PcPlay.class) { last = SystemClock.elapsedRealtime(); }
          }
        } finally { s.close(); }
      }
    } catch (IOException | RuntimeException x) { Log.i(TAG, "pc play: " + x); /* the player closed the connection: usual when it jumps to another place */ } finally { count(-1); }
  }
}