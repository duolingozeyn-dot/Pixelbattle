package com.zeyn.pixelbattle;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.Random;

final class Sim {
    static final float DT = 1f / 60f;
    static final int LIVES = 3;
    static final float HW = 0.38f, HH = 1.8f;

    static final int IN_L = 1, IN_R = 2, IN_JUMP = 4, IN_ATK = 8, IN_SKILL = 16,
            IN_DIG = 32, IN_PLACE = 64, IN_UP = 128, IN_DOWN = 256, IN_AIM = 512;
    // bits 10..17 of the input hold the aim angle (0..255 -> 0..2*PI)

    static final int EV_EXPLOSION = 1, EV_HIT = 2, EV_SLASH = 3, EV_DEATH = 4, EV_HEAL = 5,
            EV_TELE = 6, EV_SHIELD = 7, EV_BREAK = 8, EV_SPARK = 9, EV_PLACE = 10;

    static final class Fighter {
        int hero;
        float x, y, vx, vy, hp;
        int lives = LIVES, facing = 1, aimY;
        float aimAng;
        boolean hasAim;
        boolean onGround, dead;
        float atkT, skT, shieldT, pierceT, poisonT, invulnT, respawnT, digT, lockT;
        int poisonOwner;
        float anim;
        // client-side smoothing
        float rx, ry;
        // simple AI state
        float aiT, aiJumpT;
        int aiDir;
    }

    static final class Proj {
        int type;
        float x, y, vx, vy, dmg, life, grav, expl, kb;
        int owner;
        boolean breaks, poison, pierceBlocks;
    }

    static final class Mine {
        int owner;
        float x, y, arm;
    }

    final World world;
    final Fighter[] f = new Fighter[2];
    final ArrayList<Proj> projs = new ArrayList<>();
    final ArrayList<Mine> mines = new ArrayList<>();
    final ArrayList<float[]> events = new ArrayList<>();
    final ArrayList<int[]> tileChanges = new ArrayList<>();
    final Random rnd = new Random();
    int state = 0;     // 0 playing, 1 over
    int winner = -1;
    float time;

    Sim(int seed, int hero0, int hero1) {
        world = new World(seed);
        int[] heroes = {hero0, hero1};
        for (int i = 0; i < 2; i++) {
            Fighter p = new Fighter();
            p.hero = heroes[i];
            p.hp = Hero.ALL[p.hero].hp;
            p.x = world.spawnX[i];
            p.y = world.spawnY[i] - 0.01f;
            p.facing = i == 0 ? 1 : -1;
            p.rx = p.x;
            p.ry = p.y;
            f[i] = p;
        }
    }

    void event(int type, float x, float y, float extra) {
        events.add(new float[]{type, x, y, extra});
    }

    void setTile(int x, int y, byte v) {
        if (world.get(x, y) == v) return;
        if (x < 0 || x >= World.W || y < 0 || y >= World.H) return;
        world.set(x, y, v);
        tileChanges.add(new int[]{x, y, v});
    }

    // ---------- step ----------

    void step(int in0, int in1) {
        if (state == 1) return;
        time += DT;
        updateFighter(0, in0);
        updateFighter(1, in1);
        updateProjs();
        updateMines();
    }

    private void updateFighter(int i, int in) {
        Fighter p = f[i];
        p.atkT = Math.max(0, p.atkT - DT);
        p.skT = Math.max(0, p.skT - DT);
        p.shieldT = Math.max(0, p.shieldT - DT);
        p.pierceT = Math.max(0, p.pierceT - DT);
        p.invulnT = Math.max(0, p.invulnT - DT);
        p.digT = Math.max(0, p.digT - DT);
        p.lockT = Math.max(0, p.lockT - DT);

        if (p.dead) {
            p.respawnT -= DT;
            if (p.respawnT <= 0 && state == 0) respawn(i);
            return;
        }
        if (p.poisonT > 0) {
            p.poisonT -= DT;
            p.hp -= 4f * DT;
            if (p.hp <= 0) {
                kill(i, p.poisonOwner);
                return;
            }
        }

        Hero h = Hero.ALL[p.hero];
        boolean left = (in & IN_L) != 0, right = (in & IN_R) != 0;
        float target = 0;
        if (left) target -= h.speed;
        if (right) target += h.speed;
        if (p.lockT <= 0) {
            p.vx += (target - p.vx) * Math.min(1f, (p.onGround ? 18f : 8f) * DT);
        }
        if (left && !right) p.facing = -1;
        if (right && !left) p.facing = 1;
        if ((in & IN_JUMP) != 0 && p.onGround) {
            p.vy = -h.jump;
            p.onGround = false;
        }
        p.vy = Math.min(30f, p.vy + 40f * DT);
        move(p);
        if (Math.abs(p.vx) > 0.5f) p.anim += DT * Math.abs(p.vx) * 0.45f;

        p.hasAim = (in & IN_AIM) != 0;
        if (p.hasAim) {
            p.aimAng = ((in >> 10) & 255) * (float) (Math.PI * 2 / 256);
            float cs = (float) Math.cos(p.aimAng), sn = (float) Math.sin(p.aimAng);
            if (cs > 0.1f) p.facing = 1;
            else if (cs < -0.1f) p.facing = -1;
            p.aimY = sn < -0.5f ? -1 : (sn > 0.5f ? 1 : 0);
        } else {
            p.aimY = (in & IN_UP) != 0 ? -1 : ((in & IN_DOWN) != 0 ? 1 : 0);
        }
        if ((in & IN_ATK) != 0 && p.atkT <= 0) Combat.attack(this, i);
        if ((in & IN_SKILL) != 0 && p.skT <= 0) Combat.skill(this, i);
        if ((in & IN_DIG) != 0 && p.digT <= 0) Combat.dig(this, i);
        if ((in & IN_PLACE) != 0 && p.digT <= 0) Combat.place(this, i);
    }

    boolean collides(float x, float y) {
        int x0 = (int) Math.floor(x - HW), x1 = (int) Math.floor(x + HW);
        int y0 = (int) Math.floor(y - HH), y1 = (int) Math.floor(y - 0.001f);
        for (int ty = y0; ty <= y1; ty++)
            for (int tx = x0; tx <= x1; tx++)
                if (world.solid(tx, ty)) return true;
        return false;
    }

    private void move(Fighter p) {
        p.x += p.vx * DT;
        if (collides(p.x, p.y)) {
            boolean stepped = false;
            if (p.onGround && !collides(p.x, p.y - 1.02f)) {
                p.y -= 1.02f;
                stepped = true;
            }
            if (!stepped) {
                if (p.vx > 0) p.x = (float) Math.floor(p.x + HW) - HW - 0.001f;
                else p.x = (float) Math.floor(p.x - HW) + 1f + HW + 0.001f;
                p.vx = 0;
            }
        }
        p.onGround = false;
        p.y += p.vy * DT;
        if (collides(p.x, p.y)) {
            if (p.vy > 0) {
                p.y = (float) Math.floor(p.y) - 0.001f;
                p.onGround = true;
            } else {
                p.y = (float) Math.floor(p.y - HH) + 1f + HH + 0.001f;
            }
            p.vy = 0;
        }
    }

    // ---------- damage ----------

    void damage(int target, float dmg, int src, float kx, float ky) {
        Fighter e = f[target];
        if (e.dead || e.invulnT > 0 || state == 1) return;
        if (e.shieldT > 0) {
            event(EV_SHIELD, e.x, e.y - 0.9f, 0);
            return;
        }
        e.hp -= dmg;
        e.vx += kx;
        e.vy += ky;
        e.lockT = Math.max(e.lockT, 0.12f);
        event(EV_HIT, e.x, e.y - 0.9f, dmg);
        if (e.hp <= 0) kill(target, src);
    }

    private void kill(int target, int src) {
        Fighter e = f[target];
        if (e.dead) return;
        e.dead = true;
        e.hp = 0;
        e.lives--;
        e.respawnT = 2.0f;
        e.poisonT = 0;
        event(EV_DEATH, e.x, e.y - 0.9f, 0);
        if (e.lives <= 0) {
            state = 1;
            winner = 1 - target;
        }
    }

    private void respawn(int i) {
        Fighter p = f[i];
        p.dead = false;
        p.hp = Hero.ALL[p.hero].hp;
        p.x = world.spawnX[i];
        p.y = world.spawnY[i] - 0.01f;
        p.vx = 0;
        p.vy = 0;
        p.invulnT = 1.5f;
        p.poisonT = 0;
        p.shieldT = 0;
        p.rx = p.x;
        p.ry = p.y;
        for (int k = 0; collides(p.x, p.y) && k < 40; k++) p.y -= 1f;
    }

    void explode(float x, float y, float radius, float dmg, int owner, float breakR, float selfFactor) {
        event(EV_EXPLOSION, x, y, radius);
        for (int i = 0; i < 2; i++) {
            Fighter e = f[i];
            if (e.dead) continue;
            float dx = e.x - x, dy = (e.y - 0.9f) - y;
            float d = (float) Math.sqrt(dx * dx + dy * dy);
            if (d > radius + 0.5f) continue;
            float k = 1f - 0.5f * d / (radius + 0.5f);
            float factor = (i == owner) ? selfFactor : 1f;
            float nx = d < 0.01f ? 0 : dx / d, ny = d < 0.01f ? -1 : dy / d;
            if (factor > 0) damage(i, dmg * k * factor, owner, nx * 9f, ny * 9f - 3f);
            else {
                e.vx += nx * 9f;
                e.vy += ny * 9f - 3f;
            }
        }
        if (breakR > 0) {
            int r = (int) Math.ceil(breakR);
            for (int ty = (int) Math.floor(y) - r; ty <= (int) Math.floor(y) + r; ty++)
                for (int tx = (int) Math.floor(x) - r; tx <= (int) Math.floor(x) + r; tx++) {
                    float ddx = tx + 0.5f - x, ddy = ty + 0.5f - y;
                    if (ddx * ddx + ddy * ddy <= breakR * breakR && world.breakable(tx, ty)) {
                        event(EV_BREAK, tx + 0.5f, ty + 0.5f, world.get(tx, ty));
                        setTile(tx, ty, World.AIR);
                    }
                }
        }
    }

    boolean overlapsFighter(int tx, int ty) {
        for (Fighter p : f) {
            if (p.dead) continue;
            if (p.x + HW > tx && p.x - HW < tx + 1 && p.y > ty && p.y - HH < ty + 1) return true;
        }
        return false;
    }

    // ---------- projectiles and mines ----------

    private void updateProjs() {
        Iterator<Proj> it = projs.iterator();
        while (it.hasNext()) {
            Proj q = it.next();
            q.life -= DT;
            q.vy += q.grav * DT;
            float speed = (float) Math.sqrt(q.vx * q.vx + q.vy * q.vy);
            int steps = Math.max(1, (int) Math.ceil(speed * DT / 0.3f));
            boolean dead = false;
            for (int s = 0; s < steps && !dead; s++) {
                q.x += q.vx * DT / steps;
                q.y += q.vy * DT / steps;
                int tx = (int) Math.floor(q.x), ty = (int) Math.floor(q.y);
                if (world.solid(tx, ty)) {
                    if (q.pierceBlocks && world.get(tx, ty) != World.BEDROCK) {
                        // pass through
                    } else {
                        if (q.expl > 0) explode(q.x - q.vx * 0.01f, q.y - q.vy * 0.01f, q.expl, q.dmg, q.owner,
                                q.breaks ? q.expl * 0.7f : 0, 0.4f);
                        else event(EV_SPARK, q.x, q.y, 0);
                        dead = true;
                        break;
                    }
                }
                int en = 1 - q.owner;
                Fighter e = f[en];
                if (!e.dead && q.x > e.x - HW - 0.15f && q.x < e.x + HW + 0.15f
                        && q.y > e.y - HH - 0.1f && q.y < e.y + 0.1f) {
                    if (q.expl > 0) {
                        explode(q.x, q.y, q.expl, q.dmg, q.owner, q.breaks ? q.expl * 0.7f : 0, 0.4f);
                    } else {
                        float dir = q.vx >= 0 ? 1 : -1;
                        damage(en, q.dmg, q.owner, dir * q.kb, -q.kb * 0.3f);
                        if (q.poison && !e.dead) {
                            e.poisonT = 4f;
                            e.poisonOwner = q.owner;
                        }
                    }
                    dead = true;
                }
            }
            if (!dead && q.life <= 0) {
                if (q.expl > 0 && q.type == 4) explode(q.x, q.y, q.expl, q.dmg, q.owner, q.breaks ? q.expl * 0.7f : 0, 0.4f);
                dead = true;
            }
            if (!dead && (q.x < -2 || q.x > World.W + 2 || q.y > World.H + 2 || q.y < -30)) dead = true;
            if (dead) it.remove();
        }
    }

    private void updateMines() {
        Iterator<Mine> it = mines.iterator();
        while (it.hasNext()) {
            Mine m = it.next();
            m.arm = Math.max(0, m.arm - DT);
            if (m.arm > 0) continue;
            Fighter e = f[1 - m.owner];
            if (!e.dead && Math.abs(e.x - m.x) < 1.0f && e.y > m.y - 0.2f && e.y - HH < m.y + 0.3f) {
                explode(m.x, m.y - 0.3f, 2.4f, 28f, m.owner, 1.5f, 0.4f);
                it.remove();
            }
        }
    }
}
