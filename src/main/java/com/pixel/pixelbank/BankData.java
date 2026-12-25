package com.pixel.pixelbank;

import com.pixel.pixelbank.core.Ledger;
import net.minecraft.nbt.CompoundNBT;
import net.minecraft.nbt.ListNBT;
import net.minecraft.nbt.StringNBT;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.storage.WorldSavedData;

import java.util.Map;
import java.util.UUID;

public class BankData extends WorldSavedData {
    public final Ledger ledger = new Ledger();
    public final java.util.Set<UUID> bankers = new java.util.HashSet<>();

    public BankData() {
        super(PixelBank.MODID);
    }

    public static BankData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(BankData::new, PixelBank.MODID);
    }

    @Override
    public void load(CompoundNBT tag) {
        ledger.accounts.clear();
        bankers.clear();
        ListNBT staff = tag.getList("bankers", 8);
        for (int i=0;i<staff.size();i++) bankers.add(UUID.fromString(staff.getString(i)));
        ListNBT list = tag.getList("accounts", 10);
        for (int i = 0; i < list.size(); i++) {
            CompoundNBT t = list.getCompound(i);
            Ledger.Account a = ledger.open(t.getUUID("id"), t.getString("name"));
            a.balance = t.getLong("balance");
            a.loanDue = t.getLong("loanDue");
            a.loanOriginal = t.getLong("loanOriginal");
            if (t.contains("iban")) a.iban = t.getString("iban");
            a.pinHash = t.getString("pin");
            a.cardSerial = t.getString("card");
            a.cardEverIssued = t.getBoolean("cardEverIssued") || !a.cardSerial.isEmpty();
            a.failedPins = t.getInt("failed");
            ListNBT history = t.getList("history", 8);
            for (int j = 0; j < history.size(); j++) a.history.add(history.getString(j));
        }
    }

    @Override
    public CompoundNBT save(CompoundNBT tag) {
        ListNBT list = new ListNBT();
        for (Map.Entry<UUID, Ledger.Account> e : ledger.accounts.entrySet()) {
            CompoundNBT t = new CompoundNBT();
            t.putUUID("id", e.getKey());
            t.putString("name", e.getValue().name);
            t.putLong("balance", e.getValue().balance);
            t.putLong("loanDue", e.getValue().loanDue);
            t.putLong("loanOriginal", e.getValue().loanOriginal);
            t.putString("iban", e.getValue().iban);
            t.putString("pin", e.getValue().pinHash);
            t.putString("card", e.getValue().cardSerial);
            t.putBoolean("cardEverIssued", e.getValue().cardEverIssued);
            t.putInt("failed", e.getValue().failedPins);
            ListNBT history = new ListNBT();
            for (String line : e.getValue().history) history.add(StringNBT.valueOf(line));
            t.put("history", history);
            list.add(t);
        }
        tag.put("accounts", list);
        ListNBT staff = new ListNBT();
        for (UUID id : bankers) staff.add(StringNBT.valueOf(id.toString()));
        tag.put("bankers", staff);
        return tag;
    }
}
