package local.x300.home;

import java.io.*;
import java.net.*;
import java.util.*;
import java.util.regex.*;

/**
 * Started by the installer as root, never by the application: makes YouTube from a phone work without any settings.
 * Arguments: the data folder of SmartTube and ours. SmartTube must not be running. Every projector gets an identity of its own: an existing one of SmartTube is kept,
 * otherwise YouTube gives a new anonymous one, in the same way as to SmartTube itself. The same identity is then written for Dial.
 */
public class DialSetup {
  private static final String D = "%OB%";   // separates the fields in the files of SmartTube
  public static void main(String[] a) {
    try { run(new File(a[0], "files"), new File(a[1], "files")); System.out.println("DONE"); } catch (Throwable e) { System.out.println("FAILED " + e.getClass().getSimpleName()); }   // no details: they may contain the secret
  }
  private static void run(File tube, File ours) throws IOException {
    File mf = new File(tube, "global_prefs/media_service_data"), lf = new File(tube, "app_prefs/device_link_data");
    List<String> m = read(mf, 3), l = read(lf, 10); String[] id = m.get(1).split(",");
    if (id.length != 2 || id[0].isEmpty() || id[0].equals("null") || id[1].isEmpty() || id[1].equals("null")) { id = ask(); m.set(1, id[0] + "," + id[1]); }
    if (m.get(2).equals("null") || m.get(2).isEmpty()) m.set(2, UUID.randomUUID().toString());
    for (int i = 2; i < 9; i++) if (i != 6 && !l.get(i).equals("true")) l.set(i, "false"); l.set(8, "true");   // 8 = "Show in YouTube cast list"
    if (l.get(9).equals("null") || l.get(9).isEmpty()) l.set(9, UUID.randomUUID().toString());
    write(mf, join(m)); write(lf, join(l)); write(new File(ours, "dial"), id[0] + "\n" + id[1] + "\n" + m.get(2) + "\n" + l.get(9) + "\nX300\n");
  }
  private static List<String> read(File f, int least) throws IOException {
    List<String> r = new ArrayList<>(); String s = "";
    if (f.exists()) try (InputStream in = new FileInputStream(f)) { s = all(in); } while (s.endsWith("\n") || s.endsWith("\r")) s = s.substring(0, s.length() - 1);
    if (!s.trim().isEmpty() && !s.equals("null")) r.addAll(Arrays.asList(s.split(D, -1))); while (r.size() < least) r.add("null"); return r;
  }
  private static String join(List<String> l) { StringBuilder b = new StringBuilder(); for (String s : l) b.append(b.length() > 0 ? D : "").append(s); return b.toString(); }
  /** A new file first, then the name: a broken file would cost the user all the settings. */
  private static void write(File f, String s) throws IOException {
    f.getParentFile().mkdirs(); File n = new File(f.getPath() + ".x300"); try (FileOutputStream o = new FileOutputStream(n)) { o.write(s.getBytes("UTF-8")); o.getFD().sync(); }
    if (!n.renameTo(f)) { f.delete(); if (!n.renameTo(f)) throw new IOException("rename"); }
  }
  private static String[] ask() throws IOException {
    for (int i = 0; ; i++) try {
      HttpURLConnection h = (HttpURLConnection) new URL("https://www.youtube.com/api/lounge/pairing/generate_screen_id?enable_screen_id_secret_generation=true").openConnection(); h.setConnectTimeout(8000); h.setReadTimeout(8000);
      String s; try (InputStream in = h.getInputStream()) { s = all(in); } finally { h.disconnect(); } return new String[] { find(s, "screenId"), find(s, "screenIdSecret") };
    } catch (IOException e) { if (i == 2) throw e; try { Thread.sleep(2000); } catch (InterruptedException x) { throw e; } }
  }
  private static String find(String s, String k) throws IOException { Matcher m = Pattern.compile("\"" + k + "\"\\s*:\\s*\"([^\"]+)\"").matcher(s); if (!m.find()) throw new IOException(k); return m.group(1); }
  private static String all(InputStream in) throws IOException { ByteArrayOutputStream o = new ByteArrayOutputStream(); byte[] b = new byte[4096]; for (int n; (n = in.read(b)) > 0; ) o.write(b, 0, n); return o.toString("UTF-8"); }
}
