package sk.gamblerplus;

import java.util.ArrayList;
import java.util.List;

/** Pay tracker: kto mi paynul a ci to sedelo. */
public final class Pay {
    public enum State { NEW, VERIFIED, LOSE }

    public static class Entry {
        public final String who;
        public final long amount;
        public final String note;
        public long when;
        public State state = State.NEW;

        Entry(String who, long amount, String note, long when) {
            this.who = who;
            this.amount = amount;
            this.note = note;
            this.when = when;
        }
    }

    private static final List<Entry> PENDING = new ArrayList<>();
    /** Hrac, ktoreho prave riesime cez klavesu W. */
    private static Entry current;

    private Pay() { }

    /**
     * Rozpozna pay z chatu. Server pise napriklad:
     *   You received $1 from Marekxnex
     *   Marekxnex payed you $1
     *   Marekxnex sent you 5m
     * Hrac je vzdy ten, kto paynul; mod ho da do fronty a ponukne W / L.
     */
    public static synchronized boolean fromChat(String user, String message) {
        String lower = message.toLowerCase();
        boolean got = lower.contains("received") || lower.contains("recieved")
                || lower.contains("payed") || lower.contains("paid")
                || lower.contains("sent") || lower.contains("pay");
        boolean aboutMe = lower.contains("you") || lower.contains("me") || lower.contains("$");
        if (!got || !aboutMe) return false;

        String who = payer(message, user);
        long amount = amountOf(lower);
        PENDING.add(new Entry(who, amount, message.trim(), Plus.now()));
        if (current == null) current = PENDING.get(PENDING.size() - 1);
        // hned do chatu: kto paynul a kolko, aby sa dalo rozhodnut
        Plus.message("PAY: " + who + " $" + amount + "   W = verify   W again = L (lose)");
        return true;
    }

    /** Meno platiaceho: "from Marekxnex" alebo "Marekxnex payed you". */
    private static String payer(String message, String fallback) {
        String lower = message.toLowerCase();
        int from = lower.indexOf(" from ");
        if (from >= 0) {
            String rest = message.substring(from + 6).trim();
            int space = rest.indexOf(' ');
            String name = space < 0 ? rest : rest.substring(0, space);
            name = name.replaceAll("[^A-Za-z0-9_]", "");
            if (!name.isEmpty()) return name;
        }
        int payed = lower.indexOf(" payed");
        if (payed < 0) payed = lower.indexOf(" paid");
        if (payed < 0) payed = lower.indexOf(" sent");
        if (payed > 0) {
            String name = message.substring(0, payed).replaceAll("[^A-Za-z0-9_]", "");
            if (!name.isEmpty()) return name;
        }
        return fallback;
    }

    /** Rucne pridanie, ked niekto payne mimo chatu. */
    public static synchronized void manual(String user, long amount) {
        Entry e = new Entry(user, amount, "manual", Plus.now());
        PENDING.add(e);
        if (current == null) current = e;
    }

    /** Cislo z textu: 5m -> 5000000, 500k -> 500000, inak samotne cislo. */
    public static long amountOf(String text) {
        String digits = text.replaceAll("[^0-9km]", "");
        long mult = 1;
        if (digits.endsWith("m")) {
            mult = 1_000_000L;
            digits = digits.substring(0, digits.length() - 1);
        } else if (digits.endsWith("k")) {
            mult = 1_000L;
            digits = digits.substring(0, digits.length() - 1);
        }
        digits = digits.replaceAll("[^0-9]", "");
        if (digits.isEmpty()) return 0;
        try {
            return Long.parseLong(digits) * mult;
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** Stlacenie W: NEW -> VERIFIED, VERIFIED -> LOSE. */
    public static synchronized String press() {
        if (current == null) {
            if (PENDING.isEmpty()) return "Nothing to verify";
            current = PENDING.get(PENDING.size() - 1);
        }
        if (current.state == State.NEW) {
            current.state = State.VERIFIED;
            Plus.earn(current.amount, "Pay from " + current.who, current.who);
            return "W - VERIFIED: " + current.who + " $" + current.amount;
        }
        current.state = State.LOSE;
        Plus.lose(current.amount, "Pay L: " + current.who);
        String who = current.who;
        current = null;
        return "L - LOSE: " + who + " marked as invalid";
    }

    public static synchronized Entry current() {
        return current;
    }

    public static synchronized List<Entry> all() {
        return new ArrayList<>(PENDING);
    }

    public static synchronized void clear() {
        PENDING.clear();
        current = null;
    }

    public static synchronized int verified() {
        int n = 0;
        for (Entry e : PENDING) if (e.state == State.VERIFIED) n++;
        return n;
    }

    public static synchronized int lose() {
        int n = 0;
        for (Entry e : PENDING) if (e.state == State.LOSE) n++;
        return n;
    }
}
