package local.x300.home;

import android.app.IntentService;
import android.content.Intent;
import android.net.Uri;
import android.os.SystemClock;
import android.util.Log;
import java.io.*;
import java.net.*;
import java.util.regex.*;
import org.json.*;

/**
 * A phone sends a YouTube video. SmartTube begins to listen to the phone only 10 seconds after its screen has opened, and what the phone has sent before that is lost.
 * So for these seconds we are the TV ourselves: join YouTube's session under the name of SmartTube, let the phone in, take the video and open it. SmartTube then joins under the same name and takes the control over.
 * A process of its own: the protected connections must not stay in the memory of the home screen.
 */
public class CastStart extends IntentService {
  private static final String API = "https://www.youtube.com/api/lounge/", TAG = Dial.TAG;
  private String[] id; private String session = "", token; private boolean shown; private int sent; private volatile long end, at, heard; private volatile String playing; private volatile JSONObject now; private volatile int from;
  private static final int PLAYS = 3500, TAKEN = 13000;   // after the opening of a video: it plays; SmartTube has taken over (it counts its 10 seconds anew from the opening)
  public CastStart() { super("cast"); }

  @Override protected void onHandleIntent(Intent i) {
    String code = i == null ? null : i.getStringExtra("code"); id = Dial.ids(this); if (code == null || id == null) return; long t0 = SystemClock.elapsedRealtime();
    try {
      if (i.getBooleanExtra("listening", false)) { register(code); if (Running.state(Dial.APP) != 2) open(null); return; }
      Running.makeRoom(this, Dial.APP); open(null);   // never close SmartTube here: a video window closed by force is suspected of freezing the projector
      Matcher m = Pattern.compile("\"loungeToken\"\\s*:\\s*\"([^\"]+)\"").matcher(post(API + "pairing/get_lounge_token_batch", "screen_ids", id[0])); if (!m.find()) throw new IOException("no token"); token = m.group(1);
      String bind = API + "bc/bind?device=LOUNGE_SCREEN&theme=cl&capabilities=dsp%2Cmic%2Cdpa&enforce_screen_id_secret_validation=true&mdxVersion=2&VER=8&v=2&t=1&app=lb-v4&zx=" + Long.toString(t0, 36) + "&name=" + e(id[4]) + "&id=" + e(id[2]) + "&loungeIdToken=" + e(m.group(1)) + "&screenIdSecret=" + e(id[1]);
      String hello = post(bind + "&RID=1337&AID=42", "count", "0"); session = "&SID=" + e(find(hello, "\\[\"c\",\"([^\"]+)")) + "&gsessionid=" + e(find(hello, "\\[\"S\",\"([^\"]+)")); int aid = 0; for (Matcher n = Pattern.compile("\\[(\\d+),\\[").matcher(hello); n.find(); ) aid = Math.max(aid, Integer.parseInt(n.group(1)));
      register(code); listen(bind, aid, t0);
      for (long till = SystemClock.elapsedRealtime() + 60000; shown && !sounds() && SystemClock.elapsedRealtime() < till && Running.state(Dial.APP) == 2; ) SystemClock.sleep(500);   // nothing to control yet
      for (int k = 0; k < 3 && shown && Running.state(Dial.APP) == 2; k++) if (tell()) break;
    } catch (Exception e) { Log.w(TAG, "dial: " + e); }
  }
  private boolean told;
  /** The sound is the only sign, visible from outside, that the film really plays. The very first film of a new SmartTube needs about half a minute of preparation. */
  private boolean sounds() {
    boolean s = ((android.media.AudioManager) getSystemService(AUDIO_SERVICE)).isMusicActive(); long now = SystemClock.elapsedRealtime(); if (s && heard == 0 && now - opened > 2500) heard = now;
    if (!s && heard == 0 && !told && opened > 0 && now - opened > 11000) { told = true; new android.os.Handler(getMainLooper()).post(() -> android.widget.Toast.makeText(this, T.t("Первое видео готовится, подождите"), android.widget.Toast.LENGTH_LONG).show()); }
    return s;
  }
  private volatile long opened;
  /** Reads what the phone sends until SmartTube has taken over. */
  private void listen(String bind, int aid, long t0) throws Exception {
    HttpURLConnection h = (HttpURLConnection) new URL(bind + "&RID=rpc&CI=0&AID=" + aid + session).openConnection(); h.setConnectTimeout(8000); h.setReadTimeout(1000); String last = null; end = t0 + 30000; StringBuilder b = new StringBuilder();
    Thread stop = new Thread(() -> { while (SystemClock.elapsedRealtime() < end) { SystemClock.sleep(300); boolean s = sounds(); if (at > 0 && SystemClock.elapsedRealtime() - at > PLAYS && s) plays(bind); } h.disconnect(); }); stop.setDaemon(true); stop.start();   // a quiet connection holds the reading for half a minute
    try (InputStream in = open(h, end)) {
      while (SystemClock.elapsedRealtime() < end) {
        int x; try { x = in.read(); } catch (SocketTimeoutException e) { continue; } if (x < 0) break; if (x != '\n') { b.append((char) x); continue; }
        String s = new String(b.toString().getBytes("ISO-8859-1"), "UTF-8"); b.setLength(0); { Matcher w = Pattern.compile("^[^\"]{0,12}\"(\\w+)\"").matcher(s); if (w.find()) Log.i(TAG, "dial: got " + w.group(1)); } int p = s.indexOf("[\"setPlaylist\",{"); if (p < 0) continue;
        JSONObject o = (JSONObject) new JSONTokener(s.substring(p + 15)).nextValue(); String v = o.optString("videoId"); if (!v.matches("[A-Za-z0-9_-]{6,20}") || v.equals(last)) continue; last = v; int sec = (int) o.optDouble("currentTime", 0);
        Running.makeRoom(this, Dial.APP); open("https://www.youtube.com/watch?v=" + v + (sec > 0 ? "&t=" + sec + "s" : "")); Log.i(TAG, "dial: video after " + (SystemClock.elapsedRealtime() - t0) + " ms"); shown = true; now = o; from = sec; playing = v; heard = 0; at = opened = SystemClock.elapsedRealtime(); end = at + TAKEN;
        say(bind, v, o, "" + sec, 3, 0);
      }
    } catch (IOException e) { if (SystemClock.elapsedRealtime() < end) throw e; } finally { h.disconnect(); } Log.i(TAG, "dial: handed over after " + (SystemClock.elapsedRealtime() - t0) + " ms");
  }
  private void say(String bind, String v, JSONObject o, String sec, int state, int d) {
    try { post(bind + "&RID=1337&AID=42" + session, "count", "1", "ofs", "" + sent++, "req0__sc", "nowPlaying", "req0_videoId", v, "req0_listId", o.optString("listId"), "req0_ctt", o.optString("ctt"), "req0_currentIndex", o.optString("currentIndex", "0"), "req0_currentTime", sec, "req0_duration", "" + d, "req0_seekableEndTime", "" + d, "req0_state", "" + state, "req0_loadedTime", "0", "req0_seekableStartTime", "0", "req0_cpn", "foo"); } catch (IOException e) { Log.w(TAG, "dial state: " + e); }
  }
  /** By now the video is on the screen: the phone must not wait for the takeover. Not in the reading thread, a quiet connection holds it. */
  private void plays(String bind) {
    at = 0; String v = playing; int d = length(v); if (d == 0 || at > 0 || SystemClock.elapsedRealtime() > end - 1500) return;   // unknown, another video is already opening, or SmartTube is about to speak itself
    String s = "" + (from + Math.max(0, SystemClock.elapsedRealtime() - heard) / 1000f); say(bind, v, now, s, 1, d); state(bind, s, d);
  }
  /** The phone removes its waiting circle only after this message. */
  private void state(String bind, String sec, int d) {
    try { post(bind + "&RID=1337&AID=42" + session, "count", "1", "ofs", "" + sent++, "req0__sc", "onStateChange", "req0_currentTime", sec, "req0_duration", "" + d, "req0_seekableEndTime", "" + d, "req0_state", "1", "req0_loadedTime", "0", "req0_seekableStartTime", "0", "req0_cpn", "foo"); Log.i(TAG, "dial: said that it plays, " + d + " s"); } catch (IOException e) { Log.w(TAG, "dial state: " + e); }
  }
  /** Seconds, 0 = unknown (a live broadcast too). The page is read only up to the place where the length is. */
  private static int length(String v) {
    HttpURLConnection h = null; long till = SystemClock.elapsedRealtime() + 4000;
    try {
      h = (HttpURLConnection) new URL("https://www.youtube.com/watch?v=" + v + "&hl=en").openConnection(); h.setConnectTimeout(3000); h.setReadTimeout(3000); h.setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64)");
      InputStream in = h.getInputStream(); byte[] b = new byte[16384]; int keep = 0; Pattern p = Pattern.compile("approxDurationMs\":\"(\\d+)\"");
      for (int n; SystemClock.elapsedRealtime() < till && (n = in.read(b, keep, b.length - keep)) > 0; ) { n += keep; Matcher m = p.matcher(new String(b, 0, n, "ISO-8859-1")); if (m.find()) return (int) (Long.parseLong(m.group(1)) / 1000); keep = Math.min(40, n); System.arraycopy(b, n - keep, b, 0, keep); }
    } catch (Exception e) { Log.w(TAG, "dial length: " + e); } finally { if (h != null) h.disconnect(); } return 0;
  }
  /** SmartTube does not know that a phone is already here and tells it nothing. A second remote control that joins for a moment makes YouTube ask SmartTube what is playing, and the answer goes to the phone too. */
  private boolean tell() {
    HttpURLConnection h = null; boolean ok = false; String url = null;
    try {
      String remote = API + "bc/bind?name=X300&id=" + java.util.UUID.randomUUID() + "&mdx-version=3&pairing_type=cast&theme=cl&device=REMOTE_CONTROL&app=youtube-desktop&loungeIdToken=" + e(token) + "&VER=8&v=2&CVER=1";
      String hello = post(remote + "&RID=1", "count", "0"); int aid = 0; for (Matcher n = Pattern.compile("\\[(\\d+),\\[").matcher(hello); n.find(); ) aid = Math.max(aid, Integer.parseInt(n.group(1)));
      url = remote + "&SID=" + e(find(hello, "\\[\"c\",\"([^\"]+)")) + "&gsessionid=" + e(find(hello, "\\[\"S\",\"([^\"]+)")) + "&AID=" + aid; long till = SystemClock.elapsedRealtime() + 5000; final HttpURLConnection g = h = (HttpURLConnection) new URL(url + "&RID=rpc&CI=0").openConnection();
      Thread stop = new Thread(() -> { while (SystemClock.elapsedRealtime() < till) SystemClock.sleep(300); g.disconnect(); }); stop.setDaemon(true); stop.start();
      StringBuilder b = new StringBuilder(); InputStream in = open(h, till);
      while (!ok && SystemClock.elapsedRealtime() < till) { int x; try { x = in.read(); } catch (SocketTimeoutException e) { continue; } if (x < 0) break; if (x != '\n') { b.append((char) x); continue; } String s = b.toString(); b.setLength(0); ok = Pattern.compile("\"(nowPlaying|onStateChange)\".*\"duration\":\"?[1-9]").matcher(s).find();
        if (ok && s.contains("\"state\":\"1\"")) { post(url + "&RID=2", "count", "1", "ofs", "0", "req0__sc", "play"); SystemClock.sleep(700); } }   // it plays already; SmartTube answers with its exact state
    } catch (Exception e) { Log.w(TAG, "dial tell: " + e); } finally { if (h != null) h.disconnect(); }
    if (url != null) try { post(url + "&RID=3&TYPE=terminate", "TYPE", "terminate", "clientDisconnectReason", "MDX_SESSION_DISCONNECT_REASON_DISCONNECTED_BY_USER"); } catch (IOException e) { /* it leaves by itself later */ }
    Log.i(TAG, "dial: the phone knows what is playing: " + ok); return ok;
  }
  private static InputStream open(HttpURLConnection h, long end) throws IOException {   // the answer begins only with the first event
    h.setReadTimeout(Math.max(1000, (int) (end - SystemClock.elapsedRealtime()))); InputStream in = h.getInputStream(); h.setReadTimeout(1000); return new BufferedInputStream(in, 2048);
  }
  private void open(String video) {
    Intent a = getPackageManager().getLeanbackLaunchIntentForPackage(Dial.APP); if (a == null) a = getPackageManager().getLaunchIntentForPackage(Dial.APP); if (a == null) return;
    startActivity((video == null ? a : new Intent(Intent.ACTION_VIEW, Uri.parse(video)).setPackage(Dial.APP)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
  }
  private void register(String code) throws IOException { post(API + "pairing/register_pairing_code", "access_type", "permanent", "app", "lb-v4", "pairing_code", code, "screen_id", id[0], "screenIdSecret", id[1], "enforce_screen_id_secret_validation", "true", "screen_name", id[4], "device_id", id[2]); Log.i(TAG, "dial: the phone is let in"); }
  private static String e(String s) throws IOException { return URLEncoder.encode(s, "UTF-8"); }
  private static String find(String s, String p) throws IOException { Matcher m = Pattern.compile(p).matcher(s); if (!m.find()) throw new IOException("no session"); return m.group(1); }
  private static String post(String url, String... f) throws IOException {
    StringBuilder b = new StringBuilder(); for (int k = 0; k < f.length; k += 2) b.append(k > 0 ? "&" : "").append(f[k]).append('=').append(e(f[k + 1]));
    HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection(); h.setConnectTimeout(8000); h.setReadTimeout(8000); h.setDoOutput(true); try (OutputStream o = h.getOutputStream()) { o.write(b.toString().getBytes("UTF-8")); }
    if (h.getResponseCode() != 200) throw new IOException(url.substring(API.length()).replaceAll("\\?.*", "") + " " + h.getResponseCode());
    ByteArrayOutputStream o = new ByteArrayOutputStream(); try (InputStream in = h.getInputStream()) { byte[] d = new byte[2048]; for (int n; (n = in.read(d)) > 0; ) o.write(d, 0, n); } return o.toString("UTF-8");
  }
  @Override public void onDestroy() { super.onDestroy(); android.os.Process.killProcess(android.os.Process.myPid()); }
}
