package local.x300.setup;

import java.io.*;
import java.net.*;
import java.security.*;
import java.security.cert.*;
import java.util.*;
import java.util.regex.*;
import java.util.zip.*;
import javax.net.ssl.*;
import org.json.*;

/** Downloads. Every file is checked by SHA-256 before anybody uses it. */
final class Net {
  interface Part { void part(int percent); }
  static final class App {
    final String pkg, name, path, tag, file, sum;
    App(String p, String n, String u, String t, String f, String s) { pkg = p; name = n; path = u; tag = t; file = f; sum = s; }
  }
  /** Parts of the system: SmartTube plays YouTube from a phone, DDD Player opens films from Files and Lampa, TV Bro is the browser. */
  static final java.util.List<String> MAIN = java.util.Arrays.asList("org.smarttube.stable", "top.rootu.lampa", "top.rootu.dddplayer", "com.phlox.tvwebbrowser");
  /** Another player for those who do not like DDD: never chosen in advance. */
  static final String EXTRA = "com.justplus.player";
  /** Applications of other authors, from their own pages. The checksum is written here only where GitHub does not publish it. */
  static final App[] APPS = {
    new App("org.smarttube.stable", "SmartTube", "yuliskov/SmartTube/releases?per_page=12", "\\d+\\.\\d+s", "(?i).*stable.*arm64-v8a\\.apk", null),
    new App("top.rootu.lampa", "Lampa", "lampa-app/LAMPA/releases/latest", ".*", "app-lite-release\\.apk", null),
    new App("top.rootu.dddplayer", "DDD Player", "usmanec/dddplayer/releases/latest", ".*", "app-release\\.apk", null),
    new App(EXTRA, "Just+ Player", "just-plus-player/just-plus-player/releases/latest", ".*", "JustPlus\\.Player\\.apk", null),
    new App("com.phlox.tvwebbrowser", "TV Bro", "truefedex/tv-bro/releases/tags/v1.8.6", ".*", "tvbro1\\.8\\.6\\.apk", "b9a4fcf32990882d72e146429983c33778f0db2bfd1339d235cbc73fe1c397a9"),
    new App("com.limelight", "Moonlight", "moonlight-stream/moonlight-android/releases/latest", ".*", "app-nonRoot-release\\.apk", null),
    new App("org.jellyfin.androidtv", "Jellyfin", "jellyfin/jellyfin-androidtv/releases/latest", ".*", "jellyfin-androidtv-.*-release\\.apk", null),
    // Kodi is not on GitHub: one tested version from its own site, with the checksum published there
    new App("org.xbmc.kodi", "Kodi", "https://mirrors.kodi.tv/releases/android/arm64-v8a/kodi-21.3-Omega-arm64-v8a.apk", null, null, "34e7526705a038fa12f70161d0c1cc38f10deb0fee305b46fbd46ff015d05b44"),
  };
  private static final String WEBVIEW = "https://github.com/bromite/bromite/releases/download/96.0.4664.183/arm64_SystemWebView.apk", WEBVIEW_SUM = "94c8e2e8c2571b2fc6b2fcffd1e64850ab4ce160800b9eeb1d16b8e3b2ff92db";

  /** The certificates of Android 6 are too old for GitHub: those from our package are added, for this application only. */
  static void trust(File certs) throws Exception {
    KeyStore all = KeyStore.getInstance(KeyStore.getDefaultType()), old = KeyStore.getInstance("AndroidCAStore"); all.load(null, null); old.load(null, null);
    for (String a : Collections.list(old.aliases())) all.setCertificateEntry(a, old.getCertificate(a));
    CertificateFactory f = CertificateFactory.getInstance("X.509"); File[] l = certs.listFiles();
    if (l != null) for (File c : l) try (InputStream in = new BufferedInputStream(new FileInputStream(c))) { all.setCertificateEntry("new:" + c.getName(), f.generateCertificate(in)); }
    TrustManagerFactory t = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()); t.init(all);
    SSLContext s = SSLContext.getInstance("TLS"); s.init(null, t.getTrustManagers(), null); HttpsURLConnection.setDefaultSSLSocketFactory(s.getSocketFactory());
  }
  private static HttpURLConnection open(String u) throws IOException {
    HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection(); c.setConnectTimeout(15000); c.setReadTimeout(30000); c.setRequestProperty("User-Agent", "Android");
    // Kodi's site sends to a mirror, sometimes from https to http, which Android does not follow itself. The checksum protects the file.
    for (int i = 0; i < 5 && c.getResponseCode() / 100 == 3 && c.getHeaderField("Location") != null; i++) { URL n = new URL(c.getURL(), c.getHeaderField("Location")); c.disconnect(); c = (HttpURLConnection) n.openConnection(); c.setConnectTimeout(15000); c.setReadTimeout(30000); c.setRequestProperty("User-Agent", "Android"); }
    if (c.getResponseCode() != 200) { c.disconnect(); throw new IOException("answer " + c.getResponseCode()); } return c;
  }
  static void app(App a, File to, Part p) throws Exception {
    if (a.path.startsWith("https://")) { file(a.path, a.sum, to, p); return; }
    HttpURLConnection c = open("https://api.github.com/repos/" + a.path); ByteArrayOutputStream b = new ByteArrayOutputStream();
    try (InputStream in = c.getInputStream()) { copy(in, b); } finally { c.disconnect(); }
    String s = b.toString("UTF-8"); JSONArray l = s.startsWith("[") ? new JSONArray(s) : new JSONArray().put(new JSONObject(s));
    for (int i = 0; i < l.length(); i++) {
      JSONObject r = l.getJSONObject(i); if (!r.getString("tag_name").matches(a.tag)) continue; JSONArray f = r.getJSONArray("assets");
      for (int k = 0; k < f.length(); k++) {
        JSONObject o = f.getJSONObject(k); if (!o.getString("name").matches(a.file)) continue; String d = o.optString("digest", ""), sum = d.startsWith("sha256:") ? d.substring(7) : a.sum;
        if (sum == null) throw new IOException("the author gives no checksum"); file(o.getString("browser_download_url"), sum, to, p); return;
      }
    }
    throw new IOException("no suitable file");
  }
  private static void file(String u, String sum, File to, Part p) throws Exception {
    MessageDigest h = MessageDigest.getInstance("SHA-256"); HttpURLConnection c = open(u); long all = Math.max(1, c.getContentLength()), got = 0;
    try (InputStream in = c.getInputStream(); OutputStream out = new FileOutputStream(to)) {
      byte[] b = new byte[65536]; int was = -1; for (int n; (n = in.read(b)) > 0; ) { out.write(b, 0, n); h.update(b, 0, n); got += n; int v = (int) Math.min(100, got * 100 / all); if (v != was) p.part(was = v); }
    } finally { c.disconnect(); }
    StringBuilder s = new StringBuilder(); for (byte x : h.digest()) s.append(String.format("%02x", x)); if (!sum.equalsIgnoreCase(s.toString())) { to.delete(); throw new IOException("the file is damaged"); }
  }
  /** Downloads the new WebView into dir/webview.apk and its libraries into dir/wvlib, as system.sh wants them. */
  static void webview(File dir, Part p) throws Exception {
    File apk = new File(dir, "webview.apk"), lib = new File(dir, "wvlib"); file(WEBVIEW, WEBVIEW_SUM, apk, p); lib.mkdirs(); Pattern want = Pattern.compile("lib/(arm64-v8a|armeabi-v7a)/([\\w.]+\\.so)");
    try (ZipFile z = new ZipFile(apk)) {
      for (ZipEntry e : Collections.list(z.entries())) { Matcher m = want.matcher(e.getName()); if (m.matches()) try (InputStream in = z.getInputStream(e); OutputStream out = new FileOutputStream(new File(lib, m.group(1) + "_" + m.group(2)))) { copy(in, out); } }
    }
  }
  static void copy(InputStream in, OutputStream out) throws IOException { byte[] b = new byte[65536]; for (int n; (n = in.read(b)) > 0; ) out.write(b, 0, n); }

  /** Check without the screen: CLASSPATH=X300Setup.apk app_process / local.x300.setup.Net CERTS_DIR EMPTY_DIR */
  public static void main(String[] v) throws Exception {
    trust(new File(v[0])); File d = new File(v[1]); long t = System.currentTimeMillis();
    for (App a : APPS) try { File f = new File(d, a.pkg + ".apk"); app(a, f, x -> { }); System.out.println(a.name + " " + f.length()); f.delete(); } catch (Exception x) { System.out.println(a.name + " " + x); }
    webview(d, x -> { }); for (File f : new File(d, "wvlib").listFiles()) System.out.println(f.getName() + " " + f.length()); System.out.println((System.currentTimeMillis() - t) / 1000 + " s"); System.exit(0);
  }
}
