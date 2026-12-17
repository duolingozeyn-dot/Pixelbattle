package com.zeyn.pixelbattle;

import java.util.Random;

final class World {
    static final int W = 96, H = 44;
    static final byte AIR = 0, DIRT = 1, STONE = 2, WOOD = 3, BEDROCK = 4;

    final byte[] t = new byte[W * H];
    final float[] spawnX = new float[2];
    final float[] spawnY = new float[2];

    World(int seed) {
        generate(seed);
    }

    byte get(int x, int y) {
        if (x < 0 || x >= W || y >= H) return BEDROCK;
        if (y < 0) return AIR;
        return t[y * W + x];
    }

    void set(int x, int y, byte v) {
        if (x < 0 || x >= W || y < 0 || y >= H) return;
        t[y * W + x] = v;
    }

    boolean solid(int x, int y) {
        return get(x, y) != AIR;
    }

    boolean breakable(int x, int y) {
        byte b = get(x, y);
        return b != AIR && b != BEDROCK;
    }

    private void generate(int seed) {
        Random r = new Random(seed);
        int half = W / 2;
        int[] h = new int[W];
        double p1 = r.nextDouble() * 6.28, p2 = r.nextDouble() * 6.28;
        for (int x = 0; x < half; x++) {
            double v = 28 + 2.2 * Math.sin(x * 0.19 + p1) + 1.6 * Math.sin(x * 0.43 + p2);
            h[x] = (int) Math.round(v);
        }
        for (int x = 3; x <= 14; x++) h[x] = 28;
        for (int x = 0; x < half; x++) h[W - 1 - x] = h[x];

        for (int x = 0; x < W; x++) {
            for (int y = h[x]; y < H; y++) {
                byte type = (y < h[x] + 6) ? DIRT : STONE;
                set(x, y, type);
            }
        }

        // floating platforms, mirrored
        int count = 4 + r.nextInt(2);
        for (int i = 0; i < count; i++) {
            int len = 5 + r.nextInt(5);
            int px = 14 + r.nextInt(half - 14 - len);
            int py = 17 + r.nextInt(7);
            for (int k = 0; k < len; k++) {
                set(px + k, py, WOOD);
                set(W - 1 - (px + k), py, WOOD);
            }
        }

        // borders
        for (int y = 0; y < H; y++) {
            set(0, y, BEDROCK);
            set(W - 1, y, BEDROCK);
        }
        for (int x = 0; x < W; x++) set(x, H - 1, BEDROCK);

        spawnX[0] = 9.5f;
        spawnY[0] = h[9];
        spawnX[1] = W - 9.5f;
        spawnY[1] = h[W - 10];
    }
}
