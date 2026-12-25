package com.pixel.pixelbank.client;

import com.mojang.blaze3d.matrix.MatrixStack;
import com.pixel.pixelbank.core.Ledger;
import com.pixel.pixelbank.net.BankerPackets;
import com.pixel.pixelbank.net.Network;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.util.text.StringTextComponent;

/** Asks the customer before a replacement card is issued and charged. */
public class CardOfferScreen extends Screen {
    private final BankerPackets.Offer offer;
    private boolean answered;

    public CardOfferScreen(BankerPackets.Offer offer) {
        super(new StringTextComponent("New debit card"));
        this.offer = offer;
    }

    @Override
    protected void init() {
        int x = width / 2, y = height / 2;
        addButton(new FlatButton(x - 104, y + 22, 100, 22, "Accept", 0xFF16764D, () -> reply(true)));
        addButton(new FlatButton(x + 4, y + 22, 100, 22, "Decline", 0xFFA33434, () -> reply(false)));
    }

    private void reply(boolean accept) {
        answered = true;
        Network.CHANNEL.sendToServer(new BankerPackets.Answer(offer.nonce, accept));
        onClose();
    }

    @Override
    public void removed() {
        if (!answered && minecraft.getConnection() != null) {
            answered = true;
            Network.CHANNEL.sendToServer(new BankerPackets.Answer(offer.nonce, false));
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void render(MatrixStack ms, int mouseX, int mouseY, float partial) {
        renderBackground(ms);
        int x = width / 2, y = height / 2;
        fill(ms, x - 120, y - 52, x + 120, y + 54, 0xFF20262E);
        drawCenteredString(ms, font, "Replacement card", x, y - 40, 0xFFFFFF);
        drawCenteredString(ms, font, offer.banker + " wants to issue you a new card", x, y - 22, 0xCBD5E1);
        drawCenteredString(ms, font, "Fee " + Ledger.format(offer.fee) + ". Your old card stops working", x, y - 8, 0xFDE047);
        super.render(ms, mouseX, mouseY, partial);
    }
}
