package local.x300.screen;

import android.app.Activity;
import android.content.*;
import android.graphics.*;
import android.media.AudioManager;
import android.net.*;
import android.net.nsd.*;
import android.net.wifi.WifiManager;
import android.os.*;
import android.text.*;
import android.util.Log;
import android.view.*;
import android.widget.FrameLayout;
import io.github.jqssun.airplay.bridge.NativeBridge;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.*;

/** Phone screen on the wall. The receiver lives only while this screen is open: leaving it stops everything and frees the memory. */
public class Cast extends Activity implements SurfaceHolder.Callback, Video.Host, Wfd.Host {
  static final String TAG = "X300Screen"; static String NAME = "NOMVDIC X300";   // Settings, System, Projector name
  private static final long IDLE = 15 * 60000; private static final int STEP = 20, FAR = 300;
  /** Sound against the picture in milliseconds: more than zero is later. Zero is the usual way, without any extra waiting. */
  static volatile int shift; private boolean pin, setup; private int row; private volatile Boolean may; private volatile boolean asking; private String code = ""; private android.widget.TextView tip; private final Runnable hush = () -> tip.setVisibility(View.GONE);
  private static final HandlerThread WORK = new HandlerThread("screen"); private static final Handler work; static { WORK.start(); work = new Handler(WORK.getLooper()); }
  private static int alive;
  private final Handler ui = new Handler(Looper.getMainLooper()); private SurfaceView picture; private Panel panel; Video video; private AudioManager am;
  private long handle; private int port; private boolean asked; private WifiManager.MulticastLock multicast; private final List<NsdManager.RegistrationListener> names = new ArrayList<>(); private ConnectivityManager.NetworkCallback net;
  private Wfd wfd; private volatile boolean air; private boolean wfdReady, wfdOn; private String guest = ""; private boolean live, music, online; private String seen = "", song = ""; private int tries; private final Runnable leave = this::finish;

  static String t(String ru, String uk, String en) { String l = Locale.getDefault().getLanguage(); return "ru".equals(l) ? ru : "uk".equals(l) ? uk : en; }

  @Override protected void onCreate(Bundle b) {
    super.onCreate(b); alive++; String my = android.provider.Settings.Global.getString(getContentResolver(), "x300_name"); NAME = my == null || my.isEmpty() ? "NOMVDIC X300" : my; am = (AudioManager) getSystemService(AUDIO_SERVICE); setVolumeControlStream(AudioManager.STREAM_MUSIC); getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    video = new Video(this); FrameLayout f = new FrameLayout(this); getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0xFF000000)); picture = new SurfaceView(this); picture.getHolder().addCallback(this);
    f.addView(picture, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER)); panel = new Panel(this); f.addView(panel); SharedPreferences p = getSharedPreferences("screen", 0); shift = p.getInt("shift", 0); pin = p.getBoolean("pin", false);
    tip = new android.widget.TextView(this); tip.setTextColor(0xFFEDEFF0); tip.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, 36); tip.setBackgroundColor(0xE0141516); tip.setPadding(40, 20, 40, 20); tip.setVisibility(View.GONE); FrameLayout.LayoutParams l = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL); l.bottomMargin = 60; f.addView(tip, l); setContentView(f); waiting(); registerReceiver(side, new IntentFilter("local.x300.screen.SHIFT"));
  }
  @Override protected void onStop() { super.onStop(); finish(); }
  @Override protected void onDestroy() {
    super.onDestroy(); unregisterReceiver(side); ui.removeCallbacksAndMessages(null); final long h = handle; handle = 0;
    work.post(() -> {
      if (wfd != null) wfd.stop(); hideName(); if (net != null) try { ((ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE)).unregisterNetworkCallback(net); } catch (RuntimeException ignored) {}
      video.surface(null); if (h != 0) { NativeBridge.nativeStop(h); NativeBridge.nativeDestroy(h); } if (multicast != null && multicast.isHeld()) multicast.release(); am.abandonAudioFocus(focus); Log.i(TAG, "closed");
      new Handler(Looper.getMainLooper()).post(() -> { if (--alive == 0) android.os.Process.killProcess(android.os.Process.myPid()); });
    });
  }
  private final AudioManager.OnAudioFocusChangeListener focus = x -> {};

  @Override public void surfaceCreated(SurfaceHolder h) {
    video.surface(h.getSurface()); if (asked) return; asked = true;
    work.post(() -> { try { wfd = new Wfd(getApplicationContext(), this, work); wfd.start(NAME); } catch (Throwable e) { Log.e(TAG, "wfd start", e); } });
    work.post(() -> { try { open(); } catch (Throwable e) { Log.e(TAG, "start", e); ui.post(() -> { seen = null; panel.invalidate(); }); } });
  }
  @Override public void surfaceChanged(SurfaceHolder h, int f, int w, int hh) {}
  @Override public void surfaceDestroyed(SurfaceHolder h) { video.surface(null); }

  private void open() {
    WifiManager wifi = (WifiManager) getApplicationContext().getSystemService(WIFI_SERVICE); multicast = wifi.createMulticastLock("x300screen"); multicast.setReferenceCounted(false); multicast.acquire();
    NativeBridge.nativeSetDefaultStreamValues(number(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE), number(AudioManager.PROPERTY_OUTPUT_FRAMES_PER_BUFFER));
    final long h = NativeBridge.nativeInit(new Link(), id(), NAME, new File(getFilesDir(), "key.pem").getPath(), true, pin); if (h == 0) throw new IllegalStateException("init");
    sound(h);
    NativeBridge.nativeSetH265Enabled(h, false); NativeBridge.nativeSetCodecs(h, false, true); NativeBridge.nativeSetHlsEnabled(h, false); NativeBridge.nativeSetLang(h, Locale.getDefault().toLanguageTag());
    NativeBridge.nativeSetFeature(h, 7, true); NativeBridge.nativeSetFeature(h, 9, true); NativeBridge.nativeSetPlist(h, "maxFPS", 60); NativeBridge.nativeSetPlist(h, "overscanned", 0); NativeBridge.nativeSetDisplaySize(h, 1920, 1080, 60);
    int p = NativeBridge.nativeStart(h, 7000); if (p < 0) p = NativeBridge.nativeStart(h, 0); if (p < 0) { NativeBridge.nativeDestroy(h); throw new IllegalStateException("port"); } port = p;
    ui.post(() -> { if (isDestroyed()) work.post(() -> { NativeBridge.nativeStop(h); NativeBridge.nativeDestroy(h); }); else handle = h; });
    final Map<String, String> raop = NativeBridge.nativeGetRaopTxtRecords(h), air = NativeBridge.nativeGetAirplayTxtRecords(h); final String full = NativeBridge.nativeGetRaopServiceName(h);
    net = new ConnectivityManager.NetworkCallback() {
      @Override public void onAvailable(Network n) { work.post(() -> { hideName(); tries = 0; showName(full, "_raop._tcp", raop); showName(NAME, "_airplay._tcp", air); }); ui.post(() -> { online = true; panel.invalidate(); }); }
      @Override public void onLost(Network n) { ui.post(() -> { online = false; seen = ""; panel.invalidate(); }); }
    };
    ((ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE)).registerNetworkCallback(new NetworkRequest.Builder().addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN).build(), net);
  }
  /** 0: the library chooses the smallest store of sound itself, usually about 60 ms. A fixed store makes the sound later. */
  private static void sound(long h) { NativeBridge.nativeServerAudioConfigure(h, shift > 0 ? 60 + shift : 0, 95, 0, true, false, true, false, false); }
  private final Runnable tune = () -> work.post(() -> { if (handle != 0) sound(handle); });
  /** The side panel of the home screen asks for the shift and changes it, over the picture. */
  private final BroadcastReceiver side = new BroadcastReceiver() { @Override public void onReceive(Context c, Intent i) { if (i.hasExtra("set")) shift(i.getIntExtra("set", 0)); setResult(live || music ? 1 : 2, "" + shift, null); } };
  private void shift(int v) { int was = shift; shift = Math.max(-FAR, Math.min(FAR, v)); getSharedPreferences("screen", 0).edit().putInt("shift", shift).apply(); if (was != shift && (was > 0 || shift > 0)) { ui.removeCallbacks(tune); ui.postDelayed(tune, 400); } panel.invalidate(); }
  private String shown() { return shift == 0 ? t("0 мс, стандарт", "0 мс, стандарт", "0 ms, standard") : shift > 0 ? "+" + shift + t(" мс, звук позже", " мс, звук пізніше", " ms, sound later") : "−" + -shift + t(" мс, звук раньше", " мс, звук раніше", " ms, sound earlier"); }
  private void move(int d) {
    shift(shift + d * STEP);
    if (panel.getVisibility() != View.VISIBLE) { tip.setText("◀   " + t("Сдвиг звука: ", "Зсув звуку: ", "Audio shift: ") + shown() + "   ▶"); tip.setVisibility(View.VISIBLE); ui.removeCallbacks(hush); ui.postDelayed(hush, 3000); }
  }
  @Override public boolean onKeyDown(int k, KeyEvent e) {
    boolean ok = k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_ENTER; int d = k == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : k == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 0;
    if (asking) { if (ok && e.getRepeatCount() == 0) may = true; return ok || super.onKeyDown(k, e); }
    if (live || music) { if (d != 0) { move(d); return true; } return super.onKeyDown(k, e); }
    if (!setup) { if (ok && e.getRepeatCount() == 0) { setup = true; row = 0; panel.invalidate(); } return ok || super.onKeyDown(k, e); }
    if (k == KeyEvent.KEYCODE_DPAD_UP || k == KeyEvent.KEYCODE_DPAD_DOWN) { row = k == KeyEvent.KEYCODE_DPAD_UP ? 0 : 1; panel.invalidate(); return true; }
    if (row == 0 && d != 0) { move(d); return true; } if (row == 0 && ok) { shift(0); return true; }
    if (row == 1 && (d != 0 || ok)) { if (e.getRepeatCount() == 0) { again(); getSharedPreferences("screen", 0).edit().putBoolean("pin", pin).apply(); } return true; }
    return super.onKeyDown(k, e);
  }
  /** The library takes the PIN only at its start, so the AirPlay part starts again. */
  private void again() {
    final long h = handle; if (h == 0) return; handle = 0; pin = !pin; seen = ""; panel.invalidate();
    work.post(() -> { hideName(); try { ((ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE)).unregisterNetworkCallback(net); } catch (RuntimeException ignored) {} net = null; NativeBridge.nativeStop(h); NativeBridge.nativeDestroy(h); if (isDestroyed()) return; try { open(); } catch (Throwable e) { Log.e(TAG, "start again", e); ui.post(() -> { seen = null; panel.invalidate(); }); } });
  }
  @Override public void onBackPressed() { if (asking) { may = false; return; } if (setup && !live && !music) { setup = false; panel.invalidate(); return; } super.onBackPressed(); }
  private int number(String k) { try { return Integer.parseInt(am.getProperty(k)); } catch (RuntimeException e) { return 0; } }
  /** Own address in the network, made once: it must not repeat the address of the stock receiver. */
  private byte[] id() {
    SharedPreferences p = getSharedPreferences("screen", 0); String s = p.getString("id", null); byte[] b = new byte[6]; if (s != null) { long v = Long.parseLong(s, 16); for (int i = 5; i >= 0; i--) { b[i] = (byte) v; v >>= 8; } return b; }
    new SecureRandom().nextBytes(b); b[0] = (byte) (b[0] & 0xF0 | 0x0A); long v = 0; for (byte x : b) v = v << 8 | x & 255; p.edit().putString("id", Long.toHexString(v)).apply(); return b;
  }
  private void showName(final String name, final String type, final Map<String, String> txt) {
    final NsdManager m = (NsdManager) getSystemService(NSD_SERVICE); NsdServiceInfo i = new NsdServiceInfo(); i.setServiceName(name); i.setServiceType(type); i.setPort(port); for (Map.Entry<String, String> e : txt.entrySet()) i.setAttribute(e.getKey(), e.getValue());
    NsdManager.RegistrationListener l = new NsdManager.RegistrationListener() {
      @Override public void onServiceRegistered(NsdServiceInfo s) { Log.i(TAG, type + " " + s.getServiceName() + " port " + port); if (type.startsWith("_air")) ui.post(() -> { seen = s.getServiceName(); panel.invalidate(); }); }
      @Override public void onRegistrationFailed(NsdServiceInfo s, int code) { final Object me = this; Log.w(TAG, type + " not shown: " + code); work.postDelayed(() -> { names.remove(me); if (tries++ < 6 && !isDestroyed()) showName(name, type, txt); }, 2000); }
      @Override public void onServiceUnregistered(NsdServiceInfo s) {} @Override public void onUnregistrationFailed(NsdServiceInfo s, int code) {}
    };
    names.add(l); m.registerService(i, NsdManager.PROTOCOL_DNS_SD, l);
  }
  private void hideName() { NsdManager m = (NsdManager) getSystemService(NSD_SERVICE); for (NsdManager.RegistrationListener l : names) try { m.unregisterService(l); } catch (RuntimeException ignored) {} names.clear(); }

  private void waiting() { code = ""; setup = false; live = music = false; song = ""; panel.setVisibility(View.VISIBLE); panel.invalidate(); ui.removeCallbacks(leave); ui.postDelayed(leave, IDLE); }
  private void busy() { ui.removeCallbacks(leave); am.requestAudioFocus(focus, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN); }
  @Override public void size(final int w, final int h) { ui.post(() -> { Log.i(TAG, "size " + w + "x" + h); if (video.air && w > h && h < 1080) { picture.setLayoutParams(new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER)); return; } int[] r = Video.fit(w, h, panel.getWidth(), panel.getHeight()); picture.setLayoutParams(new FrameLayout.LayoutParams(r[0], r[1], Gravity.CENTER)); }); }
  @Override public void renew() { ui.post(() -> { picture.setVisibility(View.GONE); ui.post(() -> picture.setVisibility(View.VISIBLE)); }); }
  @Override public void first() { ui.post(() -> { if (live) panel.setVisibility(View.GONE); }); }

  // ---- Android and Windows, see Wfd
  @Override public void wfdReady(final boolean yes) { ui.post(() -> { wfdReady = yes; panel.invalidate(); }); }
  @Override public void wfdJoining(final String who) { Log.i(TAG, "wfd guest"); ui.post(() -> { if (air) return; wfdOn = live = true; guest = who; busy(); panel.invalidate(); }); }
  /** With the PIN on a phone without AirPlay is let in by the remote: such a phone cannot be made to ask for a code. The phone itself waits about 30 seconds. */
  @Override public boolean wfdMay(Wfd.Alive alive) {
    if (!pin) return true; may = null; asking = true; ui.post(() -> panel.invalidate()); long till = SystemClock.elapsedRealtime() + 25000; while (may == null && alive.yes() && SystemClock.elapsedRealtime() < till) SystemClock.sleep(100);
    boolean yes = Boolean.TRUE.equals(may) && alive.yes(); asking = false; ui.post(() -> panel.invalidate()); return yes;
  }
  @Override public void wfdSize(int w, int h) { if (!air) { video.end(); video.air = false; video.size(w, h); } }
  @Override public void wfdFrame(byte[] d, long ns) { if (!air) video.frame(d, ns); }
  @Override public void wfdEnd() { Log.i(TAG, "wfd end"); if (!air) video.end(); ui.post(() -> { wfdOn = false; guest = ""; if (!air) waiting(); }); }

  /** Called by the library from its own threads. The names and types of these methods must stay as they are. */
  final class Link {
    private volatile long now; private volatile int people; private float last = Float.NaN;
    private void audio(final int ct, final int spf) { work.post(() -> { if (handle != 0) { NativeBridge.nativeServerAudioStart(handle); NativeBridge.nativeServerAudioFormat(handle, ct, spf); } }); }
    private void end() { now = 0; last = Float.NaN; video.end(); work.post(() -> { if (now == 0 && handle != 0) NativeBridge.nativeServerAudioStop(handle); }); ui.post(() -> { if (now == 0) waiting(); }); }
    /** The library tells the name of the device only in its log: connection request from NAME (MODEL) with deviceID = ... */
    public void onLog(String s) { int a = s == null ? -1 : s.indexOf("connection request from "), b = a < 0 ? -1 : s.lastIndexOf(" ("); if (b < a + 25) return; final String who = s.substring(a + 24, b); Log.i(TAG, "airplay guest"); ui.post(() -> { if (!wfdOn) { guest = who; panel.invalidate(); } }); }
    public void onMirrorRunning(boolean on, long id) { Log.i(TAG, "mirror " + on + " " + id); air = on; work.post(() -> { if (wfd != null) wfd.quiet(on); }); if (on) { now = id; video.end(); ui.post(() -> { code = ""; live = true; music = false; busy(); panel.invalidate(); }); } else if (id == now) end(); }
    public void onMirrorError(long id, int why) { Log.w(TAG, "mirror error " + why); if (id == now) end(); }
    public void onVideoSize(float sw, float sh, float w, float h, long id) { if (id == now) { video.air = true; video.size((int) w, (int) h); } }
    public void onVideoData(byte[] d, long ns, boolean h265, long id) { if (id == now && !h265) video.frame(d, ns); }
    public void onAudioFormat(int ct, int spf, boolean screen, long id) { Log.i(TAG, "audio " + ct + " " + spf + (screen ? " screen" : " music")); audio(ct, spf); if (!screen && now == 0) ui.post(() -> { music = true; busy(); panel.invalidate(); }); }
    public void onAudioDataStarted(long id) {}
    public void onAudioTeardown() { if (now == 0) end(); }
    public void onConnectionInit() { synchronized (this) { people++; } }
    public void onConnectionDestroy() { int n; synchronized (this) { n = people = Math.max(0, people - 1); } if (n == 0) { ui.post(() -> { code = ""; panel.invalidate(); }); end(); } }
    public void onSenderReplaced() { end(); }
    public void onConnectionReset(int why) { Log.w(TAG, "connection reset " + why); }
    /** Buttons of the phone move the volume by the same step from where it is now, so the sound never jumps. */
    public void onClientVolume(float db) { float v = db <= -144 ? 0 : Math.max(0, Math.min(1, (db + 30) / 30)); if (!Float.isNaN(last) && v != last) { int max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC), n = v == 0 ? 0 : am.getStreamVolume(AudioManager.STREAM_MUSIC) + Math.round((v - last) * max); am.setStreamVolume(AudioManager.STREAM_MUSIC, Math.max(0, Math.min(max, n)), 0); } last = v; }
    public float onClientVolumeQuery() { int v = am.getStreamVolume(AudioManager.STREAM_MUSIC); return v == 0 ? -144 : -30 + 30f * v / am.getStreamMaxVolume(AudioManager.STREAM_MUSIC); }
    public void onMetadata(byte[] d) { final String s = tag(d, "minm"), a = tag(d, "asar"); ui.post(() -> { song = a.isEmpty() ? s : s + " — " + a; panel.invalidate(); }); }
    public void onCoverArt(byte[] d) {} public void onProgress(long a, long b, long c) {} public void onDacpId(String a, String b) {} public void onDisplayPin(String s) { ui.post(() -> { code = s; panel.invalidate(); }); }
    public void onVideoPreparing(long id) {} public void onVideoPlaylistRemove(long id) {} public void onVideoPlay(String s, float at, long id) {} public void onVideoScrub(float at) {} public void onVideoRate(float r) {} public void onVideoStop(long id) {} public void onVideoSessionPoll() {}
  }
  static String tag(byte[] d, String name) {
    int i = d.length > 8 && d[0] == 'm' && d[1] == 'l' && d[2] == 'i' && d[3] == 't' ? 8 : 0;
    while (i + 8 <= d.length) { int n = (d[i + 4] & 255) << 24 | (d[i + 5] & 255) << 16 | (d[i + 6] & 255) << 8 | d[i + 7] & 255; if (n < 0 || n > d.length - i - 8) break; if (new String(d, i, 4, StandardCharsets.ISO_8859_1).equals(name)) return new String(d, i + 8, n, StandardCharsets.UTF_8).trim(); i += 8 + n; } return "";
  }

  final class Panel extends View {
    private final TextPaint text = new TextPaint(Paint.ANTI_ALIAS_FLAG); private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), glow = new Paint(); private final RectF box = new RectF();
    Panel(Context c) { super(c); text.setTypeface(Typeface.create("sans-serif-medium", 0)); glow.setShader(new RadialGradient(480, 560, 900, 0x409A7CF0, 0x00000000, Shader.TileMode.CLAMP)); }
    private void write(Canvas k, String s, float x, float y, float size, int color, float max) { text.setTextSize(size); text.setColor(color); if (max > 0) s = TextUtils.ellipsize(s, text, max, TextUtils.TruncateAt.END).toString(); k.drawText(s, x, y, text); }
    @Override protected void onDraw(Canvas k) {
      k.drawColor(0xFF060607); k.scale(getWidth() / 1920f, getHeight() / 1080f); k.drawRect(0, 0, 1920, 1080, glow); final int light = 0xFFEDEFF0, grey = 0xFF9AA0A6;
      write(k, t("Повтор экрана", "Показ екрана", "Screen mirroring"), 96, 130, 56, light, 0);
      if (asking) { write(k, t("Подключить ", "Підключити ", "Connect ") + (guest.isEmpty() ? t("устройство", "пристрій", "the device") : guest) + "?", 96, 540, 64, light, 1720); write(k, t("OK: да.  «Назад»: нет", "OK: так.  «Назад»: ні", "OK: yes.  Back: no"), 96, 620, 40, grey, 1720); return; }
      if (!code.isEmpty() && !live) { write(k, t("Введите этот код на своём устройстве", "Уведіть цей код на своєму пристрої", "Enter this code on your device"), 96, 460, 44, grey, 1720); write(k, code, 96, 640, 180, light, 0); return; }
      if (live || music) { write(k, live ? !guest.isEmpty() ? t("Подключаю ", "Підключаю ", "Connecting ") + guest + "…" : t("Подключаю…", "Підключаю…", "Connecting…") : t("Играет музыка с вашего устройства", "Грає музика з вашого пристрою", "Playing music from your device"), 96, 540, 64, light, 1720); write(k, song, 96, 620, 40, grey, 1720); return; }
      String name = seen == null || seen.isEmpty() ? NAME : seen, state = seen == null ? t("Не запустилось. Закройте экран и откройте снова.", "Не запустилося. Закрийте екран і відкрийте знову.", "It did not start. Close this screen and open it again.") : !online ? t("Нет сети: подключите проектор к Wi-Fi", "Немає мережі: підключіть проєктор до Wi-Fi", "No network: connect the projector to Wi-Fi") : seen.isEmpty() ? t("Готовлюсь…", "Готуюся…", "Getting ready…") : t("Жду подключения", "Чекаю на підключення", "Waiting for a connection");
      if (setup) {
        write(k, t("Настройки", "Налаштування", "Settings"), 96, 260, 44, grey, 0); option(k, 0, 310, t("Сдвиг звука", "Зсув звуку", "Audio shift"), "◀  " + shown() + "  ▶"); option(k, 1, 410, t("PIN-код", "PIN-код", "PIN code"), pin ? t("включён", "увімкнено", "on") : t("выключен", "вимкнено", "off"));
        String[] help = row == 0 ? new String[]{t("Влево, вправо: если звук не совпадает с картинкой.", "Ліворуч, праворуч: якщо звук не збігається з картинкою.", "Left, right: if the sound does not match the picture."), t("Работает и во время показа, теми же кнопками.", "Працює й під час показу, тими самими кнопками.", "Works while mirroring too, with the same buttons."), t("OK: вернуть стандарт.", "OK: повернути стандарт.", "OK: back to standard.")}
          : new String[]{t("Чтобы никто чужой не подключился.", "Щоб ніхто чужий не під’єднався.", "Keeps strangers out."), t("iPhone, iPad, Mac: спросят код с этого экрана.", "iPhone, iPad, Mac: запитають код із цього екрана.", "iPhone, iPad, Mac: ask for a code from this screen."), t("Android, Windows: впускаете кнопкой OK.", "Android, Windows: впускаєте кнопкою OK.", "Android, Windows: you let them in with OK.")};
        for (int i = 0; i < 3; i++) write(k, help[i], 96, 560 + i * 50, 30, grey, 860); write(k, t("«Назад»: к подключению.", "«Назад»: до підключення.", "Back: to the connection."), 96, 1010, 28, grey, 0); return;
      }
      write(k, t("Выберите на телефоне, планшете или ноутбуке", "Виберіть на телефоні, планшеті чи ноутбуці", "Choose on your phone, tablet or laptop"), 96, 420, 34, grey, 0); write(k, name, 96, 516, 84, light, 860);
      fill.setColor(seen != null && online && !seen.isEmpty() ? 0xFF7ED9A0 : 0xFFE0B35C); k.drawCircle(108, 581, 10, fill); write(k, state, 136, 593, 34, grey, 860);
      card(k, 80, "iPhone, iPad, Mac", "AirPlay", new String[]{t("Та же сеть Wi-Fi, что у проектора", "Та сама мережа Wi-Fi, що й у проєктора", "Use the same Wi-Fi as the projector"), t("Откройте Пункт управления", "Відкрийте Центр керування", "Open Control Centre"), t("Нажмите «Повтор экрана»", "Натисніть «Дублювання екрана»", "Tap Screen Mirroring"), t("Выберите ", "Виберіть ", "Choose ") + name});
      card(k, 530, "Android, Windows", "Miracast", wfdReady ? new String[]{t("Включите Wi-Fi, сеть любая", "Увімкніть Wi-Fi, мережа будь-яка", "Turn on Wi-Fi, any network will do"), t("Android: «Трансляция», Cast, Smart View", "Android: «Трансляція», Cast, Smart View", "Android: Cast or Smart View"), t("Windows: клавиши Win + K", "Windows: клавіші Win + K", "Windows: press Win + K"), t("Выберите ", "Виберіть ", "Choose ") + NAME} : new String[]{t("Включите Wi-Fi на проекторе", "Увімкніть Wi-Fi на проєкторі", "Turn on Wi-Fi on the projector")});
      box.set(96, 700, 440, 784); fill.setColor(0xFFF1EEE6); k.drawRoundRect(box, 18, 18, fill); text.setTextSize(34); String set = t("Настройки", "Налаштування", "Settings"); write(k, set, 268 - text.measureText(set) / 2, 754, 34, 0xFF121212, 0);
      write(k, t("«Назад»: закрыть. Когда экран закрыт, приём выключен.", "«Назад»: закрити. Коли екран закрито, прийом вимкнено.", "Back: close. While this screen is closed, nothing is received."), 96, 1010, 28, grey, 0);
    }
    private void option(Canvas k, int n, float y, String name, String value) {
      boolean f = row == n; box.set(80, y, 940, y + 84); fill.setColor(f ? 0xFFF1EEE6 : 0xFF1B1D1F); k.drawRoundRect(box, 18, 18, fill); write(k, name, 112, y + 54, 34, f ? 0xFF121212 : 0xFFEDEFF0, 0); text.setTextSize(30); write(k, value, 912 - text.measureText(value), y + 53, 30, f ? 0xFF55524C : 0xFF9AA0A6, 0);
    }
    private void card(Canvas k, float y, String title, String how, String[] s) {
      box.set(1010, y, 1824, y + 420); fill.setColor(0xFF1B1D1F); k.drawRoundRect(box, 24, 24, fill); write(k, title, 1062, y + 74, 44, 0xFFEDEFF0, 0); float w = text.measureText(title); write(k, how, 1062 + w + 24, y + 74, 30, 0xFF9AA0A6, 0);
      for (int i = 0; i < s.length; i++) { float l = y + 152 + i * 68; write(k, "" + (i + 1), 1062, l, 34, 0xFF9A7CF0, 0); write(k, s[i], 1110, l, 34, 0xFFEDEFF0, 690); }
    }
  }
}
