package local.x300.home;

import android.app.AlarmManager;
import android.content.*;
import android.graphics.Canvas;
import android.os.*;
import android.provider.Settings;
import android.text.format.DateFormat;
import android.util.Log;
import java.util.*;

/** Time zone and the clock. The time itself comes from the internet: applications may not set it. */
public class Clock extends Page {
  private static final String[] ZONES = {
    "Pacific/Honolulu", "Гонолулу", "America/Anchorage", "Анкоридж", "America/Los_Angeles", "Лос-Анджелес", "America/Denver", "Денвер", "America/Chicago", "Чикаго", "America/New_York", "Нью-Йорк, Торонто", "America/Halifax", "Галифакс",
    "America/Sao_Paulo", "Сан-Паулу", "Atlantic/Reykjavik", "Рейкьявик", "Europe/London", "Лондон, Дублин", "Europe/Lisbon", "Лиссабон", "Europe/Berlin", "Берлин, Вена", "Europe/Paris", "Париж, Брюссель", "Europe/Madrid", "Мадрид", "Europe/Rome", "Рим",
    "Europe/Prague", "Прага, Братислава", "Europe/Warsaw", "Варшава", "Europe/Kiev", "Киев", "Europe/Bucharest", "Бухарест", "Europe/Chisinau", "Кишинёв", "Europe/Helsinki", "Хельсинки", "Europe/Vilnius", "Вильнюс, Рига, Таллин", "Europe/Athens", "Афины",
    "Asia/Jerusalem", "Иерусалим", "Asia/Dubai", "Дубай", "Asia/Tbilisi", "Тбилиси", "Asia/Karachi", "Карачи", "Asia/Tashkent", "Ташкент", "Asia/Kolkata", "Дели, Мумбаи", "Asia/Bangkok", "Бангкок", "Asia/Shanghai", "Пекин, Гонконг", "Asia/Singapore", "Сингапур", "Asia/Taipei", "Тайбэй", "Asia/Tokyo", "Токио", "Asia/Seoul", "Сеул", "Australia/Sydney", "Сидней", "Pacific/Auckland", "Окленд"};
  private final Runnable tick = new Runnable() { @Override public void run() { view.invalidate(); ui.postDelayed(this, 60000 - System.currentTimeMillis() % 60000); } };

  @Override String title() { return "Дата и время"; }
  @Override String hint(Item i) { return i.key.startsWith("#") ? "OK: открыть.  Назад: настройки" : "OK: выбрать часовой пояс.  Назад: настройки"; }
  @Override protected void onCreate(Bundle b) { super.onCreate(b); build(); for (int i = 0; i < items.size(); i++) if (items.get(i).mark) view.sel = i; view.top = Math.max(0, view.sel - 4); }
  @Override protected void onResume() { super.onResume(); build(); ui.removeCallbacks(tick); tick.run(); }
  @Override protected void onPause() { ui.removeCallbacks(tick); super.onPause(); }

  static String gmt(TimeZone z, long now) { int m = z.getOffset(now) / 60000, a = Math.abs(m); return "GMT" + (m < 0 ? "−" : "+") + a / 60 + (a % 60 == 0 ? "" : String.format(Locale.US, ":%02d", a % 60)); }
  private void build() {
    final long now = System.currentTimeMillis(); String cur = TimeZone.getDefault().getID(); List<String[]> l = new ArrayList<>(); boolean has = false;
    for (int i = 0; i < ZONES.length; i += 2) { l.add(new String[]{ZONES[i], ZONES[i + 1]}); has |= ZONES[i].equals(cur); } if (!has) l.add(new String[]{cur, cur});
    Collections.sort(l, (a, b) -> TimeZone.getTimeZone(a[0]).getOffset(now) - TimeZone.getTimeZone(b[0]).getOffset(now)); List<Item> r = new ArrayList<>();
    for (final String[] z : l) { Item i = new Item(z[0], z[1]); i.value = gmt(TimeZone.getTimeZone(z[0]), now); i.mark = z[0].equals(cur); i.press = () -> zone(z[0]); r.add(i); }
    Item a = new Item("#android", "Настройки даты в Android"); a.press = () -> open(new Intent(Settings.ACTION_DATE_SETTINGS)); r.add(a); show(r);
  }
  private void zone(String id) {
    try { Settings.Global.putInt(getContentResolver(), Settings.Global.AUTO_TIME_ZONE, 0); ((AlarmManager) getSystemService(ALARM_SERVICE)).setTimeZone(id); TimeZone.setDefault(TimeZone.getTimeZone(id)); say("Часовой пояс изменён"); }
    catch (Throwable t) { Log.e("X300Home", "zone " + id, t); say("Не удалось изменить"); } build();
  }
  @Override void side(Canvas k, Item i) {
    long now = System.currentTimeMillis(); TimeZone z = TimeZone.getDefault(); view.box.set(1180, 166, 1824, 560); view.fill.setColor(Home.DARK); k.drawRoundRect(view.box, 20, 20, view.fill);
    view.write(k, new java.text.SimpleDateFormat("H:mm", Locale.US).format(new Date(now)), 1212, 330, 150, Home.LIGHT, 0);
    view.write(k, new java.text.SimpleDateFormat(DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEEdMMMMyyyy")).format(new Date(now)), 1216, 400, 32, Home.LIGHT, 580); view.write(k, z.getID() + ", " + gmt(z, now), 1216, 450, 28, Home.GREY, 580);
    view.write(k, Settings.Global.getInt(getContentResolver(), Settings.Global.AUTO_TIME, 0) == 1 ? "Время берётся из интернета" : "Время из интернета выключено", 1216, 510, 28, Home.GREY, 580);
  }
}
