package com.pixel.pixelbank.net;

import com.pixel.pixelbank.BankService;
import com.pixel.pixelbank.PixelBank;
import com.pixel.pixelbank.client.ClientHandler;
import com.pixel.pixelbank.core.Ledger;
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
    private static final String VERSION = "1";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(PixelBank.MODID, "main"), () -> VERSION, VERSION::equals, VERSION::equals);

    public static final int DEPOSIT = 0, WITHDRAW = 1, TRANSFER = 2;

    public static class Action {
        public final BlockPos pos;
        public final int type;
        public final long amount;
        public final String target;

        public Action(BlockPos pos, int type, long amount, String target) {
            this.pos = pos;
            this.type = type;
            this.amount = amount;
            this.target = target;
        }

        static void encode(Action m, PacketBuffer b) {
            b.writeBlockPos(m.pos);
            b.writeByte(m.type);
            b.writeLong(m.amount);
            b.writeUtf(m.target, 16);
        }

        static Action decode(PacketBuffer b) {
            return new Action(b.readBlockPos(), b.readByte(), b.readLong(), b.readUtf(16));
        }

        static void handle(Action m, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> {
                ServerPlayerEntity p = ctx.get().getSender();
                // Only accept requests from a living player standing at an ATM.
                if (p == null || !p.isAlive()
                        || p.distanceToSqr(m.pos.getX() + 0.5, m.pos.getY() + 0.5, m.pos.getZ() + 0.5) > 64
                        || !p.level.getBlockState(m.pos).is(PixelBank.ATM.get())) return;
                String message;
                if (m.type == DEPOSIT) message = BankService.depositAll(p);
                else if (m.type == WITHDRAW) message = BankService.withdraw(p, m.amount);
                else if (m.type == TRANSFER) message = BankService.transfer(p, m.target, m.amount);
                else return;
                sendState(p, m.pos, message);
            });
            ctx.get().setPacketHandled(true);
        }
    }

    public static class State {
        public final BlockPos pos;
        public final long balance;
        public final List<String> history;
        public final String message;

        public State(BlockPos pos, long balance, List<String> history, String message) {
            this.pos = pos;
            this.balance = balance;
            this.history = history;
            this.message = message;
        }

        static void encode(State m, PacketBuffer b) {
            b.writeBlockPos(m.pos);
            b.writeLong(m.balance);
            b.writeVarInt(m.history.size());
            for (String line : m.history) b.writeUtf(line, 128);
            b.writeUtf(m.message, 128);
        }

        static State decode(PacketBuffer b) {
            BlockPos pos = b.readBlockPos();
            long balance = b.readLong();
            int size = b.readVarInt();
            List<String> history = new ArrayList<>();
            for (int i = 0; i < size; i++) history.add(b.readUtf(128));
            return new State(pos, balance, history, b.readUtf(128));
        }

        static void handle(State m, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() ->
                    DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientHandler.show(m)));
            ctx.get().setPacketHandled(true);
        }
    }

    public static void register() {
        CHANNEL.registerMessage(0, Action.class, Action::encode, Action::decode, Action::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(1, State.class, State::encode, State::decode, State::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }

    public static void sendState(ServerPlayerEntity player, BlockPos pos, String message) {
        Ledger.Account a = BankService.account(player);
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                new State(pos, a.balance, new ArrayList<>(a.history), message));
    }
}
