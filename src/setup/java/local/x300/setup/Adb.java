package local.x300.setup;

import android.util.Base64;
import java.io.*;
import java.math.BigInteger;
import java.net.*;
import java.nio.*;
import java.security.*;
import java.security.interfaces.RSAPublicKey;
import javax.crypto.Cipher;

/**
 * A small ADB client for the debugging service of this very projector (127.0.0.1:5555). One connection, one command at a time.
 * The key lives only in memory: Android asks the person on the screen, and after the application is closed the permission is of no use to anybody.
 */
final class Adb implements Closeable {
  interface Lines { void line(String s); }
  private static final int CNXN = 0x4e584e43, AUTH = 0x48545541, OPEN = 0x4e45504f, OKAY = 0x59414b4f, CLSE = 0x45534c43, WRTE = 0x45545257, MAX = 4096;
  private static final byte[] SHA1 = {0x30, 0x21, 0x30, 0x09, 0x06, 0x05, 0x2b, 0x0e, 0x03, 0x02, 0x1a, 0x05, 0x00, 0x04, 0x14};   // says to RSA: "the next 20 bytes are a SHA-1 sum"
  private final Socket s = new Socket(); private final DataInputStream in; private final OutputStream out; private int next = 1;
  private int cmd, a0, a1; private byte[] data;

  /** asked: called when Android shows its question. */
  Adb(Runnable asked) throws Exception {
    s.connect(new InetSocketAddress("127.0.0.1", 5555), 3000); s.setSoTimeout(10000); s.setTcpNoDelay(true);
    in = new DataInputStream(new BufferedInputStream(s.getInputStream())); out = s.getOutputStream();
    try {
      send(CNXN, 0x01000000, MAX, "host::\0".getBytes("UTF-8")); read();
      if (cmd == AUTH) {
        KeyPairGenerator g = KeyPairGenerator.getInstance("RSA"); g.initialize(2048); KeyPair k = g.generateKeyPair();
        Cipher c = Cipher.getInstance("RSA/ECB/PKCS1Padding"); c.init(Cipher.ENCRYPT_MODE, k.getPrivate()); c.update(SHA1); send(AUTH, 2, 0, c.doFinal(data)); read();
        if (cmd == AUTH) { asked.run(); s.setSoTimeout(120000); send(AUTH, 3, 0, (Base64.encodeToString(key((RSAPublicKey) k.getPublic()), Base64.NO_WRAP) + " X300Setup\0").getBytes("UTF-8")); do read(); while (cmd == AUTH); }
      }
      if (cmd != CNXN) throw new IOException("answer " + Integer.toHexString(cmd));
    } catch (Exception x) { close(); throw x; }
    s.setSoTimeout(600000);
  }
  /** Public key in the form that adbd reads: numbers of 32 bits, the lowest first. */
  private static byte[] key(RSAPublicKey k) {
    BigInteger n = k.getModulus(), w = BigInteger.ONE.shiftLeft(32); ByteBuffer b = ByteBuffer.allocate(524).order(ByteOrder.LITTLE_ENDIAN);
    b.putInt(64).putInt(n.modInverse(w).negate().mod(w).intValue()); put(b, n); put(b, BigInteger.ONE.shiftLeft(4096).mod(n)); b.putInt(k.getPublicExponent().intValue()); return b.array();
  }
  private static void put(ByteBuffer b, BigInteger v) { for (int i = 0; i < 64; i++) b.putInt(v.shiftRight(32 * i).intValue()); }

  private void send(int c, int x, int y, byte[] d) throws IOException {
    int sum = 0; for (byte v : d) sum += v & 255; ByteBuffer b = ByteBuffer.allocate(24 + d.length).order(ByteOrder.LITTLE_ENDIAN);
    b.putInt(c).putInt(x).putInt(y).putInt(d.length).putInt(sum).putInt(~c).put(d); out.write(b.array()); out.flush();
  }
  private void read() throws IOException {
    byte[] h = new byte[24]; in.readFully(h); ByteBuffer b = ByteBuffer.wrap(h).order(ByteOrder.LITTLE_ENDIAN); cmd = b.getInt(); a0 = b.getInt(); a1 = b.getInt(); int n = b.getInt();
    if (n < 0 || n > 1 << 20) throw new IOException("bad size"); data = new byte[n]; in.readFully(data);
  }
  /** Runs a command and gives its output line by line. Returns the last line. */
  String shell(String c, Lines to) throws IOException {
    int me = next++; send(OPEN, me, 0, ("shell:" + c + "\0").getBytes("UTF-8")); ByteArrayOutputStream l = new ByteArrayOutputStream(); String last = "";
    while (true) {
      read(); if (a1 != me) continue;   // rest of an earlier command
      if (cmd == CLSE) { send(CLSE, me, a0, new byte[0]); break; }
      if (cmd != WRTE) continue; send(OKAY, me, a0, new byte[0]);
      for (byte v : data) if (v == '\n') { String t = l.toString("UTF-8").trim(); l.reset(); if (!t.isEmpty()) { last = t; if (to != null) to.line(t); } } else l.write(v);
    }
    String t = l.toString("UTF-8").trim(); if (!t.isEmpty()) { last = t; if (to != null) to.line(t); } return last;
  }
  @Override public void close() { try { s.close(); } catch (IOException x) { /* closed already */ } }
}