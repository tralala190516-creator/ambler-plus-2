package sk.gamblerplus;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.function.LongSupplier;
import javax.net.ssl.SSLSocketFactory;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/** Mod state: chat, auctions and giveaways. Keeps running when the GUI is closed. */
public final class Plus {
    public enum Tab { SESSIONS, PAY, TRACKER, TOOLS, AUCTIONS, GIVEAWAYS }
    public enum Source { MANUAL, TWITCH }

    // ---- Sessions ----
    public static volatile int wins, losses;
    public static volatile long biggestWin, biggestLoss;

    // ---- Auction ----
    public static volatile String item = "Diamond Sword", minBid = "1000000", buyNow = "5000000", minutes = "5";
    public static volatile String topBidder = "";
    public static volatile long topBid;
    public static volatile long auctionEnds;
    public static volatile boolean auctionLive;

    // ---- Giveaway ----
    public static final String[] GAMES = {"Escape the Police", "Spin the Wheel", "Zombie Apocalypse"};
    public static volatile int gameIndex;
    public static volatile int duration = 60;
    public static volatile String prize = "1000000";
    public static final Set<String> players = new LinkedHashSet<>();
    public static volatile String winner = "";
    public static volatile long start;
    public static volatile boolean live, finished;

    // ---- Chat ----
    public static volatile Source source = Source.MANUAL;
    public static volatile String channel = "", status = "Not connected";
    private static volatile Socket socket;
    private static volatile int session;
    private static final Random RANDOM = new Random();
    public static LongSupplier clock = System::currentTimeMillis;

    // ---- McMMO style timer ----
    private static volatile long mcmmoStart;
    private static final long MCMMO_MS = 30000L;
    private static final String[] MCMMO_TIPS = {
        "Pay first, then swing", "Use /pay 1 to keep the log clean",
        "Ask for the pay screenshot", "Short names pay faster"
    };

    private Plus() { }

    public static long now() { return clock.getAsLong(); }

    public static String game() { return GAMES[Math.max(0, Math.min(gameIndex, GAMES.length - 1))]; }

    public static long seed() { return start * 31L + gameIndex * 7L; }

    /** Adds profit and writes it to the tracker. */
    public static void earn(long amount, String what, String who) {
        Tracker.add(what, who, amount, true);
        sync();
        Store.save();
    }

    /** Adds a loss and writes it to the tracker. */
    public static void lose(long amount, String what) {
        Tracker.add(what, "-", amount, false);
        sync();
        Store.save();
    }

    private static void sync() {
        wins = Tracker.wins;
        losses = Tracker.losses;
        biggestWin = Tracker.biggest;
        biggestLoss = Tracker.biggestLoss;
    }

    /** Sends a line into the player's own chat. */
    public static void message(String text) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) mc.player.sendSystemMessage(Component.literal("[Gambler+] " + text));
    }

    // ---- McMMO timer ----

    public static void mcmmoStart() {
        mcmmoStart = now();
        Store.save();
    }

    public static long mcmmoStartTime() { return mcmmoStart; }

    public static long mcmmoLeft() {
        long left = MCMMO_MS - (now() - mcmmoStart);
        return Math.max(0, left);
    }

    public static String mcmmoTip() { return MCMMO_TIPS[(int) (now() / 10000 % MCMMO_TIPS.length)]; }

    // ---- auction ----

    public static void auctionStart() {
        int m;
        try {
            m = Integer.parseInt(minutes.trim());
        } catch (NumberFormatException e) {
            m = 5;
        }
        topBid = 0;
        topBidder = "";
        auctionEnds = now() + Math.max(1, Math.min(m, 600)) * 60000L;
        auctionLive = true;
    }

    public static void playAuction() {
        if (topBidder.isEmpty()) return;
        String who = topBidder;
        long price = topBid;
        auctionLive = false;
        winner = who;
        Tracker.auction(item, who, price);
        sync();
        Store.save();
        Win.start();
    }

    // ---- giveaway ----

    public static void begin() {
        players.clear();
        winner = "";
        start = now();
        live = true;
        finished = false;
        Win.stop();
    }

    public static void finish() {
        if (!players.isEmpty()) {
            List<String> all = new ArrayList<>(players);
            Collections.shuffle(all, RANDOM);
            winner = all.get(0);
            Tracker.giveaway(game(), winner, prizeValue());
            sync();
            Store.save();
        }
        live = false;
        finished = true;
        Win.start();
    }

    public static long prizeValue() {
        String digits = prize.replaceAll("[^0-9]", "");
        return digits.isEmpty() ? 0 : Long.parseLong(digits);
    }

    public static float progress() {
        if (!live) return 1;
        float p = (now() - start) / (duration * 1000f);
        return Math.max(0, Math.min(1, p));
    }

    public static long secondsLeft() {
        return Math.max(0, (start + duration * 1000L - now() + 999) / 1000);
    }

    public static void reset() {
        live = false;
        finished = false;
        players.clear();
        winner = "";
        Win.stop();
    }

    public static void tick() {
        Win.update();
        if (live && now() - start >= duration * 1000L) finish();
    }

    /** One chat line. */
    public static void onChat(String user, String text) {
        String message = text.trim();
        String lower = message.toLowerCase();
        if (lower.equals("!join") || lower.equals("-join")) {
            if (live) players.add(user);
            return;
        }
        if (lower.startsWith("!bid ")) {
            String digits = message.substring(5).replaceAll("[^0-9]", "");
            if (!digits.isEmpty()) {
                long amount = Long.parseLong(digits);
                if (amount > topBid && auctionLive) {
                    topBid = amount;
                    topBidder = user;
                }
            }
            return;
        }
        if (lower.equals("!buy") && auctionLive && !topBidder.isEmpty()) {
            winner = topBidder;
            auctionLive = false;
            playAuction();
            return;
        }
        if (lower.startsWith("!mctimer") || lower.startsWith("!mcmmo")) {
            mcmmoStart();
            message("McMMO timer started");
            return;
        }
        Pay.fromChat(user, message);
    }

    // ---- chat ----

    public static void reconnect() {
        String name = channel.trim().toLowerCase().replaceAll("[^a-z0-9_]", "");
        if (name.isEmpty()) {
            status = "Enter a channel name";
            return;
        }
        close();
        int my = ++session;
        status = "Connecting...";
        Thread thread = new Thread(() -> run(name, my), "gambler-plus-chat");
        thread.setDaemon(true);
        thread.start();
    }

    private static void close() {
        try {
            if (socket != null) socket.close();
        } catch (IOException ignored) {
            // closing, nothing to report
        }
    }

    private static void run(String channel, int my) {
        try (Socket s = SSLSocketFactory.getDefault().createSocket("irc.chat.twitch.tv", 6697)) {
            socket = s;
            BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
            Writer out = new OutputStreamWriter(s.getOutputStream(), StandardCharsets.UTF_8);
            out.write("NICK justinfan" + (10000 + (int) (Math.random() * 80000)) + "\r\nJOIN #" + channel + "\r\n");
            out.flush();
            String line;
            while (my == session && (line = in.readLine()) != null) {
                if (line.startsWith("PING")) {
                    out.write("PONG :tmi.twitch.tv\r\n");
                    out.flush();
                    continue;
                }
                if (line.contains(" JOIN #")) status = "Connected: " + channel;
                int msg = line.indexOf(" PRIVMSG #");
                int bang = line.indexOf('!');
                int textStart = msg < 0 ? -1 : line.indexOf(" :", msg);
                if (msg < 0 || bang < 1 || textStart < 0) continue;
                String user = line.substring(1, bang);
                String body = line.substring(textStart + 2);
                Minecraft.getInstance().execute(() -> onChat(user, body));
            }
            if (my == session) status = "Disconnected";
        } catch (IOException e) {
            if (my == session) status = "Connection error";
        }
    }
}
