package io.github.jqssun.airplay.bridge;

import java.util.Map;

/**
 * Entry points of libairplay_native.so (GPL-3.0): UxPlay with the Android bridge from
 * jqssun/android-airplay-server, as built by LiteCast 0.3.7. The names must stay as they are.
 */
public final class NativeBridge {
  static { System.loadLibrary("airplay_native"); }
  private NativeBridge() {}
  public static native long nativeInit(Object callback, byte[] hwAddr, String name, String keyFile, boolean nohold, boolean requirePin);
  public static native int nativeStart(long handle, int port);
  public static native void nativeStop(long handle);
  public static native void nativeDestroy(long handle);
  public static native void nativeSetDisplaySize(long handle, int w, int h, int fps);
  public static native void nativeSetPlist(long handle, String key, int value);
  public static native void nativeSetH265Enabled(long handle, boolean enabled);
  public static native void nativeSetCodecs(long handle, boolean alac, boolean aac);
  public static native void nativeSetHlsEnabled(long handle, boolean enabled);
  public static native void nativeSetLang(long handle, String lang);
  public static native void nativeSetFeature(long handle, int bit, boolean enabled);
  public static native Map<String, String> nativeGetRaopTxtRecords(long handle);
  public static native Map<String, String> nativeGetAirplayTxtRecords(long handle);
  public static native String nativeGetRaopServiceName(long handle);
  public static native void nativeSetDefaultStreamValues(int sampleRate, int framesPerBurst);
  public static native boolean nativeServerAudioConfigure(long handle, int cushionMs, int percentilePct, int oboeBufferFrames, boolean forceSwAlac, boolean forceSwAac, boolean realtimePriority, boolean lowLatency, boolean benchmarkLog);
  public static native boolean nativeServerAudioStart(long handle);
  public static native void nativeServerAudioStop(long handle);
  public static native void nativeServerAudioFormat(long handle, int ct, int spf);
}
