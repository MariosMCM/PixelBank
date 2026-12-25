package com.pixel.pixelbank.client;

import com.pixel.pixelbank.net.Network;
import net.minecraft.client.Minecraft;

public class ClientHandler {
    public static void show(Network.State state) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof AtmScreen) {
            ((AtmScreen) mc.screen).update(state);
        } else if (mc.screen == null && state.message.isEmpty()) {
            mc.setScreen(new AtmScreen(state));
        }
    }
}
