package com.zeyn.pixelbattle;

import android.content.Context;
import android.net.DhcpInfo;
import android.net.wifi.WifiManager;

import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

final class Net {
    static final int DISC_PORT = 48555;
    static final int T_HELLO = 1, T_INPUT = 2, T_START = 10, T_SNAP = 11;

    static final class Msg {
        final int type;
        final byte[] data;

        Msg(int type, byte[] data) {
            this.type = type;
            this.data = data;
        }
    }

    static final class Room {
        String name, ip;
        int port;
        long seen;
    }

    final ConcurrentLinkedQueue<Msg> inbox = new ConcurrentLinkedQueue<>();
    final ConcurrentHashMap<String, Room> rooms = new ConcurrentHashMap<>();
    volatile boolean connected;
    volatile boolean closed;
    volatile String error = "";
    volatile int hostPort;

    private final Context ctx;
    private ServerSocket server;
    private Socket sock;
    private DataOutputStream out;
    private DataInputStream in;
    private DatagramSocket listen;
    private DatagramSocket bcast;
    private WifiManager.MulticastLock lock;

    Net(Context c) {
        ctx = c.getApplicationContext();
    }

    // ---------- helpers ----------

    private WifiManager wifi() {
        return (WifiManager) ctx.getSystemService(Context.WIFI_SERVICE);
    }

    String localIp() {
        try {
            DhcpInfo di = wifi().getDhcpInfo();
            int ip = di.ipAddress;
            if (ip == 0) return "?";
            return (ip & 0xff) + "." + ((ip >> 8) & 0xff) + "." + ((ip >> 16) & 0xff) + "." + ((ip >> 24) & 0xff);
        } catch (Exception e) {
            return "?";
        }
    }

    private InetAddress directedBroadcast() {
        try {
            DhcpInfo di = wifi().getDhcpInfo();
            if (di == null || di.ipAddress == 0 || di.netmask == 0) return null;
            int bc = (di.ipAddress & di.netmask) | ~di.netmask;
            return InetAddress.getByAddress(new byte[]{(byte) bc, (byte) (bc >> 8), (byte) (bc >> 16), (byte) (bc >> 24)});
        } catch (Exception e) {
            return null;
        }
    }

    private void acquireLock() {
        try {
            lock = wifi().createMulticastLock("pixelbattle");
            lock.setReferenceCounted(false);
            lock.acquire();
        } catch (Exception ignored) {
        }
    }

    // ---------- host ----------

    void startHost(final String name) {
        closed = false;
        acquireLock();
        try {
            server = new ServerSocket(0);
            hostPort = server.getLocalPort();
        } catch (IOException e) {
            error = "Не удалось открыть порт";
            return;
        }
        new Thread(() -> {
            try {
                Socket s = server.accept();
                setup(s);
            } catch (IOException e) {
                if (!closed) error = "Ошибка подключения";
            }
        }).start();
        new Thread(() -> {
            try {
                bcast = new DatagramSocket();
                bcast.setBroadcast(true);
                byte[] msg = ("PB1;" + name + ";" + hostPort).getBytes(StandardCharsets.UTF_8);
                while (!closed && !connected) {
                    try {
                        bcast.send(new DatagramPacket(msg, msg.length,
                                InetAddress.getByName("255.255.255.255"), DISC_PORT));
                    } catch (Exception ignored) {
                    }
                    InetAddress d = directedBroadcast();
                    if (d != null) {
                        try {
                            bcast.send(new DatagramPacket(msg, msg.length, d, DISC_PORT));
                        } catch (Exception ignored) {
                        }
                    }
                    Thread.sleep(700);
                }
            } catch (Exception ignored) {
            } finally {
                if (bcast != null) bcast.close();
            }
        }).start();
    }

    // ---------- client ----------

    void startSearch() {
        closed = false;
        acquireLock();
        new Thread(() -> {
            try {
                listen = new DatagramSocket(null);
                listen.setReuseAddress(true);
                listen.bind(new InetSocketAddress(DISC_PORT));
                listen.setSoTimeout(500);
                byte[] buf = new byte[256];
                while (!closed) {
                    try {
                        DatagramPacket p = new DatagramPacket(buf, buf.length);
                        listen.receive(p);
                        String s = new String(p.getData(), 0, p.getLength(), StandardCharsets.UTF_8);
                        String[] parts = s.split(";");
                        if (parts.length == 3 && parts[0].equals("PB1")) {
                            Room r = new Room();
                            r.name = parts[1];
                            r.ip = p.getAddress().getHostAddress();
                            r.port = Integer.parseInt(parts[2]);
                            r.seen = System.currentTimeMillis();
                            rooms.put(r.ip + ":" + r.port, r);
                        }
                    } catch (java.net.SocketTimeoutException ignored) {
                    }
                }
            } catch (Exception e) {
                if (!closed) error = "Не удалось искать игры по Wi-Fi";
            } finally {
                if (listen != null) listen.close();
            }
        }).start();
    }

    void connect(final String ip, final int port) {
        new Thread(() -> {
            try {
                Socket s = new Socket();
                s.connect(new InetSocketAddress(ip, port), 4000);
                setup(s);
            } catch (IOException e) {
                error = "Не удалось подключиться";
            }
        }).start();
    }

    // ---------- common ----------

    private void setup(Socket s) throws IOException {
        s.setTcpNoDelay(true);
        sock = s;
        out = new DataOutputStream(new BufferedOutputStream(s.getOutputStream()));
        in = new DataInputStream(s.getInputStream());
        connected = true;
        new Thread(() -> {
            try {
                while (!closed) {
                    int type = in.readUnsignedByte();
                    int len = in.readInt();
                    if (len < 0 || len > 1_000_000) break;
                    byte[] d = new byte[len];
                    in.readFully(d);
                    inbox.add(new Msg(type, d));
                }
            } catch (IOException ignored) {
            }
            if (!closed) {
                connected = false;
                error = "Соединение потеряно";
            }
        }).start();
    }

    synchronized void send(int type, byte[] data) {
        if (!connected || out == null) return;
        try {
            out.writeByte(type);
            out.writeInt(data.length);
            out.write(data);
            out.flush();
        } catch (IOException e) {
            connected = false;
            error = "Соединение потеряно";
        }
    }

    void stop() {
        closed = true;
        connected = false;
        try {
            if (sock != null) sock.close();
        } catch (IOException ignored) {
        }
        try {
            if (server != null) server.close();
        } catch (IOException ignored) {
        }
        if (listen != null) listen.close();
        if (bcast != null) bcast.close();
        try {
            if (lock != null && lock.isHeld()) lock.release();
        } catch (Exception ignored) {
        }
        inbox.clear();
        rooms.clear();
    }
}
