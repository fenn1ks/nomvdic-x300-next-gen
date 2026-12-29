package local.x300.home;

import android.app.*;
import android.content.*;
import android.os.*;
import android.util.Log;
import java.io.*;

/**
 * Copies, moves and deletes one file or folder at a time. A foreground service, so that Android does not stop it halfway.
 * Never overwrites: a taken name gets " (2)". A file is written as ".part" and gets its name when it is complete.
 */
public class FileWork extends Service {
  static Runnable listener; static String result = "";
  private static volatile boolean busy, stop; private static volatile long done, total; private static volatile String what = "";
  private static final Handler ui = new Handler(Looper.getMainLooper());
  private static class Cancelled extends IOException { }

  static boolean busy() { return busy; }
  static void cancel() { stop = true; }
  static String progress() { long t = total; return T.t(what) + (t > 0 ? "  " + Math.min(100, 100 * done / t) + "%" : ""); }

  static void copy(Context c, File from, File dir, boolean move) { start(c, new Intent(c, FileWork.class).putExtra("from", from.getPath()).putExtra("dir", dir.getPath()).putExtra("move", move), move ? "Перемещаю" : "Копирую"); }
  static void delete(Context c, File f) { start(c, new Intent(c, FileWork.class).putExtra("from", f.getPath()), "Удаляю"); }
  private static void start(Context c, Intent i, String name) { if (busy) return; busy = true; stop = false; done = total = 0; what = name; c.startService(i); }

  @Override public int onStartCommand(final Intent i, int flags, final int id) {
    if (i == null) { stopSelf(); return START_NOT_STICKY; }
    startForeground(7, new Notification.Builder(this).setSmallIcon(R.drawable.dir).setContentTitle(T.t(what)).build());
    new Thread(() -> {
      String r;
      try {
        File from = new File(i.getStringExtra("from")); String d = i.getStringExtra("dir");
        if (d == null) { remove(from); r = from.exists() ? "Не всё удалось удалить" : "Удалено"; }
        else r = transfer(from, new File(d), i.getBooleanExtra("move", false));
      } catch (Cancelled x) { r = "Остановлено"; }
      catch (Throwable t) { Log.e("X300Home", "files", t); r = "Не получилось: ошибка записи"; }
      result = r; busy = false; ui.post(this::tell); stopForeground(true); stopSelf(id);
    }, "filework").start();
    return START_NOT_STICKY;
  }
  @Override public IBinder onBind(Intent i) { return null; }
  private void tell() { if (listener != null) listener.run(); }

  private String transfer(File from, File dir, boolean move) throws IOException {
    String a = from.getCanonicalPath(), b = dir.getCanonicalPath();
    if (b.equals(a) || b.startsWith(a + "/")) return "Нельзя вставить папку в неё саму";
    if (move && from.getParentFile().getCanonicalPath().equals(b)) return "Файл уже в этой папке";
    File to = free(dir, from);
    if (move && from.renameTo(to)) return "Перемещено";      // the same drive: instantly
    total = size(from);
    if (total > dir.getUsableSpace() - (8 << 20)) return "Не хватает места";
    try { copy(from, to); } catch (IOException x) { try { remove(to); } catch (IOException y) { /* the drive is gone */ } throw x; }   // only our own incomplete copy
    if (!move) return "Скопировано";
    if (size(to) != size(from)) return "Скопировано, исходный файл оставлен";
    remove(from); return from.exists() ? "Скопировано, исходный файл оставлен" : "Перемещено";
  }
  static File free(File dir, File from) {
    String n = from.getName(); int d = from.isDirectory() ? -1 : n.lastIndexOf('.'); String s = d > 0 ? n.substring(0, d) : n, e = d > 0 ? n.substring(d) : "";
    File f = new File(dir, n); for (int k = 2; f.exists(); k++) f = new File(dir, s + " (" + k + ")" + e); return f;
  }
  private static long size(File f) { if (!f.isDirectory()) return f.length(); long n = 0; File[] l = f.listFiles(); if (l != null) for (File x : l) n += size(x); return n; }
  private void copy(File from, File to) throws IOException {
    if (stop) throw new Cancelled();
    if (from.isDirectory()) {
      if (!to.mkdir()) throw new IOException("mkdir " + to); File[] l = from.listFiles(); if (l == null) throw new IOException("list " + from);
      for (File f : l) copy(f, new File(to, f.getName())); return;
    }
    File part = new File(to.getPath() + ".part"); byte[] buf = new byte[256 << 10]; long told = 0;
    try (InputStream in = new FileInputStream(from); FileOutputStream out = new FileOutputStream(part)) {
      for (int n; (n = in.read(buf)) > 0; ) { if (stop) throw new Cancelled(); out.write(buf, 0, n); done += n; long now = SystemClock.uptimeMillis(); if (now - told > 500) { told = now; ui.post(this::tell); } }
      out.getFD().sync();
    } catch (IOException x) { part.delete(); throw x; }
    if (part.length() != from.length() || !part.renameTo(to)) { part.delete(); throw new IOException("incomplete " + to); }
    to.setLastModified(from.lastModified());
  }
  /** Does not follow links out of the folder. */
  private static void remove(File f) throws IOException {
    if (stop) throw new Cancelled();
    boolean link = f.getParentFile() != null && !new File(f.getParentFile().getCanonicalFile(), f.getName()).equals(f.getCanonicalFile());
    if (f.isDirectory() && !link) { File[] l = f.listFiles(); if (l != null) for (File x : l) remove(x); }
    f.delete();
  }
}
