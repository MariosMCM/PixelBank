package com.pixel.pixelbank.net;

import com.pixel.pixelbank.BankService;
import com.pixel.pixelbank.PixelBank;
import com.pixel.pixelbank.client.ClientHandler;
import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.network.NetworkDirection;
import net.minecraftforge.fml.network.NetworkEvent;
import net.minecraftforge.fml.network.NetworkRegistry;
import net.minecraftforge.fml.network.PacketDistributor;
import net.minecraftforge.fml.network.simple.SimpleChannel;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

public class Network {
    private static final String VERSION = "7";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(PixelBank.MODID, "main"), () -> VERSION, VERSION::equals, VERSION::equals);

    public static final int PIN = 0, ISSUE = 1, DEPOSIT = 2, WITHDRAW = 3, TRANSFER = 4, CHANGE_PIN = 5, LOGOUT = 6, BORROW = 7, REPAY = 8;
    public static final int NO_CARD = 0, ENTER_PIN = 1, MENU = 2;

    public static class Action {
        public final BlockPos pos;
        public final int type;
        public final long amount;
        public final String text;
        public final String token;

        public Action(BlockPos pos, int type, long amount, String text, String token) {
            this.pos = pos;
            this.type = type;
            this.amount = amount;
            this.text = text; this.token = token;
        }

        static void encode(Action m, PacketBuffer b) {
            b.writeBlockPos(m.pos);
            b.writeByte(m.type);
            b.writeLong(m.amount);
            b.writeUtf(m.text, 32); b.writeUtf(m.token, 36);
        }

        static Action decode(PacketBuffer b) {
            return new Action(b.readBlockPos(), b.readByte(), b.readLong(), b.readUtf(32), b.readUtf(36));
        }

        static void handle(Action m, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> {
                ServerPlayerEntity p = ctx.get().getSender();
                // Only accept requests from a living player standing at an ATM.
                if (p == null || !p.isAlive()
                        || p.distanceToSqr(m.pos.getX() + 0.5, m.pos.getY() + 0.5, m.pos.getZ() + 0.5) > 64
                        || !p.level.getBlockState(m.pos).is(PixelBank.ATM.get())) return;
                BankService.handle(p, m);
            });
            ctx.get().setPacketHandled(true);
        }
    }

    public static class State {
        public final BlockPos pos;
        public final int stage;
        public final String holder, iban;
        public final long balance, loanDue, loanOriginal;
        public final List<String> history;
        public final String message;
        public final boolean open;
        public final String token;

        public State(BlockPos pos, int stage, String holder, String iban, long balance,
                     List<String> history, String message, boolean open, long loanDue, long loanOriginal, String token) {
            this.pos = pos;
            this.stage = stage;
            this.holder = holder;
            this.iban = iban;
            this.balance = balance;
            this.loanDue = loanDue;
            this.loanOriginal = loanOriginal;
            this.history = history;
            this.message = message;
            this.open = open; this.token = token;
        }

        static void encode(State m, PacketBuffer b) {
            b.writeBlockPos(m.pos);
            b.writeByte(m.stage);
            b.writeUtf(m.holder, 40);
            b.writeUtf(m.iban, 32);
            b.writeLong(m.balance);
            b.writeVarInt(m.history.size());
            for (String line : m.history) b.writeUtf(line, 128);
            b.writeUtf(m.message, 128);
            b.writeBoolean(m.open);
            b.writeLong(m.loanDue);
            b.writeLong(m.loanOriginal); b.writeUtf(m.token, 36);
        }

        static State decode(PacketBuffer b) {
            BlockPos pos = b.readBlockPos();
            int stage = b.readByte();
            String holder = b.readUtf(40), iban = b.readUtf(32);
            long balance = b.readLong();
            int size = b.readVarInt();
            List<String> history = new ArrayList<>();
            for (int i = 0; i < size; i++) history.add(b.readUtf(128));
            return new State(pos, stage, holder, iban, balance, history, b.readUtf(128), b.readBoolean(), b.readLong(), b.readLong(), b.readUtf(36));
        }

        static void handle(State m, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() ->
                    DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientHandler.show(m)));
            ctx.get().setPacketHandled(true);
        }
    }

    public static void register() {
        PosPackets.register();
        BankerPackets.register();
        CHANNEL.registerMessage(0, Action.class, Action::encode, Action::decode, Action::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(1, State.class, State::encode, State::decode, State::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }

    public static void send(ServerPlayerEntity player, State state) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), state);
    }
}
