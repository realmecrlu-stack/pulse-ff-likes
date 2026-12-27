package com.proxyforge.mobile;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.IBinder;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

public final class ProxyService extends Service {
    public static final int PORT = 8888;
    private static final String CHANNEL = "proxyforge_server";
    public static volatile boolean active = false;
    public static volatile String lastHost = "(nenhum)";
    public static volatile String lastError = "";
    public static volatile int lastLatencyMs = 0;
    public static final AtomicInteger connections = new AtomicInteger();
    public static final AtomicLong total = new AtomicLong();
    public static final AtomicLong downloadBytes = new AtomicLong();
    public static final AtomicLong uploadBytes = new AtomicLong();

    private ExecutorService workers;
    private ServerSocket server;
    private volatile boolean alive;
    private SharedPreferences config;

    @Override public void onCreate() {
        super.onCreate();
        config = getSharedPreferences("proxyforge", MODE_PRIVATE);
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(new NotificationChannel(
                CHANNEL, "Servidor Proxy local", NotificationManager.IMPORTANCE_LOW));
        }
        Notification notification = new Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_upload_done)
            .setContentTitle("PROXY FORGE")
            .setContentText("Proxy local 127.0.0.1:" + PORT + " em funcionamento")
            .setOngoing(true).build();
        startForeground(42, notification);
        workers = Executors.newCachedThreadPool();
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (alive) return START_STICKY;
        alive = true;
        workers.execute(this::serveConnections);
        return START_STICKY;
    }

    private void serveConnections() {
        try {
            ServerSocket local = new ServerSocket();
            local.setReuseAddress(true);
            local.bind(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), PORT), 32);
            server = local;
            active = true;
            lastError = "";
            while (alive) {
                try {
                    Socket client = local.accept();
                    client.setSoTimeout(120000);
                    workers.execute(() -> handle(client));
                } catch (IOException ex) {
                    if (alive) lastError = "Aceitar conexão: " + shortError(ex);
                }
            }
        } catch (IOException ex) {
            lastError = "Porta " + PORT + ": " + shortError(ex);
        } finally {
            active = false;
            alive = false;
            try { if (server != null) server.close(); } catch (IOException ignored) {}
        }
    }

    private static String shortError(Exception e) {
        String message = e.getMessage();
        return message == null ? e.getClass().getSimpleName() : message;
    }

    private static String nextLine(BufferedInputStream input) throws IOException {
        byte[] data = new byte[8192];
        int n = 0;
        while (n < data.length) {
            int b = input.read();
            if (b == -1) return n == 0 ? null : new String(data, 0, n, StandardCharsets.ISO_8859_1);
            if (b == '\n') {
                int len = (n > 0 && data[n-1] == '\r') ? n-1 : n;
                return new String(data, 0, len, StandardCharsets.ISO_8859_1);
            }
            data[n++] = (byte)b;
        }
        throw new IOException("Cabeçalho HTTP muito longo");
    }

    private static final class Destination {
        String host;
        int port;
        String requestTarget;
    }

    private static Destination parseDestination(String method, String target, List<String> headers)
        throws Exception {
        Destination d = new Destination();
        if ("CONNECT".equalsIgnoreCase(method)) {
            // CONNECT usa host:port; no caso IPv6 o host pode aparecer entre colchetes.
            String host;
            String portText;
            if (target.startsWith("[")) {
                int close = target.indexOf(']');
                if (close < 0 || close + 2 > target.length() || target.charAt(close+1) != ':')
                    throw new IOException("Destino CONNECT inválido");
                host = target.substring(1, close);
                portText = target.substring(close + 2);
            } else {
                int split = target.lastIndexOf(':');
                if (split < 1) throw new IOException("Destino CONNECT sem porta");
                host = target.substring(0, split);
                portText = target.substring(split+1);
            }
            d.host = host;
            d.port = Integer.parseInt(portText);
            d.requestTarget = target;
        } else {
            URI url = new URI(target);
            if (url.getHost() == null || url.getScheme() == null)
                throw new IOException("HTTP precisa usar URL absoluta");
            if (!"http".equalsIgnoreCase(url.getScheme()))
                throw new IOException("HTTPS exige CONNECT");
            d.host = url.getHost();
            d.port = url.getPort() > 0 ? url.getPort() : 80;
            d.requestTarget = url.getRawPath() == null || url.getRawPath().isEmpty()
                ? "/" : url.getRawPath();
            if (url.getRawQuery() != null) d.requestTarget += "?" + url.getRawQuery();
        }
        if (d.host.length() < 1 || d.host.length() > 253 || d.host.contains(" ") ||
            d.host.contains("/") || d.host.contains("\\") || d.port < 1 || d.port > 65535)
            throw new IOException("Destino inválido");
        return d;
    }

    private boolean blocked(String host) {
        String value = config.getString("blocked", "").toLowerCase(Locale.ROOT);
        String needle = host.toLowerCase(Locale.ROOT);
        for (String raw : value.split(",")) {
            String s = raw.trim();
            if (!s.isEmpty() && (needle.equals(s) || needle.endsWith("." + s))) return true;
        }
        return false;
    }

    private static void reply(OutputStream output, String status) {
        try {
            byte[] bytes = ("HTTP/1.1 " + status +
                "\r\nConnection: close\r\nContent-Length: 0\r\n\r\n")
                .getBytes(StandardCharsets.ISO_8859_1);
            output.write(bytes);
            output.flush();
        } catch (IOException ignored) {}
    }

    private void handle(Socket incoming) {
        connections.incrementAndGet();
        total.incrementAndGet();
        try (Socket client = incoming) {
            BufferedInputStream clientIn = new BufferedInputStream(client.getInputStream(), 32768);
            OutputStream clientOut = new BufferedOutputStream(client.getOutputStream());
            String request = nextLine(clientIn);
            if (request == null) return;
            String[] parts = request.split(" ", 3);
            if (parts.length != 3) {
                reply(clientOut, "400 Bad Request");
                return;
            }
            List<String> headers = new ArrayList<>();
            String header;
            while ((header = nextLine(clientIn)) != null && !header.isEmpty()) {
                if (headers.size() > 128) throw new IOException("Cabeçalhos em excesso");
                headers.add(header);
            }
            if (header == null) throw new IOException("Fim de cabeçalho inesperado");
            Destination d = parseDestination(parts[0], parts[1], headers);
            lastHost = d.host + ":" + d.port;
            if (blocked(d.host)) {
                reply(clientOut, "403 Forbidden");
                return;
            }

            long start = System.nanoTime();
            try (Socket remote = new Socket()) {
                remote.connect(new InetSocketAddress(d.host, d.port), 8000);
                remote.setSoTimeout(120000);
                lastLatencyMs = (int)((System.nanoTime() - start)/1000000L);
                OutputStream remoteOut = new BufferedOutputStream(remote.getOutputStream());

                if ("CONNECT".equalsIgnoreCase(parts[0])) {
                    clientOut.write("HTTP/1.1 200 Connection Established\r\n\r\n"
                        .getBytes(StandardCharsets.ISO_8859_1));
                    clientOut.flush();
                } else {
                    remoteOut.write((parts[0] + " " + d.requestTarget + " " + parts[2] + "\r\n")
                        .getBytes(StandardCharsets.ISO_8859_1));
                    boolean hostHeader = false;
                    for (String h : headers) {
                        String lower = h.toLowerCase(Locale.ROOT);
                        if (lower.startsWith("host:")) hostHeader = true;
                        if (lower.startsWith("proxy-connection:") ||
                            lower.startsWith("connection:")) continue;
                        remoteOut.write((h+"\r\n").getBytes(StandardCharsets.ISO_8859_1));
                    }
                    if (!hostHeader) {
                        remoteOut.write(("Host: " + d.host +
                            (d.port == 80 ? "" : ":"+d.port) + "\r\n")
                            .getBytes(StandardCharsets.ISO_8859_1));
                    }
                    remoteOut.write("Connection: close\r\n\r\n"
                        .getBytes(StandardCharsets.ISO_8859_1));
                    remoteOut.flush();
                }

                // Relay binário. HTTPS é transportado sem descriptografar conteúdo.
                workers.execute(() -> copyBytes(clientIn, remoteOut, remote, uploadBytes));
                copyBytes(remote.getInputStream(), clientOut, client, downloadBytes);
            }
        } catch (Exception ex) {
            lastError = shortError(ex);
        } finally {
            connections.decrementAndGet();
        }
    }

    private static void copyBytes(InputStream input, OutputStream output,
                                  Socket destination, AtomicLong counter) {
        byte[] buffer = new byte[16384];
        try {
            int count;
            while ((count = input.read(buffer)) >= 0) {
                if (count == 0) continue;
                output.write(buffer, 0, count);
                output.flush();
                counter.addAndGet(count);
            }
        } catch (IOException ignored) {
        } finally {
            try { destination.shutdownOutput(); } catch (Exception ignored) {}
        }
    }

    @Override public void onDestroy() {
        alive = false;
        active = false;
        try { if (server != null) server.close(); } catch (IOException ignored) {}
        if (workers != null) workers.shutdownNow();
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}
