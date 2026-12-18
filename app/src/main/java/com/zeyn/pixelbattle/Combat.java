package com.zeyn.pixelbattle;

final class Combat {
    private Combat() {
    }

    static float[] dir(Sim.Fighter p) {
        if (p.hasAim) return new float[]{(float) Math.cos(p.aimAng), (float) Math.sin(p.aimAng)};
        float ax = p.facing * (p.aimY == 0 ? 1f : 0.7071f);
        float ay = p.aimY * 0.7071f;
        return new float[]{ax, ay};
    }

    static Sim.Proj proj(Sim s, int type, int owner, float x, float y, float vx, float vy,
                         float dmg, float life, float grav) {
        Sim.Proj q = new Sim.Proj();
        q.type = type;
        q.owner = owner;
        q.x = x;
        q.y = y;
        q.vx = vx;
        q.vy = vy;
        q.dmg = dmg;
        q.life = life;
        q.grav = grav;
        q.kb = 2f;
        Sim.Fighter p = s.f[owner];
        q.pierceBlocks = p.hero == 7 && p.pierceT > 0;
        s.projs.add(q);
        return q;
    }

    static void melee(Sim s, int i, float range, float dmg, float kb) {
        Sim.Fighter p = s.f[i], e = s.f[1 - i];
        float x0 = p.facing > 0 ? p.x - 0.3f : p.x - range;
        float x1 = p.facing > 0 ? p.x + range : p.x + 0.3f;
        float y0 = p.y - 1.9f, y1 = p.y + 0.1f;
        if (p.hasAim && p.aimY < 0) {
            x0 = p.x - 1.0f;
            x1 = p.x + 1.0f;
            y0 = p.y - 1.8f - range;
            y1 = p.y - 0.9f;
        } else if (p.hasAim && p.aimY > 0) {
            x0 = p.x - 1.0f;
            x1 = p.x + 1.0f;
            y0 = p.y - 0.9f;
            y1 = p.y + range;
        }
        s.event(Sim.EV_SLASH, p.x + p.facing * range * 0.5f, p.y - 0.9f, p.facing * range);
        if (!e.dead && e.x + Sim.HW > x0 && e.x - Sim.HW < x1 && e.y > y0 && e.y - Sim.HH < y1) {
            s.damage(1 - i, dmg, i, p.facing * kb, -kb * 0.4f);
        }
        Sim.Boss b = s.boss;
        if (s.xmas && b.alive && b.x + Sim.BOSS_HALF_W > x0 && b.x - Sim.BOSS_HALF_W < x1
                && b.y > y0 && b.y - Sim.BOSS_H < y1) {
            s.hitBoss(dmg, i);
        }
    }

    static void attack(Sim s, int i) {
        Sim.Fighter p = s.f[i];
        Hero h = Hero.ALL[p.hero];
        p.atkT = h.atkCd;
        float[] d = dir(p);
        float ox = p.x + d[0] * 0.5f, oy = p.y - 1.1f + d[1] * 0.5f;
        float base = (float) Math.atan2(d[1], d[0]);
        switch (p.hero) {
            case 0:
                melee(s, i, 1.7f, 18f, 7f);
                break;
            case 1:
                proj(s, 0, i, ox, oy, d[0] * 24f, d[1] * 24f, 14f, 2.5f, 12f);
                break;
            case 2: {
                Sim.Proj q = proj(s, 1, i, ox, oy, d[0] * 14f, d[1] * 14f, 16f, 2f, 0f);
                q.expl = 1.6f;
                q.breaks = true;
                break;
            }
            case 3:
                shotgun(s, i, ox, oy, base);
                break;
            case 4:
                for (int k = -1; k <= 1; k += 2) {
                    float a = base + k * 0.05f;
                    Sim.Proj q = proj(s, 3, i, ox, oy, (float) Math.cos(a) * 30f, (float) Math.sin(a) * 30f, 8f, 1f, 0f);
                    q.kb = 1.5f;
                }
                break;
            case 5:
                melee(s, i, 2.1f, 28f, 13f);
                break;
            case 6: {
                Sim.Proj q = proj(s, 4, i, ox, oy, d[0] * 14f, d[1] * 14f - 5f, 22f, 1.3f, 25f);
                q.expl = 2.2f;
                q.breaks = true;
                break;
            }
            case 7: {
                Sim.Proj q = proj(s, 5, i, ox, oy, d[0] * 50f, d[1] * 50f, 30f, 1.5f, 0f);
                q.kb = 5f;
                break;
            }
            case 8: {
                Sim.Proj q = proj(s, 6, i, ox, oy, d[0] * 16f, d[1] * 16f, 6f, 1.5f, 4f);
                q.poison = true;
                break;
            }
            case 9:
                melee(s, i, 1.6f, 14f, 5f);
                break;
            case 10: {
                Sim.Proj q = proj(s, 21, i, ox, oy, d[0] * 18f, d[1] * 18f, 13f, 2f, 3f);
                q.slow = true;
                break;
            }
            default:
                break;
        }
    }

    private static void shotgun(Sim s, int i, float ox, float oy, float base) {
        for (int k = -2; k <= 2; k++) {
            float a = base + k * 0.12f;
            Sim.Proj q = proj(s, 2, i, ox, oy, (float) Math.cos(a) * 28f, (float) Math.sin(a) * 28f, 6f, 0.35f, 0f);
            q.kb = 2.5f;
        }
    }

    static void skill(Sim s, int i) {
        Sim.Fighter p = s.f[i];
        Hero h = Hero.ALL[p.hero];
        p.skT = h.skillCd;
        float[] d = dir(p);
        float ox = p.x + d[0] * 0.5f, oy = p.y - 1.1f + d[1] * 0.5f;
        float base = (float) Math.atan2(d[1], d[0]);
        switch (p.hero) {
            case 0:
                p.shieldT = 2f;
                s.event(Sim.EV_SHIELD, p.x, p.y - 0.9f, 0);
                break;
            case 1:
                for (int k = -2; k <= 2; k++) {
                    float a = base + k * 0.2f;
                    proj(s, 0, i, ox, oy, (float) Math.cos(a) * 24f, (float) Math.sin(a) * 24f, 11f, 2.5f, 12f);
                }
                break;
            case 2:
                s.explode(p.x, p.y - 0.9f, 2.6f, 20f, i, 1.4f, 0f);
                break;
            case 3:
                p.vx = -p.facing * 20f;
                p.vy = -4f;
                p.lockT = 0.25f;
                p.onGround = false;
                shotgun(s, i, ox, oy, base);
                break;
            case 4: {
                float nx = p.x;
                for (float dd = 0.25f; dd <= 6f; dd += 0.25f) {
                    float tx = p.x + p.facing * dd;
                    if (!s.collides(tx, p.y)) nx = tx;
                    else break;
                }
                if (nx != p.x) {
                    s.event(Sim.EV_TELE, p.x, p.y - 0.9f, 0);
                    p.x = nx;
                    s.event(Sim.EV_TELE, p.x, p.y - 0.9f, 0);
                } else {
                    p.skT = 0.5f;
                }
                break;
            }
            case 5:
                s.explode(p.x, p.y - 0.3f, 3f, 20f, i, 1.7f, 0f);
                break;
            case 6: {
                int mine = 0;
                for (Sim.Mine m : s.mines) if (m.owner == i) mine++;
                if (mine >= 2) {
                    for (int k = 0; k < s.mines.size(); k++) {
                        if (s.mines.get(k).owner == i) {
                            s.mines.remove(k);
                            break;
                        }
                    }
                }
                Sim.Mine m = new Sim.Mine();
                m.owner = i;
                m.x = p.x;
                m.y = p.y;
                m.arm = 1f;
                s.mines.add(m);
                s.event(Sim.EV_PLACE, p.x, p.y - 0.2f, 0);
                break;
            }
            case 7:
                p.pierceT = 4f;
                s.event(Sim.EV_SHIELD, p.x, p.y - 0.9f, 1);
                break;
            case 8:
                p.hp = Math.min(h.hp, p.hp + 35f);
                p.poisonT = 0;
                s.event(Sim.EV_HEAL, p.x, p.y - 0.9f, 0);
                break;
            case 9: {
                int col = (int) Math.floor(p.x) + p.facing * 2;
                int baseY = (int) Math.floor(p.y - 0.01f);
                for (int r = 0; r < 3; r++) {
                    int ty = baseY - r;
                    if (!s.world.solid(col, ty) && !s.overlapsFighter(col, ty)) {
                        s.setTile(col, ty, World.WOOD);
                        s.event(Sim.EV_PLACE, col + 0.5f, ty + 0.5f, 0);
                    }
                }
                break;
            }
            case 10:
                s.frost(p.x, p.y - 0.9f, 4.2f, 12f, i);
                break;
            default:
                break;
        }
    }

    private static int[] target(Sim.Fighter p) {
        if (p.hasAim) {
            float ax = (float) Math.cos(p.aimAng), ay = (float) Math.sin(p.aimAng);
            return new int[]{(int) Math.floor(p.x + ax * 1.3f), (int) Math.floor(p.y - 0.9f + ay * 1.3f)};
        }
        if (p.aimY < 0) return new int[]{(int) Math.floor(p.x), (int) Math.floor(p.y - Sim.HH - 0.5f)};
        if (p.aimY > 0) return new int[]{(int) Math.floor(p.x), (int) Math.floor(p.y - 0.001f) + 1};
        return new int[]{(int) Math.floor(p.x + p.facing * 0.9f), (int) Math.floor(p.y - 0.9f)};
    }

    static void dig(Sim s, int i) {
        Sim.Fighter p = s.f[i];
        int[] t = target(p);
        if (s.world.breakable(t[0], t[1])) {
            s.event(Sim.EV_BREAK, t[0] + 0.5f, t[1] + 0.5f, s.world.get(t[0], t[1]));
            s.setTile(t[0], t[1], World.AIR);
            p.digT = p.hero == 9 ? 0.12f : 0.3f;
        } else {
            p.digT = 0.05f;
        }
    }

    static void place(Sim s, int i) {
        Sim.Fighter p = s.f[i];
        int[] t = target(p);
        if (s.world.get(t[0], t[1]) == World.AIR && !s.overlapsFighter(t[0], t[1])) {
            s.setTile(t[0], t[1], World.WOOD);
            s.event(Sim.EV_PLACE, t[0] + 0.5f, t[1] + 0.5f, 0);
            p.digT = 0.18f;
        } else {
            p.digT = 0.05f;
        }
    }
}
