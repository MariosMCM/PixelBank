package com.pixel.pixelbank;

import com.pixel.pixelbank.core.Ledger;
import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fml.RegistryObject;
import net.minecraft.item.Item;

import java.util.Map;


public class BankService {
    public static Ledger.Account account(ServerPlayerEntity player) {
        BankData data = BankData.get(player.server);
        Ledger.Account a = data.ledger.open(player.getUUID(), player.getGameProfile().getName());
        data.setDirty();
        return a;
    }

    public static String depositAll(ServerPlayerEntity player) {
        account(player);
        BankData data = BankData.get(player.server);
        long total = 0;
        for (ItemStack stack : player.inventory.items) {
            for (Map.Entry<Long, RegistryObject<Item>> cash : PixelBank.CASH.entrySet()) {
                if (!stack.isEmpty() && stack.getItem() == cash.getValue().get()) {
                    long value = cash.getKey() * stack.getCount();
                    if (data.ledger.deposit(player.getUUID(), value)) {
                        total += value;
                        stack.setCount(0);
                    }
                }
            }
        }
        data.setDirty();
        player.inventory.setChanged();
        player.inventoryMenu.broadcastChanges();
        return total > 0 ? "Deposited " + Ledger.format(total) : "No cash in inventory";
    }

    public static String withdraw(ServerPlayerEntity player, long amount) {
        account(player);
        RegistryObject<Item> note = PixelBank.CASH.get(amount);
        if (note == null) return "Invalid amount";
        BankData data = BankData.get(player.server);
        if (!data.ledger.withdraw(player.getUUID(), amount)) return "Not enough money";
        data.setDirty();
        ItemStack stack = new ItemStack(note.get());
        if (!player.inventory.add(stack)) player.drop(stack, false);
        player.inventoryMenu.broadcastChanges();
        return "Withdrew " + Ledger.format(amount);
    }

    public static String transfer(ServerPlayerEntity player, String name, long amount) {
        account(player);
        ServerPlayerEntity target = player.server.getPlayerList().getPlayerByName(name);
        if (target == null) return "Player is not online";
        if (target == player) return "You cannot pay yourself";
        if (amount <= 0) return "Invalid amount";
        account(target);
        BankData data = BankData.get(player.server);
        if (!data.ledger.transfer(player.getUUID(), target.getUUID(), amount)) return "Not enough money";
        data.setDirty();
        return "Sent " + Ledger.format(amount);
    }
}
