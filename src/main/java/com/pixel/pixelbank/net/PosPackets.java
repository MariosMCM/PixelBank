package com.pixel.pixelbank.net;

import com.pixel.pixelbank.PixelBank;
import com.pixel.pixelbank.PosService;
import com.pixel.pixelbank.client.ClientHandler;
import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.network.NetworkDirection;
import net.minecraftforge.fml.network.NetworkEvent;
import net.minecraftforge.fml.network.PacketDistributor;

import java.util.Optional;
import java.util.function.Supplier;

public class PosPackets {
    public static final int SET = 0, PAY = 1;

    public static class Action {
        public final BlockPos pos;
        public final int type;
        public final long amount;
        public final String pin, revision;

        public Action(BlockPos pos, int type, long amount, String pin, String revision) {
            this.pos = pos;
            this.type = type;
            this.amount = amount;
            this.pin = pin; this.revision = revision;
        }

        static void encode(Action m, PacketBuffer b) {
            b.writeBlockPos(m.pos);
            b.writeByte(m.type);
            b.writeLong(m.amount);
            b.writeUtf(m.pin, 8); b.writeUtf(m.revision, 36);
        }

        static Action decode(PacketBuffer b) {
            return new Action(b.readBlockPos(), b.readByte(), b.readLong(), b.readUtf(8), b.readUtf(36));
        }

        static void handle(Action m, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> {
                ServerPlayerEntity p = ctx.get().getSender();
                if (p == null || !p.isAlive()
                        || p.distanceToSqr(m.pos.getX() + 0.5, m.pos.getY() + 0.5, m.pos.getZ() + 0.5) > 64
                        || !p.level.getBlockState(m.pos).is(PixelBank.POS.get())) return;
                PosService.handle(p, m);
            });
            ctx.get().setPacketHandled(true);
        }
    }

    public static class State {
        public final BlockPos pos;
        public final boolean merchant;
        public final String shop;
        public final long amount;
        public final String message, revision;
        public final boolean open, paid;

        public State(BlockPos pos, boolean merchant, String shop, long amount,
                     String message, boolean open, boolean paid, String revision) {
            this.pos = pos;
            this.merchant = merchant;
            this.shop = shop;
            this.amount = amount;
            this.message = message;
            this.open = open;
            this.paid = paid; this.revision = revision;
        }

        static void encode(State m, PacketBuffer b) {
            b.writeBlockPos(m.pos);
            b.writeBoolean(m.merchant);
            b.writeUtf(m.shop, 40);
            b.writeLong(m.amount);
            b.writeUtf(m.message, 128);
            b.writeBoolean(m.open);
            b.writeBoolean(m.paid); b.writeUtf(m.revision, 36);
        }

        static State decode(PacketBuffer b) {
            return new State(b.readBlockPos(), b.readBoolean(), b.readUtf(40), b.readLong(),
                    b.readUtf(128), b.readBoolean(), b.readBoolean(), b.readUtf(36));
        }

        static void handle(State m, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() ->
                    DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientHandler.showPos(m)));
            ctx.get().setPacketHandled(true);
        }
    }

    static void register() {
        Network.CHANNEL.registerMessage(2, Action.class, Action::encode, Action::decode, Action::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
        Network.CHANNEL.registerMessage(3, State.class, State::encode, State::decode, State::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }

    public static void send(ServerPlayerEntity player, State state) {
        Network.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), state);
    }
}
