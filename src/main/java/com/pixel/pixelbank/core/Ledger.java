package com.pixel.pixelbank.core;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;

/** Banking rules in plain Java. All amounts are in pence. */
public class Ledger {
    public static final int HISTORY_LIMIT = 50;
    public static final int MAX_PIN_ATTEMPTS = 3;
    public static final long MAX_BALANCE = 1_000_000_000_000L;

    public static class Account {
        public String name;
        public long balance;
        public String iban = "";
        public String pinHash = "";
        public String cardSerial = "";
        public int failedPins;
        public boolean cardEverIssued;
        public long loanDue, loanOriginal;
        public final LinkedList<String> history = new LinkedList<>();

        public void log(String line) {
            history.addFirst(line);
            while (history.size() > HISTORY_LIMIT) history.removeLast();
        }

        public boolean blocked() {
            return failedPins >= MAX_PIN_ATTEMPTS;
        }
    }

    public final Map<UUID, Account> accounts = new HashMap<>();
    private final Random random = new Random();

    public Account open(UUID id, String name) {
        Account a = accounts.computeIfAbsent(id, k -> new Account());
        a.name = name;
        if (a.iban.isEmpty()) {
            String iban;
            do {
                iban = makeIban(random.nextInt(100_000_000));
            } while (findByIban(iban) != null);
            a.iban = iban;
        }
        return a;
    }

    /** Fictional "PX" country code with real mod-97 check digits. */
    public static String makeIban(int number) {
        String bban = "PXBK" + String.format(Locale.ROOT, "%08d", number);
        int check = 98 - mod97(bban + "PX00");
        return "PX" + String.format(Locale.ROOT, "%02d", check) + bban;
    }

    private static int mod97(String s) {
        StringBuilder digits = new StringBuilder();
        for (char c : s.toCharArray()) digits.append(Character.getNumericValue(c));
        return new BigInteger(digits.toString()).mod(BigInteger.valueOf(97)).intValue();
    }

    public static String cleanIban(String s) {
        return s.replaceAll("\\s", "").toUpperCase(Locale.ROOT);
    }

    public static boolean validIban(String s) {
        String i = cleanIban(s);
        return i.matches("PX\\d{2}PXBK\\d{8}") && mod97(i.substring(4) + i.substring(0, 4)) == 1;
    }

    public static String spaced(String iban) {
        return iban.replaceAll("(.{4})(?!$)", "$1 ");
    }

    public UUID findByIban(String iban) {
        String clean = cleanIban(iban);
        for (Map.Entry<UUID, Account> e : accounts.entrySet()) {
            if (e.getValue().iban.equals(clean)) return e.getKey();
        }
        return null;
    }

    /** Replaces any older card and returns the new serial. */
    public String issueCard(UUID id, String pin, long fee, String banker) {
        Account a = accounts.get(id);
        if (a == null || !validPin(pin) || fee < 0) return null;
        boolean replacement = a.cardEverIssued || !a.cardSerial.isEmpty();
        if (replacement && a.balance < fee) return null;
        if (replacement) { a.balance -= fee; a.log("-" + format(fee) + "  Card replacement"); }
        a.cardEverIssued = true;
        a.pinHash = hash(id, pin);
        a.failedPins = 0;
        a.cardSerial = UUID.randomUUID().toString();
        a.log("*  Card issued by " + banker);
        return a.cardSerial;
    }

    public boolean checkPin(UUID id, String pin) {
        Account a = accounts.get(id);
        if (a == null || a.blocked() || a.pinHash.isEmpty()) return false;
        if (a.pinHash.equals(hash(id, pin))) {
            a.failedPins = 0;
            return true;
        }
        a.failedPins++;
        return false;
    }

    public boolean changePin(UUID id, String pin) {
        Account a = accounts.get(id);
        if (a == null || !validPin(pin)) return false;
        a.pinHash = hash(id, pin);
        a.log("*  PIN changed");
        return true;
    }

    public static boolean validPin(String pin) {
        return pin.matches("\\d{4}");
    }

    private static String hash(UUID id, String pin) {
        try {
            byte[] out = MessageDigest.getInstance("SHA-256")
                    .digest((id + ":" + pin).getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(out);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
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

    // One active loan per account; fixed 5% fee, amounts in pence.
    public boolean borrow(UUID id, long amount) {
        Account a = accounts.get(id);
        if (a == null || a.loanDue != 0 || amount < 50000 || amount > 500000
                || amount > MAX_BALANCE - a.balance) return false;
        a.loanOriginal = a.loanDue = amount + (amount * 5 + 99) / 100;
        a.balance += amount;
        a.log("+" + format(amount) + "  Personal loan");
        return true;
    }

    public boolean repay(UUID id, long amount) {
        Account a = accounts.get(id);
        if (a == null || amount <= 0 || amount > a.loanDue || amount > a.balance) return false;
        a.balance -= amount;
        a.loanDue -= amount;
        a.log("-" + format(amount) + "  Loan repayment");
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
