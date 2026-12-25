package com.pixel.pixelbank.client;

import com.mojang.blaze3d.matrix.MatrixStack;
import com.pixel.pixelbank.core.Ledger;
import com.pixel.pixelbank.net.Network;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.util.text.StringTextComponent;

public class AtmScreen extends Screen {
    private static final int W = 280, H = 224;
    private static final int BLUE = 0xFF304B6B, GREEN = 0xFF16764D, RED = 0xFFA33434,
            AMBER = 0xFF304B6B, PURPLE = 0xFF304B6B, GREY = 0xFF343E49, MUTED = 0xFF94A3B8;

    private enum Page { HOME, DEPOSIT, WITHDRAW, TRANSFER, HISTORY, NEW_PIN, LOANS }

    private Network.State state;
    private Page page = Page.HOME;
    private int left, top;
    private TextFieldWidget first, second;
    private String firstText = "", secondText = "", pin = "", chosenPin = "", error = "";
    private boolean ordering;   // choosing the PIN for a new card

    public AtmScreen(Network.State state) {
        super(new StringTextComponent("PixelBank"));
        this.state = state;
    }

    public void update(Network.State next) {
        if (!state.pos.equals(next.pos)) return;
        if (next.token.isEmpty()) { onClose(); return; }
        keepInput();
        boolean stageChanged = next.stage != state.stage;
        if (stageChanged || next.open) {
            page = Page.HOME;
            ordering = false;
        }
        if (next.message.startsWith("Sent ")) firstText = secondText = "";
        state = next;
        pin = "";
        error = "";
        rebuild();
    }

    private boolean keypad() {
        return ordering || state.stage == Network.ENTER_PIN
                || (state.stage == Network.MENU && page == Page.NEW_PIN);
    }

    @Override
    protected void init() {
        minecraft.keyboardHandler.setSendRepeatsToGui(true);
        left = (width - W) / 2;
        top = (height - H) / 2;
        first = second = null;

        if (keypad()) {
            String[] keys = {"1", "2", "3", "4", "5", "6", "7", "8", "9", "C", "0", "OK"};
            for (int i = 0; i < keys.length; i++) {
                String key = keys[i];
                int color = key.equals("C") ? RED : key.equals("OK") ? GREEN : GREY;
                add(151 + (i % 3) * 38, 42 + (i / 3) * 34, 33, 27, key, color, () -> press(key));
            }
            add(8, 190, 52, 18, ordering ? "Back" : "Cancel", GREY, () -> {
                if (ordering) {
                    ordering = false;
                    pin = chosenPin = "";
                    rebuild();
                } else if (page == Page.NEW_PIN) go(Page.HOME);
                else onClose();
            });
        } else if (state.stage == Network.NO_CARD) {
            add(65, 168, 150, 22, "Exit", GREY, this::onClose);
        } else if (page == Page.HOME) {
            add(10, 112, 126, 23, "Withdraw", BLUE, () -> go(Page.WITHDRAW));
            add(144, 112, 126, 23, "Deposit cash", GREEN, () -> go(Page.DEPOSIT));
            add(10, 140, 126, 23, "Transfer", PURPLE, () -> go(Page.TRANSFER));
            add(144, 140, 126, 23, "Statement", AMBER, () -> go(Page.HISTORY));
            add(10, 168, 126, 23, "Change PIN", GREY, () -> {
                chosenPin = pin = "";
                go(Page.NEW_PIN);
            });
            add(144, 168, 126, 23, "Loans", BLUE, () -> go(Page.LOANS));
            add(204, 5, 48, 15, "Exit", RED, this::onClose);
        } else {
            add(8, 190, 52, 18, "Back", GREY, () -> go(Page.HOME));
            if (page == Page.LOANS) {
                first = field(20, 126, 240, 9, firstText);
                add(20, 150, 116, 22, state.loanDue > 0 ? "Repay amount" : "Apply", GREEN, () -> {
                    long n = Ledger.parse(first.getValue());
                    if (n <= 0) error = "Enter a valid amount";
                    else send(state.loanDue > 0 ? Network.REPAY : Network.BORROW, n, "");
                });
                if (state.loanDue > 0) add(144, 150, 116, 22, "Repay all", BLUE,
                        () -> send(Network.REPAY, state.loanDue, ""));
            } else if (page == Page.DEPOSIT) {
                first = field(30, 84, 200, 4, firstText);
                add(55, 120, 150, 22, "Confirm deposit", GREEN, () -> {
                    long n = Ledger.parse(first.getValue());
                    if (n <= 0 || n % 100 != 0 || n > 100000) error = "Whole pounds, up to 1000";
                    else send(Network.DEPOSIT, n, "");
                });
            } else if (page == Page.WITHDRAW) {
                int[] notes = {5, 10, 20, 50, 100, 200};
                for (int i = 0; i < notes.length; i++) {
                    long pence = notes[i] * 100L;
                    add(15 + (i % 3) * 85, 70 + (i / 3) * 28, 80, 22, "\u00a3" + notes[i], BLUE,
                            () -> send(Network.WITHDRAW, pence, ""));
                }
                first = field(30, 144, 130, 4, firstText);
                add(170, 142, 60, 22, "Take", GREEN, () -> {
                    long pence = Ledger.parse(first.getValue());
                    if (pence <= 0) error = "Enter an amount";
                    else send(Network.WITHDRAW, pence, "");
                });
            } else if (page == Page.TRANSFER) {
                first = field(30, 84, 200, 24, firstText);
                second = field(30, 124, 200, 12, secondText);
                add(55, 154, 150, 22, "Send money", GREEN, () -> {
                    long pence = Ledger.parse(second.getValue());
                    if (!Ledger.validIban(first.getValue())) error = "Check the IBAN";
                    else if (pence <= 0) error = "Enter a valid amount";
                    else send(Network.TRANSFER, pence, Ledger.cleanIban(first.getValue()));
                });
            }
        }
    }

    private void add(int x, int y, int w, int h, String label, int color, Runnable action) {
        addButton(new AtmButton(left + x, top + y, w, h, label, color, action));
    }

    private TextFieldWidget field(int x, int y, int w, int maxLength, String value) {
        TextFieldWidget f = new TextFieldWidget(font, left + x, top + y, w, 18, new StringTextComponent(""));
        f.setMaxLength(maxLength);
        f.setValue(value);
        addWidget(f);
        return f;
    }

    private void go(Page next) {
        keepInput();
        if (page != next) firstText = secondText = "";
        page = next;
        error = "";
        rebuild();
    }

    private void press(String key) {
        error = "";
        if (key.equals("C")) pin = "";
        else if (!key.equals("OK")) {
            if (pin.length() < 4) pin += key;
        } else if (pin.length() < 4) error = "PIN is 4 digits";
        else submitPin();
    }

    private void submitPin() {
        String entered = pin;
        pin = "";
        if (!ordering && state.stage == Network.ENTER_PIN) {
            send(Network.PIN, 0, entered);
        } else if (chosenPin.isEmpty()) {
            chosenPin = entered;
        } else if (!chosenPin.equals(entered)) {
            chosenPin = "";
            error = "PINs do not match, try again";
        } else {
            chosenPin = "";
            boolean order = ordering;
            ordering = false;
            page = Page.HOME;
            send(order ? Network.ISSUE : Network.CHANGE_PIN, 0, entered);
            rebuild();
        }
    }

    private void send(int type, long amount, String text) {
        error = "";
        Network.CHANNEL.sendToServer(new Network.Action(state.pos, type, amount, text, state.token));
    }

    private void keepInput() {
        if (first != null) firstText = first.getValue();
        if (second != null) secondText = second.getValue();
    }

    private void rebuild() {
        buttons.clear();
        children.clear();
        setFocused(null);
        init();
    }

    @Override
    public boolean charTyped(char c, int modifiers) {
        if (keypad() && c >= '0' && c <= '9') {
            press(String.valueOf(c));
            return true;
        }
        return super.charTyped(c, modifiers);
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (keypad()) {
            if (key == 259) {          // backspace
                if (!pin.isEmpty()) pin = pin.substring(0, pin.length() - 1);
                return true;
            }
            if (key == 257 || key == 335) {   // enter
                press("OK");
                return true;
            }
        }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override
    public void resize(Minecraft mc, int w, int h) {
        keepInput();
        super.resize(mc, w, h);
    }

    @Override
    public void tick() {
        if (first != null) first.tick();
        if (second != null) second.tick();
    }

    @Override
    public void removed() {
        minecraft.keyboardHandler.setSendRepeatsToGui(false);
        if (minecraft.getConnection() != null) send(Network.LOGOUT, 0, "");
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private void center(MatrixStack ms, String s, int y, int color) {
        drawCenteredString(ms, font, s, left + W / 2, top + y, color);
    }

    private void label(MatrixStack ms, String s, int x, int y, int color) {
        drawString(ms, font, s, left + x, top + y, color);
    }

    private static class AtmButton extends net.minecraft.client.gui.widget.button.Button {
        private final int color;
        AtmButton(int x, int y, int w, int h, String text, int color, Runnable action) {
            super(x, y, w, h, new StringTextComponent(text), b -> action.run());
            this.color = color;
        }
        @Override
        public void renderButton(MatrixStack ms, int mouseX, int mouseY, float partial) {
            fill(ms, x, y, x + width, y + height, isHovered() && active ? 0xFF58728F : color);
            Minecraft.getInstance().font.draw(ms, getMessage().getString(),
                    x + (width - Minecraft.getInstance().font.width(getMessage().getString())) / 2f,
                    y + (height - 8) / 2f, 0xFFFFFFFF);
        }
    }

    private void panel(MatrixStack ms, int x, int y, int w, int h, int color) {
        fill(ms, left+x, top+y, left+x+w, top+y+h, color);
    }

    @Override
    public void render(MatrixStack ms, int mouseX, int mouseY, float partial) {
        renderBackground(ms);
        fill(ms, left - 1, top - 1, left + W + 1, top + H + 1, 0xFF435266);
        fill(ms, left, top, left + W, top + H, 0xFF20262E);
        fill(ms, left, top, left + W, top + 24, 0xFF173354);
        label(ms, "PixelBank  /  Personal banking", 8, 8, 0xFFFFFF);
        label(ms, "ATM", W - 26, 8, 0xBFDBFE);

        if (keypad()) {
            boolean choosing = ordering || page == Page.NEW_PIN;
            panel(ms, 10, 32, 130, 146, 0xFF253951);
            label(ms, "SECURE ACCESS", 20, 48, MUTED);
            label(ms, !choosing ? "Enter your PIN" : chosenPin.isEmpty() ? "Choose a PIN" : "Repeat the PIN", 20, 73, 0xFFFFFFFF);
            for (int i = 0; i < 4; i++) {
                int x = left + 24 + i * 25;
                fill(ms, x, top + 96, x + 18, top + 114, 0xFF172638);
                if (i < pin.length()) fill(ms, x + 6, top + 102, x + 12, top + 108, 0xFFFFFFFF);
            }
            label(ms, "4 digits required", 20, 130, MUTED);
        } else if (state.stage == Network.NO_CARD) {
            center(ms, "Welcome", 48, 0xFFFFFF);
            center(ms, "Hold your card and right-click the ATM", 68, MUTED);
            center(ms, "Visit a banker to get a debit card", 96, MUTED);
            center(ms, Ledger.spaced(state.iban), 110, 0x93C5FD);
        } else if (page == Page.HOME) {
            panel(ms, 10, 32, 260, 70, 0xFF253951);
            label(ms, "Welcome, " + state.holder, 20, 40, 0xFFFFFFFF);
            label(ms, "Available balance", 20, 55, MUTED);
            ms.pushPose();
            ms.translate(left+20, top+70, 0);
            ms.scale(1.5f, 1.5f, 1);
            font.draw(ms, Ledger.format(state.balance), 0, 0, 0xFFFFFFFF);
            ms.popPose();
            label(ms, "BANK ACCOUNT", 184, 55, MUTED);
            String iban = state.iban;
            label(ms, "..." + iban.substring(Math.max(0, iban.length()-4)), 184, 72, 0xFFFFFFFF);
        } else {
            label(ms, "Balance " + Ledger.format(state.balance), 10, 32, 0x4ADE80);
            if (page == Page.LOANS) {
                fill(ms, left+10, top+48, left+W-10, top+112, 0xFF253951);
                label(ms, state.loanDue > 0 ? "Outstanding loan" : "Personal loan", 20, 56, 0xFFFFFFFF);
                label(ms, state.loanDue > 0 ? Ledger.format(state.loanDue) : "500 - 5000 GBP | 5% fixed fee", 20, 72, 0xFFFFFFFF);
                if (state.loanDue > 0 && state.loanOriginal > 0) {
                    int progress = (int)(240 * (state.loanOriginal-state.loanDue) / state.loanOriginal);
                    fill(ms,left+20,top+94,left+260,top+100,0xFF343E49);
                    fill(ms,left+20,top+94,left+20+progress,top+100,0xFF4ADE80);
                } else label(ms, "One active loan; manual repayments",20,94,MUTED);
                label(ms, "Amount (GBP)",20,115,MUTED);
             } else if (page == Page.DEPOSIT) {
                center(ms, "Cash deposit", 52, 0xFFFFFF);
                label(ms, "Amount (GBP, whole pounds)", 30, 72, MUTED);
                label(ms, "Exact notes required; no change given", 30, 150, MUTED);
            } else if (page == Page.WITHDRAW) {
                center(ms, "Choose an amount", 52, 0xFFFFFF);
                label(ms, "Or type another amount", 30, 132, MUTED);
            } else if (page == Page.TRANSFER) {
                center(ms, "Bank transfer", 52, 0xFFFFFF);
                label(ms, "Recipient IBAN", 30, 72, MUTED);
                label(ms, "Amount (\u00a3)", 30, 112, MUTED);
            } else if (page == Page.HISTORY) {
                center(ms, "Statement", 46, 0xFFFFFF);
                if (state.history.isEmpty()) center(ms, "No transactions yet", 100, MUTED);
                for (int i = 0; i < Math.min(10, state.history.size()); i++) {
                    String line = state.history.get(i);
                    fill(ms, left + 8, top + 60 + i * 12, left + W - 8, top + 71 + i * 12,
                            i % 2 == 0 ? 0xFF172033 : 0xFF111A2B);
                    label(ms, line, 12, 62 + i * 12,
                            line.startsWith("+") ? 0x4ADE80 : line.startsWith("-") ? 0xF87171 : MUTED);
                }
            }
        }
        if (first != null) first.render(ms, mouseX, mouseY, partial);
        if (second != null) second.render(ms, mouseX, mouseY, partial);
        panel(ms, 0, H-13, W, 13, 0xFF17212D);
        String status = error.isEmpty() ? state.message : error;
        while (font.width(status) > W-16 && !status.isEmpty()) status = status.substring(0, status.length()-1);
        center(ms, status, H - 11, error.isEmpty() ? 0xFFCBD5E1 : 0xFFF87171);
        super.render(ms, mouseX, mouseY, partial);
    }
}
