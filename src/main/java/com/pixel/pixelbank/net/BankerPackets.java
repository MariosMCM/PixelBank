package com.pixel.pixelbank.net;
import com.pixel.pixelbank.BankerService;
import com.pixel.pixelbank.client.ClientHandler;
import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.network.*;
import java.util.Optional;
import java.util.function.Supplier;
public final class BankerPackets {
    public static class Action {
        public final BlockPos pos; public final String token,name,pin; public final int type;
        public Action(BlockPos p,String t,String n,String pin,int type){pos=p;token=t;name=n;this.pin=pin;this.type=type;}
        static void encode(Action m,PacketBuffer b){b.writeBlockPos(m.pos);b.writeUtf(m.token,36);b.writeUtf(m.name,16);b.writeUtf(m.pin,4);b.writeByte(m.type);}
        static Action decode(PacketBuffer b){return new Action(b.readBlockPos(),b.readUtf(36),b.readUtf(16),b.readUtf(4),b.readByte());}
        static void handle(Action m,Supplier<NetworkEvent.Context> c){c.get().enqueueWork(()->{ServerPlayerEntity p=c.get().getSender();if(p!=null)BankerService.handle(p,m);});c.get().setPacketHandled(true);}
    }
    public static class State {
        public final BlockPos pos;public final String token,message;public final boolean open;public final long fee;
        public State(BlockPos p,String t,String m,boolean o,long f){pos=p;token=t;message=m;open=o;fee=f;}
        static void encode(State m,PacketBuffer b){b.writeBlockPos(m.pos);b.writeUtf(m.token,36);b.writeUtf(m.message,128);b.writeBoolean(m.open);b.writeLong(m.fee);}
        static State decode(PacketBuffer b){return new State(b.readBlockPos(),b.readUtf(36),b.readUtf(128),b.readBoolean(),b.readLong());}
        static void handle(State m,Supplier<NetworkEvent.Context> c){c.get().enqueueWork(()->DistExecutor.unsafeRunWhenOn(Dist.CLIENT,()->()->ClientHandler.showBanker(m)));c.get().setPacketHandled(true);}
    }
    public static class Offer {
        public final String nonce,banker;public final long fee;
        public Offer(String n,String b,long f){nonce=n;banker=b;fee=f;}
        static void encode(Offer m,PacketBuffer b){b.writeUtf(m.nonce,36);b.writeUtf(m.banker,40);b.writeLong(m.fee);}
        static Offer decode(PacketBuffer b){return new Offer(b.readUtf(36),b.readUtf(40),b.readLong());}
        static void handle(Offer m,Supplier<NetworkEvent.Context> c){c.get().enqueueWork(()->DistExecutor.unsafeRunWhenOn(Dist.CLIENT,()->()->ClientHandler.showOffer(m)));c.get().setPacketHandled(true);}
    }
    public static class Answer {
        public final String nonce;public final boolean accept;
        public Answer(String n,boolean a){nonce=n;accept=a;}
        static void encode(Answer m,PacketBuffer b){b.writeUtf(m.nonce,36);b.writeBoolean(m.accept);}
        static Answer decode(PacketBuffer b){return new Answer(b.readUtf(36),b.readBoolean());}
        static void handle(Answer m,Supplier<NetworkEvent.Context> c){c.get().enqueueWork(()->{ServerPlayerEntity p=c.get().getSender();if(p!=null)BankerService.answer(p,m.nonce,m.accept);});c.get().setPacketHandled(true);}
    }
    public static void offer(ServerPlayerEntity p,Offer o){Network.CHANNEL.send(PacketDistributor.PLAYER.with(()->p),o);}
    public static void register(){Network.CHANNEL.registerMessage(6,Offer.class,Offer::encode,Offer::decode,Offer::handle,Optional.of(NetworkDirection.PLAY_TO_CLIENT));Network.CHANNEL.registerMessage(7,Answer.class,Answer::encode,Answer::decode,Answer::handle,Optional.of(NetworkDirection.PLAY_TO_SERVER));Network.CHANNEL.registerMessage(4,Action.class,Action::encode,Action::decode,Action::handle,Optional.of(NetworkDirection.PLAY_TO_SERVER));Network.CHANNEL.registerMessage(5,State.class,State::encode,State::decode,State::handle,Optional.of(NetworkDirection.PLAY_TO_CLIENT));}
    public static void send(ServerPlayerEntity p,State s){Network.CHANNEL.send(PacketDistributor.PLAYER.with(()->p),s);}
}
