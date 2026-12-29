package local.x300.home;

import java.util.*;

/** Interface texts. The code holds Russian; Uk and En hold translations. Any system language other than Russian and Ukrainian gives English. */
final class T {
  static final int RU = 0, UK = 1, EN = 2;
  private static Map<String, String> map; private static int have = RU;

  static int lang() { String l = Locale.getDefault().getLanguage(); return "ru".equals(l) ? RU : "uk".equals(l) ? UK : EN; }
  static synchronized String t(String s) {
    int l = lang(); if (s == null || l == RU) return s;
    if (map == null || have != l) { String[] a = l == UK ? Uk.ALL : En.ALL; Map<String, String> m = new HashMap<>(a.length); for (int i = 0; i < a.length; i += 2) m.put(a[i], a[i + 1]); map = m; have = l; }
    String r = map.get(s); return r == null ? s : r;
  }
}