package local.x300.sound;
import java.lang.reflect.Method;

/**
 * The equalizer inside the amplifier (TAS5805M): 15 filters per channel, reached through the system's own functions.
 * 12 of them are ours. Filters 1, 2 and 14 (the cut of the deepest bass) and the limiters, which protect the speakers, stay as the factory set them.
 * The settings live until the sound mode changes or the projector restarts, then the system loads its own table again.
 */
final class Amp {
  private static final double FS = 48000; private static final int CHIP = 37, BOOK = 0xaa, VOLUME = 0x28;
  static final int BANDS = 12; private static final int[] SLOT = {3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 14, 2};
  /** How far a band may be moved from the preset, in dB. The deepest two and the highest ones have less room upwards: it protects the speakers. */
  private static final int DOWN = -24; private static final int[] UP = {2, 2, 7, 7, 6, 6, 6, 6, 6, 4, 4, 4};
  private static final double LOUD = 14;   // the highest point of the whole curve; what is above it is taken off the volume
  /** Presets found by measuring and listening: frequency, width, level of the 12 filters. The last one is the factory table written in the same way, within 0.3 dB. */
  private static final double[][][] SET = {
    {{79.0939, 144.8773, 195.9469, 381.2978, 396.8824, 628.2049, 1250.0000, 1842.2797, 2453.6812, 5827.3784, 8537.5842, 12360.4109},
     {1.66860, 1.13747, 3.49913, 1.41902, 2.40064, 2.80533, 2.10000, 1.63523, 1.31140, 1.88698, 1.81212, 0.70241},
     {12, 7, -2.5, -6, -4, -4.5, 0, -3.5, -4, -5, 1.5, 3.5}},
    {{78.7973, 147.2769, 195.8671, 389.9511, 391.9765, 623.8985, 1338.7837, 1694.8756, 2432.0562, 5833.6362, 8387.2639, 12125.3777},
     {1.86626, 1.04254, 3.49740, 2.38703, 0.85138, 3.49781, 3.02305, 1.28074, 1.38152, 1.87154, 1.92886, 0.70162},
     {12, 6, -2.5, -6, -4, -3.5, 2, -4.5, -4, -5.5, 1, 3.5}},
    {{78.8831, 135.1570, 252.9110, 397.6333, 617.2787, 800.0000, 1686.4448, 2164.5476, 2957.6407, 5713.7208, 9290.3868, 12493.3357},
     {1.89277, 0.96647, 0.70103, 2.08272, 3.16566, 2.10000, 3.49925, 2.00620, 3.14443, 1.72612, 2.29758, 0.70098},
     {12, 6.5, -4, -8.5, -4, 0, -2, -4.5, -1.5, -6, 1.5, 3.5}},
    {{78.7421, 140.7030, 198.6643, 383.2940, 398.6853, 622.1881, 1303.7084, 2015.8668, 3150.0000, 5850.7516, 10793.9718, 12500.0000},
     {1.54938, 1.12640, 3.49740, 1.54746, 1.93846, 3.49983, 3.49599, 0.96470, 2.10000, 1.87684, 0.70160, 0.75609},
     {12, 7.5, -2, -6, -4.5, -4, 2, -6, 0, -5.5, 4, 0}},
    {{80.2853, 136.2796, 174.0385, 242.5296, 398.3611, 1039.8576, 1236.2441, 2025.1764, 3266.4835, 6499.1100, 8897.6223, 15746.7705},
     {1.89385, 1.07016, 2.72243, 1.55161, 2.09822, 1.07103, 0.50382, 1.78204, 0.63432, 1.62743, 1.35198, 0.69871},
     {11, 3, -2, -2, -5, 2, -5.5, -4.5, -1.5, 2, -6, -10.5}}
  };
  /** For every preset of the home screen: which of these it starts from and the five bands before the amplifier. */
  private static final int[] BASE = {0, 1, 2, 3, 4, 4, 0}; private static final int[][] BEFORE = {null, null, null, null, {4, -4, 1, 3, 4}, {1, -2, 3, 2, 5}, null};
  /** The factory table of the Music mode, the same for both channels. */
  private static final String STOCK = "07f4a11cf016bdc807f4a11c0fe92d90f816a92107f32673f019b31a07f326730fe63843f8199e760528e76ffe3160e800ff625305c53f13fde11643080c0fc8f0072be407ecfae40ff8d41cf806f55408000000f179cbec06a649a50e863414f959b65b077ce22ef26c58ae069160bb0d93a752f9f1bd1607f5b076f03d6a3c07d26ebd0fc295c4f837e0cd074cb5c0f8988eb6029a515f06e3841dfd950bb308000000f4c68eb60625e5220b39714af9da1ade0764bf1efaf0083905d5c7dc050ff7c7fac57906080169aaf008c9ab07f61d930ff73655f80878c306b645fe03deda7e0366f398fc212582fde2c66a0801dcb7f009aa7d07f51c280ff65583f809072107f74994f0116cd707f749940fee8043f81159f20800000000000000000000000000000000000000";
  static final int[] FACTORY = new int[75]; static { for (int i = 0; i < 75; i++) FACTORY[i] = (int) Long.parseLong(STOCK.substring(i * 8, i * 8 + 8), 16); }

  static boolean known(int p) { return p >= 0 && p < BASE.length; }
  static int before(int p, int band) { return BEFORE[p] == null ? 0 : BEFORE[p][band]; }
  /** 75 numbers for the amplifier; add: 12 levels on top of the preset. */
  static int[] table(int p, int[] add) {
    int[] r = FACTORY.clone(); double[][] s = SET[BASE[p]]; boolean same = true; for (int x : add) same &= x == 0; if (same && BASE[p] == 4) return r;
    for (int i = 0; i < BANDS; i++) {
      double g = s[2][i] + Math.max(DOWN, Math.min(UP[i], add[i])), a = Math.pow(10, g / 40), w = 2 * Math.PI * s[0][i] / FS, al = Math.sin(w) / 2 / s[1][i], a0 = 1 + al / a, c = Math.cos(w);
      double[] v = {(1 + al * a) / a0, -2 * c / a0, (1 - al * a) / a0, 2 * c / a0, -(1 - al / a) / a0}; for (int k = 0; k < 5; k++) r[SLOT[i] * 5 + k] = (int) Math.round(v[k] * 134217728.0);
    }
    return r;
  }
  static double gain(int[] t, double f) {
    double w = 2 * Math.PI * f / FS, c1 = Math.cos(w), s1 = -Math.sin(w), c2 = Math.cos(2 * w), s2 = -Math.sin(2 * w), sum = 0;
    for (int q = 0; q < 75; q += 5) { double[] v = new double[5]; for (int k = 0; k < 5; k++) v[k] = t[q + k] / 134217728.0; double nr = v[0] + v[1] * c1 + v[2] * c2, ni = v[1] * s1 + v[2] * s2, dr = 1 - v[3] * c1 - v[4] * c2, di = -v[3] * s1 - v[4] * s2; sum += 10 * Math.log10((nr * nr + ni * ni) / (dr * dr + di * di) + 1e-30); }
    return sum;
  }
  /** Register of the volume, half a decibel per step. */
  static int volume(int[] t) { double m = 0; for (double f = 40; f < 16000; f *= 1.06) m = Math.max(m, gain(t, f)); return VOLUME + (int) Math.ceil(Math.max(0, m - LOUD) * 2); }

  // ---- the chip

  private static Object bus; private static Method rd, wr;
  private static void open() throws Exception {
    if (bus != null) return; Class<?> c = Class.forName("com.mstar.android.tvapi.factory.FactoryManager");
    rd = c.getMethod("readBytesFromI2C", int.class, short[].class, short.class); wr = c.getMethod("writeBytesToI2C", int.class, short[].class, short[].class); bus = c.getMethod("getInstance").invoke(null);
  }
  private static void put(int reg, int... v) throws Exception {
    short[] d = new short[v.length]; for (int i = 0; i < d.length; i++) d[i] = (short) (v[i] & 255);
    if (!(Boolean) wr.invoke(bus, CHIP, new short[]{(short) reg}, d)) throw new java.io.IOException("amplifier register " + reg);
  }
  private static void page(int book, int page) throws Exception { put(0, 0); put(0x7f, book); put(0, page); }
  private static int place(int ch, int i) { return 0x24 * 120 + 16 + ch * 300 + i * 4; }

  /** Is this table in the amplifier? Looks at one filter that differs between all of the tables. */
  static synchronized boolean holds(int[] t) throws Exception {
    open(); try {
      int at = -1;
      for (int i : new int[]{20, 21, 22, 35, 36, 55, 56, 70, 71}) {
        int p = place(0, i); if (p / 120 != at) page(BOOK, at = p / 120); short[] b = (short[]) rd.invoke(bus, CHIP, new short[]{(short) (p % 120 + 8)}, (short) 4); if (b == null || b.length < 4) return false;
        if (((b[0] & 255) << 24 | (b[1] & 255) << 16 | (b[2] & 255) << 8 | b[3] & 255) != t[i]) return false;
      }
      return true;
    } finally { page(0, 0); }
  }
  /** was: the table that is there now, then only the different filters are written; null = write everything. The sound is silent meanwhile. */
  static synchronized void write(int[] t, int[] was) throws Exception {
    open(); page(0, 0); put(3, 0x0b);
    try {
      Thread.sleep(60); int at = -1;
      for (int ch = 0; ch < 2; ch++) for (int q = 0; q < 75; q += 5) {
        boolean same = was != null; for (int i = q; same && i < q + 5; i++) same = t[i] == was[i]; if (same) continue;
        for (int i = q; i < q + 5; i++) { int p = place(ch, i); if (p / 120 != at) page(BOOK, at = p / 120); put(p % 120 + 8, t[i] >> 24, t[i] >> 16, t[i] >> 8, t[i]); }
      }
      page(0, 0); put(0x4c, volume(t)); Thread.sleep(30);
    } finally { try { page(0, 0); } finally { put(3, 3); } }
  }
}
