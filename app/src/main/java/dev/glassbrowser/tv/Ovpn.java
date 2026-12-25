package dev.glassbrowser.tv;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.OutputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.SecureRandom;
import java.security.cert.Certificate;
import java.security.cert.CertificateFactory;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collection;
import java.util.List;
import java.util.TreeMap;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLEngine;
import javax.net.ssl.SSLEngineResult;
import javax.net.ssl.TrustManagerFactory;

/**
 * A small OpenVPN client without native code: TLS mode, tun, UDP or TCP, AES-CBC with SHA1, which is what the public VPN Gate servers speak.
 * run() blocks for as long as the connection lives. No Android classes here, so it can also be tried on a computer.
 */
final class Ovpn {
    /** What the .ovpn file says. */
    static final class Profile {
        String host, cipher = "AES-128-CBC", ca = "", cert = "", key = "";
        int port;
        boolean tcp;

        static Profile parse(String s) throws Exception {
            Profile p = new Profile();
            p.ca = block(s, "ca"); p.cert = block(s, "cert"); p.key = block(s, "key");
            for (String l : s.replaceAll("(?s)<(\\w[\\w-]*)>.*?</\\1>", "").split("\\r?\\n")) {
                String[] w = l.trim().split("\\s+");
                if (w[0].equals("proto")) p.tcp = w[1].startsWith("tcp");
                else if (w[0].equals("remote")) { p.host = w[1]; p.port = Integer.parseInt(w[2]); }
                else if (w[0].equals("cipher")) p.cipher = w[1].toUpperCase();
                else if (w[0].equals("auth") && !w[1].equalsIgnoreCase("SHA1")) throw new Exception("auth " + w[1]);
                else if (w[0].startsWith("tls-auth") || w[0].startsWith("tls-crypt") || w[0].startsWith("comp")) throw new Exception(w[0]);
            }
            if (p.host == null || !p.cipher.matches("AES-(128|256)-CBC") || p.ca.isEmpty() || p.cert.isEmpty() || p.key.isEmpty()) throw new Exception("unsupported profile");
            return p;
        }
        private static String block(String s, String t) { int a = s.indexOf("<" + t + ">"), b = s.indexOf("</" + t + ">"); return a < 0 || b < a ? "" : s.substring(a + t.length() + 2, b).trim(); }
        int keyLen() { return cipher.contains("256") ? 32 : 16; }
    }

    interface Host {
        default java.net.InetAddress resolve(String name) throws Exception { return java.net.InetAddress.getByName(name); }
        void protect(Object socket) throws Exception;
        void up(String ip, List<String> dns) throws Exception;
        void packet(byte[] b, int off, int len) throws Exception;
    }

    private static final int SOFT = 3, CONTROL = 4, ACK = 5, DATA1 = 6, RESET_C = 7, RESET_S = 8, DATA2 = 9;
    private static final byte[] PING = {0x2a, 0x18, 0x7b, (byte) 0xf3, 0x64, 0x1e, (byte) 0xb4, (byte) 0xcb, 0x07, (byte) 0xed, 0x2d, 0x0a, (byte) 0x98, 0x1f, (byte) 0xc7, 0x48};
    private final Profile p;
    private final Host host;
    private final SecureRandom rnd = new SecureRandom();
    private final byte[] sid = new byte[8];
    private byte[] remote;
    private final Slot[] slots = new Slot[8];
    private volatile Slot live;       // the keys used for sending
    private DatagramSocket udp;
    private Socket tcp;
    private OutputStream tcpOut;
    private DataInputStream tcpIn;
    private SSLContext ssl;
    private volatile boolean closed, up;
    private volatile long lastIn, lastOut;
    private int peerId = -1, pingEvery = 10000, pingDead = 40000;

    Ovpn(Profile p, Host h) { this.p = p; host = h; rnd.nextBytes(sid); }

    void close() {
        closed = true;
        try { if (udp != null) udp.close(); } catch (Exception ignored) { }
        try { if (tcp != null) tcp.close(); } catch (Exception ignored) { }
    }

    static long now() { return System.nanoTime() / 1000000; }

    void run() throws Exception {
        try {
            ssl = context();
            // The address is looked up here, outside the tunnel.
            InetSocketAddress to = new InetSocketAddress(host.resolve(p.host), p.port);
            if (p.tcp) {
                tcp = new Socket(); tcp.setTcpNoDelay(true); host.protect(tcp); tcp.connect(to, 6000); tcp.setSoTimeout(500);
                tcpOut = tcp.getOutputStream(); tcpIn = new DataInputStream(new java.io.BufferedInputStream(tcp.getInputStream(), 65536));
            } else {
                udp = new DatagramSocket(); host.protect(udp); udp.setReceiveBufferSize(1 << 20); udp.connect(to); udp.setSoTimeout(500);
            }
            if (closed) return;
            long start = now();
            lastIn = start;
            Slot s = new Slot(0);
            slots[0] = s;
            s.queue(RESET_C, new byte[0]);
            byte[] buf = new byte[65536];
            DatagramPacket dp = new DatagramPacket(buf, buf.length);
            while (!closed) {
                int n = 0;
                try {
                    if (p.tcp) n = readTcp(buf); else { dp.setLength(buf.length); udp.receive(dp); n = dp.getLength(); }
                } catch (SocketTimeoutException ignored) { }
                if (n > 0) input(buf, n);
                long t = now();
                for (Slot x : slots) if (x != null) x.tick(t);
                if (up && t - lastOut > pingEvery) send(PING, 0, PING.length);
                if (!up && t - start > 10000) throw new Exception("no answer");
                if (up && t - lastIn > pingDead) throw new Exception("connection lost");
            }
        } finally { close(); }
    }

    private int got, want = -1;   // a TCP packet may arrive in pieces, with timeouts between them
    private final byte[] head = new byte[2];
    private int readTcp(byte[] b) throws Exception {
        if (want < 0) {
            while (got < 2) { int r = tcpIn.read(head, got, 2 - got); if (r < 0) throw new Exception("closed"); got += r; }
            want = (head[0] & 255) << 8 | head[1] & 255; got = 0;
        }
        while (got < want) { int r = tcpIn.read(b, got, want - got); if (r < 0) throw new Exception("closed"); got += r; }
        int n = want; want = -1; got = 0;
        return n;
    }

    private void raw(byte[] b, int n) throws Exception {
        if (p.tcp) synchronized (tcpOut) { byte[] f = new byte[n + 2]; f[0] = (byte) (n >> 8); f[1] = (byte) n; System.arraycopy(b, 0, f, 2, n); tcpOut.write(f); }
        else udp.send(new DatagramPacket(b, n));
    }

    private void input(byte[] b, int n) throws Exception {
        int op = (b[0] & 255) >> 3, id = b[0] & 7;
        if (op == DATA1 || op == DATA2) { Slot s = slots[id]; if (s != null && s.ready) s.data(b, op == DATA2 ? 4 : 1, n); return; }
        if (n < 10 || op < SOFT || op > RESET_S) return;
        byte[] from = java.util.Arrays.copyOfRange(b, 1, 9);
        if (remote == null) { if (op != RESET_S) return; remote = from; } else if (!java.util.Arrays.equals(remote, from)) return;
        if (op == SOFT && (slots[id] == null || slots[id].ready)) { slots[id] = new Slot(id); slots[id].queue(SOFT, new byte[0]); }   // the server wants fresh keys
        Slot s = slots[id];
        if (s != null) s.control(op, ByteBuffer.wrap(b, 9, n - 9));
    }

    /** One packet from the TUN interface. */
    void send(byte[] b, int off, int len) throws Exception { Slot s = live; if (s != null) { s.encrypt(b, off, len); lastOut = now(); } }

    /** One generation of keys: its own reliable channel, TLS session and ciphers. */
    private final class Slot {
        final int id;
        final TreeMap<Integer, byte[]> out = new TreeMap<>(), in = new TreeMap<>();
        final TreeMap<Integer, Long> sent = new TreeMap<>();
        final List<Integer> acks = new ArrayList<>();
        int nextOut = 0, nextIn = 0;
        final SSLEngine tls;
        ByteBuffer net = ByteBuffer.allocate(70000), app = ByteBuffer.allocate(70000);
        final byte[] pre = new byte[48], r1 = new byte[32], r2 = new byte[32];
        boolean hello, keyed;
        volatile boolean ready;
        long asked;
        ByteArrayOutputStream text = new ByteArrayOutputStream();
        Cipher enc, dec;
        Mac macOut, macIn;
        SecretKeySpec keyOut, keyIn;
        int pid = 0;

        Slot(int id) throws Exception {
            this.id = id;
            rnd.nextBytes(pre); rnd.nextBytes(r1); rnd.nextBytes(r2);
            tls = ssl.createSSLEngine(); tls.setUseClientMode(true); tls.beginHandshake();
        }

        void queue(int op, byte[] d) throws Exception {
            byte[] x = new byte[d.length + 1]; x[0] = (byte) op; System.arraycopy(d, 0, x, 1, d.length);
            out.put(nextOut, x); transmit(nextOut++);
        }

        void transmit(int n) throws Exception { byte[] x = out.get(n); sent.put(n, now()); emit(x[0], n, x); }

        void emit(int op, int n, byte[] x) throws Exception {
            ByteBuffer o = ByteBuffer.allocate(1500);
            int k = remote == null ? 0 : Math.min(4, acks.size());
            o.put((byte) (op << 3 | id)).put(sid).put((byte) k);
            for (int i = 0; i < k; i++) o.putInt(acks.remove(0));
            if (k > 0) o.put(remote);
            if (op != ACK) { o.putInt(n); o.put(x, 1, x.length - 1); }
            raw(o.array(), o.position());
        }

        void tick(long t) throws Exception {
            int k = 0;
            for (Integer n : new ArrayList<>(out.keySet())) if (k++ < 6 && t - sent.get(n) > 1500) transmit(n);
            if (keyed && !ready && !up && t - asked > 2000) { asked = t; tlsWrite("PUSH_REQUEST\0".getBytes(StandardCharsets.US_ASCII)); }
        }

        void control(int op, ByteBuffer b) throws Exception {
            int k = b.get() & 255;
            if (b.remaining() < k * 4 + (k > 0 ? 8 : 0)) return;
            for (int i = 0; i < k; i++) { int a = b.getInt(); out.remove(a); sent.remove(a); }
            if (k > 0) b.position(b.position() + 8);
            if (op == ACK || b.remaining() < 4) return;
            int n = b.getInt();
            if (n > nextIn + 64) return;
            acks.add(n);
            if (n >= nextIn && !in.containsKey(n)) { byte[] d = new byte[b.remaining()]; b.get(d); in.put(n, d); }
            while (in.containsKey(nextIn)) { byte[] d = in.remove(nextIn++); if (d.length > 0) net.put(d); }
            if (nextIn > 0) pump();
            while (!acks.isEmpty()) emit(ACK, 0, null);
        }

        void pump() throws Exception {
            while (true) {
                SSLEngineResult.HandshakeStatus h = tls.getHandshakeStatus();
                if (h == SSLEngineResult.HandshakeStatus.NEED_TASK) { Runnable r; while ((r = tls.getDelegatedTask()) != null) r.run(); continue; }
                if (h == SSLEngineResult.HandshakeStatus.NEED_WRAP) { wrap(ByteBuffer.allocate(0)); continue; }
                net.flip();
                SSLEngineResult r = tls.unwrap(net, app);
                net.compact();
                if (r.getStatus() == SSLEngineResult.Status.CLOSED) throw new Exception("tls closed");
                boolean more = r.bytesConsumed() > 0 || r.getHandshakeStatus() == SSLEngineResult.HandshakeStatus.NEED_WRAP || r.getHandshakeStatus() == SSLEngineResult.HandshakeStatus.NEED_TASK;
                if (r.getStatus() == SSLEngineResult.Status.BUFFER_UNDERFLOW || !more) break;
            }
            SSLEngineResult.HandshakeStatus h = tls.getHandshakeStatus();
            if (!hello && (h == SSLEngineResult.HandshakeStatus.NOT_HANDSHAKING || h == SSLEngineResult.HandshakeStatus.FINISHED)) { hello = true; sayKeys(); }
            app.flip(); byte[] d = new byte[app.remaining()]; app.get(d); app.clear();
            if (d.length > 0) { text.write(d); talk(); }
        }

        void wrap(ByteBuffer src) throws Exception {
            ByteBuffer o = ByteBuffer.allocate(tls.getSession().getPacketBufferSize() + 512);
            do { SSLEngineResult r = tls.wrap(src, o); if (r.getStatus() == SSLEngineResult.Status.CLOSED) throw new Exception("tls closed"); if (r.bytesProduced() == 0) break; } while (src.hasRemaining());
            o.flip();
            while (o.hasRemaining()) { byte[] d = new byte[Math.min(1100, o.remaining())]; o.get(d); queue(CONTROL, d); }
        }
        void tlsWrite(byte[] d) throws Exception { wrap(ByteBuffer.wrap(d)); }

        void sayKeys() throws Exception {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            o.write(new byte[]{0, 0, 0, 0, 2}); o.write(pre); o.write(r1); o.write(r2);
            str(o, "V4,dev-type tun,link-mtu 1557,tun-mtu 1500,proto " + (p.tcp ? "TCPv4_CLIENT" : "UDPv4") + ",cipher " + p.cipher + ",auth SHA1,keysize " + p.keyLen() * 8 + ",key-method 2,tls-client");
            o.write(new byte[4]);     // no user name, no password
            str(o, "IV_VER=2.5.0\nIV_PLAT=android\nIV_PROTO=2\n");
            tlsWrite(o.toByteArray());
        }
        void str(ByteArrayOutputStream o, String s) throws Exception { byte[] b = (s + "\0").getBytes(StandardCharsets.US_ASCII); o.write(b.length >> 8); o.write(b.length); o.write(b); }

        void talk() throws Exception {
            byte[] d = text.toByteArray();
            int at = 0;
            if (!keyed) {
                if (d.length < 71) return;
                int l = (d[69] & 255) << 8 | d[70] & 255;
                if (d.length < 71 + l) return;
                derive(java.util.Arrays.copyOfRange(d, 5, 37), java.util.Arrays.copyOfRange(d, 37, 69));
                keyed = true;
                text.reset();       // the rest of this message is not needed
                if (up) { ready = true; live = this; } else asked = 0;
                return;
            }
            for (int i = 0; i < d.length; i++) if (d[i] == 0) { String m = new String(d, at, i - at, StandardCharsets.US_ASCII); at = i + 1; if (!m.isEmpty()) message(m); }
            text.reset(); text.write(d, at, d.length - at);
        }

        void message(String m) throws Exception {
            if (m.startsWith("AUTH_FAILED") || m.startsWith("RESTART") || m.startsWith("HALT")) throw new Exception(m);
            if (!m.startsWith("PUSH_REPLY") || up) return;
            String ip = null; List<String> dns = new ArrayList<>();
            for (String x : m.split(",")) {
                String[] w = x.trim().split("\\s+");
                if (w[0].equals("ifconfig")) ip = w[1];
                else if (w[0].equals("dhcp-option") && w.length > 2 && w[1].equals("DNS")) dns.add(w[2]);
                else if (w[0].equals("ping")) pingEvery = Math.max(2, Integer.parseInt(w[1])) * 1000;
                else if (w[0].equals("ping-restart")) pingDead = Math.max(20, Integer.parseInt(w[1])) * 1000;
                else if (w[0].equals("peer-id")) peerId = Integer.parseInt(w[1]);
                else if (w[0].equals("cipher") && !w[1].equalsIgnoreCase(p.cipher)) throw new Exception("cipher " + w[1]);
            }
            if (ip == null) throw new Exception("no address");
            ready = true; live = this; up = true; lastIn = now();
            host.up(ip, dns);
        }

        void derive(byte[] s1, byte[] s2) throws Exception {
            byte[] master = prf(pre, "OpenVPN master secret", cat(r1, s1), 48);
            byte[] k = prf(master, "OpenVPN key expansion", cat(r2, s2, sid, remote), 256);
            keyOut = new SecretKeySpec(k, 0, p.keyLen(), "AES"); keyIn = new SecretKeySpec(k, 128, p.keyLen(), "AES");
            macOut = Mac.getInstance("HmacSHA1"); macOut.init(new SecretKeySpec(k, 64, 20, "HmacSHA1"));
            macIn = Mac.getInstance("HmacSHA1"); macIn.init(new SecretKeySpec(k, 192, 20, "HmacSHA1"));
            enc = Cipher.getInstance("AES/CBC/PKCS5Padding"); dec = Cipher.getInstance("AES/CBC/PKCS5Padding");
        }

        synchronized void encrypt(byte[] b, int off, int len) throws Exception {
            int h = peerId >= 0 ? 4 : 1;
            byte[] o = new byte[h + 36 + len + 24], iv = new byte[16], n = new byte[4];
            rnd.nextBytes(iv);
            pid++; n[0] = (byte) (pid >> 24); n[1] = (byte) (pid >> 16); n[2] = (byte) (pid >> 8); n[3] = (byte) pid;
            o[0] = (byte) ((h == 4 ? DATA2 : DATA1) << 3 | id);
            if (h == 4) { o[1] = (byte) (peerId >> 16); o[2] = (byte) (peerId >> 8); o[3] = (byte) peerId; }
            System.arraycopy(iv, 0, o, h + 20, 16);
            enc.init(Cipher.ENCRYPT_MODE, keyOut, new IvParameterSpec(iv));
            int c = enc.update(n, 0, 4, o, h + 36);
            c += enc.doFinal(b, off, len, o, h + 36 + c);
            macOut.update(o, h + 20, 16 + c); macOut.doFinal(o, h);
            raw(o, h + 36 + c);
        }

        // Replay window: the 64 packets behind the newest one.
        long top = 0, seen = 0;
        boolean fresh(long n) {
            if (n == 0) return false;
            if (n > top) { long g = n - top; seen = g >= 64 ? 1 : seen << g | 1; top = n; return true; }
            long g = top - n;
            if (g >= 64 || (seen >> g & 1) != 0) return false;
            seen |= 1L << g;
            return true;
        }

        final byte[] plain = new byte[66000];
        void data(byte[] b, int h, int n) throws Exception {
            int c = n - h - 36;
            if (c < 16 || c % 16 != 0) return;
            macIn.update(b, h + 20, n - h - 20);
            byte[] m = macIn.doFinal();
            int diff = 0; for (int i = 0; i < 20; i++) diff |= m[i] ^ b[h + i];
            if (diff != 0) return;
            dec.init(Cipher.DECRYPT_MODE, keyIn, new IvParameterSpec(b, h + 20, 16));
            int l = dec.doFinal(b, h + 36, c, plain, 0) - 4;
            if (l < 0 || !fresh((plain[0] & 255L) << 24 | (plain[1] & 255) << 16 | (plain[2] & 255) << 8 | plain[3] & 255)) return;
            lastIn = now();
            if (l == 16 && ByteBuffer.wrap(plain, 4, 16).equals(ByteBuffer.wrap(PING))) return;
            if (up && l >= 20 && plain[4] >> 4 == 4) host.packet(plain, 4, l);
        }
    }

    static byte[] cat(byte[]... a) { ByteArrayOutputStream o = new ByteArrayOutputStream(); for (byte[] x : a) o.write(x, 0, x.length); return o.toByteArray(); }

    /** The TLS 1.0 PRF, which OpenVPN uses for its data keys whatever the TLS version is. */
    static byte[] prf(byte[] secret, String label, byte[] seed, int n) throws Exception {
        byte[] s = cat(label.getBytes(StandardCharsets.US_ASCII), seed), r = new byte[n];
        int half = (secret.length + 1) / 2;
        String[] alg = {"HmacMD5", "HmacSHA1"};
        for (int i = 0; i < 2; i++) {
            Mac m = Mac.getInstance(alg[i]); m.init(new SecretKeySpec(secret, i == 0 ? 0 : secret.length - half, half, alg[i]));
            byte[] a = s;
            for (int at = 0; at < n; ) { a = m.doFinal(a); m.update(a); byte[] x = m.doFinal(s); for (int j = 0; j < x.length && at < n; j++) r[at++] ^= x[j]; }
        }
        return r;
    }

    private SSLContext context() throws Exception {
        CertificateFactory cf = CertificateFactory.getInstance("X.509");
        KeyStore trust = KeyStore.getInstance(KeyStore.getDefaultType()), mine = KeyStore.getInstance(KeyStore.getDefaultType());
        trust.load(null, null); mine.load(null, null);
        int i = 0;
        for (Certificate c : cf.generateCertificates(new ByteArrayInputStream(p.ca.getBytes(StandardCharsets.US_ASCII)))) trust.setCertificateEntry("ca" + i++, c);
        Collection<? extends Certificate> chain = cf.generateCertificates(new ByteArrayInputStream(p.cert.getBytes(StandardCharsets.US_ASCII)));
        byte[] der = Base64.getMimeDecoder().decode(p.key.replaceAll("-----[^-]+-----", ""));
        if (p.key.contains("BEGIN RSA")) {     // PKCS#1: put the PKCS#8 wrapper around it
            byte[] alg = {0x02, 0x01, 0x00, 0x30, 0x0d, 0x06, 0x09, 0x2a, (byte) 0x86, 0x48, (byte) 0x86, (byte) 0xf7, 0x0d, 0x01, 0x01, 0x01, 0x05, 0x00};
            der = tlv(0x30, cat(alg, tlv(0x04, der)));
        }
        PrivateKey k = KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(der));
        mine.setKeyEntry("me", k, new char[0], chain.toArray(new Certificate[0]));
        KeyManagerFactory km = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()); km.init(mine, new char[0]);
        TrustManagerFactory tm = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()); tm.init(trust);
        SSLContext c = SSLContext.getInstance("TLS"); c.init(km.getKeyManagers(), tm.getTrustManagers(), rnd);
        return c;
    }
    private static byte[] tlv(int t, byte[] d) { return cat(d.length < 128 ? new byte[]{(byte) t, (byte) d.length} : new byte[]{(byte) t, (byte) 0x82, (byte) (d.length >> 8), (byte) d.length}, d); }
}
