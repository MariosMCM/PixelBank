package com.pixel.pixelbank;

import com.pixel.pixelbank.core.Ledger;
import com.pixel.pixelbank.net.PosPackets;
import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.StringTextComponent;

import java.util.UUID;

/** Server side of the card terminal. */
public class PosService {
    private static final long MAX_SALE = 10_000_000;   // 100,000 pounds
    public static final long PIN_REQUIRED_ABOVE = 10_000;

    private static PosTile tile(ServerPlayerEntity player, BlockPos pos) {
        TileEntity tile = player.level.getBlockEntity(pos);
        return tile instanceof PosTile && ((PosTile) tile).owner != null ? (PosTile) tile : null;
    }

    public static void open(ServerPlayerEntity player, BlockPos pos) {
        PosTile pos1 = tile(player, pos);
        if (pos1 != null) send(player, pos1, "", true, false);
    }

    public static void handle(ServerPlayerEntity player, PosPackets.Action m) {
        PosTile terminal = tile(player, m.pos);
        if (terminal == null) return;
        if (!terminal.revision.equals(m.revision)) { send(player, terminal, "Sale changed", false, false); return; }
        boolean merchant = player.getUUID().equals(terminal.owner);

        if (m.type == PosPackets.SET) {
            if (!merchant || m.amount < 0 || m.amount > MAX_SALE) return;
            terminal.amount = m.amount; terminal.revision = UUID.randomUUID().toString();
            terminal.setChanged();
            send(player, terminal, m.amount == 0 ? "Sale cancelled" : "Waiting for payment", false, false);
        } else if (m.type == PosPackets.PAY && !merchant) {
            pay(player, terminal, m);
        }
    }

    private static void pay(ServerPlayerEntity player, PosTile terminal, PosPackets.Action m) {
        // The customer must pay exactly the amount they were shown.
        if (terminal.amount <= 0 || m.amount != terminal.amount) {
            send(player, terminal, "The amount changed, please check", false, false);
            return;
        }
        ItemStack card = player.getMainHandItem();
        if (!DebitCardItem.isBound(card)) card = player.getOffhandItem();
        if (!DebitCardItem.isBound(card)) {
            send(player, terminal, "Hold your card", false, false);
            return;
        }
        BankData data = BankData.get(player.server);
        Ledger ledger = data.ledger;
        UUID id = card.getTag().getUUID("account");
        Ledger.Account a = ledger.accounts.get(id);
        String message;
        boolean paid = false;
        long saleAmount = terminal.amount;
        ledger.open(terminal.owner, terminal.ownerName);
        if (a == null || !a.cardSerial.equals(card.getTag().getString("serial"))) {
            message = "Card declined: cancelled card";
        } else if (a.blocked()) {
            message = "Card declined: blocked";
        } else if (terminal.amount > PIN_REQUIRED_ABOVE && !ledger.checkPin(id, m.pin)) {
            message = a.blocked() ? "Card blocked after 3 wrong PINs" : "Wrong PIN";
        } else if (id.equals(terminal.owner)) {
            message = "You cannot pay your own terminal";
        } else if (!ledger.transfer(id, terminal.owner, terminal.amount)) {
            message = "Card declined: not enough money";
        } else {
            paid = true;
            message = "Payment approved";
            ServerPlayerEntity owner = player.server.getPlayerList().getPlayer(terminal.owner);
            if (owner != null) {
                owner.displayClientMessage(new StringTextComponent(
                        "PixelBank: " + Ledger.format(terminal.amount) + " received from " + a.name), true);
            }
            terminal.amount = 0; terminal.revision = UUID.randomUUID().toString();
            terminal.setChanged();
        }
        data.setDirty();
        if (paid) {
            PosPackets.send(player, new PosPackets.State(terminal.getBlockPos(), false,
                    terminal.ownerName, saleAmount, message, false, true, terminal.revision));
            ServerPlayerEntity owner = player.server.getPlayerList().getPlayer(terminal.owner);
            if (owner != null) PosPackets.send(owner, new PosPackets.State(terminal.getBlockPos(), true,
                    terminal.ownerName, saleAmount, message, false, true, terminal.revision));
        } else send(player, terminal, message, false, false);
    }

    private static void send(ServerPlayerEntity player, PosTile terminal, String message,
                             boolean open, boolean paid) {
        PosPackets.send(player, new PosPackets.State(terminal.getBlockPos(),
                player.getUUID().equals(terminal.owner), terminal.ownerName,
                terminal.amount, message, open, paid, terminal.revision));
    }
}
