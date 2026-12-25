package com.pixel.pixelbank.client;

import com.pixel.pixelbank.net.Network;
import com.pixel.pixelbank.net.PosPackets;
import net.minecraft.client.Minecraft;

public class ClientHandler {
    public static void showOffer(com.pixel.pixelbank.net.BankerPackets.Offer o) {
        Minecraft.getInstance().setScreen(new CardOfferScreen(o));
    }
    public static void showBanker(com.pixel.pixelbank.net.BankerPackets.State s) {
        Minecraft mc=Minecraft.getInstance();
        if(mc.screen instanceof BankerScreen) ((BankerScreen)mc.screen).update(s);
        else if(s.open) mc.setScreen(new BankerScreen(s));
    }
    public static void showPos(PosPackets.State state) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof PosScreen) {
            ((PosScreen) mc.screen).update(state);
        } else if (mc.screen == null && state.open) {
            mc.setScreen(new PosScreen(state));
        }
    }

    public static void show(Network.State state) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof AtmScreen) {
            ((AtmScreen) mc.screen).update(state);
        } else if (state.open) {
            mc.setScreen(new AtmScreen(state));
        }
    }
}
