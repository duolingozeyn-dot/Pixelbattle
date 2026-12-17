package com.zeyn.pixelbattle;

/** Very simple bot for the training mode. */
final class Ai {
    private Ai() {
    }

    static int input(Sim s, int me) {
        Sim.Fighter p = s.f[me], e = s.f[1 - me];
        int in = 0;
        if (p.dead || e.dead) return 0;
        Hero h = Hero.ALL[p.hero];
        boolean melee = p.hero == 0 || p.hero == 5 || p.hero == 9;
        float dx = e.x - p.x, dy = e.y - p.y;
        float dist = Math.abs(dx);
        float pref = melee ? 1.4f : 7f;

        p.aiT -= Sim.DT;
        if (p.aiT <= 0) {
            p.aiT = 0.4f + s.rnd.nextFloat() * 0.8f;
            p.aiDir = s.rnd.nextInt(3) - 1;
        }
        int toward = dx > 0 ? 1 : -1;
        if (dist > pref + 1f) {
            in |= toward > 0 ? Sim.IN_R : Sim.IN_L;
        } else if (dist < pref - 1.5f && !melee) {
            in |= toward > 0 ? Sim.IN_L : Sim.IN_R;
        } else if (p.aiDir != 0) {
            in |= p.aiDir > 0 ? Sim.IN_R : Sim.IN_L;
        }
        int moveDir = (in & Sim.IN_R) != 0 ? 1 : ((in & Sim.IN_L) != 0 ? -1 : 0);

        // jump over walls or to reach a higher enemy
        p.aiJumpT -= Sim.DT;
        boolean blocked = moveDir != 0 && s.world.solid((int) Math.floor(p.x + moveDir * 0.8f), (int) Math.floor(p.y - 0.5f));
        if (p.onGround && (blocked || (dy < -2.5f && p.aiJumpT <= 0) || s.rnd.nextInt(240) == 0)) {
            in |= Sim.IN_JUMP;
            p.aiJumpT = 1f;
        }

        // face and shoot
        boolean facing = (dx > 0) == (p.facing > 0);
        if (!facing && dist > 0.5f) {
            in |= toward > 0 ? Sim.IN_R : Sim.IN_L;
        }
        float range = melee ? 2.0f : 12f;
        boolean aligned = Math.abs(dy) < 1.8f;
        if (facing && dist < range && aligned) in |= Sim.IN_ATK;
        if (facing && dist < range && s.rnd.nextInt(200) == 0) in |= Sim.IN_SKILL;
        if (p.hero == 8 && p.hp < h.hp * 0.5f && s.rnd.nextInt(30) == 0) in |= Sim.IN_SKILL;

        // dig through blocks in the way
        if (blocked && s.rnd.nextInt(10) == 0) in |= Sim.IN_DIG;
        return in;
    }
}
