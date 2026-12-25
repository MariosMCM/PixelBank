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
@net.minecraftforge.fml.common.Mod.EventBusSubscriber(modid = PixelBank.MODID)
public class BankService {
    @net.minecraftforge.eventbus.api.SubscribeEvent
    public static void logout(net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event) {
        SESSIONS.remove(event.getPlayer().getUUID());
    }
    @net.minecraftforge.eventbus.api.SubscribeEvent
    public static void tick(net.minecraftforge.event.TickEvent.ServerTickEvent event) {
        if (event.phase == net.minecraftforge.event.TickEvent.Phase.END)
            SESSIONS.entrySet().removeIf(e -> {
                Session s = e.getValue();
                if (System.nanoTime() - s.touched < TIMEOUT) return false;
                s.account = null; s.authed = false; s.token = "";
                send(s.player, s, "Session expired. Reopen ATM", false); return true;
            });
    }
    private static class Session {
        BlockPos pos;
        UUID account;      // null when no card is inserted
        String serial = "";
        boolean authed;
        String token = UUID.randomUUID().toString();
        long touched = System.nanoTime();
        ServerPlayerEntity player;
        net.minecraft.world.World world;
    }

    private static final Map<UUID, Session> SESSIONS = new HashMap<>();
    private static final long TIMEOUT = java.util.concurrent.TimeUnit.MINUTES.toNanos(2);
    private static final long MAX_WITHDRAWAL = 100_000;

    public static void openAtm(ServerPlayerEntity player, BlockPos pos) {
        Session s = new Session();
        s.pos = pos; s.player = player; s.world = player.level;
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
        if (s == null || !s.pos.equals(m.pos) || s.player != player || s.world != player.level) return;
        if (System.nanoTime() - s.touched >= TIMEOUT) {
            SESSIONS.remove(player.getUUID());
            s.account = null; s.authed = false; s.token = "";
            send(player, s, "Session expired. Reopen ATM", false); return;
        }
        if (!s.token.equals(m.token)) return;
        s.token = UUID.randomUUID().toString(); s.touched = System.nanoTime();
        if (m.type == Network.LOGOUT) {
            SESSIONS.remove(player.getUUID());
            return;
        }
        BankData data = BankData.get(player.server);
        Ledger ledger = data.ledger;
        String message = "";

        if (m.type == Network.ISSUE) {
            message = "Visit a banker for a debit card";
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
            } else if (!s.authed || a.blocked()) {
                s.authed = false; send(player, s, "Authentication required", false); return;
            } else if (m.type == Network.BORROW || m.type == Network.REPAY) {
                if (!player.getUUID().equals(s.account)) message = "Use your own card for loans";
                else if (m.type == Network.BORROW) message = ledger.borrow(s.account, m.amount)
                        ? "Loan approved" : "Loan unavailable (500-5000, one active loan)";
                else message = ledger.repay(s.account, m.amount) ? "Repayment successful" : "Invalid repayment or insufficient funds";
            } else if (m.type == Network.DEPOSIT) {
                message = depositExact(player, ledger, s.account, m.amount);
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
        Network.send(player, new Network.State(s.pos, stage, a == null ? "" : a.name, a == null ? "" : a.iban,
                s.authed ? a.balance : 0,
                s.authed ? new ArrayList<>(a.history) : new ArrayList<>(),
                message, open, s.authed ? a.loanDue : 0, s.authed ? a.loanOriginal : 0, s.token));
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

    private static String depositExact(ServerPlayerEntity player, Ledger ledger, UUID account, long amount) {
        if (amount <= 0 || amount % 100 != 0 || amount > MAX_WITHDRAWAL) return "Whole pounds, up to 1000";
        int[] counts = new int[5];
        long[] notes = {5000, 2000, 1000, 500, 100};
        for (ItemStack stack : player.inventory.items) for (int i=0;i<notes.length;i++)
            if (!stack.isEmpty() && stack.getItem() == PixelBank.CASH.get(notes[i]).get()) counts[i] += stack.getCount();
        int[] plan = com.pixel.pixelbank.core.CashPlan.exact((int)(amount/100), counts);
        if (plan == null) return "Not enough exact cash in inventory";
        if (!ledger.deposit(account, amount)) return "Deposit exceeds balance limit";
        for (ItemStack stack : player.inventory.items) for (int i=0;i<notes.length;i++) {
            if (!stack.isEmpty() && stack.getItem() == PixelBank.CASH.get(notes[i]).get()) {
                int take = Math.min(plan[i], stack.getCount()); stack.shrink(take); plan[i] -= take;
            }
        }
        player.inventory.setChanged(); player.inventoryMenu.broadcastChanges();
        return "Deposited " + Ledger.format(amount);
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
