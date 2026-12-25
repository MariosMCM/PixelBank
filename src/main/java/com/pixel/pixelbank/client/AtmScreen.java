package com.pixel.pixelbank.client;

import com.mojang.blaze3d.matrix.MatrixStack;
import com.pixel.pixelbank.core.Ledger;
import com.pixel.pixelbank.net.Network;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.util.text.StringTextComponent;

public class AtmScreen extends Screen {
    private static final int W = 260, H = 224;
    private static final int BLUE = 0xFF3B82F6, GREEN = 0xFF22C55E, RED = 0xFFEF4444,
            AMBER = 0xFFF59E0B, PURPLE = 0xFF8B5CF6, GREY = 0xFF64748B, MUTED = 0xFF94A3B8;

    private enum Page { HOME, WITHDRAW, TRANSFER, HISTORY, NEW_PIN }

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
                add(70 + (i % 3) * 42, 82 + (i / 3) * 27, 36, 23, key, color, () -> press(key));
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
            add(55, 140, 150, 22, "Order a new card", BLUE, () -> {
                ordering = true;
                pin = chosenPin = "";
                rebuild();
            });
            add(55, 168, 150, 22, "Exit", GREY, this::onClose);
        } else if (page == Page.HOME) {
            add(10, 122, 116, 22, "Withdraw", BLUE, () -> go(Page.WITHDRAW));
            add(134, 122, 116, 22, "Deposit cash", GREEN, () -> send(Network.DEPOSIT, 0, ""));
            add(10, 148, 116, 22, "Transfer", PURPLE, () -> go(Page.TRANSFER));
            add(134, 148, 116, 22, "Statement", AMBER, () -> go(Page.HISTORY));
            add(10, 174, 116, 22, "Change PIN", GREY, () -> {
                chosenPin = pin = "";
                go(Page.NEW_PIN);
            });
            add(134, 174, 116, 22, "Return card", RED, this::onClose);
        } else {
            add(8, 190, 52, 18, "Back", GREY, () -> go(Page.HOME));
            if (page == Page.WITHDRAW) {
                int[] notes = {5, 10, 20, 50, 100, 200};
                for (int i = 0; i < notes.length; i++) {
                    long pence = notes[i] * 100L;
                    add(10 + (i % 3) * 82, 70 + (i / 3) * 28, 76, 22, "\u00a3" + notes[i], BLUE,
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
        addButton(new FlatButton(left + x, top + y, w, h, label, color, action));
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
        Network.CHANNEL.sendToServer(new Network.Action(state.pos, type, amount, text));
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

    private void card(MatrixStack ms) {
        int x = left + 40, y = top + 34;
        fillGradient(ms, x, y, x + 180, y + 80, 0xFF2563EB, 0xFF4C1D95);
        fill(ms, x + 12, y + 24, x + 32, y + 39, 0xFFE8C468);
        fill(ms, x + 12, y + 31, x + 32, y + 32, 0xFF9C7A2E);
        fill(ms, x + 21, y + 24, x + 22, y + 39, 0xFF9C7A2E);
        label(ms, "PixelBank", 50, 42, 0xFFFFFF);
        label(ms, "DEBIT", 183, 42, 0xC7D2FE);
        center(ms, Ledger.spaced(state.iban), 80, 0xFFFFFF);
        label(ms, state.holder.toUpperCase(java.util.Locale.ROOT), 50, 99, 0xE0E7FF);
    }

    @Override
    public void render(MatrixStack ms, int mouseX, int mouseY, float partial) {
        renderBackground(ms);
        fill(ms, left - 6, top - 6, left + W + 6, top + H + 6, 0xFF3A4152);
        fill(ms, left - 3, top - 3, left + W + 3, top + H + 3, 0xFF12161F);
        fillGradient(ms, left, top, left + W, top + H, 0xFF0F172A, 0xFF0B1020);
        fillGradient(ms, left, top, left + W, top + 24, 0xFF1D4ED8, 0xFF1E3A8A);
        label(ms, "\u25a0 PixelBank", 8, 8, 0xFFFFFF);
        label(ms, "ATM", W - 26, 8, 0xBFDBFE);

        if (keypad()) {
            boolean choosing = ordering || page == Page.NEW_PIN;
            center(ms, !choosing ? "Enter your PIN" : chosenPin.isEmpty() ? "Choose a new PIN" : "Repeat the PIN",
                    36, 0xFFFFFF);
            for (int i = 0; i < 4; i++) {
                int x = left + 91 + i * 22;
                fill(ms, x, top + 54, x + 12, top + 66, 0xFF334155);
                if (i < pin.length()) fill(ms, x + 3, top + 57, x + 9, top + 63, 0xFFFFFFFF);
            }
        } else if (state.stage == Network.NO_CARD) {
            center(ms, "Welcome", 48, 0xFFFFFF);
            center(ms, "Hold your card and right-click the ATM", 68, MUTED);
            center(ms, "Your IBAN", 96, MUTED);
            center(ms, Ledger.spaced(state.iban), 110, 0x93C5FD);
        } else if (page == Page.HOME) {
            card(ms);
            label(ms, "Balance", 10, 206 - 8, MUTED);
            label(ms, Ledger.format(state.balance), 60, 198, 0x4ADE80);
        } else {
            label(ms, "Balance " + Ledger.format(state.balance), 10, 32, 0x4ADE80);
            if (page == Page.WITHDRAW) {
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
        center(ms, error.isEmpty() ? state.message : error, H - 12, 0xFDE047);
        super.render(ms, mouseX, mouseY, partial);
    }
}
