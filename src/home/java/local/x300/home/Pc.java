package local.x300.home;

import android.content.*;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;

/**
 * Computers of the home network for "Files". A path looks like an ordinary one: /pc/COMPUTER/share/folder/file. Read only.
 * The address is found again when the router changes it. Not for the main thread.
 */
final class Pc {
  static final File ROOT = new File("/pc");
  static final class NeedLogin extends IOException { final boolean wrong; NeedLogin(boolean w) { wrong = w; } }
  private static final Map<String, Smb> idle = new HashMap<>();   // one free connection for each computer

  static boolean is(File f) { return f != null && (f.getPath().equals("/pc") || f.getPath().startsWith("/pc/")); }
  private static String[] parts(File f) { return f.getPath().substring(1).split("/", 4); }   // pc, computer, share, the rest
  static String computer(File f) { String[] p = parts(f); return p.length > 1 ? p[1] : null; }
  /** /pc/COMPUTER: the row of a computer, not of its folder. */
  static boolean isComputer(File f) { return is(f) && parts(f).length == 2; }
  private static String inner(File f) { String[] p = parts(f); return p.length > 3 ? p[3].replace('/', '\\') : ""; }

  // ---- saved computers. The password lies in the private folder of the application: a separate read-only user on the computer is the safe choice.
  private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("pc", 0); }
  static List<String> saved(Context c) { List<String> l = new ArrayList<>(); for (String k : prefs(c).getAll().keySet()) if (k.endsWith(".ip")) l.add(k.substring(0, k.length() - 3)); Collections.sort(l); return l; }
  static boolean known(Context c, String name) { return prefs(c).contains(name + ".user"); }
  static String user(Context c, String name) { return prefs(c).getString(name + ".user", ""); }
  static void address(Context c, String name, String ip) { prefs(c).edit().putString(name + ".ip", ip).apply(); }
  static void login(Context c, String name, String user, String pass) { drop(name); prefs(c).edit().putString(name + ".user", user).putString(name + ".pass", pass).apply(); }
  static void forget(Context c, String name) { drop(name); prefs(c).edit().remove(name + ".ip").remove(name + ".user").remove(name + ".pass").apply(); }

  // ---- connections
  private static void drop(String name) { Smb s; synchronized (idle) { s = idle.remove(name); } if (s != null) s.close(); }
  static void closeAll() { synchronized (idle) { for (Smb s : idle.values()) s.close(); idle.clear(); } }
  static void free(String name, Smb s) { if (s.dead()) return; Smb old; synchronized (idle) { old = idle.put(name, s); } if (old != null) old.close(); }
  static Smb connect(Context c, String name, boolean fresh) throws IOException {
    Smb s = null; if (!fresh) synchronized (idle) { s = idle.remove(name); } if (s != null && !s.dead()) return s;
    if (!known(c, name)) throw new NeedLogin(false);
    String ip = prefs(c).getString(name + ".ip", "");
    try { if (ip.isEmpty()) throw new IOException("no address"); return enter(c, name, ip); }
    catch (Smb.Err x) { throw x; }
    catch (NeedLogin x) { throw x; }
    catch (IOException x) { String now = scan().get(name); if (now == null || now.equals(ip)) throw x; address(c, name, now); return enter(c, name, now); }
  }
  private static Smb enter(Context c, String name, String ip) throws IOException {
    Smb s = dial(ip, 4000);
    try { s.login(user(c, name), prefs(c).getString(name + ".pass", "")); }
    catch (Smb.Err x) { s.close(); if (x.login()) throw new NeedLogin(true); throw x; } catch (IOException x) { s.close(); throw x; }
    if (!s.name.isEmpty() && !s.name.equals(name)) { s.close(); throw new IOException("another computer at " + ip); }   // the router gave this address away
    return s;
  }
  private static Smb dial(String ip, int timeout) throws IOException { int i = ip.indexOf(':'); return new Smb(i < 0 ? ip : ip.substring(0, i), i < 0 ? 445 : Integer.parseInt(ip.substring(i + 1)), timeout); }

  /** Computers of the home network that have shared folders switched on: name and address. Takes about 3 seconds. */
  static Map<String, String> scan() {
    final Map<String, String> found = new ConcurrentSkipListMap<>(); ExecutorService pool = Executors.newFixedThreadPool(40);
    try {
      for (NetworkInterface n : Collections.list(NetworkInterface.getNetworkInterfaces())) {
        if (!n.isUp() || n.isLoopback()) continue;
        for (InetAddress a : Collections.list(n.getInetAddresses())) {
          if (!(a instanceof Inet4Address) || !a.isSiteLocalAddress()) continue; final String own = a.getHostAddress(), net = own.substring(0, own.lastIndexOf('.') + 1);
          for (int i = 1; i < 255; i++) { final String ip = net + i; if (!ip.equals(own)) pool.execute(() -> { try (Smb s = dial(ip, 400)) { s.login(null, null); found.put(s.name.isEmpty() ? ip : s.name, ip); } catch (IOException x) { /* nobody here */ } }); }
        }
      }
    } catch (SocketException x) { /* no network */ }
    pool.shutdown(); try { pool.awaitTermination(8, TimeUnit.SECONDS); } catch (InterruptedException x) { /* what is found is found */ } pool.shutdownNow(); return found;
  }

  // ---- folders and files
  interface Job<R> { R run(Smb s) throws IOException; }
  /** A connection that stood idle may be closed by the computer: then once more with a new one. */
  private static <R> R with(Context c, String name, Job<R> j) throws IOException {
    for (int i = 0; ; i++) {
      Smb s = connect(c, name, i > 0);
      try { R r = j.run(s); free(name, s); return r; } catch (Smb.Err x) { free(name, s); throw x; } catch (IOException x) { s.close(); if (i > 0) throw x; }
    }
  }
  static List<Smb.Item> list(Context c, File d) throws IOException {
    final String[] p = parts(d);
    return with(c, p[1], s -> {
      if (p.length > 2) return s.list(p[2], inner(d));
      List<Smb.Item> l = new ArrayList<>(); for (String n : s.shares()) { Smb.Item i = new Smb.Item(); i.name = n; i.dir = true; l.add(i); } return l;
    });
  }
  /** One open file with its own connection: the player may ask for several places at once. */
  static final class Source implements Closeable {
    final Smb s; final Smb.Handle h; private final String name;
    Source(Context c, File f) throws IOException { name = parts(f)[1]; Smb a = connect(c, name, false); Smb.Handle b; try { b = a.open(parts(f)[2], inner(f)); } catch (Smb.Err x) { free(name, a); throw x; } catch (IOException x) { a.close(); a = connect(c, name, true); b = a.open(parts(f)[2], inner(f)); } s = a; h = b; }
    @Override public void close() { try { if (!s.dead()) { s.close(h); free(name, s); } } catch (IOException x) { s.close(); } }
  }
  /** Pictures are copied to the cache first. */
  static File fetch(Context c, File f) throws IOException { File to = new File(c.getCacheDir(), "pc_picture"); copy(c, f, to, 60 << 20, p -> true); return to; }
  interface Progress { /** false = stop */ boolean go(int percent); }
  /** Returns false if it was stopped. An unfinished copy is deleted. */
  static boolean copy(Context c, File f, File to, long limit, Progress g) throws IOException {
    boolean ok = false; Source s = new Source(c, f);
    try (OutputStream o = new FileOutputStream(to)) {
      if (s.h.size > limit) throw new IOException("too large"); byte[] b = new byte[s.s.block()]; long at = 0; int n;
      while (at < s.h.size) { if (!g.go((int) (at * 100 / s.h.size))) return false; n = s.s.read(s.h, at, b, b.length); if (n <= 0) throw new IOException("short file"); o.write(b, 0, n); at += n; }
      ok = true; return true;
    } finally { s.close(); if (!ok) to.delete(); }
  }
}