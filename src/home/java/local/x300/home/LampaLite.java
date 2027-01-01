package local.x300.home;

import java.io.*;
import java.util.regex.*;

/**
 * Started by the installer as root, never by the application: changes settings of a Lampa that already has data. Arguments: the data folder of Lampa, then NAME=VALUE, as many as needed; without them "Lite version" is turned on. Lampa must not be running.
 * Its settings are a LevelDB of Chromium. One batch of records is added at the end of the newest log, nothing else is changed: history and the other settings stay as they are.
 */
public class LampaLite {
  private static final int BLOCK = 32768;
  private static final int[] CRC = new int[256];
  static { for (int i = 0; i < 256; i++) { int c = i; for (int k = 0; k < 8; k++) c = (c & 1) != 0 ? c >>> 1 ^ 0x82F63B78 : c >>> 1; CRC[i] = c; } }

  public static void main(String[] a) {
    try { run(new File(a[0]), a.length > 1 ? java.util.Arrays.copyOfRange(a, 1, a.length) : new String[] {"light_version=true"}); System.out.println("DONE"); } catch (Throwable e) { System.out.println("FAILED " + e.getClass().getSimpleName() + " " + e.getMessage()); }
  }
  private static void run(File lampa, String[] set) throws IOException {
    File db = new File(lampa, "app_webview/Default/Local Storage/leveldb"); String m = new String(read(new File(db, "CURRENT")), "UTF-8").trim();
    if (!m.matches("MANIFEST-\\d+")) throw new IOException("CURRENT");
    long[] last = new long[2]; log(read(new File(db, m)), true, last);   // last[0] = the largest sequence number so far, last[1] = the oldest log in use
    File newest = null; long number = -1; File[] all = db.listFiles(); if (all == null) throw new IOException("no files");
    for (File f : all) if (f.getName().matches("\\d+\\.log")) { long n = Long.parseLong(f.getName().replace(".log", "")); if (n > number) { number = n; newest = f; } }
    if (newest == null || number < last[1]) throw new IOException("no log");
    int end = 0; for (File f : all) if (f.getName().endsWith(".log")) { int e = log(read(f), false, last); if (f.equals(newest)) end = e; }
    byte[] add = frame(batch(last[0] + 1, origin(lampa), set), end);
    try (RandomAccessFile r = new RandomAccessFile(newest, "rw")) {
      byte[] tail = new byte[(int) (r.length() - end)]; r.seek(end); r.readFully(tail);   // a record cut off by a power failure: Chromium drops it as well
      try { r.setLength(end); r.seek(end); r.write(add); r.getFD().sync(); } catch (IOException e) { r.setLength(end); r.seek(end); r.write(tail); throw e; }
    }
    long[] now = new long[2]; if (log(read(newest), false, now) != end + add.length || now[0] != last[0] + set.length) throw new IOException("check");
  }
  /** The address of the page whose settings these are. */
  private static String origin(File lampa) {
    try { Matcher m = Pattern.compile("name=\"url\">\\s*(https?://[^/<\\s]+)").matcher(new String(read(new File(lampa, "shared_prefs/settings.xml")), "UTF-8")); if (m.find()) return m.group(1).toLowerCase(java.util.Locale.US); } catch (IOException e) { }
    return "http://lampa.mx";
  }
  private static byte[] batch(long seq, String origin, String[] set) throws IOException {
    ByteArrayOutputStream o = new ByteArrayOutputStream(); put(o, seq, 8); put(o, set.length, 4);
    for (String s : set) {
      int i = s.indexOf('='); if (i < 1) throw new IOException("setting"); byte[] k = ("_" + origin + "\0\1" + s.substring(0, i)).getBytes("ISO-8859-1"), v = ("\1" + s.substring(i + 1)).getBytes("ISO-8859-1");
      if (k.length > 127 || v.length > 127) throw new IOException("address"); o.write(1); o.write(k.length); o.write(k); o.write(v.length); o.write(v);
    }
    return o.toByteArray();
  }
  /** Cuts a record to the blocks of 32 KB in which a log is written. */
  private static byte[] frame(byte[] d, int at) throws IOException {
    ByteArrayOutputStream o = new ByteArrayOutputStream(); int p = 0; boolean first = true;
    while (first || p < d.length) {
      int room = BLOCK - (at + o.size()) % BLOCK; if (room < 7) { o.write(new byte[room]); room = BLOCK; }
      int n = Math.min(room - 7, d.length - p); boolean end = p + n == d.length; int type = first ? end ? 1 : 2 : end ? 4 : 3;
      put(o, crc(type, d, p, n), 4); put(o, n, 2); o.write(type); o.write(d, p, n); p += n; first = false;
    }
    return o.toByteArray();
  }
  /** Reads a log or a manifest from start to end and returns where its last whole record ends. A damaged file is left alone. */
  private static int log(byte[] b, boolean manifest, long[] last) throws IOException {
    int p = 0, good = 0; ByteArrayOutputStream rec = null;
    while (true) {
      int room = BLOCK - p % BLOCK; if (room < 7) { p += room; continue; } if (p + 7 > b.length) return good;
      int n = b[p + 4] & 255 | (b[p + 5] & 255) << 8, type = b[p + 6]; if (type < 1 || type > 4 || n > room - 7) throw new IOException("damaged at " + p); if (p + 7 + n > b.length) return good;
      if ((int) num(b, p, 4) != crc(type, b, p + 7, n)) throw new IOException("sum at " + p);
      if (type < 3) rec = new ByteArrayOutputStream(); else if (rec == null) throw new IOException("order at " + p);
      rec.write(b, p + 7, n); p += 7 + n; if (type == 2 || type == 3) continue;
      byte[] r = rec.toByteArray(); rec = null; good = p;
      if (manifest) edit(r, last); else { if (r.length < 12) throw new IOException("short"); last[0] = Math.max(last[0], num(r, 0, 8) + num(r, 8, 4) - 1); }
    }
  }
  private static void edit(byte[] r, long[] last) throws IOException {
    int[] p = {0};
    while (p[0] < r.length) switch ((int) var(r, p)) {
      case 1: skip(r, p); break;                                                   // comparator
      case 2: last[1] = var(r, p); break;                                          // log in use
      case 3: case 9: var(r, p); break;
      case 4: last[0] = Math.max(last[0], var(r, p)); break;                       // last sequence number
      case 5: var(r, p); skip(r, p); break;
      case 6: var(r, p); var(r, p); break;
      case 7: var(r, p); var(r, p); var(r, p); skip(r, p); skip(r, p); break;
      default: throw new IOException("manifest");
    }
  }
  private static void skip(byte[] r, int[] p) { int n = (int) var(r, p); p[0] += n; }
  private static long var(byte[] r, int[] p) { long v = 0; for (int s = 0; ; s += 7) { int x = r[p[0]++]; v |= (long) (x & 127) << s; if (x >= 0) return v; } }
  private static long num(byte[] b, int p, int n) { long v = 0; for (int i = n - 1; i >= 0; i--) v = v << 8 | b[p + i] & 255; return v; }
  private static void put(OutputStream o, long v, int n) throws IOException { for (int i = 0; i < n; i++) o.write((int) (v >>> 8 * i) & 255); }
  private static int crc(int type, byte[] d, int p, int n) {
    int c = -1; c = CRC[(c ^ type) & 255] ^ c >>> 8; for (int i = 0; i < n; i++) c = CRC[(c ^ d[p + i]) & 255] ^ c >>> 8;
    c = ~c; return (c >>> 15 | c << 17) + 0xa282ead8;
  }
  private static byte[] read(File f) throws IOException {
    try (DataInputStream in = new DataInputStream(new FileInputStream(f))) { byte[] b = new byte[(int) f.length()]; in.readFully(b); return b; }
  }
}
