package local.x300.home;

import android.content.*;
import android.net.wifi.WifiManager;
import android.os.*;
import android.util.Log;
import java.io.*;
import java.net.*;
import java.util.*;

/**
 * Answers a phone that looks for a TV to send YouTube to (protocol DIAL), so SmartTube does not have to wait in the memory.
 * SmartTube is started only when a video is sent (CastStart) and closed two minutes after the user has left it.
 * Works only with files/dial, five lines written once at the set-up: screen id, its secret, device id, unique name, visible name. They are SmartTube's own.
 */
final class Dial {
  static final String TAG = "X300Home", APP = "org.smarttube.stable", ST = "urn:dial-multiscreen-org:service:dial:1", PATH = "/apps/YouTube";
  private static final String MARK = "lc.x300.cast";   // survives our own process: after a lack of memory we must still know that a phone has started the film
  private static final int PORT = 8765, STEP = 15000, LEAVE = 120000;
  private static boolean on; private static volatile boolean ready, running; private static String[] id; private static Context c;

  static String[] ids(Context x) {
    try (BufferedReader r = new BufferedReader(new FileReader(new File(x.getFilesDir(), "dial")), 512)) {
      String[] v = new String[5]; for (int i = 0; i < 5; i++) if ((v[i] = r.readLine()) == null || v[i].isEmpty()) return null; v[4] = Name.get(x); return v;
    } catch (IOException e) { return null; }
  }
  static synchronized void start(Context x) {
    if (on) return; c = x.getApplicationContext(); id = ids(c); if (id == null || c.getPackageManager().getLaunchIntentForPackage(APP) == null) return; on = true;
    thread("dial-http", Dial::http); thread("dial-find", Dial::find);
  }
  private interface Job { void run() throws Exception; }
  private static void thread(String name, Job j) {
    Thread t = new Thread(null, () -> { for (int wait = 3; ; wait = Math.min(60, wait * 2)) { long t0 = SystemClock.elapsedRealtime(); try { j.run(); } catch (Throwable e) { Log.w(TAG, name + ": " + e); } if (SystemClock.elapsedRealtime() - t0 > 50000) wait = 3; SystemClock.sleep(wait * 1000); } }, name, 65536);
    t.setDaemon(true); t.setPriority(Thread.MIN_PRIORITY); t.start();
  }
  /** Search requests come to a group address. The membership is renewed every minute: a router or a Wi-Fi reconnection may lose it. */
  private static void find() throws Exception {
    WifiManager.MulticastLock lock = ((WifiManager) c.getSystemService(Context.WIFI_SERVICE)).createMulticastLock("x300dial"); lock.setReferenceCounted(false); lock.acquire();
    try { byte[] b = new byte[1500]; for (;;) if (!round(b)) return; } finally { lock.release(); }
  }
  private static boolean round(byte[] b) throws Exception {
    try (MulticastSocket s = new MulticastSocket(null)) {
      s.setReuseAddress(true); s.bind(new InetSocketAddress(1900)); InetSocketAddress group = new InetSocketAddress(InetAddress.getByName("239.255.255.250"), 1900); List<InterfaceAddress> own = new ArrayList<>();
      for (NetworkInterface n : Collections.list(NetworkInterface.getNetworkInterfaces())) {
        if (!n.isUp() || n.isLoopback() || !n.supportsMulticast()) continue; boolean v4 = false;
        for (InterfaceAddress a : n.getInterfaceAddresses()) if (a.getAddress() instanceof Inet4Address) { own.add(a); v4 = true; }
        if (v4) try { s.joinGroup(group, n); } catch (IOException e) { Log.w(TAG, "dial " + n.getName() + ": " + e); }
      }
      if (own.isEmpty()) return false;   // no network yet: try again later
      long end = SystemClock.elapsedRealtime() + 60000;
      for (long left; (left = end - SystemClock.elapsedRealtime()) > 0; ) {
        DatagramPacket p = new DatagramPacket(b, b.length); s.setSoTimeout((int) left); try { s.receive(p); } catch (SocketTimeoutException e) { break; }
        if (!ready || b[0] != 'M') continue; String q = new String(b, 0, p.getLength(), "ISO-8859-1"); if (!q.startsWith("M-SEARCH") || !(q.contains(ST) || q.contains("ssdp:all"))) continue;
        InetAddress me = near(own, p.getAddress()); if (me == null) continue;
        byte[] a = ("HTTP/1.1 200 OK\r\nCACHE-CONTROL: max-age=1800\r\nEXT:\r\nLOCATION: http://" + me.getHostAddress() + ":" + PORT + "/dd.xml\r\nSERVER: Linux/" + Build.VERSION.RELEASE + " UPnP/1.0 X300/1.0\r\nST: " + ST + "\r\nUSN: uuid:" + id[3] + "::" + ST + "\r\nBOOTID.UPNP.ORG: 1\r\n\r\n").getBytes("UTF-8");
        try (DatagramSocket o = new DatagramSocket()) { o.send(new DatagramPacket(a, a.length, p.getAddress(), p.getPort())); } catch (IOException e) { Log.w(TAG, "dial answer: " + e); }
      }
    } return true;
  }
  /** Our address in the network of the phone. */
  private static InetAddress near(List<InterfaceAddress> own, InetAddress from) {
    byte[] f = from.getAddress(); if (f.length != 4) return null;
    for (InterfaceAddress a : own) { byte[] m = a.getAddress().getAddress(); int n = a.getNetworkPrefixLength(); boolean same = true; for (int i = 0; i < n && same; i++) same = ((f[i / 8] ^ m[i / 8]) >> (7 - i % 8) & 1) == 0; if (same) return a.getAddress(); }
    return null;
  }
  private static void http() throws Exception {
    try (ServerSocket s = new ServerSocket()) {
      s.setReuseAddress(true); s.bind(new InetSocketAddress(PORT)); ready = true; Log.i(TAG, "dial: ready"); long busy = "1".equals(Hw.prop(MARK)) && Running.state(APP) > 0 ? SystemClock.elapsedRealtime() + 30000 : -1; boolean kept = busy >= 0; running = kept;   // when SmartTube, started by a phone, was last on the screen; -1 = not started by a phone
      for (;;) {
        s.setSoTimeout(busy < 0 ? 0 : STEP);
        try (Socket k = s.accept()) { k.setSoTimeout(5000); if (answer(k)) busy = SystemClock.elapsedRealtime() + 30000; } catch (SocketTimeoutException e) { /* time to look at SmartTube */ } catch (IOException e) { if (s.isClosed()) throw e; }
        if (kept != busy >= 0) Hw.prop(MARK, (kept = busy >= 0) ? "1" : "0"); if (busy < 0) { running = false; continue; } long now = SystemClock.elapsedRealtime(); int st = Running.state(APP);
        if (st == 2) busy = Math.max(busy, now); else if (st == 0 && now > busy) busy = -1; else if (st == 1 && now - busy > LEAVE) { Running.close(c, APP); busy = -1; } running = busy >= 0 && now - busy < STEP;   // left with Home: let the phone go, or it brings SmartTube back to the screen
      }
    } finally { ready = false; }
  }
  /** true = a video is being sent. */
  private static boolean answer(Socket k) throws IOException {
    InputStream in = new BufferedInputStream(k.getInputStream(), 1024); String first = line(in); int len = 0;
    for (String h; !(h = line(in)).isEmpty(); ) if (h.toLowerCase(Locale.ROOT).startsWith("content-length:")) len = Hw.num(h.substring(15).trim(), 0);
    String[] q = first.split(" "); if (q.length < 2) return false; String m = q[0], p = q[1].endsWith("/") ? q[1].substring(0, q[1].length() - 1) : q[1], base = "http://" + k.getLocalAddress().getHostAddress().replace("::ffff:", "") + ":" + PORT;
    Log.i(TAG, "dial: " + m + " " + p + (running ? " running" : " stopped"));
    if (m.equals("GET") && p.startsWith("/dd.xml")) send(k, "200 OK", "Application-URL: " + base + "/apps/\r\n", "<?xml version=\"1.0\"?>\n<root xmlns=\"urn:schemas-upnp-org:device-1-0\"><specVersion><major>1</major><minor>0</minor></specVersion><device><deviceType>urn:dial-multiscreen-org:device:dial:1</deviceType><friendlyName>" + Name.get(c).replace("&", "&amp;").replace("<", "&lt;") + "</friendlyName><manufacturer>SmartTube</manufacturer><modelName>X300</modelName><UDN>uuid:" + id[3] + "</UDN></device></root>");
    else if (m.equals("GET") && p.equals(PATH)) send(k, "200 OK", "", "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<service xmlns=\"urn:dial-multiscreen-org:schemas:dial\" dialVer=\"1.7\"><name>YouTube</name><options allowStop=\"false\"/><state>" + (running ? "running" : "stopped") + "</state></service>");
    else if (m.equals("POST") && p.equals(PATH)) {
      byte[] b = new byte[Math.min(Math.max(len, 0), 16384)]; int n = 0; for (int r; n < b.length && (r = in.read(b, n, b.length - n)) > 0; ) n += r; String code = null; running = true;   // a phone that reads "stopped" after this leaves in 10 seconds
      for (String s : new String(b, 0, n, "UTF-8").split("&")) if (s.startsWith("pairingCode=")) code = URLDecoder.decode(s.substring(12), "UTF-8");
      send(k, "201 Created", "Location: " + base + PATH + "/run\r\n", ""); if (code == null || code.isEmpty()) return false;
      Log.i(TAG, "dial: a phone sends a video"); boolean l = listening(); if (!l) mark(); c.startService(new Intent(c, CastStart.class).putExtra("code", code).putExtra("listening", l)); return true;
    } else send(k, m.equals("DELETE") ? "200 OK" : "404 Not Found", "", "");
    return false;
  }
  /** SmartTube switches its own start with the projector on again, so after the start it is closed, if nobody has opened it. Nothing has been played yet. */
  static void quiet(Context x) { if (on && opened == 0 && !running && Running.state(APP) == 1) Running.close(x, APP); }
  private static volatile long opened;   // when the screen of SmartTube was opened, 0 = unknown
  /** Our screens call it when they start an application. */
  static void opened(String pkg) { if (on && APP.equals(pkg)) new Thread(Dial::mark).start(); }
  private static void mark() { long now = SystemClock.elapsedRealtime(), age = Running.age(APP); if (opened == 0 || age < now - opened - 5000) opened = now; }   // the same process goes on listening
  /** SmartTube listens to the phone from the 10th second after its screen has been opened and as long as the same process lives, in the background too. */
  private static boolean listening() {
    long age = Running.age(APP), past = SystemClock.elapsedRealtime() - opened; if (age < 0) return false;
    return opened == 0 ? Running.state(APP) == 2 : past > 13000 && age > past - 5000;
  }
  private static String line(InputStream in) throws IOException { StringBuilder b = new StringBuilder(); for (int x; (x = in.read()) >= 0 && x != '\n'; ) { if (b.length() > 4000) throw new IOException("long line"); if (x != '\r') b.append((char) x); } return b.toString(); }
  private static void send(Socket k, String status, String head, String body) throws IOException {
    byte[] d = body.getBytes("UTF-8"); ByteArrayOutputStream o = new ByteArrayOutputStream(); o.write(("HTTP/1.1 " + status + "\r\n" + head + (d.length > 0 ? "Content-Type: text/xml; charset=utf-8\r\n" : "") + "Content-Length: " + d.length + "\r\nConnection: close\r\n\r\n").getBytes("UTF-8")); o.write(d);
    k.getOutputStream().write(o.toByteArray()); k.getOutputStream().flush();
  }
}
