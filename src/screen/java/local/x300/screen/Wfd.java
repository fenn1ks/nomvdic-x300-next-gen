package local.x300.screen;

import android.content.*;
import android.media.*;
import android.net.NetworkInfo;
import android.net.wifi.p2p.*;
import android.os.*;
import android.util.Log;
import java.io.*;
import java.net.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.regex.*;

/**
 * Receiver of the wireless display built into Android phones and Windows (Miracast). The phone connects to the projector directly,
 * by Wi-Fi Direct, asks what the screen can do (RTSP) and sends the picture and the sound as an MPEG transport stream.
 * Works only while the screen "Phone" is open. Content protection (HDCP) is not supported.
 */
final class Wfd {
  interface Alive { boolean yes(); }
  interface Host { void wfdReady(boolean yes); void wfdJoining(String who); boolean wfdMay(Alive alive); void wfdSize(int w, int h); void wfdFrame(byte[] d, long ns); void wfdEnd(); }
  private static final String TAG = Cast.TAG; private static final int RTP = 19000, PORT = 7236;
  private final Context c; private final Host host; private final Handler on; private WifiP2pManager m; private WifiP2pManager.Channel ch; private BroadcastReceiver ear; private boolean open, quiet, joining; private volatile Session now;
  Wfd(Context c, Host host, Handler on) { this.c = c; this.host = host; this.on = on; }

  // ---- being visible to phones; everything here runs on one thread (on)
  void start(String name) {
    m = (WifiP2pManager) c.getSystemService(Context.WIFI_P2P_SERVICE); if (m == null) return; ch = m.initialize(c, on.getLooper(), () -> Log.w(TAG, "wfd: channel lost")); if (ch == null) return; open = true;
    ear = new BroadcastReceiver() { @Override public void onReceive(Context x, Intent i) { heard(i); } };
    IntentFilter f = new IntentFilter(WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION); f.addAction(WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION); f.addAction(WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION); c.registerReceiver(ear, f, null, on);
    call("setDeviceName", new Class[]{WifiP2pManager.Channel.class, String.class, WifiP2pManager.ActionListener.class}, ch, cut(name), say("name")); info(true); on.postDelayed(again, 500); on.postDelayed(link, 1000);
  }
  void stop() {
    open = false; on.removeCallbacks(again); on.removeCallbacks(link); if (ear != null) c.unregisterReceiver(ear); ear = null; Session s = now; if (s != null) s.close(); if (ch == null) return;
    listen(false); info(false); m.cancelConnect(ch, say("cancel")); m.removeGroup(ch, say("leave")); ch = null;
  }
  /** Wi-Fi Direct allows 32 bytes, a Cyrillic letter takes two. */
  private static String cut(String s) { while (s.getBytes(StandardCharsets.UTF_8).length > 32) s = s.substring(0, s.offsetByCodePoints(s.length(), -1)); return s; }
  /** While an iPhone shows its screen the radio must not jump between channels. */
  void quiet(boolean q) { if (quiet == q || ch == null) return; quiet = q; if (q) { on.removeCallbacks(again); listen(false); } else on.post(again); }
  private final Runnable again = new Runnable() { @Override public void run() { if (!open || quiet || now != null) return; listen(true); on.postDelayed(this, 60000); } };
  /** The phone is already on the line but the keys are not agreed yet: a jump to another channel now breaks the connection. */
  private final Runnable link = new Runnable() { @Override public void run() { if (!open) return; boolean up = false; if (now == null && !quiet) { try (FileInputStream f = new FileInputStream("/sys/class/net/p2p0/carrier")) { up = f.read() == '1'; } catch (IOException ignored) {} } if (up && !joining) hold("link"); if (!up) joining = false; on.postDelayed(this, 100); } };
  private void hold(String why) { joining = true; Log.i(TAG, "wfd joining: " + why); listen(false); on.removeCallbacks(again); on.postDelayed(again, 15000); }
  private WifiP2pManager.ActionListener say(final String what) { return new WifiP2pManager.ActionListener() {
    @Override public void onSuccess() { Log.i(TAG, "wfd " + what + ": ok"); if (what.equals("listen on")) host.wfdReady(true); }
    @Override public void onFailure(int r) { Log.w(TAG, "wfd " + what + ": " + r); if (what.equals("listen on")) m.discoverPeers(ch, new WifiP2pManager.ActionListener() { @Override public void onSuccess() { host.wfdReady(true); } @Override public void onFailure(int r) { host.wfdReady(false); } }); } }; }
  private void listen(boolean yes) { if (!call("listen", new Class[]{WifiP2pManager.Channel.class, boolean.class, WifiP2pManager.ActionListener.class}, ch, yes, say(yes ? "listen on" : "listen off"))) say("listen on").onFailure(-1); }
  private void info(boolean yes) {
    try {
      Class<?> k = Class.forName("android.net.wifi.p2p.WifiP2pWfdInfo"); Object i = k.newInstance(); k.getMethod("setWfdEnabled", boolean.class).invoke(i, yes); k.getMethod("setDeviceType", int.class).invoke(i, 1); k.getMethod("setSessionAvailable", boolean.class).invoke(i, yes); k.getMethod("setControlPort", int.class).invoke(i, PORT); k.getMethod("setMaxThroughput", int.class).invoke(i, 50);
      call("setWFDInfo", new Class[]{WifiP2pManager.Channel.class, k, WifiP2pManager.ActionListener.class}, ch, i, say("info " + yes));
    } catch (Exception e) { Log.w(TAG, "wfd info: " + e); }
  }
  private boolean call(String name, Class<?>[] t, Object... a) { try { WifiP2pManager.class.getMethod(name, t).invoke(m, a); return true; } catch (Exception e) { Log.w(TAG, "wfd " + name + ": " + e); return false; } }

  private void heard(Intent i) {
    if (!open) return; if (WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION.equals(i.getAction())) { if (now == null && !joining && !quiet && ch != null) m.requestPeers(ch, l -> { for (WifiP2pDevice d : l.getDeviceList()) if (d.status == WifiP2pDevice.INVITED && !joining && now == null) hold("invited"); }); return; }
    if (WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION.equals(i.getAction())) { boolean yes = i.getIntExtra(WifiP2pManager.EXTRA_WIFI_STATE, 1) == 2; host.wfdReady(yes); if (yes) { info(true); on.removeCallbacks(again); on.postDelayed(again, 500); } return; }
    NetworkInfo n = i.getParcelableExtra(WifiP2pManager.EXTRA_NETWORK_INFO); WifiP2pInfo p = i.getParcelableExtra(WifiP2pManager.EXTRA_WIFI_P2P_INFO); WifiP2pGroup g = i.getParcelableExtra(WifiP2pManager.EXTRA_WIFI_P2P_GROUP); boolean yes = n != null && n.isConnected() && p != null && p.groupFormed;
    Log.i(TAG, "wfd connected " + yes + (p == null ? "" : " owner " + p.isGroupOwner)); Session s = now;
    if (!yes) { if (s != null) s.close(); on.removeCallbacks(again); on.postDelayed(again, 1000); return; } if (s != null || g == null) return;
    WifiP2pDevice d = p.isGroupOwner ? g.getClientList().isEmpty() ? null : g.getClientList().iterator().next() : g.getOwner(); if (d == null && p.isGroupOwner) return;   // the owner of a group without guests
    listen(false);   // searching takes the radio to another channel every second and tears the picture
    host.wfdJoining(who(d, g.getNetworkName())); now = s = new Session(p.isGroupOwner ? null : p.groupOwnerAddress, g.getInterface(), port(d)); new Thread(s, "wfd").start();
  }
  /** A phone that is remembered comes without its name, but the name is a part of its network: DIRECT-xy-Name. */
  private static String who(WifiP2pDevice d, String net) { if (d != null && d.deviceName != null && !d.deviceName.isEmpty()) return d.deviceName; return net != null && net.startsWith("DIRECT-") && net.length() > 10 && net.charAt(9) == '-' ? net.substring(10) : ""; }
  private static int port(WifiP2pDevice d) { try { Object i = WifiP2pDevice.class.getField("wfdInfo").get(d); int p = (Integer) i.getClass().getMethod("getControlPort").invoke(i); return p > 0 ? p : PORT; } catch (Exception e) { return PORT; } }

  // ---- one phone
  private final class Session implements Runnable {
    private final InetAddress peer; private final String net; private final int port; private volatile boolean run = true; private Socket tcp; private DatagramSocket udp; private OutputStream out; private int seq = 1; private String url = "rtsp://localhost/wfd1.0/streamid=0", session; private final Map<Integer, String> asked = new HashMap<>(); private Sound sound; private long idr; private volatile boolean playing;
    Session(InetAddress peer, String net, int port) { this.peer = peer; this.net = net; this.port = port; }
    void close() { run = false; try { if (tcp != null) tcp.close(); } catch (IOException ignored) {} if (udp != null) udp.close(); }
    @Override public void run() {
      try { talk(); } catch (Exception e) { if (run) Log.w(TAG, "wfd: " + e); } close(); if (sound != null) sound.close(); host.wfdEnd();
      on.post(() -> { if (now == this) now = null; if (ch != null && open) { m.removeGroup(ch, say("leave")); on.removeCallbacks(again); on.postDelayed(again, 2000); } });
    }
    private InetAddress find() throws Exception {
      if (peer != null) return peer; long till = SystemClock.elapsedRealtime() + 20000;
      for (int n = 0; run && SystemClock.elapsedRealtime() < till; n++) {
        if (n % 5 == 2) try (DatagramSocket s = new DatagramSocket()) { for (int k = 2; k < 255; k++) s.send(new DatagramPacket(new byte[1], 1, InetAddress.getByAddress(new byte[]{(byte) 192, (byte) 168, 49, (byte) k}), 9)); } catch (IOException ignored) {}   // makes the phone show its address
        try (BufferedReader r = new BufferedReader(new FileReader("/proc/net/arp"))) { for (String l; (l = r.readLine()) != null; ) { String[] f = l.trim().split("\\s+"); if (f.length > 5 && f[5].equals(net) && f[2].equals("0x2")) return InetAddress.getByName(f[0]); } } SystemClock.sleep(400);
      } throw new IOException("the phone has no address");
    }
    private void talk() throws Exception {
      InetAddress a = find(); Log.i(TAG, "wfd phone found, port " + port); if (!host.wfdMay(() -> run)) { Log.i(TAG, "wfd refused"); return; } udp = new DatagramSocket(null); udp.setReuseAddress(true); udp.setReceiveBufferSize(1 << 20); udp.bind(new InetSocketAddress(RTP));
      for (long till = SystemClock.elapsedRealtime() + 20000; ; ) { Socket s = new Socket(); tcp = s; try { s.connect(new InetSocketAddress(a, port), 3000); break; } catch (IOException e) { s.close(); if (!run || SystemClock.elapsedRealtime() > till) throw e; SystemClock.sleep(400); } }
      Log.i(TAG, "wfd talking"); tcp.setTcpNoDelay(true); tcp.setSoTimeout(65000); out = tcp.getOutputStream(); InputStream in = new BufferedInputStream(tcp.getInputStream(), 4096);
      while (run) {
        String first = line(in); if (first.isEmpty()) continue; Map<String, String> h = new HashMap<>(); for (String l; !(l = line(in)).isEmpty(); ) { int k = l.indexOf(':'); if (k > 0) h.put(l.substring(0, k).trim().toLowerCase(Locale.ROOT), l.substring(k + 1).trim()); }
        int n = num(h.get("content-length")); if (n > 65536) throw new IOException("long message"); byte[] b = new byte[n]; new DataInputStream(in).readFully(b); String body = new String(b, StandardCharsets.UTF_8), cseq = h.get("cseq"); Log.i(TAG, "wfd < " + first + (n > 0 ? " | " + body.trim().replace("\r\n", " | ") : ""));
        if (first.startsWith("RTSP/")) { answered(asked.remove(num(cseq)), first, h); continue; }
        if (first.startsWith("OPTIONS")) { reply(cseq, "Public: org.wfa.wfd1.0, GET_PARAMETER, SET_PARAMETER\r\n", ""); ask("OPTIONS", "*", "Require: org.wfa.wfd1.0\r\n", ""); }
        else if (first.startsWith("GET_PARAMETER")) reply(cseq, "", able(body));
        else if (first.startsWith("SET_PARAMETER")) { reply(cseq, "", ""); if (!set(body)) return; }
        else reply(cseq, "", "");
      }
    }
    private String able(String body) {
      StringBuilder s = new StringBuilder(); for (String k : body.split("\r?\n")) { k = k.trim(); if (k.isEmpty()) continue; String v = "none";
        if (k.equals("wfd_video_formats")) v = "40 00 02 10 000001E1 00000000 00000000 00 0000 0000 00 none none, 01 10 000001E1 00000000 00000000 00 0000 0000 00 none none";   // high and simple profile, up to 1920x1080, 60 pictures a second
        else if (k.equals("wfd_audio_codecs")) v = "LPCM 00000002 00, AAC 00000001 00"; else if (k.equals("wfd_client_rtp_ports")) v = "RTP/AVP/UDP;unicast " + RTP + " 0 mode=play"; else if (k.equals("wfd_connector_type")) v = "05"; else if (k.equals("wfd_idr_request_capability")) v = "1";
        s.append(k).append(": ").append(v).append("\r\n"); } return s.toString();
    }
    private boolean set(String body) throws IOException {
      for (String l : body.split("\r?\n")) { int k = l.indexOf(':'); if (k < 0) continue; String n = l.substring(0, k).trim(), v = l.substring(k + 1).trim();
        if (n.equals("wfd_presentation_URL")) { String u = v.split("\\s+")[0]; if (u.startsWith("rtsp:")) url = u; }
        else if (n.equals("wfd_video_formats")) { String[] f = v.split("\\s+"); if (f.length > 4) { long bits = Long.parseLong(f[4], 16); boolean hd = (bits & 0x180) != 0, half = (bits & 0x60) != 0; host.wfdSize(hd ? 1920 : half ? 1280 : 640, hd ? 1080 : half ? 720 : 480); } }
        else if (n.equals("wfd_audio_codecs")) { if (sound == null) sound = new Sound(); }
        else if (n.equals("wfd_trigger_method")) {
          if (v.equals("SETUP")) { if (sound == null) sound = new Sound(); ask("SETUP", url, "Transport: RTP/AVP/UDP;unicast;client_port=" + RTP + "\r\n", ""); }
          else if (v.equals("TEARDOWN")) { ask("TEARDOWN", url, "Session: " + session + "\r\n", ""); SystemClock.sleep(200); return false; } else ask(v, url, "Session: " + session + "\r\n", "");
        } } return true;
    }
    private void answered(String what, String first, Map<String, String> h) throws IOException {
      if (what == null) return; if (!first.contains(" 200")) { if (what.equals("SETUP") || what.equals("PLAY")) throw new IOException(what + ": " + first); return; }
      if (what.equals("SETUP")) { String s = h.get("session"); session = s == null ? "1" : s.split(";")[0].trim(); if (!playing) { playing = true; Thread t = new Thread(this::receive, "wfd-rtp"); t.start(); } ask("PLAY", url, "Session: " + session + "\r\n", ""); }
    }
    private void reply(String cseq, String head, String body) throws IOException { send("RTSP/1.0 200 OK\r\nCSeq: " + cseq + "\r\n" + head, body); }
    private synchronized void ask(String what, String url, String head, String body) throws IOException { int n = seq++; asked.put(n, what); send(what + " " + url + " RTSP/1.0\r\nCSeq: " + n + "\r\n" + head, body); }
    private synchronized void send(String head, String body) throws IOException { Log.i(TAG, "wfd > " + head.substring(0, head.indexOf('\r'))); out.write((head + (body.isEmpty() ? "" : "Content-Type: text/parameters\r\nContent-Length: " + body.length() + "\r\n") + "\r\n" + body).getBytes(StandardCharsets.UTF_8)); out.flush(); }
    /** The picture is damaged: ask for a full one, at most once a second. */
    private void repair() { long t = SystemClock.elapsedRealtime(); if (t - idr < 1000 || !run) return; idr = t; on.post(() -> new Thread(() -> { try { ask("SET_PARAMETER", "rtsp://localhost/wfd1.0", "", "wfd_idr_request\r\n"); } catch (IOException ignored) {} }).start()); }

    /** Packets come in order almost always; a late one is waited for until 24 newer ones have come. */
    private void receive() {
      android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_DISPLAY); Ts ts = new Ts(sound); TreeMap<Integer, byte[]> late = new TreeMap<>(); byte[] b = new byte[2048]; DatagramPacket p = new DatagramPacket(b, b.length); int want = -1; long lost = 0, got = 0;
      try { while (run) {
        p.setLength(b.length); udp.receive(p); int n = p.getLength(); if (n < 12 || (b[1] & 127) != 33) continue; int s = (b[2] & 255) << 8 | b[3] & 255, from = 12 + 4 * (b[0] & 15); if (++got == 1) Log.i(TAG, "wfd stream has come"); if (want < 0) want = s; int gap = (short) (s - want); if (gap < 0) continue;
        if (gap == 0) { ts.eat(b, from, n); want = want + 1 & 65535; } else late.put(gap + want, Arrays.copyOfRange(b, from, n));   // keys go on over 65535
        while (!late.isEmpty()) { int k = late.firstKey(); byte[] d; if ((short) (k - want) < 0) { late.pollFirstEntry(); continue; } if ((k & 65535) == want) { d = late.pollFirstEntry().getValue(); ts.eat(d, 0, d.length); want = want + 1 & 65535; if (late.isEmpty()) break; continue; } if (late.size() < 24) break; int miss = (short) (k - want); lost += miss; ts.hole(); repair(); if (lost < 200 || lost % 100 == 0) Log.w(TAG, "wfd lost " + lost + " of " + got); want = k & 65535; }
      } } catch (IOException e) { if (run) Log.w(TAG, "wfd rtp: " + e); }
    }
  }
  private static String line(InputStream in) throws IOException { StringBuilder b = new StringBuilder(); for (int x; (x = in.read()) != '\n'; ) { if (x < 0) throw new EOFException("the phone has left"); if (b.length() > 8000) throw new IOException("long line"); if (x != '\r') b.append((char) x); } return b.toString(); }
  private static int num(String s) { try { return s == null ? 0 : Integer.parseInt(s.trim()); } catch (NumberFormatException e) { return 0; } }

  /** Takes the transport stream apart: H.264 pictures and sound. */
  private final class Ts {
    private final Sound sound; private int map = -1, video = -1, audio = -1, kind; private final Part v = new Part(), a = new Part(); private boolean told, mixed, early;
    Ts(Sound s) { sound = s; }
    void hole() { a.drop(); }   // a damaged picture is still shown, a damaged sound is not
    void eat(byte[] b, int i, int end) {
      for (; i + 188 <= end; i += 188) {
        if (b[i] != 0x47) continue; boolean start = (b[i + 1] & 0x40) != 0; int pid = (b[i + 1] & 31) << 8 | b[i + 2] & 255, f = b[i + 3] >> 4 & 3, at = i + 4, stop = i + 188; if ((f & 2) != 0) at += 1 + (b[at] & 255); if ((f & 1) == 0 || at >= stop) continue;
        if (pid == video) { if (start) { v.flush(true); v.begin(b, at, stop); } else { if (early && !mixed) { mixed = true; Log.i(TAG, "wfd pictures come in pieces"); } v.add(b, at, stop); } early = false;
          if (v.full()) v.flush(true); else if (!start && !mixed && v.open() && f == 3 && (b[i + 4] == 0 || b[i + 5] == 0)) { v.flush(true); early = true; } }   // filling closes the picture: no need to wait for the next one
        else if (pid == audio) { if (start) { a.flush(false); a.begin(b, at, stop); } else a.add(b, at, stop); if (a.full()) a.flush(false); }
        else if (start && pid == 0) { int t = at + 1 + (b[at] & 255) + 8; if (t + 4 <= stop) map = (b[t + 2] & 31) << 8 | b[t + 3] & 255; }
        else if (start && pid == map) table(b, at + 1 + (b[at] & 255), stop);
      }
    }
    private void table(byte[] b, int t, int stop) {
      int end = Math.min(stop, t + 3 + ((b[t + 1] & 15) << 8 | b[t + 2] & 255) - 4), k = t + 12 + ((b[t + 10] & 15) << 8 | b[t + 11] & 255);
      for (; k + 5 <= end; k += 5 + ((b[k + 3] & 15) << 8 | b[k + 4] & 255)) { int type = b[k] & 255, pid = (b[k + 1] & 31) << 8 | b[k + 2] & 255; if (type == 0x1B) video = pid; else if (type == 0x0F || type == 0x83) { audio = pid; kind = type; } }
      if (!told) { told = true; Log.i(TAG, "wfd picture " + video + ", sound " + audio + " " + Integer.toHexString(kind)); }
    }
    private final class Part {
      private byte[] d = new byte[1 << 16]; private int n, need; private long pts; private boolean on;
      void drop() { on = false; n = 0; } boolean open() { return on && need == 0; } boolean full() { return on && need > 0 && n >= need; }
      void begin(byte[] b, int i, int stop) {
        n = 0; on = i + 9 <= stop && b[i] == 0 && b[i + 1] == 0 && b[i + 2] == 1; if (!on) return; int len = (b[i + 4] & 255) << 8 | b[i + 5] & 255, h = b[i + 8] & 255; need = len > 0 ? len - 3 - h : 0;
        if ((b[i + 7] & 0x80) != 0 && i + 14 <= stop) pts = (b[i + 9] >> 1 & 7L) << 30 | (b[i + 10] & 255L) << 22 | (b[i + 11] >> 1 & 127L) << 15 | (b[i + 12] & 255L) << 7 | b[i + 13] >> 1 & 127L; add(b, i + 9 + h, stop);
      }
      void add(byte[] b, int i, int stop) { int k = stop - i; if (!on || k <= 0) return; if (n + k > d.length) { if (n > 1 << 22) { drop(); return; } d = Arrays.copyOf(d, d.length * 2); } System.arraycopy(b, i, d, n, k); n += k; }
      void flush(boolean picture) { if (on && n > 0) { if (picture) host.wfdFrame(Arrays.copyOf(d, n), pts * 100000 / 9); else if (sound != null) sound.put(Arrays.copyOf(d, n), kind); } on = false; n = 0; }
    }
  }

  /** Sound goes out at once or after the shift chosen by the user; if it falls behind, the oldest is thrown away. */
  private static final class Sound implements Runnable {
    private static final class Piece { final byte[] d; final long due; Piece(byte[] d) { this.d = d; due = SystemClock.elapsedRealtime() + Math.max(0, Cast.shift); } }
    private final ArrayBlockingQueue<Piece> q = new ArrayBlockingQueue<>(200); private int was = Cast.shift; private final Thread t = new Thread(this, "wfd-sound"); private volatile boolean run = true; private volatile int kind; private AudioTrack track; private MediaCodec aac; private long thrown;
    Sound() { t.start(); }
    void put(byte[] d, int kind) { this.kind = kind; Piece p = new Piece(d); while (!q.offer(p)) { q.poll(); if (++thrown % 50 == 1) Log.w(TAG, "wfd sound is late, thrown " + thrown); } }
    void close() { run = false; t.interrupt(); try { t.join(1000); } catch (InterruptedException e) { Thread.currentThread().interrupt(); } }
    @Override public void run() {
      android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_AUDIO);
      try {
        int size = AudioTrack.getMinBufferSize(48000, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT); track = new AudioTrack(AudioManager.STREAM_MUSIC, 48000, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT, Math.max(size, 12288), AudioTrack.MODE_STREAM); track.play(); Log.i(TAG, "wfd sound buffer " + size);
        while (run) {
          Piece p = q.take(); long ms = p.due - SystemClock.elapsedRealtime(); if (ms > 0) Thread.sleep(ms); int s = Cast.shift, max = 8; if (s != was) { if (s < was) { track.pause(); track.flush(); track.play(); max = 0; } was = s; }
          if (overdue() > max) { while (overdue() > Math.min(3, max)) { p = q.take(); thrown++; } Log.i(TAG, "wfd sound caught up, thrown " + thrown); } byte[] d = p.d; if (kind == 0x83) pcm(d); else adts(d); }
      } catch (InterruptedException ignored) {} catch (Exception e) { Log.e(TAG, "wfd sound", e); } finally { if (aac != null) try { aac.stop(); aac.release(); } catch (RuntimeException ignored) {} if (track != null) { try { track.pause(); track.flush(); } catch (RuntimeException ignored) {} track.release(); } }
    }
    /** How many pieces should have been heard already. */
    private int overdue() { long t = SystemClock.elapsedRealtime(); int n = 0; for (Piece p : q) if (p.due <= t) n++; return n; }
    private void pcm(byte[] d) { int n = (d.length - 4) / 4 * 4; for (int i = 4; i < 4 + n; i += 2) { byte x = d[i]; d[i] = d[i + 1]; d[i + 1] = x; } if (n > 0) track.write(d, 4, n); }   // a header of 4 bytes, then samples with the high byte first
    private void adts(byte[] d) throws Exception {
      if (aac == null) { MediaFormat f = MediaFormat.createAudioFormat("audio/mp4a-latm", 48000, 2); f.setByteBuffer("csd-0", ByteBuffer.wrap(new byte[]{0x11, (byte) 0x90})); aac = MediaCodec.createDecoderByType("audio/mp4a-latm"); aac.configure(f, null, null, 0); aac.start(); }
      MediaCodec.BufferInfo b = new MediaCodec.BufferInfo();
      for (int i = 0; i + 7 < d.length && (d[i] & 255) == 0xFF && (d[i + 1] & 0xF0) == 0xF0; ) {
        int len = (d[i + 3] & 3) << 11 | (d[i + 4] & 255) << 3 | (d[i + 5] & 255) >> 5, h = (d[i + 1] & 1) == 1 ? 7 : 9; if (len <= h || i + len > d.length) break;
        int k = aac.dequeueInputBuffer(20000); if (k >= 0) { ByteBuffer x = aac.getInputBuffer(k); x.clear(); x.put(d, i + h, len - h); aac.queueInputBuffer(k, 0, len - h, 0, 0); } i += len;
        for (int o; (o = aac.dequeueOutputBuffer(b, 0)) != MediaCodec.INFO_TRY_AGAIN_LATER; ) if (o >= 0) { byte[] p = new byte[b.size]; aac.getOutputBuffer(o).get(p); aac.releaseOutputBuffer(o, false); if (p.length > 0) track.write(p, 0, p.length); }
      }
    }
  }
}
