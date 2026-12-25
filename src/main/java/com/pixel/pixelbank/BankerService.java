package com.pixel.pixelbank;
import com.pixel.pixelbank.core.CashPlan;
import com.pixel.pixelbank.core.Ledger;
import com.pixel.pixelbank.net.BankerPackets;
import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.StringTextComponent;
import java.util.*;
public final class BankerService {
    private static final Map<UUID,Session> sessions = new HashMap<>();
    private static final long[] NOTES={5000,2000,1000,500,100};
    private static final Map<UUID,Pending> pending=new HashMap<>();
    private static class Pending {
        final UUID banker; final String pin, nonce=UUID.randomUUID().toString();
        final long expires=System.nanoTime()+60000000000L;
        Pending(UUID banker,String pin){this.banker=banker;this.pin=pin;}
    }
    private static class Session {
        final ServerPlayerEntity player; final BlockPos pos; final net.minecraft.world.World world;
        String token = UUID.randomUUID().toString(); long touched = System.nanoTime();
        Session(ServerPlayerEntity p,BlockPos pos){player=p;this.pos=pos;world=p.level;}
    }
    private static boolean allowed(ServerPlayerEntity p){return p.hasPermissions(2)||BankData.get(p.server).bankers.contains(p.getUUID());}
    public static void open(ServerPlayerEntity p,BlockPos pos){
        if(!allowed(p)){p.displayClientMessage(new StringTextComponent("Banker access required"),false);return;}
        Session s=new Session(p,pos);sessions.put(p.getUUID(),s);send(p,s,"Enter an online customer name",true);
    }
    private static void send(ServerPlayerEntity p,Session s,String msg,boolean open){BankerPackets.send(p,new BankerPackets.State(s.pos,s.token,msg,open,BankerConfig.REPLACEMENT_FEE.get()));}
    public static void handle(ServerPlayerEntity p,BankerPackets.Action m){
        Session s=sessions.get(p.getUUID());
        if(s==null||s.player!=p||s.world!=p.level||!s.pos.equals(m.pos)||!allowed(p)||!p.isAlive()||p.distanceToSqr(m.pos.getX()+.5,m.pos.getY()+.5,m.pos.getZ()+.5)>64||!p.level.getBlockState(m.pos).is(PixelBank.BANKER.get()))return;
        if(System.nanoTime()-s.touched>120000000000L){sessions.remove(p.getUUID());return;}
        if(!s.token.equals(m.token))return;
        s.token=UUID.randomUUID().toString();s.touched=System.nanoTime();
        ServerPlayerEntity target=p.server.getPlayerList().getPlayerByName(m.name);
        if(target==null){send(p,s,"Customer must be online",false);return;}
        BankData d=BankData.get(p.server); Ledger.Account a=d.ledger.accounts.get(target.getUUID());
        if(m.type==0){send(p,s,a==null?"No account - first card free":(a.cardEverIssued?"Replacement: "+Ledger.format(BankerConfig.REPLACEMENT_FEE.get()):"First card free"),false);return;}
        if(m.type!=1||!Ledger.validPin(m.pin)){send(p,s,"Enter a four-digit temporary PIN",false);return;}
        if(a==null||(!a.cardEverIssued&&a.cardSerial.isEmpty())){send(p,s,issue(p,target,m.pin,false),false);return;}
        if(!canPay(target,a)){send(p,s,"Customer cannot pay the fee",false);return;}
        Pending old=pending.get(target.getUUID());
        if(old!=null&&System.nanoTime()<old.expires){send(p,s,"Already waiting for this customer",false);return;}
        Pending q=new Pending(p.getUUID(),m.pin);pending.put(target.getUUID(),q);
        BankerPackets.offer(target,new BankerPackets.Offer(q.nonce,p.getGameProfile().getName(),BankerConfig.REPLACEMENT_FEE.get()));
        send(p,s,"Waiting for the customer to accept",false);
    }
    /** The customer's answer to a replacement offer. */
    public static void answer(ServerPlayerEntity customer,String nonce,boolean accept){
        Pending q=pending.get(customer.getUUID());
        if(q==null||!q.nonce.equals(nonce))return;
        pending.remove(customer.getUUID());
        ServerPlayerEntity banker=customer.server.getPlayerList().getPlayer(q.banker);
        String result;
        if(!accept)result="Customer declined the new card";
        else if(System.nanoTime()>q.expires||banker==null||!allowed(banker))result="Card request expired";
        else result=issue(banker,customer,q.pin,true);
        customer.displayClientMessage(new StringTextComponent(result),false);
        if(banker!=null&&banker!=customer)banker.displayClientMessage(new StringTextComponent(result),false);
    }
    private static int[] cashCounts(ServerPlayerEntity p){
        int[] counts=new int[5];
        for(ItemStack stack:p.inventory.items)for(int i=0;i<NOTES.length;i++)
            if(!stack.isEmpty()&&stack.getItem()==PixelBank.CASH.get(NOTES[i]).get())counts[i]+=stack.getCount();
        return counts;
    }
    private static int[] cashPlan(ServerPlayerEntity p,long fee){
        return fee%100!=0||fee>100000?null:CashPlan.exact((int)(fee/100),cashCounts(p));
    }
    private static boolean canPay(ServerPlayerEntity p,Ledger.Account a){
        long fee=BankerConfig.REPLACEMENT_FEE.get();
        return a.balance>=fee||cashPlan(p,fee)!=null;
    }
    /** The fee comes from the account, or from exact cash if the balance is too low. */
    private static String issue(ServerPlayerEntity banker,ServerPlayerEntity target,String pin,boolean replacement){
        if(target.inventory.getFreeSlot()<0)return "Customer needs a free inventory slot";
        BankData d=BankData.get(target.server);
        Ledger.Account a=d.ledger.open(target.getUUID(),target.getGameProfile().getName());
        long fee=BankerConfig.REPLACEMENT_FEE.get();
        int[] plan=null;
        if(replacement&&a.balance<fee){plan=cashPlan(target,fee);if(plan==null)return "Customer cannot pay the fee";}
        String serial=d.ledger.issueCard(target.getUUID(),pin,plan==null?fee:0,banker.getGameProfile().getName());
        if(serial==null)return "Issue failed";
        if(plan!=null){
            for(ItemStack stack:target.inventory.items)for(int i=0;i<NOTES.length;i++)
                if(!stack.isEmpty()&&stack.getItem()==PixelBank.CASH.get(NOTES[i]).get()){
                    int take=Math.min(plan[i],stack.getCount());stack.shrink(take);plan[i]-=take;
                }
            a.log("*  Card fee "+Ledger.format(fee)+" paid in cash");
        }
        d.setDirty();
        ItemStack card=DebitCardItem.create(target.getUUID(),serial,a.name,a.iban);
        if(!target.inventory.add(card))target.drop(card,false);
        target.inventoryMenu.broadcastChanges();
        target.displayClientMessage(new StringTextComponent("Debit card issued. Change your temporary PIN at an ATM."),false);
        return "Card issued to "+a.name;
    }
    @net.minecraftforge.fml.common.Mod.EventBusSubscriber(modid=PixelBank.MODID)
    public static class Events {
        @net.minecraftforge.eventbus.api.SubscribeEvent public static void logout(net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent e){sessions.remove(e.getPlayer().getUUID());pending.remove(e.getPlayer().getUUID());}
        @net.minecraftforge.eventbus.api.SubscribeEvent public static void tick(net.minecraftforge.event.TickEvent.ServerTickEvent e){if(e.phase==net.minecraftforge.event.TickEvent.Phase.END)sessions.values().removeIf(s->System.nanoTime()-s.touched>120000000000L);}
        @net.minecraftforge.eventbus.api.SubscribeEvent public static void commands(net.minecraftforge.event.RegisterCommandsEvent e){
            e.getDispatcher().register(net.minecraft.command.Commands.literal("pixelbankstaff").requires(s->s.hasPermission(2))
                .then(net.minecraft.command.Commands.literal("grant").then(net.minecraft.command.Commands.argument("player",net.minecraft.command.arguments.EntityArgument.player()).executes(c->change(c,true))))
                .then(net.minecraft.command.Commands.literal("revoke").then(net.minecraft.command.Commands.argument("player",net.minecraft.command.arguments.EntityArgument.player()).executes(c->change(c,false)))));
        }
        private static int change(com.mojang.brigadier.context.CommandContext<net.minecraft.command.CommandSource> c,boolean grant)throws com.mojang.brigadier.exceptions.CommandSyntaxException{
            ServerPlayerEntity p=net.minecraft.command.arguments.EntityArgument.getPlayer(c,"player");BankData d=BankData.get(p.server);
            if(grant)d.bankers.add(p.getUUID());else {d.bankers.remove(p.getUUID());sessions.remove(p.getUUID());}d.setDirty();
            c.getSource().sendSuccess(new StringTextComponent(grant?"Banker access granted":"Banker access revoked"),true);return 1;
        }
    }
}
