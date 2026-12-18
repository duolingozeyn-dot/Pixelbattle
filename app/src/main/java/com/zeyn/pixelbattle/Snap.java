package com.zeyn.pixelbattle;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;

/** Serialization of the simulation state host -> client. */
final class Snap {
    private Snap() {
    }

    /** Drains pending events and tile changes from the sim into the snapshot. */
    static byte[] write(Sim s) throws IOException {
        ByteArrayOutputStream bo = new ByteArrayOutputStream(512);
        DataOutputStream o = new DataOutputStream(bo);
        o.writeByte(s.state);
        o.writeByte(s.winner);
        o.writeFloat(s.time);
        for (int i = 0; i < 2; i++) {
            Sim.Fighter p = s.f[i];
            o.writeFloat(p.x);
            o.writeFloat(p.y);
            o.writeFloat(p.vx);
            o.writeFloat(p.vy);
            o.writeShort((int) Math.ceil(p.hp));
            o.writeByte(p.lives);
            o.writeByte(p.facing);
            o.writeByte(((int) Math.round(p.aimAng / (Math.PI * 2) * 256)) & 255);
            int flags = 0;
            if (p.dead) flags |= 1;
            if (p.shieldT > 0) flags |= 2;
            if (p.pierceT > 0) flags |= 4;
            if (p.poisonT > 0) flags |= 8;
            if (p.invulnT > 0) flags |= 16;
            if (p.onGround) flags |= 32;
            if (p.hasAim) flags |= 64;
            o.writeByte(flags);
            o.writeFloat(p.skT);
            o.writeFloat(p.atkT);
            int fl2 = 0;
            if (p.speedT > 0) fl2 |= 1;
            if (p.dmgT > 0) fl2 |= 2;
            if (p.slowT > 0) fl2 |= 4;
            o.writeByte(fl2);
        }
        if (s.xmas) {
            o.writeByte(s.boss.alive ? 1 : 0);
            o.writeFloat(s.boss.hp);
            o.writeFloat(s.boss.respawnT);
            o.writeFloat(s.boss.atkT);
            o.writeByte(s.gifts.size());
            for (Sim.Gift g : s.gifts) {
                o.writeByte(g.type);
                o.writeFloat(g.x);
                o.writeFloat(g.y);
            }
        }
        o.writeShort(s.projs.size());
        for (Sim.Proj q : s.projs) {
            o.writeByte(q.type);
            o.writeFloat(q.x);
            o.writeFloat(q.y);
            o.writeFloat(q.vx);
            o.writeFloat(q.vy);
        }
        o.writeByte(s.mines.size());
        for (Sim.Mine m : s.mines) {
            o.writeByte(m.owner);
            o.writeFloat(m.x);
            o.writeFloat(m.y);
            o.writeByte(m.arm > 0 ? 0 : 1);
        }
        o.writeShort(s.tileChanges.size());
        for (int[] c : s.tileChanges) {
            o.writeByte(c[0]);
            o.writeByte(c[1]);
            o.writeByte(c[2]);
        }
        o.writeByte(Math.min(120, s.events.size()));
        for (int k = 0; k < s.events.size() && k < 120; k++) {
            float[] ev = s.events.get(k);
            o.writeByte((int) ev[0]);
            o.writeFloat(ev[1]);
            o.writeFloat(ev[2]);
            o.writeFloat(ev[3]);
        }
        o.flush();
        return bo.toByteArray();
    }

    /** Applies a snapshot; returns the events it contained. */
    static ArrayList<float[]> read(Sim s, byte[] data) throws IOException {
        DataInputStream in = new DataInputStream(new java.io.ByteArrayInputStream(data));
        s.state = in.readByte();
        s.winner = in.readByte();
        s.time = in.readFloat();
        for (int i = 0; i < 2; i++) {
            Sim.Fighter p = s.f[i];
            p.x = in.readFloat();
            p.y = in.readFloat();
            p.vx = in.readFloat();
            p.vy = in.readFloat();
            p.hp = in.readShort();
            p.lives = in.readByte();
            p.facing = in.readByte();
            p.aimAng = in.readUnsignedByte() * (float) (Math.PI * 2 / 256);
            int flags = in.readByte();
            p.hasAim = (flags & 64) != 0;
            float sn = (float) Math.sin(p.aimAng);
            p.aimY = !p.hasAim ? 0 : (sn < -0.5f ? -1 : (sn > 0.5f ? 1 : 0));
            p.dead = (flags & 1) != 0;
            p.shieldT = (flags & 2) != 0 ? 1f : 0f;
            p.pierceT = (flags & 4) != 0 ? 1f : 0f;
            p.poisonT = (flags & 8) != 0 ? 1f : 0f;
            p.invulnT = (flags & 16) != 0 ? 1f : 0f;
            p.onGround = (flags & 32) != 0;
            p.skT = in.readFloat();
            p.atkT = in.readFloat();
            int fl2 = in.readByte();
            p.speedT = (fl2 & 1) != 0 ? 1f : 0f;
            p.dmgT = (fl2 & 2) != 0 ? 1f : 0f;
            p.slowT = (fl2 & 4) != 0 ? 1f : 0f;
        }
        if (s.xmas) {
            s.boss.alive = in.readByte() == 1;
            s.boss.hp = in.readFloat();
            s.boss.respawnT = in.readFloat();
            s.boss.atkT = in.readFloat();
            int gn = in.readUnsignedByte();
            s.gifts.clear();
            for (int k = 0; k < gn; k++) {
                Sim.Gift g = new Sim.Gift();
                g.type = in.readByte();
                g.x = in.readFloat();
                g.y = in.readFloat();
                s.gifts.add(g);
            }
        }
        int n = in.readShort();
        s.projs.clear();
        for (int k = 0; k < n; k++) {
            Sim.Proj q = new Sim.Proj();
            q.type = in.readByte();
            q.x = in.readFloat();
            q.y = in.readFloat();
            q.vx = in.readFloat();
            q.vy = in.readFloat();
            s.projs.add(q);
        }
        n = in.readByte();
        s.mines.clear();
        for (int k = 0; k < n; k++) {
            Sim.Mine m = new Sim.Mine();
            m.owner = in.readByte();
            m.x = in.readFloat();
            m.y = in.readFloat();
            m.arm = in.readByte() == 1 ? 0f : 1f;
            s.mines.add(m);
        }
        n = in.readShort();
        for (int k = 0; k < n; k++) {
            int x = in.readUnsignedByte();
            int y = in.readUnsignedByte();
            byte t = in.readByte();
            s.world.set(x, y, t);
        }
        n = in.readUnsignedByte();
        ArrayList<float[]> evs = new ArrayList<>();
        for (int k = 0; k < n; k++) {
            int type = in.readUnsignedByte();
            evs.add(new float[]{type, in.readFloat(), in.readFloat(), in.readFloat()});
        }
        return evs;
    }
}
