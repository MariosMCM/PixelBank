package com.pixel.pixelbank.core;

import java.util.*;

/** Banking rules in plain Java. All amounts are in pence. */
public class Ledger {
    public static final int HISTORY_LIMIT = 50;
    public static final long MAX_BALANCE = 1_000_000_000_000L;

    public static class Account {
        public String name;
        public long balance;
        public final LinkedList<String> history = new LinkedList<>();

        public void log(String line) {
            history.addFirst(line);
            while (history.size() > HISTORY_LIMIT) history.removeLast();
        }
    }

    public final Map<UUID, Account> accounts = new HashMap<>();

    public Account open(UUID id, String name) {
        Account a = accounts.computeIfAbsent(id, k -> new Account());
        a.name = name;
        return a;
    }

    public boolean deposit(UUID id, long amount) {
        Account a = accounts.get(id);
        if (a == null || amount <= 0 || amount > MAX_BALANCE - a.balance) return false;
        a.balance += amount;
        a.log("+" + format(amount) + "  Cash deposit");
        return true;
    }

    public boolean withdraw(UUID id, long amount) {
        Account a = accounts.get(id);
        if (a == null || amount <= 0 || amount > a.balance) return false;
        a.balance -= amount;
        a.log("-" + format(amount) + "  Cash withdrawal");
        return true;
    }

    public boolean transfer(UUID from, UUID to, long amount) {
        Account a = accounts.get(from), b = accounts.get(to);
        if (a == null || b == null || a == b || amount <= 0 || amount > a.balance
                || amount > MAX_BALANCE - b.balance) return false;
        a.balance -= amount;
        b.balance += amount;
        a.log("-" + format(amount) + "  To " + b.name);
        b.log("+" + format(amount) + "  From " + a.name);
        return true;
    }

    public static String format(long pence) {
        return String.format(Locale.ROOT, "\u00a3%d.%02d", pence / 100, pence % 100);
    }

    /** "12", "12.5", "12,50" to pence; -1 if invalid. */
    public static long parse(String text) {
        String s = text.trim().replace(',', '.');
        if (!s.matches("\\d{1,9}(\\.\\d{1,2})?")) return -1;
        return new java.math.BigDecimal(s).movePointRight(2).longValueExact();
    }
}
