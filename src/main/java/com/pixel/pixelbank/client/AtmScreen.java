package com.pixel.pixelbank.client;

import com.mojang.blaze3d.matrix.MatrixStack;
import com.pixel.pixelbank.core.Ledger;
import com.pixel.pixelbank.net.Network;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.gui.widget.button.Button;
import net.minecraft.util.text.StringTextComponent;

public class AtmScreen extends Screen {
    private static final int W = 248, H = 200;
    private static final String[] TABS = {"Home", "Cash", "Transfer", "History"};

    private Network.State state;
    private int tab;
    private int left, top;
    private TextFieldWidget nameField, amountField;
    private String name = "", amount = "", error = "";

    public AtmScreen(Network.State state) {
        super(new StringTextComponent("PixelBank"));
        this.state = state;
    }

    public void update(Network.State newState) {
        state = newState;
        error = "";
    }

    private static StringTextComponent text(String s) {
        return new StringTextComponent(s);
    }

    @Override
    protected void init() {
        minecraft.keyboardHandler.setSendRepeatsToGui(true);
        left = (width - W) / 2;
        top = (height - H) / 2;
        nameField = null;
        amountField = null;

        for (int i = 0; i < TABS.length; i++) {
            final int index = i;
            Button b = addButton(new Button(left + 6 + i * 59, top + 22, 57, 20, text(TABS[i]), x -> {
                tab = index;
                error = "";
                rebuild();
            }));
            b.active = i != tab;
        }

        if (tab == 1) {
            addButton(new Button(left + 24, top + 70, 200, 20, text("Deposit all cash"),
                    x -> send(Network.DEPOSIT, 0, "")));
            int[] notes = {1, 5, 10, 20, 50};
            for (int i = 0; i < notes.length; i++) {
                final long pence = notes[i] * 100L;
                addButton(new Button(left + 14 + i * 45, top + 124, 40, 20, text("\u00a3" + notes[i]),
                        x -> send(Network.WITHDRAW, pence, "")));
            }
        } else if (tab == 2) {
            nameField = field(top + 68, 16, name);
            amountField = field(top + 108, 12, amount);
            addButton(new Button(left + 24, top + 138, 200, 20, text("Send"), x -> {
                long pence = Ledger.parse(amountField.getValue());
                if (nameField.getValue().trim().isEmpty() || pence <= 0) {
                    error = "Enter a player name and a valid amount";
                } else {
                    send(Network.TRANSFER, pence, nameField.getValue().trim());
                }
            }));
        }
    }

    private TextFieldWidget field(int y, int maxLength, String value) {
        TextFieldWidget f = new TextFieldWidget(font, left + 24, y, 200, 18, text(""));
        f.setMaxLength(maxLength);
        f.setValue(value);
        addWidget(f);
        return f;
    }

    private void send(int type, long pence, String target) {
        error = "";
        Network.CHANNEL.sendToServer(new Network.Action(state.pos, type, pence, target));
    }

    private void keepInput() {
        if (nameField != null) {
            name = nameField.getValue();
            amount = amountField.getValue();
        }
    }

    private void rebuild() {
        keepInput();
        buttons.clear();
        children.clear();
        setFocused(null);
        init();
    }

    @Override
    public void resize(net.minecraft.client.Minecraft mc, int w, int h) {
        keepInput();
        super.resize(mc, w, h);
    }

    @Override
    public void tick() {
        if (nameField != null) {
            nameField.tick();
            amountField.tick();
        }
    }

    @Override
    public void removed() {
        minecraft.keyboardHandler.setSendRepeatsToGui(false);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void render(MatrixStack ms, int mouseX, int mouseY, float partial) {
        renderBackground(ms);
        fill(ms, left - 2, top - 2, left + W + 2, top + H + 2, 0xFF2D6CDF);
        fill(ms, left, top, left + W, top + H, 0xF0141A26);
        drawCenteredString(ms, font, "PixelBank", width / 2, top + 8, 0xFFFFFF);

        if (tab == 0) {
            drawCenteredString(ms, font, "Available balance", width / 2, top + 76, 0x9AA4B8);
            ms.pushPose();
            ms.translate(width / 2.0, top + 96, 0);
            ms.scale(2, 2, 2);
            drawCenteredString(ms, font, Ledger.format(state.balance), 0, 0, 0x55FF88);
            ms.popPose();
        } else {
            drawString(ms, font, "Balance: " + Ledger.format(state.balance), left + 14, top + 48, 0x55FF88);
        }
        if (tab == 1) {
            drawCenteredString(ms, font, "Withdraw", width / 2, top + 108, 0x9AA4B8);
        } else if (tab == 2) {
            drawString(ms, font, "Player name", left + 24, top + 58, 0x9AA4B8);
            drawString(ms, font, "Amount", left + 24, top + 98, 0x9AA4B8);
            nameField.render(ms, mouseX, mouseY, partial);
            amountField.render(ms, mouseX, mouseY, partial);
        } else if (tab == 3) {
            if (state.history.isEmpty()) {
                drawCenteredString(ms, font, "No transactions yet", width / 2, top + 100, 0x9AA4B8);
            }
            for (int i = 0; i < Math.min(10, state.history.size()); i++) {
                String line = state.history.get(i);
                drawString(ms, font, line, left + 14, top + 64 + i * 11,
                        line.startsWith("+") ? 0x55FF88 : 0xFF7777);
            }
        }
        String message = error.isEmpty() ? state.message : error;
        drawCenteredString(ms, font, message, width / 2, top + H - 16, 0xFFDD66);
        super.render(ms, mouseX, mouseY, partial);
    }
}
