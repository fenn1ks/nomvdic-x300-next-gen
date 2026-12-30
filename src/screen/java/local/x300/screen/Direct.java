package local.x300.screen;

import android.net.LocalSocket;
import android.net.LocalSocketAddress;
import java.io.File;

/** Started by the installer as root, never by the application: tells wpa_supplicant not to make a separate interface for Wi-Fi Direct, this chip has none. Argument: 1 or 0. */
public class Direct {
  public static void main(String[] a) throws Exception {
    File me = new File("/data/local/tmp/x300_direct" + android.os.Process.myPid()); LocalSocket s = new LocalSocket(LocalSocket.SOCKET_DGRAM);
    try {
      s.bind(new LocalSocketAddress(me.getPath(), LocalSocketAddress.Namespace.FILESYSTEM)); me.setWritable(true, false);
      s.connect(new LocalSocketAddress("/data/misc/wifi/sockets/p2p0", LocalSocketAddress.Namespace.FILESYSTEM)); s.setSoTimeout(3000); boolean ok = true;
      for (String q : new String[] { "SET p2p_no_group_iface " + ("1".equals(a[0]) ? 1 : 0), "SAVE_CONFIG" }) {
        s.getOutputStream().write(q.getBytes()); byte[] b = new byte[256]; int n = s.getInputStream().read(b); String r = new String(b, 0, Math.max(n, 0)).trim(); System.out.println(q + ": " + r); ok &= r.equals("OK");
      }
      System.out.println(ok ? "DONE" : "FAILED");
    } finally { s.close(); me.delete(); }
  }
}
