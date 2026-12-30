package local.x300.home;

import android.content.*;
import android.content.pm.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.util.Log;
import java.text.DateFormat;
import java.util.*;

/** Applications that the user has installed: size, open, close, delete. Android asks before it deletes. Full stop and wiping data are closed to applications: the last button opens the Android page. */
public class Apps extends Page {
  private int turn;
  @Override String title() { return "Приложения"; }
  @Override String hint(Item i) { return i.press != null ? "OK: открыть.  Назад: настройки" : "OK или вправо: действия.  Назад: настройки"; }
  @Override protected void onResume() { super.onResume(); load(); }

  private void load() {
    final int t = ++turn; final Map<String, Item> had = new HashMap<>(); for (Item i : items) had.put(i.key, i);
    bg.post(() -> {
      final PackageManager pm = getPackageManager(); final List<Item> l = new ArrayList<>(), ask = new ArrayList<>();
      for (PackageInfo p : pm.getInstalledPackages(0)) {
        if ((p.applicationInfo.flags & ApplicationInfo.FLAG_SYSTEM) != 0 || p.packageName.startsWith("local.x300.") || p.packageName.equals("com.allshare.chromcast.castapp")) continue;   // ours go away with X300 Setup; the second is Chromecast, a part of the projector
        final String pkg = p.packageName; Item o = had.get(pkg), i = new Item(pkg, String.valueOf(p.applicationInfo.loadLabel(pm)));
        if (o != null) { i.icon = o.icon; i.value = o.value; } else try { i.icon = Home.bitmap(p.applicationInfo.loadIcon(pm), 60); } catch (Throwable x) { Log.w("X300Home", "icon " + pkg, x); }
        i.info = new String[]{"Версия", String.valueOf(p.versionName), "Обновлено", DateFormat.getDateInstance(DateFormat.SHORT).format(new Date(p.lastUpdateTime))};
        final Intent go = pm.getLeanbackLaunchIntentForPackage(pkg) != null ? pm.getLeanbackLaunchIntentForPackage(pkg) : pm.getLaunchIntentForPackage(pkg); List<String> a = new ArrayList<>(); List<Runnable> r = new ArrayList<>();
        if (go != null) { a.add("Открыть"); r.add(() -> { Dial.opened(pkg); open(go); }); }
        a.add("Закрыть, освободить память"); r.add(() -> { Running.close(this, pkg); say("Закрыто"); });
        a.add("Удалить"); r.add(() -> open(new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + pkg))));
        a.add("Очистка и остановка (Android)"); r.add(() -> open(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + pkg))));
        i.acts = a.toArray(new String[0]); i.run = r.toArray(new Runnable[0]); l.add(i); ask.add(i);
      }
      Collections.sort(l, (x, y) -> x.name.compareToIgnoreCase(y.name));
      Item all = new Item("#all", "Все приложения, вместе с системными"); all.press = () -> open(new Intent(Settings.ACTION_MANAGE_ALL_APPLICATIONS_SETTINGS)); l.add(all);
      ui.post(() -> { if (t == turn && !isDestroyed()) show(l); }); for (Item i : ask) size(pm, i);
    });
  }
  /** The method is hidden in the SDK, its permission is an ordinary one. The answer comes from the system by itself. */
  private void size(PackageManager pm, final Item i) {
    try {
      final Class<?> c = Class.forName("android.content.pm.IPackageStatsObserver");
      final Binder b = new Binder() { @Override protected boolean onTransact(int code, Parcel d, Parcel r, int f) throws RemoteException {
        if (code != IBinder.FIRST_CALL_TRANSACTION) return super.onTransact(code, d, r, f);
        d.enforceInterface("android.content.pm.IPackageStatsObserver"); final PackageStats s = d.readInt() != 0 ? PackageStats.CREATOR.createFromParcel(d) : null; if (s != null && d.readInt() != 0) ui.post(() -> {
          long app = s.codeSize + s.externalCodeSize + s.externalObbSize, data = s.dataSize + s.externalDataSize + s.externalMediaSize, cache = s.cacheSize + s.externalCacheSize;   // data of Android 6 already includes the inner cache
          i.value = mb(app + data + s.externalCacheSize); String[] n = Arrays.copyOf(i.info, 10); n[4] = "Приложение"; n[5] = mb(app); n[6] = "Данные"; n[7] = mb(Math.max(0, data - s.cacheSize)); n[8] = "Кэш"; n[9] = mb(cache); i.info = n; view.invalidate();
        }); return true;
      } };
      Object o = java.lang.reflect.Proxy.newProxyInstance(c.getClassLoader(), new Class<?>[]{c}, (p, m, a) -> m.getName().equals("asBinder") ? b : null);
      PackageManager.class.getMethod("getPackageSizeInfo", String.class, c).invoke(pm, i.key, o);
    } catch (Throwable t) { Log.w("X300Home", "size " + i.key, t); }
  }
  private static String mb(long n) { return (n + 524288 >> 20) + T.t(" МБ"); }
}
