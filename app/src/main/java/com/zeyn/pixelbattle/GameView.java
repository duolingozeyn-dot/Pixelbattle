package com.zeyn.pixelbattle;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Random;

final class GameView extends SurfaceView implements SurfaceHolder.Callback, Runnable {

    static final int SC_MENU = 0, SC_SELECT = 1, SC_HOST_WAIT = 2, SC_SEARCH = 3, SC_JOINING = 4, SC_GAME = 5;
    static final int M_TRAIN = 0, M_HOST = 1, M_JOIN = 2;
    static final int A_TRAIN = 1, A_HOST = 2, A_JOIN = 3, A_NEXT = 4, A_BACK = 5, A_MENU = 6, A_XMAS = 7,
            A_HERO = 100, A_ROOM = 200;
    static final int[] BITS = {Sim.IN_JUMP, Sim.IN_ATK, Sim.IN_SKILL, Sim.IN_DIG, Sim.IN_PLACE};
    static final String[] PAD_LABELS = {"ПРЫЖОК", "УДАР", "СПОСОБ", "КОПАТЬ", "БЛОК"};

    static final class Btn {
        final RectF r = new RectF();
        String label = "";
        int id;
        boolean on;
    }

    final Object lock = new Object();
    final Context ctx;
    Thread thread;
    volatile boolean running;
    int sw = 1, sh = 1;

    int screen = SC_MENU, mode;
    int selHero = 0;
    boolean xmas;
    String message = "";
    String hostIp = "";
    boolean helloSent;
    Net net;
    Sim sim;
    int localIdx;

    float acc, sendT, anim, shake, camX, camY, tile = 60f;
    int tick, remoteInput;

    static final class Part {
        float x, y, vx, vy, life, max, size, grav;
        int color;
    }

    final ArrayList<Part> parts = new ArrayList<>();
    final ArrayList<Btn> uis = new ArrayList<>();
    final ArrayList<Net.Room> roomList = new ArrayList<>();
    final Btn[] pad = new Btn[5];
    int padMask;
    // virtual joystick + drag-to-aim state
    int joyId = -1;
    float joyCx, joyCy, joyKx, joyKy, joyDx, joyDy, joyR;
    final int[] cap = {-1, -1, -1, -1, -1};
    final float[] capX = new float[5], capY = new float[5];
    boolean aimOn;
    float aimLocal;
    final Paint T = new Paint();
    final Random rnd = new Random();

    GameView(Context c) {
        super(c);
        ctx = c;
        xmas = c.getSharedPreferences("pb", 0).getBoolean("xmas", false);
        getHolder().addCallback(this);
        T.setAntiAlias(false);
        T.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
        for (int i = 0; i < pad.length; i++) {
            pad[i] = new Btn();
            pad[i].label = PAD_LABELS[i];
        }
        setFocusable(true);
    }

    // ---------- lifecycle ----------

    @Override
    public void surfaceCreated(SurfaceHolder holder) {
        running = true;
        thread = new Thread(this);
        thread.start();
    }

    @Override
    public void surfaceChanged(SurfaceHolder holder, int format, int w, int h) {
        synchronized (lock) {
            sw = Math.max(1, w);
            sh = Math.max(1, h);
            layoutPad();
        }
    }

    @Override
    public void surfaceDestroyed(SurfaceHolder holder) {
        running = false;
        try {
            if (thread != null) thread.join(500);
        } catch (InterruptedException ignored) {
        }
    }

    void shutdown() {
        synchronized (lock) {
            closeNet();
        }
    }

    boolean onBack() {
        synchronized (lock) {
            if (screen == SC_MENU) return false;
            if (screen == SC_SELECT) {
                screen = SC_MENU;
            } else {
                closeNet();
                sim = null;
                screen = SC_MENU;
            }
            return true;
        }
    }

    private void closeNet() {
        if (net != null) {
            net.stop();
            net = null;
        }
        helloSent = false;
    }

    private void fail(String msg) {
        message = msg;
        closeNet();
        sim = null;
        screen = SC_MENU;
    }

    private void layoutPad() {
        float b = sh * 0.17f, m = sh * 0.04f, a = b * 1.4f;
        pad[1].r.set(sw - m - a, sh - m - a, sw - m, sh - m);
        float sx = sw - m - a - b * 1.15f;
        pad[2].r.set(sx, sh - m - b, sx + b, sh - m);
        float jy = sh - m - a - b * 1.1f;
        pad[0].r.set(sw - m - b, jy, sw - m, jy + b);
        pad[3].r.set(sw - m - b * 2.15f, jy, sw - m - b * 1.15f, jy + b);
        pad[4].r.set(sw - m - b * 3.3f, jy, sw - m - b * 2.3f, jy + b);
        joyR = sh * 0.13f;
        joyDx = m + joyR * 1.4f;
        joyDy = sh - m - joyR * 1.4f;
    }

    private void resetTouch() {
        joyId = -1;
        for (int i = 0; i < cap.length; i++) cap[i] = -1;
        padMask = 0;
        aimOn = false;
        joyKx = joyDx;
        joyKy = joyDy;
    }

    // ---------- main loop ----------

    @Override
    public void run() {
        long last = System.nanoTime();
        while (running) {
            long now = System.nanoTime();
            float dt = Math.min(0.1f, (now - last) / 1e9f);
            last = now;
            Canvas c = null;
            try {
                c = getHolder().lockCanvas();
                if (c != null) {
                    synchronized (lock) {
                        update(dt);
                        renderFrame(c);
                    }
                }
            } catch (Exception e) {
                synchronized (lock) {
                    message = "Ошибка: " + e;
                    closeNet();
                    sim = null;
                    screen = SC_MENU;
                }
            } finally {
                if (c != null) {
                    try {
                        getHolder().unlockCanvasAndPost(c);
                    } catch (Exception ignored) {
                    }
                }
            }
            try {
                Thread.sleep(3);
            } catch (InterruptedException ignored) {
            }
        }
    }

    // ---------- update ----------

    private void update(float dt) {
        anim += dt;
        shake = Math.max(0, shake - dt * 2f);
        if (net != null && !net.error.isEmpty() && screen != SC_GAME) {
            fail(net.error);
            return;
        }
        switch (screen) {
            case SC_SEARCH:
                if (net != null) {
                    long now = System.currentTimeMillis();
                    net.rooms.values().removeIf(r -> now - r.seen > 3500);
                }
                break;
            case SC_HOST_WAIT:
                if (net != null && net.connected) {
                    Net.Msg m;
                    while ((m = net.inbox.poll()) != null) {
                        if (m.type == Net.T_HELLO && m.data.length >= 1) {
                            startHostMatch(Math.max(0, Math.min(Hero.ALL.length - 1, m.data[0])));
                            break;
                        }
                    }
                }
                break;
            case SC_JOINING:
                if (net != null && net.connected) {
                    if (!helloSent) {
                        net.send(Net.T_HELLO, new byte[]{(byte) selHero});
                        helloSent = true;
                    }
                    Net.Msg m;
                    while ((m = net.inbox.poll()) != null) {
                        if (m.type == Net.T_START && m.data.length >= 6) {
                            ByteBuffer bb = ByteBuffer.wrap(m.data);
                            int hh = bb.get(), ch = bb.get(), seed = bb.getInt();
                            boolean xm = m.data.length >= 7 && m.data[6] == 1;
                            sim = new Sim(seed, hh, ch, xm);
                            localIdx = 1;
                            resetMatch();
                            screen = SC_GAME;
                            break;
                        }
                    }
                }
                break;
            case SC_GAME:
                if (sim == null) {
                    screen = SC_MENU;
                    break;
                }
                if (mode == M_JOIN) updateClient(dt);
                else updateHost(dt);
                updateParticles(dt);
                updateCamera(dt, false);
                break;
            default:
                break;
        }
    }

    private void startHostMatch(int clientHero) {
        int seed = rnd.nextInt();
        sim = new Sim(seed, selHero, clientHero, xmas);
        localIdx = 0;
        ByteBuffer bb = ByteBuffer.allocate(7);
        bb.put((byte) selHero).put((byte) clientHero).putInt(seed).put((byte) (xmas ? 1 : 0));
        net.send(Net.T_START, bb.array());
        resetMatch();
        screen = SC_GAME;
    }

    private void resetMatch() {
        acc = 0;
        tick = 0;
        remoteInput = 0;
        sendT = 0;
        parts.clear();
        resetTouch();
        for (Sim.Fighter p : sim.f) {
            p.rx = p.x;
            p.ry = p.y;
        }
        tile = sh / 13f;
        updateCamera(0, true);
    }

    private int localInput() {
        return padMask;
    }

    private void updateHost(float dt) {
        if (mode == M_HOST && net != null) {
            Net.Msg m;
            while ((m = net.inbox.poll()) != null) {
                if (m.type == Net.T_INPUT && m.data.length >= 4) {
                    remoteInput = java.nio.ByteBuffer.wrap(m.data).getInt();
                }
            }
            if (!net.connected && sim.state == 0) {
                fail("Соперник вышел");
                return;
            }
        }
        acc += dt;
        int guard = 0;
        while (acc >= Sim.DT && guard++ < 6) {
            int in0 = localInput();
            int in1 = mode == M_TRAIN ? Ai.input(sim, 1) : remoteInput;
            sim.step(in0, in1);
            tick++;
            if (mode == M_HOST) {
                if ((tick & 1) == 0) {
                    try {
                        net.send(Net.T_SNAP, Snap.write(sim));
                    } catch (IOException ignored) {
                    }
                    flushEvents();
                }
            } else {
                flushEvents();
            }
            acc -= Sim.DT;
        }
        if (acc > 0.2f) acc = 0;
        for (Sim.Fighter p : sim.f) {
            p.rx = p.x;
            p.ry = p.y;
        }
    }

    private void flushEvents() {
        for (float[] ev : sim.events) addEvent(ev);
        sim.events.clear();
        sim.tileChanges.clear();
    }

    private void updateClient(float dt) {
        if (net == null || (!net.connected && sim.state == 0)) {
            fail("Соединение потеряно");
            return;
        }
        Net.Msg m;
        while ((m = net.inbox.poll()) != null) {
            if (m.type == Net.T_SNAP) {
                try {
                    for (float[] ev : Snap.read(sim, m.data)) addEvent(ev);
                } catch (IOException ignored) {
                }
            }
        }
        sendT += dt;
        if (sendT >= 0.033f) {
            sendT = 0;
            int in = localInput();
            net.send(Net.T_INPUT, new byte[]{(byte) (in >> 24), (byte) (in >> 16), (byte) (in >> 8), (byte) in});
        }
        float k = Math.min(1f, 25f * dt);
        for (Sim.Fighter p : sim.f) {
            if (Math.abs(p.x - p.rx) > 3f || Math.abs(p.y - p.ry) > 3f) {
                p.rx = p.x;
                p.ry = p.y;
            } else {
                p.rx += (p.x - p.rx) * k;
                p.ry += (p.y - p.ry) * k;
            }
            if (Math.abs(p.vx) > 0.5f) p.anim += dt * Math.abs(p.vx) * 0.45f;
        }
    }

    private void updateCamera(float dt, boolean snap) {
        tile = sh / 13f;
        float viewW = sw / tile, viewH = sh / tile;
        Sim.Fighter me = sim.f[localIdx];
        float tx = me.rx - viewW / 2f;
        float ty = me.ry - viewH * 0.6f;
        tx = Math.max(0, Math.min(World.W - viewW, tx));
        ty = Math.max(0, Math.min(World.H - viewH, ty));
        if (snap) {
            camX = tx;
            camY = ty;
        } else {
            float k = Math.min(1f, 8f * dt);
            camX += (tx - camX) * k;
            camY += (ty - camY) * k;
        }
    }

    // ---------- particles ----------

    private void burst(float x, float y, int n, int c1, int c2, float speed, float life, float size, float grav) {
        for (int i = 0; i < n; i++) {
            double a = rnd.nextDouble() * Math.PI * 2;
            float sp = speed * (0.3f + rnd.nextFloat() * 0.7f);
            float l = life * (0.6f + rnd.nextFloat() * 0.6f);
            Part q = new Part();
            q.x = x;
            q.y = y;
            q.vx = (float) Math.cos(a) * sp;
            q.vy = (float) Math.sin(a) * sp;
            q.life = l;
            q.max = l;
            q.color = rnd.nextBoolean() ? c1 : c2;
            q.size = size;
            q.grav = grav;
            parts.add(q);
        }
        if (parts.size() > 600) parts.subList(0, parts.size() - 600).clear();
    }

    private int tileColor(int t) {
        switch (t) {
            case World.DIRT: return 0xFF8B5A2B;
            case World.STONE: return 0xFF7D7D85;
            case World.WOOD: return 0xFFC8924F;
            default: return 0xFF555555;
        }
    }

    private void addEvent(float[] ev) {
        int t = (int) ev[0];
        float x = ev[1], y = ev[2], ex = ev[3];
        switch (t) {
            case Sim.EV_EXPLOSION:
                burst(x, y, 30, 0xFFFF8A1A, 0xFFFFE066, 9f, 0.6f, 0.22f, 2f);
                burst(x, y, 12, 0xFF555555, 0xFF888888, 5f, 0.8f, 0.2f, -1f);
                shake = Math.min(0.6f, shake + 0.35f);
                break;
            case Sim.EV_HIT:
                burst(x, y, 8, 0xFFE03030, 0xFFFFFFFF, 6f, 0.4f, 0.14f, 8f);
                break;
            case Sim.EV_SLASH:
                for (int i = 0; i < 8; i++) {
                    float fx = x + ex * (i / 8f - 0.4f);
                    Part q = new Part();
                    q.x = fx;
                    q.y = y - 0.4f + (float) Math.sin(i * 0.5) * 0.4f;
                    q.life = 0.15f;
                    q.max = 0.15f;
                    q.color = 0xFFFFFFFF;
                    q.size = 0.18f;
                    parts.add(q);
                }
                break;
            case Sim.EV_DEATH:
                burst(x, y, 36, 0xFFE03030, 0xFFFFD0A0, 10f, 0.9f, 0.2f, 10f);
                shake = Math.min(0.6f, shake + 0.3f);
                break;
            case Sim.EV_HEAL:
                burst(x, y, 14, 0xFF55DD66, 0xFFB5FFB8, 3f, 0.8f, 0.16f, -4f);
                break;
            case Sim.EV_TELE:
                burst(x, y, 16, 0xFF9B4DFF, 0xFFE0C0FF, 5f, 0.5f, 0.16f, 0f);
                break;
            case Sim.EV_SHIELD:
                burst(x, y, 12, 0xFF4DA6FF, 0xFFFFFFFF, 4f, 0.4f, 0.14f, 0f);
                break;
            case Sim.EV_BREAK:
                burst(x, y, 6, tileColor((int) ex), 0xFF444444, 4f, 0.5f, 0.14f, 12f);
                break;
            case Sim.EV_SPARK:
                burst(x, y, 4, 0xFFFFE066, 0xFFAAAAAA, 3f, 0.25f, 0.1f, 4f);
                break;
            case Sim.EV_PLACE:
                burst(x, y, 4, 0xFFC8924F, 0xFFDDAA66, 2f, 0.3f, 0.12f, 6f);
                break;
            case Sim.EV_GIFT: {
                int g1 = ex < 0.5f ? 0xFFE53935 : (ex < 1.5f ? 0xFF2EAD55 : 0xFFF2B01E);
                burst(x, y, 22, g1, 0xFFFFFFFF, 6f, 0.7f, 0.16f, 3f);
                break;
            }
            case Sim.EV_FROST:
                burst(x, y, 40, 0xFF9BE3FF, 0xFFFFFFFF, ex * 2.4f, 0.6f, 0.18f, 0f);
                break;
            default:
                break;
        }
    }

    private void updateParticles(float dt) {
        for (int i = parts.size() - 1; i >= 0; i--) {
            Part p = parts.get(i);
            p.life -= dt;
            if (p.life <= 0) {
                parts.remove(i);
                continue;
            }
            p.vy += p.grav * dt;
            p.x += p.vx * dt;
            p.y += p.vy * dt;
        }
    }

    // ---------- input ----------

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        synchronized (lock) {
            int action = e.getActionMasked();
            boolean down = action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN;
            if (screen == SC_GAME) gameTouch(e);
            if (down) {
                int i = e.getActionIndex();
                tap(e.getX(i), e.getY(i));
            }
        }
        return true;
    }

    private void gameTouch(MotionEvent e) {
        int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_CANCEL) {
            resetTouch();
            return;
        }
        int ai = e.getActionIndex();
        boolean up = action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_POINTER_UP;
        int upId = up ? e.getPointerId(ai) : -2;
        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN) {
            int id = e.getPointerId(ai);
            float x = e.getX(ai), y = e.getY(ai);
            boolean hit = false;
            for (int b = 1; b < 5; b++) {
                if (cap[b] < 0 && pad[b].r.contains(x, y)) {
                    cap[b] = id;
                    capX[b] = x;
                    capY[b] = y;
                    hit = true;
                    break;
                }
            }
            if (!hit && joyId < 0 && x < sw * 0.45f && y > sh * 0.2f && !pad[0].r.contains(x, y)) {
                joyId = id;
                joyCx = x;
                joyCy = y;
                joyKx = x;
                joyKy = y;
            }
        }
        if (up) {
            for (int b = 1; b < 5; b++) if (cap[b] == upId) cap[b] = -1;
            if (joyId == upId) {
                joyId = -1;
                joyKx = joyDx;
                joyKy = joyDy;
            }
        }
        int mask = 0;
        for (int i = 0; i < e.getPointerCount(); i++) {
            int id = e.getPointerId(i);
            if (id == upId) continue;
            float x = e.getX(i), y = e.getY(i);
            boolean used = false;
            if (id == joyId) {
                used = true;
                float dx = x - joyCx, dy = y - joyCy;
                float dist = (float) Math.sqrt(dx * dx + dy * dy);
                if (dist > joyR) {
                    float over = (dist - joyR) / dist;
                    joyCx += dx * over;
                    joyCy += dy * over;
                    dx = x - joyCx;
                    dy = y - joyCy;
                    dist = joyR;
                }
                joyKx = joyCx + dx;
                joyKy = joyCy + dy;
                if (dx / joyR > 0.28f) mask |= Sim.IN_R;
                else if (dx / joyR < -0.28f) mask |= Sim.IN_L;
                if (dy / joyR < -0.5f) mask |= Sim.IN_JUMP;
            }
            for (int b = 1; b < 5; b++) {
                if (cap[b] == id) {
                    used = true;
                    capX[b] = x;
                    capY[b] = y;
                }
            }
            if (!used && pad[0].r.contains(x, y)) mask |= Sim.IN_JUMP;
        }
        boolean aim = false;
        float ang = 0;
        for (int b = 1; b < 5; b++) {
            if (cap[b] < 0) continue;
            mask |= BITS[b];
            if (aim) continue;
            float dx = capX[b] - pad[b].r.centerX(), dy = capY[b] - pad[b].r.centerY();
            if (Math.sqrt(dx * dx + dy * dy) > pad[b].r.width() * 0.3f) {
                aim = true;
                ang = (float) Math.atan2(dy, dx);
            }
        }
        aimOn = aim;
        if (aim) {
            float tau = (float) (Math.PI * 2);
            float n = ang < 0 ? ang + tau : ang;
            int q = Math.round(n / tau * 256f) & 255;
            aimLocal = q * tau / 256f;
            mask |= Sim.IN_AIM | (q << 10);
        }
        padMask = mask;
    }

    private void tap(float x, float y) {
        for (Btn b : new ArrayList<>(uis)) {
            if (b.r.contains(x, y)) {
                act(b.id);
                return;
            }
        }
    }

    private void act(int id) {
        if (id >= A_ROOM) {
            int k = id - A_ROOM;
            if (k < roomList.size() && net != null) {
                Net.Room r = roomList.get(k);
                helloSent = false;
                net.connect(r.ip, r.port);
                screen = SC_JOINING;
            }
            return;
        }
        if (id >= A_HERO) {
            selHero = id - A_HERO;
            return;
        }
        message = "";
        switch (id) {
            case A_TRAIN:
                mode = M_TRAIN;
                screen = SC_SELECT;
                break;
            case A_HOST:
                mode = M_HOST;
                screen = SC_SELECT;
                break;
            case A_JOIN:
                mode = M_JOIN;
                screen = SC_SELECT;
                break;
            case A_XMAS:
                xmas = !xmas;
                ctx.getSharedPreferences("pb", 0).edit().putBoolean("xmas", xmas).apply();
                break;
            case A_NEXT:
                next();
                break;
            case A_BACK:
                onBack();
                break;
            case A_MENU:
                closeNet();
                sim = null;
                screen = SC_MENU;
                break;
            default:
                break;
        }
    }

    private void next() {
        if (mode == M_TRAIN) {
            sim = new Sim(rnd.nextInt(), selHero, rnd.nextInt(Hero.ALL.length), xmas);
            localIdx = 0;
            resetMatch();
            screen = SC_GAME;
        } else if (mode == M_HOST) {
            closeNet();
            net = new Net(ctx);
            net.startHost(android.os.Build.MODEL);
            hostIp = net.localIp();
            screen = SC_HOST_WAIT;
        } else {
            closeNet();
            net = new Net(ctx);
            net.startSearch();
            screen = SC_SEARCH;
        }
    }

    // ---------- drawing helpers ----------

    private void text(Canvas c, String s, float x, float y, float size, int color, Paint.Align al, boolean shadow) {
        T.setTextSize(size);
        T.setTextAlign(al);
        if (shadow) {
            T.setColor(0xCC000000);
            c.drawText(s, x + size * 0.07f, y + size * 0.07f, T);
        }
        T.setColor(color);
        c.drawText(s, x, y, T);
    }

    /** Draws text scaled down to fit inside maxW. */
    private void fitText(Canvas c, String s, float cx, float cy, float maxW, float size, int color) {
        T.setTextSize(size);
        float w = T.measureText(s);
        if (w > maxW) size *= maxW / w;
        text(c, s, cx, cy + size * 0.35f, size, color, Paint.Align.CENTER, false);
    }

    private void box(Canvas c, RectF r, int fill, int border) {
        Gfx.rect(c, r.left, r.top, r.width(), r.height(), 0xFF101820);
        float t = Math.max(2f, sh * 0.006f);
        Gfx.rect(c, r.left + t, r.top + t, r.width() - 2 * t, r.height() - 2 * t, border);
        Gfx.rect(c, r.left + 2 * t, r.top + 2 * t, r.width() - 4 * t, r.height() - 4 * t, fill);
    }

    private Btn button(Canvas c, String label, float l, float t, float r, float b, int id, boolean sel) {
        Btn bt = new Btn();
        bt.r.set(l, t, r, b);
        bt.label = label;
        bt.id = id;
        uis.add(bt);
        box(c, bt.r, sel ? 0xFFFFC400 : (xmas ? 0xFF1E7A45 : 0xFF3A6FD8),
                sel ? 0xFFFFF2A0 : (xmas ? 0xFFFF6A6A : 0xFF7FA8FF));
        fitText(c, label, (l + r) / 2f, (t + b) / 2f, (r - l) * 0.88f, (b - t) * 0.42f,
                sel ? 0xFF2A1A00 : 0xFFFFFFFF);
        return bt;
    }

    private ArrayList<String> wrap(String s, float size, float maxW) {
        ArrayList<String> lines = new ArrayList<>();
        T.setTextSize(size);
        String cur = "";
        for (String w : s.split(" ")) {
            String test = cur.isEmpty() ? w : cur + " " + w;
            if (T.measureText(test) > maxW && !cur.isEmpty()) {
                lines.add(cur);
                cur = w;
            } else {
                cur = test;
            }
        }
        if (!cur.isEmpty()) lines.add(cur);
        return lines;
    }

    private void menuBackdrop(Canvas c) {
        float t = sh / 13f;
        Gfx.background(c, sw, sh, anim * 1.5f, t);
        float gy = sh * 0.9f;
        if (xmas) {
            Gfx.rect(c, 0, gy, sw, sh - gy, 0xFFD6E6F7);
            Gfx.rect(c, 0, gy, sw, t * 0.25f, 0xFFFFFFFF);
            Gfx.snow(c, sw, sh, anim, t);
            Gfx.garland(c, sw, sh, anim);
            return;
        }
        Gfx.rect(c, 0, gy, sw, sh - gy, 0xFF8B5A2B);
        Gfx.rect(c, 0, gy, sw, t * 0.25f, 0xFF4CAF50);
    }

    // ---------- drawing ----------

    private void renderFrame(Canvas c) {
        uis.clear();
        Gfx.xmas = screen == SC_GAME && sim != null ? sim.xmas : xmas;
        switch (screen) {
            case SC_MENU:
                drawMenu(c);
                break;
            case SC_SELECT:
                drawSelect(c);
                break;
            case SC_HOST_WAIT:
                drawWait(c, "Ждём второго игрока" + dots(), "Твой IP: " + hostIp,
                        "На втором планшете нажми «Найти игру». Оба должны быть в одной Wi-Fi сети.");
                break;
            case SC_SEARCH:
                drawSearch(c);
                break;
            case SC_JOINING:
                drawWait(c, "Подключаюсь" + dots(), "", "Ждём, пока хозяин начнёт бой.");
                break;
            case SC_GAME:
                if (sim != null) drawGame(c);
                break;
            default:
                break;
        }
    }

    private String dots() {
        int n = ((int) (anim * 2f)) % 4;
        return "...".substring(0, n);
    }

    private void drawMenu(Canvas c) {
        menuBackdrop(c);
        text(c, "PIXEL BATTLE", sw / 2f, sh * 0.18f, sh * 0.13f, xmas ? 0xFFFF6A6A : 0xFFFFD84D,
                Paint.Align.CENTER, true);
        text(c, xmas ? "С Новым годом! Ёлка-босс, подарки, Дед Мороз" : "арена 1 на 1 по Wi-Fi, "
                        + Hero.ALL.length + " бойцов", sw / 2f, sh * 0.25f, sh * 0.04f, 0xFFFFFFFF,
                Paint.Align.CENTER, true);
        float w = sw * 0.36f, h = sh * 0.085f, x = (sw - w) / 2f, y = sh * 0.30f, gap = sh * 0.105f;
        button(c, "Создать игру", x, y, x + w, y + h, A_HOST, false);
        button(c, "Найти игру", x, y + gap, x + w, y + gap + h, A_JOIN, false);
        button(c, "Тренировка с ботом", x, y + 2 * gap, x + w, y + 2 * gap + h, A_TRAIN, false);
        button(c, xmas ? "Новогодний режим: ВКЛ" : "Новогодний режим: ВЫКЛ", x, y + 3 * gap, x + w,
                y + 3 * gap + h, A_XMAS, xmas);
        if (!message.isEmpty()) {
            text(c, message, sw / 2f, sh * 0.73f, sh * 0.035f, 0xFFFF7A7A, Paint.Align.CENTER, true);
        }
        int n = Hero.ALL.length;
        for (int i = 0; i < n; i++) {
            float cx = sw * (0.08f + 0.84f * i / (n - 1f));
            Gfx.portrait(c, i, cx, sh * 0.92f, sh * 0.17f);
        }
    }

    private void drawSelect(Canvas c) {
        menuBackdrop(c);
        Gfx.rect(c, 0, 0, sw, sh, 0x88101828);
        text(c, "Выбери бойца", sw / 2f, sh * 0.09f, sh * 0.06f, 0xFFFFD84D, Paint.Align.CENTER, true);
        float cw = sw * 0.145f, ch = sh * 0.27f;
        float gx = (sw - 6 * cw) / 7f, top = sh * 0.13f, gapY = sh * 0.03f;
        for (int i = 0; i < Hero.ALL.length; i++) {
            int col = i % 6, row = i / 6;
            float l = gx + col * (cw + gx), t = top + row * (ch + gapY);
            Btn b = new Btn();
            b.r.set(l, t, l + cw, t + ch);
            b.id = A_HERO + i;
            uis.add(b);
            boolean sel = i == selHero;
            box(c, b.r, sel ? 0xFF4A5A2A : 0xFF24324A, sel ? 0xFFFFC400 : 0xFF506080);
            Gfx.portrait(c, i, l + cw / 2f, t + ch * 0.72f, ch * 0.5f);
            fitText(c, Hero.ALL[i].name, l + cw / 2f, t + ch * 0.88f, cw * 0.92f, ch * 0.11f, 0xFFFFFFFF);
        }
        Hero h = Hero.ALL[selHero];
        float ix = sw * 0.04f, iy = sh * 0.73f, iw = sw * 0.6f;
        text(c, h.name + "   здоровье " + h.hp, ix, iy, sh * 0.04f, 0xFFFFD84D, Paint.Align.LEFT, true);
        float y = iy + sh * 0.05f;
        for (String s : wrap("Оружие: " + h.weapon, sh * 0.03f, iw)) {
            text(c, s, ix, y, sh * 0.03f, 0xFFFFFFFF, Paint.Align.LEFT, true);
            y += sh * 0.04f;
        }
        for (String s : wrap("Способность: " + h.skill, sh * 0.03f, iw)) {
            text(c, s, ix, y, sh * 0.03f, 0xFF9BE3FF, Paint.Align.LEFT, true);
            y += sh * 0.04f;
        }
        float bt = sh * 0.84f, bb = sh * 0.96f;
        button(c, "Назад", sw * 0.67f, bt, sw * 0.81f, bb, A_BACK, false);
        button(c, "Дальше", sw * 0.83f, bt, sw * 0.97f, bb, A_NEXT, true);
    }

    private void drawWait(Canvas c, String title, String sub, String hint) {
        menuBackdrop(c);
        Gfx.rect(c, 0, 0, sw, sh, 0x66101828);
        text(c, title, sw / 2f, sh * 0.3f, sh * 0.07f, 0xFFFFD84D, Paint.Align.CENTER, true);
        if (!sub.isEmpty()) text(c, sub, sw / 2f, sh * 0.42f, sh * 0.05f, 0xFFFFFFFF, Paint.Align.CENTER, true);
        float y = sh * 0.52f;
        for (String s : wrap(hint, sh * 0.032f, sw * 0.7f)) {
            text(c, s, sw / 2f, y, sh * 0.032f, 0xFFDDEEFF, Paint.Align.CENTER, true);
            y += sh * 0.045f;
        }
        button(c, "Назад", sw * 0.4f, sh * 0.8f, sw * 0.6f, sh * 0.9f, A_BACK, false);
    }

    private void drawSearch(Canvas c) {
        menuBackdrop(c);
        Gfx.rect(c, 0, 0, sw, sh, 0x66101828);
        text(c, "Ищем игры в Wi-Fi сети" + dots(), sw / 2f, sh * 0.15f, sh * 0.06f, 0xFFFFD84D,
                Paint.Align.CENTER, true);
        roomList.clear();
        if (net != null) roomList.addAll(net.rooms.values());
        float w = sw * 0.5f, h = sh * 0.1f, x = (sw - w) / 2f, y = sh * 0.25f;
        for (int i = 0; i < roomList.size() && i < 5; i++) {
            Net.Room r = roomList.get(i);
            button(c, r.name + "  " + r.ip, x, y, x + w, y + h, A_ROOM + i, false);
            y += h * 1.25f;
        }
        if (roomList.isEmpty()) {
            float ty = sh * 0.4f;
            for (String s : wrap("Игр пока не видно. На другом планшете нажми «Создать игру». "
                    + "Оба планшета должны быть в одной Wi-Fi сети.", sh * 0.032f, sw * 0.7f)) {
                text(c, s, sw / 2f, ty, sh * 0.032f, 0xFFDDEEFF, Paint.Align.CENTER, true);
                ty += sh * 0.045f;
            }
        }
        button(c, "Назад", sw * 0.4f, sh * 0.82f, sw * 0.6f, sh * 0.92f, A_BACK, false);
    }

    private void drawGame(Canvas c) {
        float ox = 0, oy = 0;
        if (shake > 0) {
            ox = (rnd.nextFloat() - 0.5f) * shake * tile * 0.5f;
            oy = (rnd.nextFloat() - 0.5f) * shake * tile * 0.5f;
        }
        c.save();
        c.translate(ox, oy);
        Gfx.background(c, sw, sh, camX, tile);
        int x0 = (int) Math.floor(camX) - 1, y0 = (int) Math.floor(camY) - 1;
        int x1 = x0 + (int) (sw / tile) + 3, y1 = y0 + (int) (sh / tile) + 3;
        for (int ty = Math.max(0, y0); ty <= Math.min(World.H - 1, y1); ty++) {
            for (int tx = Math.max(0, x0); tx <= Math.min(World.W - 1, x1); tx++) {
                Gfx.tile(c, sim.world, tx, ty, (tx - camX) * tile, (ty - camY) * tile, tile);
            }
        }
        if (sim.xmas) {
            for (int tx = Math.max(1, x0); tx <= Math.min(World.W - 2, x1); tx++) {
                int hh = (tx * 73856093) ^ 0x5bd1e995;
                if (Math.floorMod(hh >> 5, 9) != 0 || Math.abs(tx - World.W / 2) < 4) continue;
                int gy = 0;
                while (gy < World.H - 1 && !sim.world.solid(tx, gy)) gy++;
                Gfx.pine(c, (tx + 0.5f - camX) * tile, (gy - camY) * tile, tile, hh, true);
            }
            if (sim.boss.alive) {
                Gfx.boss(c, sim.boss, (sim.boss.x - camX) * tile, (sim.boss.y - camY) * tile, tile, anim);
            }
            for (Sim.Gift g : sim.gifts) {
                Gfx.gift(c, g.type, (g.x - camX) * tile, (g.y - camY) * tile, tile, anim);
            }
        }
        for (Sim.Mine m : sim.mines) {
            Gfx.mine(c, m, (m.x - camX) * tile, (m.y - camY) * tile, tile, anim);
        }
        for (int i = 0; i < 2; i++) {
            Sim.Fighter p = sim.f[i];
            if (p.dead) continue;
            if (p.invulnT > 0 && (((int) (anim * 12f)) & 1) == 0) continue;
            float sx = (p.rx - camX) * tile, sy = (p.ry - camY) * tile;
            Gfx.fighter(c, p, sx, sy, tile, anim);
            if (p.shieldT > 0) {
                Gfx.rect(c, sx - tile * 0.8f, sy - tile * 2.1f, tile * 1.6f, tile * 2.2f, 0x444DA6FF);
                Gfx.rect(c, sx - tile * 0.8f, sy - tile * 2.1f, tile * 1.6f, tile * 0.08f, 0xAA9BD0FF);
                Gfx.rect(c, sx - tile * 0.8f, sy + tile * 0.02f, tile * 1.6f, tile * 0.08f, 0xAA9BD0FF);
            }
            if (p.poisonT > 0) Gfx.rect(c, sx - tile * 0.15f, sy - tile * 2.4f, tile * 0.3f, tile * 0.3f, 0xFF55DD66);
            if (p.pierceT > 0) Gfx.rect(c, sx - tile * 0.15f, sy - tile * 2.4f, tile * 0.3f, tile * 0.3f, 0xFFFFA020);
            if (p.speedT > 0) Gfx.rect(c, sx - tile * 0.6f, sy - tile * 2.4f, tile * 0.3f, tile * 0.3f, 0xFF2EAD55);
            if (p.dmgT > 0) Gfx.rect(c, sx + tile * 0.3f, sy - tile * 2.4f, tile * 0.3f, tile * 0.3f, 0xFFF2B01E);
            if (p.slowT > 0) Gfx.rect(c, sx - tile * 0.15f, sy - tile * 2.75f, tile * 0.3f, tile * 0.3f, 0xFF9BE3FF);
            float hp = Math.max(0, p.hp) / Hero.ALL[p.hero].hp;
            Gfx.rect(c, sx - tile * 0.6f, sy - tile * 2.15f, tile * 1.2f, tile * 0.14f, 0xFF000000);
            Gfx.rect(c, sx - tile * 0.6f + 1, sy - tile * 2.15f + 1, (tile * 1.2f - 2) * hp, tile * 0.14f - 2,
                    i == localIdx ? 0xFF4CD964 : 0xFFE5483C);
        }
        for (Sim.Proj q : sim.projs) {
            Gfx.proj(c, q, (q.x - camX) * tile, (q.y - camY) * tile, tile, anim);
        }
        if (aimOn && !sim.f[localIdx].dead) {
            Sim.Fighter me = sim.f[localIdx];
            float ax = (float) Math.cos(aimLocal), ay = (float) Math.sin(aimLocal);
            float d0 = tile * 0.12f;
            for (int k = 1; k <= 7; k++) {
                float dist = tile * (0.9f + 0.7f * k);
                float px = (me.rx - camX) * tile + ax * dist, py = (me.ry - 1.1f - camY) * tile + ay * dist;
                Gfx.rect(c, px - d0 / 2f, py - d0 / 2f, d0, d0, 0xBBFFFFFF);
            }
        }
        for (Part p : parts) {
            float a = p.life / p.max;
            int alpha = (int) (255 * Math.min(1f, a * 1.5f));
            int argb = (alpha << 24) | (p.color & 0xFFFFFF);
            float s = p.size * tile;
            Gfx.rect(c, (p.x - camX) * tile - s / 2f, (p.y - camY) * tile - s / 2f, s, s, argb);
        }
        c.restore();
        if (sim.xmas) Gfx.snow(c, sw, sh, anim, tile);
        drawHud(c);
        drawPad(c);
        if (sim.state == 1) drawOver(c);
    }

    private void drawHud(Canvas c) {
        if (sim.xmas) {
            Gfx.garland(c, sw, sh, anim);
            float bw0 = sw * 0.3f, bx0 = (sw - bw0) / 2f, by0 = sh * 0.075f, bh0 = sh * 0.03f;
            if (sim.boss.alive) {
                text(c, "ЁЛКА-БОСС", sw / 2f, sh * 0.065f, sh * 0.028f, 0xFFFFD84D, Paint.Align.CENTER, true);
                Gfx.rect(c, bx0, by0, bw0, bh0, 0xFF000000);
                Gfx.rect(c, bx0 + 2, by0 + 2, (bw0 - 4) * Math.max(0f, sim.boss.hp / Sim.BOSS_HP), bh0 - 4,
                        0xFFE5483C);
            } else {
                text(c, "Ёлка вырастет через " + (int) Math.ceil(sim.boss.respawnT) + " с", sw / 2f,
                        sh * 0.075f, sh * 0.028f, 0xFFDDEEFF, Paint.Align.CENTER, true);
            }
            if (sim.time < 7f) {
                text(c, "Новогодний режим: победи ёлку, она стреляет шарами", sw / 2f, sh * 0.2f, sh * 0.04f,
                        0xFFFFFFFF, Paint.Align.CENTER, true);
                text(c, "Подарки: красный лечит, зелёный ускоряет, золотой усиливает урон", sw / 2f,
                        sh * 0.255f, sh * 0.032f, 0xFFFFE066, Paint.Align.CENTER, true);
            }
        }
        for (int k = 0; k < 2; k++) {
            int idx = k == 0 ? localIdx : 1 - localIdx;
            Sim.Fighter p = sim.f[idx];
            Hero h = Hero.ALL[p.hero];
            boolean left = k == 0;
            float bw = sw * 0.26f, bh = sh * 0.035f, m = sh * 0.03f;
            float x = left ? m : sw - m - bw;
            text(c, h.name, left ? x : x + bw, m + sh * 0.03f, sh * 0.03f, 0xFFFFFFFF,
                    left ? Paint.Align.LEFT : Paint.Align.RIGHT, true);
            float y = m + sh * 0.05f;
            Gfx.rect(c, x, y, bw, bh, 0xFF000000);
            float r = Math.max(0, p.hp) / h.hp;
            Gfx.rect(c, x + 2, y + 2, (bw - 4) * r, bh - 4, left ? 0xFF4CD964 : 0xFFE5483C);
            for (int i = 0; i < Sim.LIVES; i++) {
                float lx = left ? x + i * sh * 0.04f : x + bw - (i + 1) * sh * 0.04f;
                Gfx.rect(c, lx, y + bh + 6, sh * 0.03f, sh * 0.03f, i < p.lives ? 0xFFE5283C : 0xFF444444);
            }
        }
    }

    private void drawPad(Canvas c) {
        Sim.Fighter me = sim.f[localIdx];
        Hero h = Hero.ALL[me.hero];
        // joystick
        boolean act = joyId >= 0;
        float bx = act ? joyCx : joyDx, by = act ? joyCy : joyDy;
        float kx = act ? joyKx : joyDx, ky = act ? joyKy : joyDy;
        Gfx.disc(c, bx, by, joyR, act ? 0x66406090 : 0x33203060);
        Gfx.disc(c, bx, by, joyR * 0.92f, act ? 0x55102040 : 0x22102040);
        Gfx.disc(c, kx, ky, joyR * 0.45f, act ? 0xCC9FC0FF : 0x66608AD0);
        // buttons
        for (int i = 0; i < pad.length; i++) {
            Btn b = pad[i];
            boolean on = (padMask & BITS[i]) != 0;
            int fill = on ? 0xCC7FA8FF : 0x88203060;
            if (i == 1) fill = on ? 0xCCFF8A80 : 0x88802020;
            if (i == 2) fill = on ? 0xCC9BE3FF : 0x88206070;
            Gfx.rect(c, b.r.left, b.r.top, b.r.width(), b.r.height(), fill);
            float t = Math.max(2f, sh * 0.005f);
            int border = 0xCCFFFFFF;
            Gfx.rect(c, b.r.left, b.r.top, b.r.width(), t, border);
            Gfx.rect(c, b.r.left, b.r.bottom - t, b.r.width(), t, border);
            Gfx.rect(c, b.r.left, b.r.top, t, b.r.height(), border);
            Gfx.rect(c, b.r.right - t, b.r.top, t, b.r.height(), border);
            if (i == 2 && me.skT > 0) {
                float ratio = Math.min(1f, me.skT / h.skillCd);
                Gfx.rect(c, b.r.left, b.r.top, b.r.width(), b.r.height() * ratio, 0xAA000000);
            }
            fitText(c, b.label, b.r.centerX(), b.r.centerY(), b.r.width() * 0.9f, b.r.height() * 0.3f, 0xFFFFFFFF);
            if (i >= 1 && cap[i] >= 0) {
                float cx = b.r.centerX(), cy = b.r.centerY();
                float ddx = capX[i] - cx, ddy = capY[i] - cy;
                float d = sh * 0.012f;
                for (int k = 1; k <= 5; k++) {
                    Gfx.rect(c, cx + ddx * k / 6f - d / 2f, cy + ddy * k / 6f - d / 2f, d, d, 0xAAFFFFFF);
                }
                Gfx.disc(c, capX[i], capY[i], sh * 0.025f, 0xCCFFFFFF);
            }
        }
    }

    private void drawOver(Canvas c) {
        Gfx.rect(c, 0, 0, sw, sh, 0xAA000000);
        boolean win = sim.winner == localIdx;
        text(c, win ? "ПОБЕДА!" : "ПОРАЖЕНИЕ", sw / 2f, sh * 0.42f, sh * 0.14f,
                win ? 0xFFFFD84D : 0xFFFF6A6A, Paint.Align.CENTER, true);
        button(c, "В меню", sw * 0.38f, sh * 0.55f, sw * 0.62f, sh * 0.67f, A_MENU, false);
    }
}
