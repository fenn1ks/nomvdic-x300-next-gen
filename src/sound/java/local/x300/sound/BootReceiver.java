package local.x300.sound;
import android.content.*;
public class BootReceiver extends BroadcastReceiver {
  @Override public void onReceive(Context c, Intent i) {
    boolean boot = Intent.ACTION_BOOT_COMPLETED.equals(i.getAction());
    c.startService(new Intent(c, SoundService.class).putExtra("delay", boot ? 20000 : 1000));
  }
}