package sk.gamblerplus;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Gambler+ : Sessions, Tracker, Tools, Auctions and Giveaways. */
public class PlusScreen extends Screen {
    private static Plus.Tab tab = Plus.Tab.SESSIONS;

    public PlusScreen() { super(Component.literal("Gambler+")); }

    @Override
    public boolean isPauseScreen() { return false; }

    @Override
    protected void init() {
        int cx = width / 2;
        for (Plus.Tab value : Plus.Tab.values()) {
            String label = (value == tab ? "[ " : "") + title(value) + (value == tab ? " ]" : "");
            final Plus.Tab target = value;
            button(label, cx - 170 + value.ordinal() * 86, 34, 84, () -> {
                tab = target;
                rebuildWidgets();
            });
        }
        switch (tab) {
            case SESSIONS -> {
                button("+1M win", cx - 170, 66, 106, () -> Plus.earn(1_000_000, "test win", "test"));
                button("1M loss", cx - 60, 66, 106, () -> Plus.lose(1_000_000, "test loss"));
                button("Reset", cx + 50, 66, 106, () -> { Tracker.clear(); Pay.clear(); Store.save(); });
            }
            case PAY -> {
                button("Add pay", cx - 170, 66, 106, () -> Pay.manual("test_viewer", 1_000_000));
                button("W: verify", cx - 60, 66, 106, () -> Plus.message(Pay.press()));
                button("Clear pays", cx + 50, 66, 106, Pay::clear);
            }
            case TRACKER -> {
                button("Reset tracker", cx - 170, 66, 106, () -> { Tracker.clear(); Store.save(); });
                button("Refresh", cx - 60, 66, 106, this::rebuildWidgets);
            }
            case TOOLS -> {
                button(Plus.source == Plus.Source.TWITCH ? "Source: Twitch" : "Source: Manual", cx - 170, 80, 106, () -> {
                    Plus.source = Plus.source == Plus.Source.TWITCH ? Plus.Source.MANUAL : Plus.Source.TWITCH;
                    rebuildWidgets();
                });
                field(cx - 60, 80, 212, Plus.channel, v -> Plus.channel = v);
                button("Connect", cx + 160, 80, 106, Plus::reconnect);
                button("Test player", cx - 170, 106, 106, () -> Plus.onChat("test_player", "!join"));
                button("End round", cx - 60, 106, 106, Plus::finish);
            }
            case AUCTIONS -> {
                field(cx, 66, 420, Plus.item, v -> Plus.item = v);
                field(cx, 90, 420, Plus.minBid, v -> Plus.minBid = v);
                field(cx, 114, 420, Plus.buyNow, v -> Plus.buyNow = v);
                field(cx, 138, 420, Plus.minutes, v -> Plus.minutes = v);
                button("START AUCTION", cx - 170, 164, 106, Plus::auctionStart);
                button("Stop", cx - 60, 164, 106, () -> Plus.auctionLive = false);
                button("Take profit", cx + 50, 164, 106, Plus::playAuction);
            }
            case GIVEAWAYS -> {
                for (int i = 0; i < Plus.GAMES.length; i++) {
                    final int index = i;
                    String label = (i == Plus.gameIndex ? "> " : "") + Plus.GAMES[i];
                    button(label, cx - 170 + i * 110, 66, 106, () -> { Plus.gameIndex = index; rebuildWidgets(); });
                }
                field(cx, 90, 320, Plus.prize, v -> Plus.prize = v);
                button("Time: " + Plus.duration + "s", cx - 170, 116, 106, () -> {
                    Plus.duration = Plus.duration >= 180 ? 30 : Plus.duration + 30;
                    rebuildWidgets();
                });
                button("START GIVEAWAY", cx - 60, 116, 106, Plus::begin);
                button("New", cx + 50, 116, 106, Plus::reset);
            }
        }
    }

    private static String title(Plus.Tab value) {
        return switch (value) {
            case SESSIONS -> "Sessions";
            case PAY -> "Pay";
            case TRACKER -> "Tracker";
            case TOOLS -> "Tools";
            case AUCTIONS -> "Auctions";
            case GIVEAWAYS -> "Giveaways";
        };
    }

    private void button(String label, int x, int y, int w, Runnable action) {
        addRenderableWidget(Button.builder(Component.literal(label), b -> action.run()).bounds(x, y, w, 20).build());
    }

    private void field(int cx, int y, int w, String value, java.util.function.Consumer<String> save) {
        EditBox box = new EditBox(font, cx - w / 2, y, w, 20, Component.empty());
        box.setMaxLength(50);
        box.setValue(value);
        box.setResponder(save);
        addRenderableWidget(box);
    }

    @Override
    public void tick() {
        Plus.tick();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        super.extractRenderState(g, mouseX, mouseY, delta);
        int cx = width / 2;
        switch (tab) {
            case SESSIONS -> {
                long p = Tracker.profit;
                String sign = p < 0 ? "-" : "+";
                int color = p < 0 ? 0xFFFF5555 : 0xFF55FF55;
                g.centeredText(font, "SESSION", cx, 12, 0xFFFFD700);
                g.centeredText(font, sign + Math.abs(p) + " $", cx, 100, color);
                g.centeredText(font, Tracker.streakText(), cx, 118, Tracker.streakColor());
                g.centeredText(font, "Rounds: " + Tracker.rounds + "   Wins: " + Tracker.wins + "   Losses: " + Tracker.losses, cx, 136, 0xFFFFFFFF);
                g.centeredText(font, "Best win " + Tracker.biggest + "   worst loss " + Tracker.biggestLoss, cx, 152, 0xFFFFFFFF);
                g.centeredText(font, "Press W to verify a pay", cx, 170, 0xFFAAAAAA);
            }
            case PAY -> {
                g.centeredText(font, "PAY TRACKER", cx, 12, 0xFFFFD700);
                Pay.Entry e = Pay.current();
                if (e == null) {
                    g.centeredText(font, "No pending pay", cx, 92, 0xFFFFFFFF);
                } else {
                    int color = switch (e.state) {
                        case NEW -> 0xFFFFD700;
                        case VERIFIED -> 0xFF55FF55;
                        case LOSE -> 0xFFFF5555;
                    };
                    g.centeredText(font, "W -> " + e.state, cx, 92, color);
                    g.centeredText(font, e.who + " payed " + e.amount, cx, 110, 0xFFFFFFFF);
                }
                g.centeredText(font, "McMMO timer", cx, 134, 0xFFFFD700);
                long left = Plus.mcmmoLeft();
                if (left > 0) {
                    g.centeredText(font, "ready in " + (left / 1000) + "s", cx, 148, 0xFF55FF55);
                    int w = (int) Math.min(200, left * 200 / 30000);
                    g.fill(cx - 100, 160, cx - 100 + w, 166, 0xFF55FF55);
                } else {
                    g.centeredText(font, "ready", cx, 148, 0xFF55FF55);
                }
                g.centeredText(font, "McMMO tip: " + Plus.mcmmoTip(), cx, 180, 0xFFFFFFFF);
                g.centeredText(font, "Verified " + Pay.verified() + "   Lose " + Pay.lose(), cx, 196, 0xFFAAAAAA);
            }
            case TRACKER -> {
                g.centeredText(font, "TRACKER", cx, 12, 0xFFFFD700);
                g.centeredText(font, "WIN STREAK: " + Tracker.streak, cx, 92, Tracker.streakColor());
                g.centeredText(font, Tracker.streakText() + "   |   best " + Tracker.bestStreak, cx, 108, 0xFFFFFFFF);
                g.centeredText(font, "Profit " + Tracker.profit + "   rounds " + Tracker.rounds, cx, 124, 0xFFFFFFFF);
                java.util.List<Tracker.Row> rows = Tracker.history();
                if (rows.isEmpty()) {
                    g.centeredText(font, "No rounds yet", cx, 150, 0xFFAAAAAA);
                } else {
                    g.text(font, "History", cx - 190, 146, 0xFFAAAAAA);
                    int shown = Math.min(rows.size(), 8);
                    for (int i = 0; i < shown; i++) {
                        Tracker.Row row = rows.get(i);
                        int y = 160 + i * 13;
                        int c = row.won ? 0xFF55FF55 : 0xFFFF5555;
                        g.text(font, (row.won ? "+" : "-") + row.amount + "  " + row.what, cx - 190, y, c);
                        g.text(font, row.who, cx + 60, y, 0xFFDDDDDD);
                    }
                }
            }
            case TOOLS -> {
                g.centeredText(font, "TOOLS", cx, 12, 0xFFFFD700);
                g.text(font, "Twitch channel", cx - 166, 66, 0xFFFFFFFF);
                g.centeredText(font, Plus.source == Plus.Source.TWITCH ? Plus.status : "Chat: manual (Test player)", cx, 136, 0xFFAAAAAA);
                g.centeredText(font, "Chat: !join, !bid and !buy", cx, 152, 0xFFAAAAAA);
            }
            case AUCTIONS -> {
                g.centeredText(font, "AUCTION", cx, 12, 0xFFFFD700);
                g.text(font, "Item", cx - 206, 70, 0xFFFFFFFF);
                g.text(font, "Min bid", cx - 206, 94, 0xFFFFFFFF);
                g.text(font, "Buy now", cx - 206, 118, 0xFFFFFFFF);
                g.text(font, "Minutes", cx - 206, 142, 0xFFFFFFFF);
                if (Plus.auctionLive) {
                    long left = Math.max(0, (Plus.auctionEnds - Plus.now() + 999) / 1000);
                    g.centeredText(font, "LIVE  " + left + "s", cx, 196, 0xFF55FF55);
                    g.centeredText(font, Plus.item + "   min " + Plus.minBid + "   buy now " + Plus.buyNow, cx, 212, 0xFFFFFFFF);
                    g.centeredText(font, "Top bid: " + Plus.topBid
                            + (Plus.topBidder.isEmpty() ? "" : " by " + Plus.topBidder), cx, 228, 0xFFFFD700);
                } else {
                    g.centeredText(font, "No auction running", cx, 200, 0xFFAAAAAA);
                }
            }
            case GIVEAWAYS -> {
                g.centeredText(font, "GIVEAWAYS - " + Plus.game(), cx, 12, 0xFFFFD700);
                if (Plus.live || Plus.finished) {
                    g.fill(0, 0, width, height, 0xCC101018);
                    Anim.render(g, font, width, height);
                    String line = Plus.live
                            ? Plus.secondsLeft() + "s   " + Plus.players.size() + " players   prize " + Plus.prize
                            : "ROUND OVER";
                    g.centeredText(font, line, cx, height - 30, Plus.live ? 0xFFFFFFFF : 0xFFFFD700);
                } else {
                    g.centeredText(font, "Prize", cx, 70, 0xFFFFFFFF);
                    g.centeredText(font, "Players join with !join", cx, 150, 0xFFAAAAAA);
                }
                Anim.banner(g, font, width, height, Plus.winner);
            }
        }
    }
}
