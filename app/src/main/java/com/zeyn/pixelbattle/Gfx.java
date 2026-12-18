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

    /** New year theme switch, set by the screen before drawing. */
    static boolean xmas;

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
        if (xmas && b != World.BEDROCK && w.get(tx, ty - 1) == World.AIR) {
            rect(c, sx, sy, s, px * 2.4f, 0xFFF4F9FF);
            rect(c, sx, sy + 2.4f * px, s, px * 0.9f, 0xFFB9D4F0);
            if (((hash >> 3) & 3) == 0) rect(c, sx + 2 * px, sy - px, px * 2, px, 0xFFF4F9FF);
            if (((hash >> 7) & 3) == 0) rect(c, sx + 5 * px, sy - px, px * 2, px, 0xFFF4F9FF);
        } else if (b == World.DIRT && w.get(tx, ty - 1) == World.AIR) {
            rect(c, sx, sy, s, px * 2f, 0xFF4CAF50);
            rect(c, sx, sy + 2 * px, s, px * 0.8f, 0xFF3A8C3E);
            if (((hash >> 3) & 3) == 0) rect(c, sx + 2 * px, sy - px, px, px, 0xFF66C463);
            if (((hash >> 7) & 3) == 0) rect(c, sx + 5 * px, sy - px, px, px, 0xFF66C463);
        }
    }

    static void background(Canvas c, float sw, float sh, float camX, float tile) {
        if (xmas) {
            winterBackground(c, sw, sh, camX, tile);
            return;
        }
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


    // ---------- new year theme ----------

    private static void winterBackground(Canvas c, float sw, float sh, float camX, float tile) {
        int[] bands = {0xFF0B1536, 0xFF14224D, 0xFF1E3366, 0xFF2C4680, 0xFF4565A0, 0xFF6F8FC4};
        float bh = sh / bands.length;
        for (int i = 0; i < bands.length; i++) rect(c, 0, i * bh, sw, bh + 1, bands[i]);
        float px = tile / 8f;
        for (int i = 0; i < 46; i++) {
            int hsh = i * 7919 ^ (i * 104729 >> 3);
            float x = ((hsh & 1023) / 1023f) * sw;
            float y = (((hsh >> 10) & 511) / 511f) * sh * 0.5f;
            boolean tw = ((int) (System.nanoTime() / 400000000L) + i) % 5 == 0;
            rect(c, x, y, px * (tw ? 1.6f : 1f), px * (tw ? 1.6f : 1f), tw ? 0xFFFFFFFF : 0xFFBFD0F0);
        }
        rect(c, sw * 0.82f, sh * 0.08f, px * 9, px * 9, 0xFFFFF6D0);
        rect(c, sw * 0.82f + px * 2, sh * 0.08f - px, px * 5, px, 0xFFFFF6D0);
        rect(c, sw * 0.82f + px * 2, sh * 0.08f + px * 9, px * 5, px, 0xFFFFF6D0);
        rect(c, sw * 0.82f + px * 4, sh * 0.08f, px * 5, px * 9, 0xFF14224D);
        for (int i = 0; i < 40; i++) {
            float wx = i * 3.2f;
            float x = (wx - camX * 0.55f) * tile;
            float h = (3f + 2.2f * (float) Math.sin(i * 0.7f)) * tile;
            if (x < -4 * tile || x > sw + 4 * tile) continue;
            rect(c, x, sh * 0.72f - h * 0.5f, 3.3f * tile, h + sh, 0xFF9DB8DA);
            rect(c, x, sh * 0.72f - h * 0.5f, 3.3f * tile, px * 1.5f, 0xFFEAF3FF);
        }
        for (int i = 0; i < 26; i++) {
            float wx = i * 4.7f + 1.3f;
            float x = (wx - camX * 0.75f) * tile;
            if (x < -3 * tile || x > sw + 3 * tile) continue;
            pine(c, x, sh * 0.8f, tile * 0.9f, i * 31, false);
        }
    }

    /** Decorative pine standing with its feet at (sx, sy); size is one tile. */
    static void pine(Canvas c, float sx, float sy, float tile, int hash, boolean lights) {
        float px = tile / 8f;
        rect(c, sx - px, sy - px * 3, px * 2, px * 3, 0xFF5A3A1A);
        for (int t = 0; t < 3; t++) {
            float w = px * (10 - t * 3);
            float y = sy - px * (3 + t * 6);
            for (int r = 0; r < 6; r++) {
                float ww = w * (0.35f + 0.65f * (r + 1) / 6f);
                rect(c, sx - ww / 2f, y - px * (6 - r), ww, px + 0.5f, (r & 1) == 0 ? 0xFF1F6B34 : 0xFF2A8044);
            }
            rect(c, sx - w * 0.18f, y - px * 6, w * 0.36f, px, 0xFFF4F9FF);
        }
        if (lights) {
            int[] cols = {0xFFFF4040, 0xFFFFD84D, 0xFF4DA6FF, 0xFFFF8CF0};
            for (int k = 0; k < 5; k++) {
                int hh = (hash >> (k * 3)) & 7;
                float bx = sx + ((hh % 5) - 2) * px * 1.2f, by = sy - px * (5 + k * 3.2f);
                boolean on = (((int) (System.nanoTime() / 350000000L)) + k) % 2 == 0;
                rect(c, bx, by, px * 1.2f, px * 1.2f, on ? cols[(hh + k) & 3] : 0xFF444444);
            }
        }
        rect(c, sx - px * 0.8f, sy - px * 22f, px * 1.6f, px * 1.6f, 0xFFFFE066);
    }

    static void snow(Canvas c, float sw, float sh, float time, float tile) {
        float px = Math.max(2f, tile / 10f);
        for (int i = 0; i < 70; i++) {
            float spd = 0.07f + (i % 5) * 0.03f;
            float x = (((i * 97.31f) % 1000f) / 1000f) * sw + (float) Math.sin(time * 0.8f + i) * tile * 0.5f;
            float y = (((i * 61.7f) % 1000f) / 1000f + time * spd) % 1f * sh;
            float s = px * (1 + (i % 3) * 0.5f);
            rect(c, ((x % sw) + sw) % sw, y, s, s, 0xCCFFFFFF);
        }
    }

    /** Strand of lights across the top of the screen. */
    static void garland(Canvas c, float sw, float sh, float time) {
        int[] cols = {0xFFFF4040, 0xFFFFD84D, 0xFF4DDC6A, 0xFF4DA6FF};
        float sag = sh * 0.03f, bulb = Math.max(4f, sh * 0.012f);
        int arcs = 5, per = 14;
        float aw = sw / arcs;
        for (int a = 0; a < arcs; a++) {
            for (int k = 0; k <= per; k++) {
                float t = k / (float) per;
                float x = a * aw + t * aw;
                float y = sag * (float) Math.sin(Math.PI * t) + bulb * 0.3f;
                rect(c, x, y, bulb * 0.5f, bulb * 0.5f, 0xFF1A3A22);
                if (k % 2 == 1) {
                    boolean on = (((int) (time * 2.5f)) + k + a) % 2 == 0;
                    rect(c, x - bulb * 0.25f, y + bulb * 0.4f, bulb, bulb * 1.3f,
                            on ? cols[(k + a) & 3] : 0xFF3A3A3A);
                }
            }
        }
    }

    // ---------- tree boss and gifts ----------

    /** Boss tree; sx = center x, sy = feet y, tile = pixels per tile. */
    static void boss(Canvas c, Sim.Boss b, float sx, float sy, float tile, float time) {
        float px = tile / 8f;
        boolean angry = b.atkT < 0.5f;
        float sway = (float) Math.sin(time * 1.5f) * px * 0.6f;
        rect(c, sx - px * 4, sy - px * 8, px * 8, px * 8, 0xFF5A3A1A);
        rect(c, sx - px * 4, sy - px * 8, px * 2, px * 8, 0xFF704A24);
        float[] tierW = {26f, 21f, 16f, 11f};
        float[] tierY = {8f, 20f, 31f, 41f};
        for (int t = 0; t < 4; t++) {
            float w = px * tierW[t];
            float y = sy - px * tierY[t];
            int rows = 12;
            for (int r = 0; r < rows; r++) {
                float ww = w * (0.3f + 0.7f * (r + 1) / rows);
                int col = (r & 1) == 0 ? 0xFF1F6B34 : 0xFF2A8044;
                if (angry) col = (r & 1) == 0 ? 0xFF7A2A2A : 0xFF8F3535;
                rect(c, sx - ww / 2f + sway * (4 - t) * 0.3f, y - px * (rows - r), ww, px + 0.5f, col);
            }
            rect(c, sx - w * 0.2f + sway * (4 - t) * 0.3f, y - px * rows, w * 0.4f, px * 1.5f, 0xFFF4F9FF);
        }
        // ornaments
        int[] cols = {0xFFFF4040, 0xFFFFD84D, 0xFF4DA6FF, 0xFFFF8CF0};
        for (int k = 0; k < 14; k++) {
            int hh = k * 2654435 >>> 7;
            int t = k % 4;
            float w = px * tierW[t] * 0.7f;
            float ox = ((hh % 100) / 100f - 0.5f) * w;
            float oy = sy - px * (tierY[t] + 2 + (hh / 100 % 8));
            boolean on = (((int) (time * 3f)) + k) % 3 != 0;
            rect(c, sx + ox, oy, px * 2, px * 2, on ? cols[k & 3] : 0xFF555555);
        }
        // face on the second tier
        float fy = sy - px * 28f;
        int eye = angry ? 0xFFFF3030 : 0xFFFFFFFF;
        rect(c, sx - px * 5, fy, px * 3, px * 3, eye);
        rect(c, sx + px * 2, fy, px * 3, px * 3, eye);
        rect(c, sx - px * 4, fy + px, px, px * 2, 0xFF111111);
        rect(c, sx + px * 3, fy + px, px, px * 2, 0xFF111111);
        rect(c, sx - px * 6, fy - px * 1.5f, px * 4, px, 0xFF111111);
        rect(c, sx + px * 2, fy - px * 1.5f, px * 4, px, 0xFF111111);
        rect(c, sx - px * 3, fy + px * 6, px * 6, px * 2, 0xFF111111);
        if (angry) rect(c, sx - px * 2, fy + px * 6, px * 4, px * 2, 0xFFFFFFFF);
        // star
        float pulse = 1f + 0.15f * (float) Math.sin(time * 6f);
        float st = px * 3 * pulse;
        rect(c, sx - st / 2f, sy - px * 53f - st / 2f, st, st, 0xFFFFE066);
        rect(c, sx - st * 0.2f, sy - px * 53f - st, st * 0.4f, st * 2f, 0xFFFFF2A0);
        rect(c, sx - st, sy - px * 53f - st * 0.2f, st * 2f, st * 0.4f, 0xFFFFF2A0);
    }

    static void gift(Canvas c, int type, float sx, float sy, float tile, float time) {
        float px = tile / 8f;
        float bob = (float) Math.sin(time * 4f + sx) * px * 0.6f;
        int body = type == 0 ? 0xFFE53935 : (type == 1 ? 0xFF2EAD55 : 0xFFF2B01E);
        int dark = type == 0 ? 0xFFA82522 : (type == 1 ? 0xFF1E7A3C : 0xFFB87F0E);
        float y = sy - px * 6f + bob;
        rect(c, sx - px * 3, y, px * 6, px * 6, body);
        rect(c, sx - px * 3, y + px * 4.5f, px * 6, px * 1.5f, dark);
        rect(c, sx - px * 0.7f, y, px * 1.4f, px * 6, 0xFFFFFFFF);
        rect(c, sx - px * 3, y + px * 2, px * 6, px * 1.2f, 0xFFFFFFFF);
        rect(c, sx - px * 2, y - px * 1.5f, px * 1.8f, px * 1.5f, 0xFFFFFFFF);
        rect(c, sx + px * 0.2f, y - px * 1.5f, px * 1.8f, px * 1.5f, 0xFFFFFFFF);
        rect(c, sx - px * 3.5f, y - px, px * 7, px, 0x22FFFFFF);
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
        if (p.hero == 10) {
            for (int i = 2; i <= 5; i++) px(c, i, 4, 0xFFFFFFFF, left, top, px, f);
            px(c, 3, 5, 0xFFFFFFFF, left, top, px, f);
            px(c, 4, 5, 0xFFFFFFFF, left, top, px, f);
        }
        hat(c, h, left, top, px, f);
        weapon(c, p, h, sx, sy, px, f);
    }

    private static void hat(Canvas c, Hero h, float left, float top, float px, int f) {
        int hatId = xmas ? 8 : h.hat;
        switch (hatId) {
            case 8: {
                int red = 0xFFD42A2A, white = 0xFFFFFFFF;
                for (int i = 1; i <= 6; i++) px(c, i, 0, white, left, top, px, f);
                for (int i = 2; i <= 5; i++) px(c, i, -1, red, left, top, px, f);
                for (int i = 3; i <= 6; i++) px(c, i, -2, red, left, top, px, f);
                px(c, 6, -3, red, left, top, px, f);
                px(c, 7, -3, white, left, top, px, f);
                break;
            }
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
            case 10:
                part(c, hx, hy, px, f, 0, -3, 1, 9, 0xFFB8D4F0);
                part(c, hx, hy, px, f, -1, 6, 3, 3, 0xFF7FD6FF);
                part(c, hx, hy, px, f, 0, 7, 1, 1, 0xFFFFFFFF);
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
            case 20: {
                int[] cc = {0xFFFF4040, 0xFFFFD84D, 0xFF4DA6FF};
                int col = cc[((int) (time * 8f)) % 3];
                rect(c, sx - px * 3, sy - px * 3, px * 6, px * 6, col);
                rect(c, sx - px * 2, sy - px * 2, px * 2, px * 2, 0xCCFFFFFF);
                rect(c, sx - px, sy - px * 4, px * 2, px, 0xFFCCCCCC);
                break;
            }
            case 21:
                c.rotate(time * 700f, sx, sy);
                rect(c, sx - px * 3, sy - px * 0.8f, px * 6, px * 1.6f, 0xFFBEEBFF);
                rect(c, sx - px * 0.8f, sy - px * 3, px * 1.6f, px * 6, 0xFFBEEBFF);
                rect(c, sx - px, sy - px, px * 2, px * 2, 0xFFFFFFFF);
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
