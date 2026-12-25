package com.pixel.pixelbank;

import com.pixel.pixelbank.core.Ledger;
import com.pixel.pixelbank.net.Network;
import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.RegistryObject;

import java.util.*;

/** Server side of the ATM. The client is never trusted with who is logged in. */
public class BankService {
    private static class Session {
        BlockPos pos;
        UUID account;      // null when no card is inserted
        String serial = "";
        boolean authed;
    }

    private static final Map<UUID, Session> SESSIONS = new HashMap<>();
    private static final long MAX_WITHDRAWAL = 100_000;

    private static Ledger.Account own(ServerPlayerEntity player) {
        BankData data = BankData.get(player.server);
        Ledger.Account a = data.ledger.open(player.getUUID(), player.getGameProfile().getName());
        data.setDirty();
        return a;
    }

    public static void openAtm(ServerPlayerEntity player, BlockPos pos) {
        own(player);
        Session s = new Session();
        s.pos = pos;
        ItemStack card = player.getMainHandItem();
        if (!DebitCardItem.isBound(card)) card = player.getOffhandItem();
        String message = "";
        if (DebitCardItem.isBound(card)) {
            UUID id = card.getTag().getUUID("account");
            Ledger.Account a = BankData.get(player.server).ledger.accounts.get(id);
            if (a == null || !a.cardSerial.equals(card.getTag().getString("serial"))) {
                message = "This card has been cancelled";
            } else if (a.blocked()) {
                message = "Card blocked. The owner must order a new one";
            } else {
                s.account = id;
                s.serial = a.cardSerial;
            }
        }
        SESSIONS.put(player.getUUID(), s);
        send(player, s, message, true);
    }

    public static void handle(ServerPlayerEntity player, Network.Action m) {
        Session s = SESSIONS.get(player.getUUID());
        if (s == null || !s.pos.equals(m.pos)) return;
        if (m.type == Network.LOGOUT) {
            SESSIONS.remove(player.getUUID());
            return;
        }
        BankData data = BankData.get(player.server);
        Ledger ledger = data.ledger;
        String message = "";

        if (m.type == Network.ISSUE) {
            // Always for the player's own account, never the inserted card's.
            Ledger.Account a = own(player);
            String serial = ledger.issueCard(player.getUUID(), m.text);
            if (serial == null) message = "PIN must be 4 digits";
            else {
                give(player, DebitCardItem.create(player.getUUID(), serial, a.name, a.iban));
                s.account = player.getUUID();
                s.serial = serial;
                s.authed = false;
                message = "Card ready. Enter your PIN";
            }
        } else {
            Ledger.Account a = s.account == null ? null : ledger.accounts.get(s.account);
            if (a == null || !a.cardSerial.equals(s.serial) || !hasCard(player, s.serial)) {
                s.account = null;
                s.authed = false;
                send(player, s, "Card removed", false);
                return;
            }
            if (m.type == Network.PIN) {
                s.authed = ledger.checkPin(s.account, m.text);
                if (!s.authed) {
                    if (a.blocked()) {
                        s.account = null;
                        message = "Card blocked after 3 wrong PINs";
                    } else {
                        message = "Wrong PIN. " + (Ledger.MAX_PIN_ATTEMPTS - a.failedPins) + " tries left";
                    }
                }
            } else if (!s.authed) {
                return;
            } else if (m.type == Network.DEPOSIT) {
                message = depositAll(player, ledger, s.account);
            } else if (m.type == Network.WITHDRAW) {
                message = withdraw(player, ledger, s.account, m.amount);
            } else if (m.type == Network.TRANSFER) {
                UUID target = ledger.findByIban(m.text);
                if (!Ledger.validIban(m.text) || target == null) message = "Unknown IBAN";
                else if (target.equals(s.account)) message = "That is this account";
                else if (!ledger.transfer(s.account, target, m.amount)) message = "Not enough money";
                else message = "Sent " + Ledger.format(m.amount) + " to " + ledger.accounts.get(target).name;
            } else if (m.type == Network.CHANGE_PIN) {
                message = ledger.changePin(s.account, m.text) ? "PIN changed" : "PIN must be 4 digits";
            }
        }
        data.setDirty();
        send(player, s, message, false);
    }

    private static void send(ServerPlayerEntity player, Session s, String message, boolean open) {
        Ledger ledger = BankData.get(player.server).ledger;
        Ledger.Account mine = ledger.accounts.get(player.getUUID());
        Ledger.Account a = s.account == null ? mine : ledger.accounts.get(s.account);
        int stage = s.account == null ? Network.NO_CARD : s.authed ? Network.MENU : Network.ENTER_PIN;
        // Balance and history only leave the server after a correct PIN.
        Network.send(player, new Network.State(s.pos, stage, a.name, a.iban,
                s.authed ? a.balance : 0,
                s.authed ? new ArrayList<>(a.history) : new ArrayList<>(),
                message, open));
    }

    private static boolean hasCard(ServerPlayerEntity player, String serial) {
        List<ItemStack> stacks = new ArrayList<>(player.inventory.items);
        stacks.add(player.getOffhandItem());
        for (ItemStack stack : stacks) {
            if (DebitCardItem.isBound(stack) && stack.getTag().getString("serial").equals(serial)) return true;
        }
        return false;
    }

    private static void give(ServerPlayerEntity player, ItemStack stack) {
        if (!player.inventory.add(stack)) player.drop(stack, false);
        player.inventoryMenu.broadcastChanges();
    }

    private static String depositAll(ServerPlayerEntity player, Ledger ledger, UUID account) {
        long total = 0;
        for (ItemStack stack : player.inventory.items) {
            for (Map.Entry<Long, RegistryObject<Item>> cash : PixelBank.CASH.entrySet()) {
                if (!stack.isEmpty() && stack.getItem() == cash.getValue().get()) {
                    long value = cash.getKey() * stack.getCount();
                    if (ledger.deposit(account, value)) {
                        total += value;
                        stack.setCount(0);
                    }
                }
            }
        }
        player.inventory.setChanged();
        player.inventoryMenu.broadcastChanges();
        return total > 0 ? "Deposited " + Ledger.format(total) : "No cash in inventory";
    }

    private static String withdraw(ServerPlayerEntity player, Ledger ledger, UUID account, long amount) {
        if (amount <= 0 || amount % 100 != 0 || amount > MAX_WITHDRAWAL) return "Whole pounds, up to \u00a31000";
        if (!ledger.withdraw(account, amount)) return "Not enough money";
        long left = amount;
        long[] notes = {5000, 2000, 1000, 500, 100};
        for (long note : notes) {
            int count = (int) (left / note);
            left %= note;
            if (count > 0) give(player, new ItemStack(PixelBank.CASH.get(note).get(), count));
        }
        return "Take your cash: " + Ledger.format(amount);
    }
}
