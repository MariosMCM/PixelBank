package com.pixel.pixelbank.client;
import com.mojang.blaze3d.matrix.MatrixStack;
import com.pixel.pixelbank.core.Ledger;
import com.pixel.pixelbank.net.*;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.util.text.StringTextComponent;
public class BankerScreen extends Screen {
    private BankerPackets.State state; private TextFieldWidget name,pin; private int x,y;
    public BankerScreen(BankerPackets.State s){super(new StringTextComponent("PixelBank Staff"));state=s;}
    public void update(BankerPackets.State s){if(state.pos.equals(s.pos)){state=s;pin.setValue("");}}
    @Override protected void init(){x=(width-280)/2;y=(height-190)/2;
        name=new TextFieldWidget(font,x+12,y+54,256,20,new StringTextComponent("Customer"));name.setMaxLength(16);addWidget(name);
        pin=new TextFieldWidget(font,x+12,y+98,256,20,new StringTextComponent("Temporary PIN"));pin.setMaxLength(4);pin.setFilter(s->s.matches("[0-9]*"));pin.setFormatter((s,i)->new StringTextComponent("****".substring(0,Math.min(4,s.length()))).getVisualOrderText());addWidget(pin);
        addButton(new FlatButton(x+12,y+128,122,22,"Lookup",0xFF304B6B,()->send(0)));
        addButton(new FlatButton(x+146,y+128,122,22,"Issue / replace",0xFF16764D,()->send(1)));
        addButton(new FlatButton(x+220,y+5,48,16,"Exit",0xFFA33434,this::onClose));
    }
    private void send(int type){Network.CHANNEL.sendToServer(new BankerPackets.Action(state.pos,state.token,name.getValue(),pin.getValue(),type));}
    @Override public void render(MatrixStack ms,int mx,int my,float pt){renderBackground(ms);fill(ms,x,y,x+280,y+190,0xFF20262E);fill(ms,x+6,y+27,x+274,y+154,0xFF253951);font.draw(ms,"PixelBank / Staff",x+12,y+9,0xFFFFFFFF);font.draw(ms,"Online customer",x+12,y+42,0xFFCBD5E1);font.draw(ms,"Temporary PIN (4 digits)",x+12,y+86,0xFFCBD5E1);font.draw(ms,"First card free | Replacement "+Ledger.format(state.fee),x+12,y+158,0xFFCBD5E1);font.draw(ms,state.message,x+12,y+174,0xFFFFFFFF);super.render(ms,mx,my,pt);name.render(ms,mx,my,pt);pin.render(ms,mx,my,pt);}
    @Override public void tick(){name.tick();pin.tick();}
    @Override public boolean isPauseScreen(){return false;}
}
