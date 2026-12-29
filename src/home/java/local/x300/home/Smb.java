package local.x300.home;

import java.io.*;
import java.net.*;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Small read-only client for shared folders of Windows and Samba: SMB 2.0.2 and 2.1, NTLMv2 login, signed messages. No libraries.
 * One object is one connection and is used by one thread at a time. No Android classes here, so it can be tested on a computer.
 */
final class Smb implements Closeable {
  static final int LOGON = 0xC000006D, DENIED = 0xC0000022, NO_SHARE = 0xC00000CC, END = 0xC0000011, NO_MORE = 0x80000006, PENDING = 0x103, MORE = 0xC0000016;
  static final class Err extends IOException { final int status; Err(int s, String where) { super(where + " 0x" + Integer.toHexString(s)); status = s; }
    /** The computer answered, but did not accept this name and password. */
    boolean login() { return status == LOGON || status == 0xC000006E || status == 0xC0000064 || status == 0xC000006A || status == 0xC0000071 || status == 0xC0000072 || status == 0xC0000224 || status == 0xC0000234 || status == 0xC000015B; } }
  static final class Item { String name; boolean dir; long size, time; }
  final class Handle { byte[] id; int tree; long size; boolean dir; }

  private static final int NEGOTIATE = 0, SESSION = 1, TREE = 3, CREATE = 5, CLOSE = 6, READ = 8, WRITE = 9, FIND = 14;
  private static final int NTLM = 0xE2888215;   // Unicode, target, sign, NTLM, always sign, extended security, target info, version, 128 bit, key exchange, 56 bit
  private static final SecureRandom RANDOM = new SecureRandom();

  private final Socket socket = new Socket(); private final DataInputStream in; private final OutputStream out; private final String host;
  private long message, session; private int credits = 1, dialect, block; private byte[] key; private Mac mac; private boolean dead;
  private final Map<String, Integer> trees = new HashMap<>();
  /** Name of the computer: known after the first step of the login, before any password. */
  String name = "";

  Smb(String host, int port, int timeout) throws IOException {
    this.host = host;
    try {
      socket.connect(new InetSocketAddress(host, port), timeout); socket.setSoTimeout(15000); socket.setTcpNoDelay(true);
      in = new DataInputStream(new BufferedInputStream(socket.getInputStream(), 65536)); out = socket.getOutputStream();
      ByteBuffer b = body(40); b.putShort((short) 36).putShort((short) 2).putShort((short) 1).putShort((short) 0).putInt(0);
      byte[] guid = new byte[16]; RANDOM.nextBytes(guid); b.put(guid).putLong(0).putShort((short) 0x202).putShort((short) 0x210);
      ByteBuffer r = send(NEGOTIATE, 0, b, 1); ok(r, "negotiate"); dialect = r.getShort(68) & 0xFFFF;
      int max = r.getInt(96); block = dialect == 0x210 && (r.getInt(88) & 4) != 0 ? Math.min(max, 512 * 1024) : Math.min(max, 65536);
    } catch (IOException | RuntimeException x) { close(); throw x instanceof IOException ? (IOException) x : new IOException(x); }
  }
  @Override public void close() { dead = true; try { socket.close(); } catch (IOException x) { /* nothing to do */ } }
  boolean dead() { return dead || socket.isClosed(); }

  // ---- login

  /** user = null: only find out the name of the computer. user may be "name", "COMPUTER\name" or an e-mail address. */
  void login(String user, String pass) throws IOException {
    try {
      ByteBuffer one = body(40); one.put("NTLMSSP\0".getBytes(StandardCharsets.US_ASCII)).putInt(1).putInt(NTLM).putLong(0).putLong(0).put(VERSION);
      ByteBuffer r = setup(one.array()); if (r.getInt(8) != MORE) throw new Err(r.getInt(8), "session");
      session = r.getLong(40); byte[] two = blob(r); ByteBuffer c = ByteBuffer.wrap(two).order(ByteOrder.LITTLE_ENDIAN);
      if (two.length < 48 || c.getInt(8) != 2) throw new IOException("not NTLM");
      int flags = c.getInt(20); byte[] challenge = Arrays.copyOfRange(two, 24, 32), info = Arrays.copyOfRange(two, c.getInt(44), c.getInt(44) + (c.getShort(40) & 0xFFFF));
      long time = 0; ByteBuffer p = ByteBuffer.wrap(info).order(ByteOrder.LITTLE_ENDIAN);
      while (p.remaining() >= 4) { int id = p.getShort(), n = p.getShort() & 0xFFFF; if (id == 0) break; int at = p.position(); if (id == 1) name = new String(info, at, n, StandardCharsets.UTF_16LE); if (id == 7) time = p.getLong(at); p.position(at + n); }
      if (user == null) return;
      String domain = ""; int s = user.indexOf('\\'); if (s >= 0) { domain = user.substring(0, s); user = user.substring(s + 1); }
      if (time == 0) time = (System.currentTimeMillis() + 11644473600000L) * 10000;
      byte[] mine = new byte[8]; RANDOM.nextBytes(mine);
      byte[] owf = owf(user, domain, pass), temp = temp(time, mine, info), proof = hmac("HmacMD5", owf, challenge, temp), base = hmac("HmacMD5", owf, proof), sealed = new byte[0]; byte[] signing = base;
      if ((flags & 0x40000000) != 0) { signing = new byte[16]; RANDOM.nextBytes(signing); Cipher rc4 = Cipher.getInstance("RC4"); rc4.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(base, "RC4")); sealed = rc4.doFinal(signing); }
      byte[][] parts = {new byte[24], join(proof, temp), utf(domain), utf(user), utf("X300"), sealed}; int total = 72; for (byte[] x : parts) total += x.length;
      ByteBuffer three = body(total); three.put("NTLMSSP\0".getBytes(StandardCharsets.US_ASCII)).putInt(3); int at = 72;
      for (byte[] x : parts) { three.putShort((short) x.length).putShort((short) x.length).putInt(at); at += x.length; }
      three.putInt(flags & NTLM).put(VERSION); for (byte[] x : parts) three.put(x);
      r = setup(three.array()); ok(r, "login"); if ((r.getShort(66) & 3) != 0) throw new Err(LOGON, "guest");   // a wrong name became a guest: such a session is not protected
      key = signing; mac = Mac.getInstance("HmacSHA256"); mac.init(new SecretKeySpec(key, "HmacSHA256")); if ((r.getInt(16) & 8) != 0) verify(r);   // some servers sign only what follows
    } catch (GeneralSecurityException | RuntimeException x) { throw new IOException(x); }
  }
  private static final byte[] VERSION = {6, 1, (byte) 0xB1, 0x1D, 0, 0, 0, 15};
  private ByteBuffer setup(byte[] token) throws IOException {
    ByteBuffer b = body(24 + token.length); b.putShort((short) 25).put((byte) 0).put((byte) 1).putInt(0).putInt(0).putShort((short) 88).putShort((short) token.length).putLong(0).put(token);
    return send(SESSION, 0, b, 1);
  }
  private static byte[] blob(ByteBuffer r) { int at = r.getShort(68) & 0xFFFF; return Arrays.copyOfRange(r.array(), at, at + (r.getShort(70) & 0xFFFF)); }
  static byte[] owf(String user, String domain, String pass) throws GeneralSecurityException { return hmac("HmacMD5", md4(utf(pass)), utf(user.toUpperCase(Locale.ROOT) + domain)); }
  static byte[] temp(long time, byte[] mine, byte[] info) { ByteBuffer t = body(32 + info.length); t.put((byte) 1).put((byte) 1).position(8); t.putLong(time).put(mine).putInt(0).put(info).putInt(0); return t.array(); }
  static byte[] hmac(String alg, byte[] key, byte[]... data) throws GeneralSecurityException { Mac m = Mac.getInstance(alg); m.init(new SecretKeySpec(key, alg)); for (byte[] d : data) m.update(d); return m.doFinal(); }
  private static byte[] utf(String s) { return s.getBytes(StandardCharsets.UTF_16LE); }
  private static byte[] join(byte[] a, byte[] b) { byte[] r = Arrays.copyOf(a, a.length + b.length); System.arraycopy(b, 0, r, a.length, b.length); return r; }
  /** Java has no MD4, Windows still builds the password hash with it. */
  static byte[] md4(byte[] m) {
    int n = (m.length + 8) / 64 * 64 + 64; ByteBuffer p = body(n); p.put(m).put((byte) 0x80); p.putLong(n - 8, m.length * 8L);
    int a = 0x67452301, b = 0xEFCDAB89, c = 0x98BADCFE, d = 0x10325476; int[] x = new int[16], shift = {3, 7, 11, 19, 3, 5, 9, 13, 3, 9, 11, 15}, third = {0, 8, 4, 12, 2, 10, 6, 14, 1, 9, 5, 13, 3, 11, 7, 15};
    for (int o = 0; o < n; o += 64) {
      for (int i = 0; i < 16; i++) x[i] = p.getInt(o + i * 4); int aa = a, bb = b, cc = c, dd = d;
      for (int i = 0; i < 48; i++) {
        int f = i < 16 ? (b & c) | (~b & d) : i < 32 ? (b & c) | (b & d) | (c & d) : b ^ c ^ d, w = i < 16 ? i : i < 32 ? (i - 16) / 4 + (i - 16) % 4 * 4 : third[i - 32];
        int t = Integer.rotateLeft(a + f + x[w] + (i < 16 ? 0 : i < 32 ? 0x5A827999 : 0x6ED9EBA1), shift[i / 16 * 4 + i % 4]); a = d; d = c; c = b; b = t;
      }
      a += aa; b += bb; c += cc; d += dd;
    }
    return body(16).putInt(a).putInt(b).putInt(c).putInt(d).array();
  }

  // ---- files. A path has the form "folder\file", "" is the share itself

  private int tree(String share) throws IOException {
    Integer t = trees.get(share); if (t != null) return t;
    byte[] p = utf("\\\\" + host + "\\" + share); ByteBuffer b = body(8 + p.length); b.putShort((short) 9).putShort((short) 0).putShort((short) 72).putShort((short) p.length).put(p);
    ByteBuffer r = send(TREE, 0, b, 1); ok(r, "share " + share); int id = r.getInt(36); trees.put(share, id); return id;
  }
  private Handle create(String share, String path, int access, int options) throws IOException {
    Handle h = new Handle(); h.tree = tree(share); byte[] p = utf(path); ByteBuffer b = body(56 + Math.max(1, p.length));
    b.putShort((short) 57).put((byte) 0).put((byte) 0).putInt(2).putLong(0).putLong(0).putInt(access).putInt(0).putInt(7).putInt(1).putInt(options).putShort((short) 120).putShort((short) p.length).putInt(0).putInt(0).put(p);
    ByteBuffer r = send(CREATE, h.tree, b, 1); ok(r, "open"); h.size = r.getLong(64 + 48); h.dir = (r.getInt(64 + 56) & 16) != 0; h.id = Arrays.copyOfRange(r.array(), 128, 144); return h;
  }
  Handle open(String share, String path) throws IOException { return create(share, path, 0x120089, 0x40); }
  void close(Handle h) throws IOException { ByteBuffer b = body(24); b.putShort((short) 24).putShort((short) 0).putInt(0).put(h.id); send(CLOSE, h.tree, b, 1); }

  List<Item> list(String share, String path) throws IOException {
    Handle h = create(share, path, 0x100081, 0x21); List<Item> l = new ArrayList<>();
    try {
      while (true) {
        ByteBuffer b = body(34); b.putShort((short) 33).put((byte) 1).put((byte) 0).putInt(0).put(h.id).putShort((short) 96).putShort((short) 2).putInt(65536).put(utf("*"));
        ByteBuffer r = send(FIND, h.tree, b, 1); if (r.getInt(8) == NO_MORE) return l; ok(r, "list"); int at = r.getShort(66) & 0xFFFF, next;
        if (r.getInt(68) == 0) return l;
        do {
          next = r.getInt(at); int attr = r.getInt(at + 56); Item i = new Item(); i.name = new String(r.array(), at + 64, r.getInt(at + 60), StandardCharsets.UTF_16LE); i.dir = (attr & 16) != 0; i.size = r.getLong(at + 40); i.time = r.getLong(at + 24) / 10000 - 11644473600000L;
          if (!i.name.equals(".") && !i.name.equals("..") && (attr & 6) == 0) l.add(i);   // without hidden and system files
          at += next;
        } while (next != 0);
      }
    } finally { if (!dead) close(h); }
  }
  /** Returns how many bytes were read, -1 at the end of the file. buf must have at least block() bytes. */
  int read(Handle h, long from, byte[] buf, int max) throws IOException {
    int n = Math.min(Math.min(max, buf.length), block); n = Math.min(n, Math.max(1, credits) * 65536); ByteBuffer b = body(49);
    b.putShort((short) 49).put((byte) 0x50).put((byte) 0).putInt(n).putLong(from).put(h.id).putInt(0).putInt(0).putInt(0).putInt(0);
    ByteBuffer r = send(READ, h.tree, b, (n + 65535) / 65536); if (r.getInt(8) == END) return -1; if (r.getInt(8) != 0x80000005) ok(r, "read");   // 0x80000005: more data in a pipe
    int got = r.getInt(68); System.arraycopy(r.array(), r.get(66) & 0xFF, buf, 0, got); return got;
  }
  int block() { return block; }

  // ---- list of the shared folders: the server service of Windows, asked through a named pipe

  List<String> shares() throws IOException {
    Handle h = create("IPC$", "srvsvc", 0x12019F, 0); List<String> l = new ArrayList<>();
    try {
      ByteBuffer b = body(72); b.putInt(0x030B0005).putInt(16).putShort((short) 72).putShort((short) 0).putInt(1).putShort((short) 4280).putShort((short) 4280).putInt(0).putInt(1).putShort((short) 0).putShort((short) 1);
      b.putInt(0x4B324FC8).putShort((short) 0x1670).putShort((short) 0x01D3).put(new byte[]{0x12, 0x78, 0x5A, 0x47, (byte) 0xBF, 0x6E, (byte) 0xE1, (byte) 0x88}).putInt(3);
      b.putInt(0x8A885D04).putShort((short) 0x1CEB).putShort((short) 0x11C9).put(new byte[]{(byte) 0x9F, (byte) 0xE8, 8, 0, 0x2B, 0x10, 0x48, 0x60}).putInt(2);
      write(h, b.array()); byte[] buf = new byte[65536]; int n = read(h, 0, buf, buf.length); if (n < 4 || buf[2] != 12) throw new IOException("bind");
      String s = "\\\\" + host + "\0"; byte[] u = utf(s); int pad = (4 - u.length % 4) % 4; ByteBuffer q = body(24 + 16 + u.length + pad + 28);
      q.putInt(0x03000005).putInt(16).putShort((short) q.capacity()).putShort((short) 0).putInt(2).putInt(q.capacity() - 24).putShort((short) 0).putShort((short) 15);
      q.putInt(0x20000).putInt(s.length()).putInt(0).putInt(s.length()).put(u).put(new byte[pad]).putInt(1).putInt(1).putInt(0x20004).putInt(0).putInt(0).putInt(-1).putInt(0);
      write(h, q.array()); ByteArrayOutputStream all = new ByteArrayOutputStream(); boolean last = false;
      while (!last) {   // the answer may come in several fragments
        ByteArrayOutputStream f = new ByteArrayOutputStream(); int need = 16;
        while (f.size() < need) { n = read(h, 0, buf, buf.length); if (n <= 0) throw new IOException("pipe"); f.write(buf, 0, n); if (f.size() >= 16) need = ByteBuffer.wrap(f.toByteArray()).order(ByteOrder.LITTLE_ENDIAN).getShort(8) & 0xFFFF; }
        byte[] x = f.toByteArray(); if (x[2] != 2) throw new IOException("rpc fault"); all.write(x, 24, need - 24); last = (x[3] & 2) != 0;
      }
      ByteBuffer r = ByteBuffer.wrap(all.toByteArray()).order(ByteOrder.LITTLE_ENDIAN); r.position(12); int count = r.getInt(); if (r.getInt() == 0) return l; r.getInt();
      int[] type = new int[count], name = new int[count], note = new int[count]; for (int i = 0; i < count; i++) { name[i] = r.getInt(); type[i] = r.getInt(); note[i] = r.getInt(); }
      for (int i = 0; i < count; i++) { String t = name[i] == 0 ? "" : text(r); if (note[i] != 0) text(r); if (type[i] == 0 && !t.endsWith("$")) l.add(t); }
      return l;
    } catch (RuntimeException x) { throw new IOException(x); } finally { if (!dead) close(h); }
  }
  private static String text(ByteBuffer r) { r.getInt(); r.getInt(); int n = r.getInt(); byte[] b = new byte[n * 2]; r.get(b); if (r.position() % 4 != 0 && r.remaining() > 1) r.getShort(); String s = new String(b, StandardCharsets.UTF_16LE); int z = s.indexOf(0); return z < 0 ? s : s.substring(0, z); }
  private void write(Handle h, byte[] d) throws IOException {
    ByteBuffer b = body(48 + d.length); b.putShort((short) 49).putShort((short) 112).putInt(d.length).putLong(0).put(h.id).putInt(0).putInt(0).putInt(0).putInt(0).put(d); ok(send(WRITE, h.tree, b, 1), "write");
  }

  // ---- messages

  private static ByteBuffer body(int n) { return ByteBuffer.allocate(n).order(ByteOrder.LITTLE_ENDIAN); }
  private static void ok(ByteBuffer r, String where) throws Err { if (r.getInt(8) != 0) throw new Err(r.getInt(8), where); }

  /** Sends one request and waits for its answer. Offsets in the answer count from the start of its header, the body begins at 64. */
  private ByteBuffer send(int command, int tree, ByteBuffer body, int charge) throws IOException {
    if (dead) throw new IOException("closed");
    try {
      ByteBuffer m = body(68 + body.capacity()); m.put(4, (byte) 0xFE).put(5, (byte) 'S').put(6, (byte) 'M').put(7, (byte) 'B'); m.putShort(8, (short) 64).putShort(10, (short) (dialect == 0x210 ? charge : 0));
      m.putShort(16, (short) command).putShort(18, (short) 64).putInt(20, mac != null ? 8 : 0).putLong(28, message).putInt(40, tree).putLong(44, session); m.position(68); m.put(body.array());
      int n = m.capacity() - 4; m.put(0, (byte) 0).put(1, (byte) (n >> 16)).put(2, (byte) (n >> 8)).put(3, (byte) n);
      if (mac != null) { mac.update(m.array(), 4, n); System.arraycopy(mac.doFinal(), 0, m.array(), 52, 16); }
      long id = message; message += charge; credits -= charge; out.write(m.array()); out.flush();
      while (true) {
        int size = in.readInt(); if (size < 64 || size > 0xFFFFFF) throw new IOException("size " + size); byte[] a = new byte[size]; in.readFully(a);
        ByteBuffer r = ByteBuffer.wrap(a).order(ByteOrder.LITTLE_ENDIAN); if (r.getInt(0) != 0x424D53FE) throw new IOException("not SMB2"); credits += r.getShort(14) & 0xFFFF;
        if (r.getLong(24) != id || r.getInt(8) == PENDING) continue;   // "wait" or an old answer
        if (mac != null) verify(r); return r;
      }
    } catch (IOException | RuntimeException x) { close(); throw x instanceof IOException ? (IOException) x : new IOException(x); }
  }
  /** Every answer after the login must carry a correct signature. */
  private void verify(ByteBuffer r) throws IOException {
    byte[] a = r.array(), was = Arrays.copyOfRange(a, 48, 64); Arrays.fill(a, 48, 64, (byte) 0); mac.update(a);
    if (!MessageDigest.isEqual(was, Arrays.copyOf(mac.doFinal(), 16))) { close(); throw new IOException("signature"); }
  }
}
