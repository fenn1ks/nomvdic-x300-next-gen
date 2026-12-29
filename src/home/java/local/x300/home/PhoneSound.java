package local.x300.home;

import android.content.*;

/** A phone started playing through the projector without our speaker screen: use the speaker sound; open the screen only when nothing but the home screen is shown. */
public class PhoneSound extends BroadcastReceiver {
  static final String PLAYING = "android.bluetooth.a2dp-sink.profile.action.PLAYING_STATE_CHANGED"; private static final int ON = 10;
  @Override public void onReceive(Context context, Intent i) {
    final Context c = context.getApplicationContext(); if (Speaker.open()) return; int s = i.getIntExtra("android.bluetooth.profile.extra.STATE", -1);
    SharedPreferences p = c.getSharedPreferences("speaker", 0); boolean on = p.getBoolean("auto", false);
    if (PLAYING.equals(i.getAction()) && s == ON) {
      if (Home.shown) { c.startActivity(new Intent(c, Speaker.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return; }
      p.edit().putBoolean("auto", true).apply(); Speaker.sound(c, Speaker.saved(c));
    } else if (on && (PLAYING.equals(i.getAction()) || s == 0)) {
      p.edit().putBoolean("auto", false).apply(); final PendingResult r = goAsync(); new Thread(() -> { Speaker.soundBack(c); r.finish(); }).start();
    }
  }
}