package com.bdstudios.joglo;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

public class Net {
    /** Parser TXT: host:port | host:port:user:pass | user:pass@host:port | http://.. | socks5://.. */
    public static List<Store.Proxy> parse(String txt) {
        List<Store.Proxy> out = new ArrayList<>();
        for (String line : txt.split("\\r?\\n")) {
            String s = line.trim();
            if (s.isEmpty() || s.startsWith("#")) continue;
            Store.Proxy p = new Store.Proxy();
            if (s.toLowerCase().startsWith("socks5://")) { p.type = "socks5"; s = s.substring(9); }
            else if (s.toLowerCase().startsWith("socks5h://")) { p.type = "socks5"; s = s.substring(10); }
            else if (s.toLowerCase().startsWith("https://")) { s = s.substring(8); }
            else if (s.toLowerCase().startsWith("http://")) { s = s.substring(7); }
            s = s.replaceAll("/.*$", "");
            String[] a = s.split(":");
            try {
                if (s.contains("@")) {
                    int at = s.lastIndexOf('@');
                    String cred = s.substring(0, at), hp = s.substring(at + 1);
                    String[] c = cred.split(":", 2);
                    String[] h2 = hp.split(":");
                    p.host = h2[0]; p.port = Integer.parseInt(h2[1]);
                    p.user = c[0]; p.pass = c.length > 1 ? c[1] : "";
                } else if (a.length >= 4) {
                    p.host = a[0]; p.port = Integer.parseInt(a[1]); p.user = a[2]; p.pass = a[3];
                } else if (a.length == 2) {
                    p.host = a[0]; p.port = Integer.parseInt(a[1]);
                } else continue;
                if (p.host.isEmpty()) continue;
                out.add(p);
            } catch (Exception ignored) { }
        }
        return out;
    }

    /** Proxy lokal di 127.0.0.1:port untuk proxy ber-auth / socks5. WebView dipasang ke proxy ini. */
    public static class LocalProxy {
        public final int port;
        private final ServerSocket server;
        private volatile boolean running = true;

        public LocalProxy(final Store.Proxy up) throws IOException {
            server = new ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"));
            port = server.getLocalPort();
            Thread t = new Thread(() -> {
                while (running) {
                    try { final Socket c = server.accept(); new Thread(() -> handle(c, up)).start(); }
                    catch (IOException e) { break; }
                }
            });
            t.setDaemon(true);
            t.start();
        }

        public void stop() {
            running = false;
            try { server.close(); } catch (IOException ignored) { }
        }

        private void handle(Socket client, Store.Proxy up) {
            Socket remote = null;
            try {
                client.setSoTimeout(20000);
                InputStream in = client.getInputStream();
                OutputStream out = client.getOutputStream();
                String head = readHead(in);
                if (head == null) { client.close(); return; }
                String first = head.split("\r?\n")[0];
                String[] parts = first.split(" ");
                if (parts.length < 2 || !parts[0].equalsIgnoreCase("CONNECT")) { fail(out, 405, "Method Not Allowed"); client.close(); return; }
                String hostPort = parts[1];
                int c = hostPort.lastIndexOf(':');
                if (c < 0) { fail(out, 400, "Bad Request"); client.close(); return; }
                String host = hostPort.substring(0, c).replace("[", "").replace("]", "");
                int port = Integer.parseInt(hostPort.substring(c + 1));

                if (up.type.equals("socks5")) {
                    remote = socksConnect(up, host, port);
                    if (remote == null) { fail(out, 403, "Proxy menolak"); client.close(); return; }
                } else {
                    remote = new Socket();
                    remote.connect(new InetSocketAddress(up.host, up.port), 15000);
                    remote.setSoTimeout(20000);
                    String req = "CONNECT " + host + ":" + port + " HTTP/1.1\r\nHost: " + host + ":" + port + "\r\n";
                    if (!up.user.isEmpty()) req += "Proxy-Authorization: Basic " + Base64.getEncoder().encodeToString((up.user + ":" + up.pass).getBytes(StandardCharsets.UTF_8)) + "\r\n";
                    req += "\r\n";
                    remote.getOutputStream().write(req.getBytes(StandardCharsets.UTF_8));
                    remote.getOutputStream().flush();
                    String resp = readLine(remote.getInputStream());
                    if (resp == null || !resp.contains(" 200")) { fail(out, 403, "Proxy menolak"); client.close(); return; }
                    skipHeaders(remote.getInputStream());
                }
                remote.setSoTimeout(0);
                out.write("HTTP/1.1 200 Connection established\r\n\r\n".getBytes(StandardCharsets.UTF_8));
                out.flush();
                client.setSoTimeout(0);
                final Socket r = remote;
                final Socket cl = client;
                Thread pipe = new Thread(() -> pipe(in, r));
                pipe.start();
                pipe(remote.getInputStream(), cl);
                pipe.join();
            } catch (Exception e) {
                try { client.close(); } catch (Exception ignored) { }
                if (remote != null) try { remote.close(); } catch (Exception ignored) { }
            }
        }

        private static Socket socksConnect(Store.Proxy up, String host, int port) throws IOException {
            Socket s = new Socket();
            s.connect(new InetSocketAddress(up.host, up.port), 15000);
            s.setSoTimeout(15000);
            InputStream in = s.getInputStream();
            OutputStream out = s.getOutputStream();
            boolean auth = !up.user.isEmpty();
            out.write(new byte[]{5, 1, (byte) (auth ? 2 : 0)});
            out.flush();
            byte[] r = new byte[2];
            readFully(in, r);
            if (r[0] != 5 || r[1] == (byte) 0xFF) { s.close(); return null; }
            if (r[1] == 2) {
                byte[] u = up.user.getBytes(StandardCharsets.UTF_8), p = up.pass.getBytes(StandardCharsets.UTF_8);
                ByteArrayOutputStream b = new ByteArrayOutputStream();
                b.write(1); b.write(u.length); b.write(u); b.write(p.length); b.write(p);
                out.write(b.toByteArray());
                out.flush();
                readFully(in, r);
                if (r[1] != 0) { s.close(); return null; }
            }
            byte[] addr;
            try { addr = InetAddress.getByName(host).getAddress(); } catch (Exception e) { addr = null; }
            ByteArrayOutputStream q = new ByteArrayOutputStream();
            q.write(5); q.write(1); q.write(0);
            if (addr != null && addr.length == 4) { q.write(1); q.write(addr, 0, 4); }
            else {
                q.write(3);
                byte[] h = host.getBytes(StandardCharsets.UTF_8);
                q.write(h.length); q.write(h, 0, h.length);
            }
            q.write((port >> 8) & 0xFF); q.write(port & 0xFF);
            out.write(q.toByteArray());
            out.flush();
            byte[] hdr = new byte[4];
            readFully(in, hdr);
            if (hdr[1] != 0) { s.close(); return null; }
            int len = hdr[3] == 1 ? 4 : hdr[3] == 4 ? 16 : in.read();
            byte[] skip = new byte[len + 2];
            readFully(in, skip);
            s.setSoTimeout(0);
            return s;
        }

        private static void pipe(InputStream in, Socket outSocket) {
            byte[] buf = new byte[32768];
            try {
                OutputStream out = outSocket.getOutputStream();
                int n;
                while ((n = in.read(buf)) > 0) { out.write(buf, 0, n); out.flush(); }
            } catch (IOException ignored) { }
            try { outSocket.close(); } catch (IOException ignored) { }
        }

        private static void fail(OutputStream out, int code, String msg) {
            try { out.write(("HTTP/1.1 " + code + " " + msg + "\r\nContent-Length: 0\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.UTF_8)); out.flush(); } catch (IOException ignored) { }
        }

        private static String readHead(InputStream in) throws IOException {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            int prev = -1, c, n = 0;
            while ((c = in.read()) >= 0) {
                b.write(c);
                if (++n > 65536) return null;
                if (c == '\n' && prev == '\n') break;
                if (c == '\n' && prev == '\r') { /* masih mungkin header lanjut */ }
                prev = c;
            }
            String s = b.toString("ISO-8859-1");
            int i = s.indexOf("\r\n\r\n");
            return i >= 0 ? s.substring(0, i) : null;
        }

        private static String readLine(InputStream in) throws IOException {
            StringBuilder sb = new StringBuilder();
            int c;
            while ((c = in.read()) >= 0) {
                if (c == '\n') return sb.toString().trim();
                if (c != '\r') sb.append((char) c);
                if (sb.length() > 4000) return sb.toString();
            }
            return null;
        }

        private static void skipHeaders(InputStream in) throws IOException {
            int prev = -1, c;
            while ((c = in.read()) >= 0) {
                if (prev == '\n' && c == '\r') { in.read(); break; }
                prev = c;
            }
        }

        private static void readFully(InputStream in, byte[] b) throws IOException {
            int off = 0;
            while (off < b.length) {
                int n = in.read(b, off, b.length - off);
                if (n < 0) throw new IOException("EOF");
                off += n;
            }
        }
    }

    /** Cek IP keluar. Tanpa proxy: HTTPS biasa. Dengan proxy: CONNECT ke proxy lokal lalu TLS ke api.ipify.org. */
    public static class IpResult {
        public boolean ok; public String ip = ""; public String error = "";
        public IpResult(boolean ok, String ip, String error) { this.ok = ok; this.ip = ip; this.error = error; }
    }

    public static IpResult checkIp(LocalProxy proxy) {
        try {
            Socket s;
            if (proxy == null) {
                s = new Socket("api.ipify.org", 443);
            } else {
                s = new Socket("127.0.0.1", proxy.port);
                s.setSoTimeout(15000);
                OutputStream o = s.getOutputStream();
                o.write("CONNECT api.ipify.org:443 HTTP/1.1\r\nHost: api.ipify.org:443\r\n\r\n".getBytes(StandardCharsets.UTF_8));
                o.flush();
                String line = readStatus(s.getInputStream());
                if (line == null || !line.contains("200")) return new IpResult(false, "", "PROXY_GAGAL");
                s = ((javax.net.ssl.SSLSocketFactory) javax.net.ssl.SSLSocketFactory.getDefault()).createSocket(s, "api.ipify.org", 443, true);
            }
            s.setSoTimeout(12000);
            OutputStream o = s.getOutputStream();
            o.write("GET / HTTP/1.1\r\nHost: api.ipify.org\r\nConnection: close\r\nUser-Agent: joglo/1\r\n\r\n".getBytes(StandardCharsets.UTF_8));
            o.flush();
            InputStream in = s.getInputStream();
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
            s.close();
            String all = b.toString("UTF-8");
            int i = all.indexOf("\r\n\r\n");
            String body = i >= 0 ? all.substring(i + 4).trim() : all.trim();
            if (body.matches("[0-9a-fA-F.:]+")) return new IpResult(true, body, "");
            return new IpResult(false, "", "FORMAT_ANE");
        } catch (java.net.SocketTimeoutException e) {
            return new IpResult(false, "", "TIMEOUT");
        } catch (java.net.ConnectException e) {
            return new IpResult(false, "", "CONNECTION_FAILED");
        } catch (Exception e) {
            return new IpResult(false, "", "GAGAL");
        }
    }

    private static String readStatus(InputStream in) throws IOException {
        StringBuilder sb = new StringBuilder();
        int c, n = 0;
        while ((c = in.read()) >= 0 && n++ < 4000) {
            if (c == '\n') break;
            if (c != '\r') sb.append((char) c);
        }
        return sb.toString();
    }
}
