package com.pixel.pixelbank.client;

import com.mojang.blaze3d.matrix.MatrixStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.widget.button.Button;
import net.minecraft.util.text.StringTextComponent;

public class FlatButton extends Button {
    private final int color;

    public FlatButton(int x, int y, int w, int h, String label, int color, Runnable action) {
        super(x, y, w, h, new StringTextComponent(label), b -> action.run());
        this.color = color;
    }

    @Override
    public void renderButton(MatrixStack ms, int mouseX, int mouseY, float partial) {
        boolean hover = isHovered() && active;
        fill(ms, x, y, x + width, y + height, hover ? 0xFFFFFFFF : 0xFF2A3550);
        fill(ms, x + 1, y + 1, x + width - 1, y + height - 1, hover ? 0xFF26314A : 0xFF1B2337);
        fill(ms, x + 1, y + 1, x + 4, y + height - 1, color);
        drawCenteredString(ms, Minecraft.getInstance().font, getMessage(),
                x + width / 2, y + (height - 8) / 2, 0xFFFFFF);
    }
}
