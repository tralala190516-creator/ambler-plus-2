package sk.gamblerplus;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Animated games and the win effect. */
public final class Anim {
    private static final List<Piece> CONFETTI = new ArrayList<>();
    private static final int[] COLORS = {0xFFFFD700, 0xFFFF5555, 0xFF55FF55, 0xFF55AAFF, 0xFFFF55FF, 0xFFFFFFFF};
    private static final String[] MOBS = {"Zombie", "Husk", "Drowned", "Skeleton", "Creeper", "Witch", "Spider", "Pillager"};
    private static final java.util.Random RANDOM = new java.util.Random();
    private static long confettiStart;
    private static long lastFrame;
    private static boolean confetti;

    private static class Piece {
        float x, y, vy, vx, spin;
        int color;
    }

    private Anim() { }

    /** 0..1, how far the animation is. */
    public static float t() { return Plus.progress(); }

    public static void render(GuiGraphicsExtractor g, Font font, int width, int height) {
        int cx = width / 2;
        List<String> names = new ArrayList<>(Plus.players);
        if (names.isEmpty()) {
            g.centeredText(font, "Waiting for players - type !join in chat", cx, height / 2, 0xFFFFFFFF);
            return;
        }
        long seed = Plus.seed();
        int win = pick(names.size(), seed);
        if (Plus.game().equals("Escape the Police")) police(g, font, width, height, names, win);
        else if (Plus.game().equals("Spin the Wheel")) wheel(g, font, width, height, cx, height / 2, names, win);
        else zombie(g, font, width, height, cx, height / 2, names, win, seed);
    }

    private static void police(GuiGraphicsExtractor g, Font font, int width, int height, List<String> names, int winner) {
        float t = t();
        int cx = width / 2, cy = height / 2;
        g.centeredText(font, "ESCAPE THE POLICE", cx, 20, 0xFFFFD700);
        for (int i = 0; i < names.size(); i++) {
            double a = 2 * Math.PI * i / Math.max(1, names.size());
            double radius = Math.min(cx, cy) * (0.85 - t * 0.45);
            int x = cx + (int) (Math.cos(a) * radius);
            int y = cy + (int) (Math.sin(a) * radius * 0.8);
            boolean caught = i != winner && t > 0.35 + i * 0.05;
            tile(g, font, names.get(i), caught ? "caught" : "running", x, y, caught ? 0xAAFF3333 : 0xAA33AA33);
        }
        for (int i = 0; i < 10; i++) {
            double a = 2 * Math.PI * i / 10;
            double radius = Math.min(cx, cy) * (1.05 - t * 0.6);
            tile(g, font, "Police", "", cx + (int) (Math.cos(a) * radius), cy + (int) (Math.sin(a) * radius * 0.8), 0xAA3355FF);
        }
        g.centeredText(font, "Closing in: " + (int) (t * 100) + "%", cx, height - 48, 0xFFFFFFFF);
    }

    private static void wheel(GuiGraphicsExtractor g, Font font, int width, int height, int cx, int cy,
                              List<String> names, int winner) {
        float t = t();
        int n = Math.max(1, names.size());
        g.centeredText(font, "SPIN THE WHEEL", cx, 20, 0xFFFFD700);
        int active = (int) Math.floor((1 - Math.pow(1 - t, 3)) * (n * 6 + winner)) % n;
        int r = Math.max(50, Math.min(140, cy - 60));
        for (int i = 0; i < n; i++) {
            double a = 2 * Math.PI * i / n - Math.PI / 2;
            int x = cx + (int) (Math.cos(a) * r * 1.9);
            int y = cy + (int) (Math.sin(a) * r * 0.85);
            int w = Math.max(38, font.width(names.get(i)) / 2 + 10);
            g.fill(x - w, y - 5, x + w, y + 14, i == active ? 0xFFE0A000 : 0xAA333355);
            g.text(font, names.get(i), x - w + 6, y + 1, 0xFFFFFFFF);
        }
        g.centeredText(font, names.get(active), cx, cy, 0xFFFFFF55);
        g.centeredText(font, "Players: " + n, cx, height - 48, 0xFFFFFFFF);
    }

    /** Zombie Apocalypse: the horde closes in on every player. */
    private static void zombie(GuiGraphicsExtractor g, Font font, int width, int height, int cx, int cy,
                               List<String> names, int winner, long seed) {
        float t = t();
        g.centeredText(font, "ZOMBIE APOCALYPSE", cx, 20, 0xFF55FF55);
        Zombie[] horde = new Zombie[20];
        for (int i = 0; i < horde.length; i++) {
            Zombie z = new Zombie();
            z.x = (pick(200, seed + i * 17) - 100) / 100f;
            z.y = (pick(200, seed + i * 31) - 100) / 100f;
            z.speed = 0.30f + pick(60, seed + i * 7) / 100f;
            z.kind = MOBS[pick(MOBS.length, seed + i * 3)];
            horde[i] = z;
        }
        for (int i = 0; i < names.size(); i++) {
            double a = 2 * Math.PI * i / Math.max(1, names.size());
            double radius = Math.min(cx, cy) * (0.9 - t * 0.65);
            int x = cx + (int) (Math.cos(a) * (cx - 40) * (1 - t * 0.35));
            int y = cy + (int) (Math.sin(a) * (cy - 40) * 0.8 * (1 - t * 0.35));
            boolean eaten = i != winner && t > 0.30 + i * 0.06;
            tile(g, font, names.get(i), eaten ? "eaten" : "surviving", x, y, eaten ? 0xAAFF3333 : 0xAA33AA33);
            Zombie z = horde[i % horde.length];
            float px = z.x * (1 - t * z.speed) + (float) Math.sin(t * 9 + i) * 0.12f;
            float py = z.y * (1 - t * z.speed);
            int zx = cx + (int) (px * radius * 1.2);
            int zy = cy + (int) (py * radius);
            tile(g, font, z.kind, "", zx, zy, 0xAA55AA33);
        }
        g.centeredText(font, "Horde closing in: " + (int) (t * 100) + "%", cx, height - 48, 0xFFFFFFFF);
    }

    private static class Zombie {
        float x, y, speed;
        String kind;
    }

    private static void tile(GuiGraphicsExtractor g, Font font, String name, String state, int x, int y, int color) {
        int w = 10 + font.width(name) + (state.isEmpty() ? 0 : font.width(state) + 8);
        g.fill(x - w / 2, y, x + w / 2, y + 16, color);
        g.fill(x - w / 2 + 2, y + 2, x - w / 2 + 14, y + 14, color(name));
        g.text(font, name, x - w / 2 + 18, y + 4, 0xFFFFFFFF);
        if (!state.isEmpty()) g.text(font, state, x - w / 2 + 24 + font.width(name), y + 4, 0xFFFFDDDD);
    }

    private static int color(String name) {
        int h = Math.abs(name.hashCode());
        return 0xFF000000 | ((60 + (h & 0x7F)) << 16) | ((60 + ((h >> 8) & 0x7F)) << 8) | (60 + ((h >> 16) & 0x7F));
    }

    /** Random 0..n-1 from a seed (same for every viewer). */
    public static int pick(int n, long seed) {
        long x = seed * 6364136223846793005L + 1442695040888963407L;
        x ^= x >>> 33;
        x *= 0xff51afd7ed558ccdL;
        x ^= x >>> 33;
        return (int) Math.floorMod(x, Math.max(1, n));
    }

    // ---- confetti and winner ----

    public static void confettiStart() {
        CONFETTI.clear();
        for (int i = 0; i < 90; i++) {
            Piece p = new Piece();
            p.x = RANDOM.nextFloat();
            p.y = -RANDOM.nextFloat();
            p.vy = 0.15f + RANDOM.nextFloat() * 0.25f;
            p.vx = (RANDOM.nextFloat() - 0.5f) * 0.08f;
            p.spin = RANDOM.nextFloat() * 6.28f;
            p.color = COLORS[RANDOM.nextInt(COLORS.length)];
            CONFETTI.add(p);
        }
        confettiStart = Plus.now();
        lastFrame = 0;
        confetti = true;
    }

    public static void confettiStop() {
        confetti = false;
        CONFETTI.clear();
    }

    public static void confettiTick() {
        if (!confetti) return;
        long now = Plus.now();
        float dt = lastFrame == 0 ? 0.016f : Math.min(0.1f, (now - lastFrame) / 1000f);
        lastFrame = now;
        if (now - confettiStart > 3000) {
            confettiStop();
            return;
        }
        for (Piece p : CONFETTI) {
            p.y += p.vy * dt;
            p.x += p.vx * dt;
            p.spin += 0.12f;
            if (p.y > 1.1f) {
                p.y = -0.05f;
                p.x = RANDOM.nextFloat();
            }
        }
    }

    public static boolean confettiOn() { return confetti; }

    /** Confetti and the scaled, blinking winner name. */
    public static void banner(GuiGraphicsExtractor g, Font font, int width, int height, String winner) {
        float p = Win.progress();
        if (p >= 1 || winner.isEmpty()) return;
        if (confetti) {
            for (Piece c : CONFETTI) {
                int x = (int) (c.x * width), y = (int) (c.y * height);
                g.fill(x, y, x + 3 + (int) (Math.abs(Math.cos(c.spin)) * 3), y + 4, c.color);
            }
        }
        int cx = width / 2, cy = height / 2;
        float scale = 1 + (float) Math.sin(Math.PI * Math.min(1, p * 2)) * 0.6f;
        int color = (Plus.now() / 120) % 2 == 0 ? 0xFFFFD700 : 0xFFFFFFFF;
        g.pose().pushMatrix();
        g.pose().translate(cx, cy);
        g.pose().scale(scale, scale);
        g.centeredText(font, "WINNER: " + winner, 0, 0, color);
        g.pose().popMatrix();
    }
}
