package com.zeyn.pixelbattle;

import android.graphics.Canvas;
import android.graphics.Paint;

/** Pixel-art drawing helpers; everything is drawn with rectangles. */
final class Gfx {
    private Gfx() {
    }

    static final Paint P = new Paint();

    static {
        P.setAntiAlias(false);
        P.setFilterBitmap(false);
    }

    static void rect(Canvas c, float x, float y, float w, float h, int color) {
        P.setColor(color);
        c.drawRect(x, y, x + w, y + h, P);
    }

    // ---------- world ----------

    static void tile(Canvas c, World w, int tx, int ty, float sx, float sy, float tile) {
        byte b = w.get(tx, ty);
        if (b == World.AIR) return;
        float px = tile / 8f;
        int base, dark, light;
        switch (b) {
            case World.DIRT:
                base = 0xFF8B5A2B; dark = 0xFF6F4520; light = 0xFFA06B38;
                break;
            case World.STONE:
                base = 0xFF7D7D85; dark = 0xFF62626A; light = 0xFF9696A0;
                break;
            case World.WOOD:
                base = 0xFFC8924F; dark = 0xFF9A6A30; light = 0xFFDDAA66;
                break;
            default:
                base = 0xFF33333A; dark = 0xFF1A1A1F; light = 0xFF4A4A52;
                break;
        }
        float s = tile + 0.6f;
        rect(c, sx, sy, s, s, base);
        int hash = tx * 73856093 ^ ty * 19349663;
        for (int k = 0; k < 4; k++) {
            int ox = (hash >> (k * 6)) & 7, oy = (hash >> (k * 6 + 3)) & 7;
            rect(c, sx + ox * px, sy + oy * px, px, px, (k & 1) == 0 ? dark : light);
        }
        if (b == World.WOOD) {
            rect(c, sx, sy + 3 * px, s, px * 0.6f, dark);
            rect(c, sx, sy + 7 * px, s, px * 0.6f, dark);
        }
        if (b == World.DIRT && w.get(tx, ty - 1) == World.AIR) {
            rect(c, sx, sy, s, px * 2f, 0xFF4CAF50);
            rect(c, sx, sy + 2 * px, s, px * 0.8f, 0xFF3A8C3E);
            if (((hash >> 3) & 3) == 0) rect(c, sx + 2 * px, sy - px, px, px, 0xFF66C463);
            if (((hash >> 7) & 3) == 0) rect(c, sx + 5 * px, sy - px, px, px, 0xFF66C463);
        }
    }

    static void background(Canvas c, float sw, float sh, float camX, float tile) {
        int[] bands = {0xFF4E9BEA, 0xFF63AAF0, 0xFF79B9F5, 0xFF92C8F8, 0xFFADD6FB, 0xFFC4E2FC};
        float bh = sh / bands.length;
        for (int i = 0; i < bands.length; i++) rect(c, 0, i * bh, sw, bh + 1, bands[i]);
        float px = tile / 8f;
        // clouds
        for (int i = 0; i < 7; i++) {
            float wx = i * 17f + 3f;
            float x = ((wx - camX * 0.3f) * tile) % (sw + 8 * tile);
            if (x < -6 * tile) x += sw + 8 * tile;
            float y = sh * (0.08f + 0.07f * (i % 3));
            rect(c, x, y, px * 14, px * 4, 0xFFFFFFFF);
            rect(c, x + px * 3, y - px * 3, px * 8, px * 3, 0xFFFFFFFF);
            rect(c, x + px * 2, y + px * 4, px * 10, px * 2, 0xFFE8F3FF);
        }
        // hills
        for (int i = 0; i < 40; i++) {
            float wx = i * 3.2f;
            float x = (wx - camX * 0.55f) * tile;
            float h = (3f + 2.2f * (float) Math.sin(i * 0.7f)) * tile;
            if (x < -4 * tile || x > sw + 4 * tile) continue;
            rect(c, x, sh * 0.72f - h * 0.5f, 3.3f * tile, h + sh, 0xFF5E9E6A);
        }
    }

    // ---------- fighters ----------

    private static final String[] BODY = {
            "..HHHH..",
            ".HHHHHH.",
            ".HSSSSH.",
            ".SESSES.",
            ".SSSSSS.",
            "..TTTT..",
            ".ATTTTA.",
            ".ATTTTA.",
            ".STTTTS.",
            "..PPPP..",
            "..P..P..",
            "..B..B.."};
    private static final String[] LEGS_STEP = {"...PP...", "...BB..."};
    private static final String[] LEGS_AIR = {".P....P.", ".B....B."};

    private static int col(char ch, Hero h) {
        switch (ch) {
            case 'H': return h.cH;
            case 'S': return Hero.SKIN;
            case 'E': return 0xFF222222;
            case 'T': return h.cT;
            case 'A': return h.cA;
            case 'P': return h.cP;
            case 'B': return h.cB;
            default: return 0;
        }
    }

    private static void px(Canvas c, int col, int row, int color, float left, float top, float px, int f) {
        int cc = f > 0 ? col : 7 - col;
        rect(c, left + cc * px, top + row * px, px + 0.5f, px + 0.5f, color);
    }

    /** sx = screen x of fighter center, sy = screen y of the feet. */
    static void fighter(Canvas c, Sim.Fighter p, float sx, float sy, float tile, float time) {
        Hero h = Hero.ALL[p.hero];
        float px = tile * 0.15f;
        float left = sx - 4 * px, top = sy - 12 * px;
        int f = p.facing >= 0 ? 1 : -1;
        boolean moving = Math.abs(p.vx) > 0.8f;
        int frame = ((int) (p.anim * 2f)) & 1;
        for (int r = 0; r < 12; r++) {
            String row = BODY[r];
            if (r >= 10) {
                if (!p.onGround) row = LEGS_AIR[r - 10];
                else if (moving && frame == 1) row = LEGS_STEP[r - 10];
            }
            for (int cidx = 0; cidx < 8; cidx++) {
                char ch = row.charAt(cidx);
                if (ch == '.') continue;
                px(c, cidx, r, col(ch, h), left, top, px, f);
            }
        }
        hat(c, h, left, top, px, f);
        weapon(c, p, h, sx, sy, px, f);
    }

    private static void hat(Canvas c, Hero h, float left, float top, float px, int f) {
        switch (h.hat) {
            case 1:
                px(c, 3, -1, 0xFFD03030, left, top, px, f);
                px(c, 4, -1, 0xFFD03030, left, top, px, f);
                px(c, 3, -2, 0xFFD03030, left, top, px, f);
                px(c, 4, -2, 0xFFD03030, left, top, px, f);
                break;
            case 2:
                for (int i = 1; i <= 6; i++) px(c, i, -1, h.cH, left, top, px, f);
                for (int i = 2; i <= 5; i++) px(c, i, -2, h.cH, left, top, px, f);
                px(c, 3, -3, h.cH, left, top, px, f);
                px(c, 4, -3, h.cH, left, top, px, f);
                px(c, 4, -4, h.cA, left, top, px, f);
                break;
            case 3:
                px(c, 7, 2, h.cH, left, top, px, f);
                break;
            case 4:
                for (int i = 1; i <= 6; i++) px(c, i, 2, h.cA, left, top, px, f);
                px(c, 0, 3, h.cA, left, top, px, f);
                break;
            case 5:
                px(c, 1, -1, 0xFFEEEEEE, left, top, px, f);
                px(c, 6, -1, 0xFFEEEEEE, left, top, px, f);
                px(c, 0, -2, 0xFFEEEEEE, left, top, px, f);
                px(c, 7, -2, 0xFFEEEEEE, left, top, px, f);
                break;
            case 6:
                for (int i = 2; i <= 5; i++) px(c, i, -1, h.cH, left, top, px, f);
                px(c, 0, 1, h.cH, left, top, px, f);
                px(c, 7, 1, h.cH, left, top, px, f);
                break;
            case 7:
                for (int i = 1; i <= 6; i++) px(c, i, 3, 0xFF2255AA, left, top, px, f);
                px(c, 2, 3, 0xFF66DDFF, left, top, px, f);
                px(c, 5, 3, 0xFF66DDFF, left, top, px, f);
                break;
            default:
                break;
        }
    }

    /** Rectangle relative to the hand: fo = forward offset, uo = up offset, len forward, th thickness (in px units). */
    private static void part(Canvas c, float hx, float hy, float px, int f, float fo, float uo,
                             float len, float th, int color) {
        float left = f > 0 ? hx + fo * px : hx - (fo + len) * px;
        rect(c, left, hy - (uo + th) * px, len * px, th * px, color);
    }

    private static void weapon(Canvas c, Sim.Fighter p, Hero h, float sx, float sy, float px, int f) {
        float hx = sx + f * px * 3f, hy = sy - px * 5.5f;
        if (p.hasAim) {
            float deg = (float) Math.toDegrees(p.aimAng);
            if (f < 0) deg -= 180f;
            c.save();
            c.rotate(deg, hx, hy);
            weaponShape(c, p, hx, hy, px, f);
            c.restore();
        } else {
            int up = p.aimY < 0 ? 2 : (p.aimY > 0 ? -2 : 0);
            weaponShape(c, p, hx, hy - up * px * 0.8f, px, f);
        }
    }

    /** Pixel disc made of horizontal strips, used for the joystick. */
    static void disc(Canvas c, float cx, float cy, float r, int color) {
        int n = 14;
        float step = r * 2f / n;
        for (int i = 0; i < n; i++) {
            float yy = -r + (i + 0.5f) * step;
            float half = (float) Math.sqrt(Math.max(0f, r * r - yy * yy));
            rect(c, cx - half, cy - r + i * step, half * 2f, step + 0.5f, color);
        }
    }

    private static void weaponShape(Canvas c, Sim.Fighter p, float hx, float hy, float px, int f) {
        switch (p.hero) {
            case 0:
                part(c, hx, hy, px, f, 0, 0, 2, 1, 0xFF8A5A2B);
                part(c, hx, hy, px, f, 2, -1, 1, 3, 0xFF8A5A2B);
                part(c, hx, hy, px, f, 3, 0, 5, 1, 0xFFDDE3EE);
                break;
            case 1:
                part(c, hx, hy, px, f, 2, -3, 1, 7, 0xFF8A5A2B);
                part(c, hx, hy, px, f, 1, -3, 1, 1, 0xFF8A5A2B);
                part(c, hx, hy, px, f, 1, 3, 1, 1, 0xFF8A5A2B);
                part(c, hx, hy, px, f, 1, -2, 0.5f, 5, 0xFFEEEEEE);
                break;
            case 2:
                part(c, hx, hy, px, f, 0, -3, 1, 9, 0xFF8A5A2B);
                part(c, hx, hy, px, f, -1, 6, 3, 3, 0xFFFF5522);
                part(c, hx, hy, px, f, 0, 7, 1, 1, 0xFFFFDD55);
                break;
            case 3:
                part(c, hx, hy, px, f, 0, -1, 3, 2, 0xFF8A5A2B);
                part(c, hx, hy, px, f, 3, 0, 6, 1.4f, 0xFF333333);
                break;
            case 4:
                part(c, hx, hy, px, f, 0, 0, 4, 1, 0xFFCCCCCC);
                part(c, hx, hy, px, f, 0, -1, 1, 2, 0xFFD03030);
                break;
            case 5:
                part(c, hx, hy, px, f, 0, -3, 1, 9, 0xFF8A5A2B);
                part(c, hx, hy, px, f, -1, 5, 4, 3, 0xFF8A8A94);
                break;
            case 6:
                part(c, hx, hy, px, f, 1, 0, 3, 3, 0xFF2F5F2F);
                part(c, hx, hy, px, f, 2, 3, 1, 1, 0xFFCC3322);
                break;
            case 7:
                part(c, hx, hy, px, f, 0, -1, 4, 2, 0xFF3A3A3A);
                part(c, hx, hy, px, f, 4, 0, 7, 1, 0xFF555555);
                part(c, hx, hy, px, f, 5, 1, 2, 1, 0xFF222222);
                break;
            case 8:
                part(c, hx, hy, px, f, 0, -3, 1, 9, 0xFF8A5A2B);
                part(c, hx, hy, px, f, -1, 6, 3, 3, 0xFF55DD66);
                break;
            case 9:
                part(c, hx, hy, px, f, 0, -3, 1, 8, 0xFF8A5A2B);
                part(c, hx, hy, px, f, -2, 5, 5, 1.2f, 0xFFAAAAAA);
                part(c, hx, hy, px, f, 2, 3, 1, 3, 0xFFAAAAAA);
                break;
            default:
                break;
        }
    }

    static void portrait(Canvas c, int heroIdx, float cx, float bottom, float size) {
        Sim.Fighter p = new Sim.Fighter();
        p.hero = heroIdx;
        p.facing = 1;
        p.onGround = true;
        fighter(c, p, cx, bottom, size / 1.8f, 0);
    }

    // ---------- projectiles ----------

    static void proj(Canvas c, Sim.Proj q, float sx, float sy, float tile, float time) {
        float px = tile / 8f;
        float ang = (float) Math.toDegrees(Math.atan2(q.vy, q.vx));
        c.save();
        c.rotate(ang, sx, sy);
        switch (q.type) {
            case 0:
                rect(c, sx - px * 4, sy - px * 0.5f, px * 8, px, 0xFF8A5A2B);
                rect(c, sx + px * 3, sy - px, px * 2, px * 2, 0xFFCCCCCC);
                rect(c, sx - px * 4, sy - px, px, px * 2, 0xFFEEEEEE);
                break;
            case 1:
                rect(c, sx - px * 3, sy - px * 3, px * 6, px * 6, 0xFFFF6A1A);
                rect(c, sx - px * 2, sy - px * 2, px * 4, px * 4, 0xFFFFC22A);
                rect(c, sx - px, sy - px, px * 2, px * 2, 0xFFFFF2A0);
                break;
            case 2:
                rect(c, sx - px, sy - px, px * 2, px * 2, 0xFFFFE066);
                break;
            case 3:
                c.rotate(time * 900f, sx, sy);
                rect(c, sx - px * 2.5f, sy - px * 0.8f, px * 5, px * 1.6f, 0xFFBBBBCC);
                rect(c, sx - px * 0.8f, sy - px * 2.5f, px * 1.6f, px * 5, 0xFFBBBBCC);
                break;
            case 4:
                rect(c, sx - px * 2, sy - px * 2, px * 4, px * 4, 0xFF2F5F2F);
                rect(c, sx - px, sy - px * 3, px * 2, px, 0xFFCC3322);
                break;
            case 5:
                rect(c, sx - px * 4, sy - px * 0.7f, px * 8, px * 1.4f, 0xFFFFF0A0);
                break;
            default:
                rect(c, sx - px * 2, sy - px * 2, px * 4, px * 4, 0xFF55DD66);
                rect(c, sx - px, sy - px, px * 2, px * 2, 0xFFB5FFB8);
                break;
        }
        c.restore();
    }

    static void mine(Canvas c, Sim.Mine m, float sx, float sy, float tile, float time) {
        float px = tile / 8f;
        rect(c, sx - px * 3, sy - px * 2, px * 6, px * 2, 0xFF444444);
        boolean blink = m.arm <= 0 && ((int) (time * 4f) & 1) == 0;
        rect(c, sx - px, sy - px * 3, px * 2, px, blink ? 0xFFFF3030 : 0xFF661111);
    }
}
