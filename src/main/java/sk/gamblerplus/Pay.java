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

    /** Chat hlasi pay: "X payed you 5000000" alebo "X sent you 5m". */
    public static synchronized boolean fromChat(String user, String message) {
        String lower = message.toLowerCase();
        boolean looksLikePay = (lower.contains("pay") || lower.contains("sent"))
                && (lower.contains("you") || lower.contains("me"));
        if (!looksLikePay) return false;
        long amount = amountOf(lower);
        PENDING.add(new Entry(user, amount, message.trim(), Plus.now()));
        if (current == null) current = PENDING.get(PENDING.size() - 1);
        return true;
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
            if (PENDING.isEmpty()) return "Nikto ti nepaynul";
            current = PENDING.get(PENDING.size() - 1);
        }
        if (current.state == State.NEW) {
            current.state = State.VERIFIED;
            Plus.earn(current.amount, "Pay od " + current.who, current.who);
            return "VERIFIED: " + current.who + " paynul " + current.amount;
        }
        current.state = State.LOSE;
        Plus.lose(current.amount, "Pay LOSE: " + current.who);
        current = null;
        return "LOSE: oznacene ako neplatne";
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
