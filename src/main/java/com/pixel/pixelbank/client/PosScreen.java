package com.pixel.pixelbank.client;

import com.mojang.blaze3d.matrix.MatrixStack;
import com.pixel.pixelbank.core.Ledger;
import com.pixel.pixelbank.PosService;
import com.pixel.pixelbank.net.PosPackets;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.button.Button;
import net.minecraft.util.text.StringTextComponent;

import java.util.Locale;

public class PosScreen extends Screen {
    private static final int W = 148, H = 224;
    private static final int SHELL = 0xFF20262E, PANEL = 0xFFF8FAFC;
    private static final int TEXT = 0xFF172438, MUTED = 0xFF52657D;
    private static final int BLUE = 0xFF2563EB, GREEN = 0xFF16764D;
    private static final int RED = 0xFFA33434, KEY = 0xFF343E49;
    private PosPackets.State state;
    private int left, top;
    private String typed = "", pin = "", error = "";

    public PosScreen(PosPackets.State state) {
        super(new StringTextComponent("PixelPOS"));
        this.state = state;
    }

    public void update(PosPackets.State next) {
        if (!state.pos.equals(next.pos)) return;
        if (next.paid || (next.merchant && next.amount == 0)) typed = "";
        state = next;
        pin = error = "";
        rebuild();
    }

    private boolean paying() { return !state.merchant && !state.paid && state.amount > 0; }
    private boolean requiresPin() { return state.amount > PosService.PIN_REQUIRED_ABOVE; }

    @Override protected void init() {
        minecraft.keyboardHandler.setSendRepeatsToGui(true);
        left = (width - W) / 2;
        top = (height - H) / 2;
        if (state.paid) {
            add(12, 174, 124, 24, "Done", GREEN, this::onClose);
        } else if (state.merchant && state.amount == 0) {
            String[] keys = {"1","2","3","4","5","6","7","8","9",".","0","<"};
            for (int i = 0; i < keys.length; i++) {
                final String key = keys[i];
                add(12 + i % 3 * 42, 103 + i / 3 * 19, 40, 15, key, KEY, () -> merchantKey(key));
            }
            add(12, 183, 80, 20, "Charge", GREEN, this::charge);
            add(96, 183, 40, 20, "Clear", RED, () -> { typed = ""; error = ""; });
        } else if (state.merchant) {
            add(12, 151, 124, 24, "Cancel sale", RED, () -> send(PosPackets.SET, 0, ""));
            add(12, 181, 124, 23, "Close", KEY, this::onClose);
        } else if (paying() && requiresPin()) {
            for (int i = 0; i < 12; i++) {
                final String key = i == 9 ? "C" : i == 10 ? "0" : i == 11 ? "OK" : String.valueOf(i + 1);
                add(12 + i % 3 * 42, 112 + i / 3 * 19, 40, 15, key,
                        i == 9 ? RED : i == 11 ? GREEN : KEY, () -> press(key));
            }
            add(12, 191, 124, 17, "Cancel", KEY, this::onClose);
        } else if (paying()) {
            add(12, 151, 124, 26, "Confirm payment", GREEN, () -> press("OK"));
            add(12, 184, 124, 23, "Cancel", KEY, this::onClose);
        } else {
            add(12, 174, 124, 26, "Close", KEY, this::onClose);
        }
    }

    private void merchantKey(String key) {
        error = "";
        if (key.equals("<")) { if (!typed.isEmpty()) typed = typed.substring(0, typed.length()-1); return; }
        String candidate = typed + key;
        if (candidate.equals(".")) candidate = "0.";
        if (candidate.matches("[0-9]{1,6}(\\.[0-9]{0,2})?")) typed = candidate;
    }

    private void charge() {
        long amount = Ledger.parse(typed.endsWith(".") ? typed + "0" : typed);
        if (amount <= 0 || amount > 10_000_000) { error = "Enter a valid amount"; return; }
        send(PosPackets.SET, amount, "");
    }

    private void add(int x, int y, int w, int h, String label, int color, Runnable action) {
        addButton(new PosButton(left + x, top + y, w, h, label, color, action));
    }

    private static class PosButton extends Button {
        private final int color;
        PosButton(int x, int y, int w, int h, String label, int color, Runnable action) {
            super(x, y, w, h, new StringTextComponent(label), button -> action.run());
            this.color = color;
        }
        @Override public void renderButton(MatrixStack ms, int mouseX, int mouseY, float partial) {
            
            roundedFill(ms, x, y, width, height, 3, isHovered() ? brighten(color) : color);
            String label = getMessage().getString();
            Minecraft.getInstance().font.draw(ms, label, x + (width - Minecraft.getInstance().font.width(label)) / 2f, y + (height - 8) / 2f, 0xFFFFFFFF);
        }
        private static int brighten(int c) {
            return 0xFF000000 | (Math.min(255, ((c >> 16) & 255) + 24) << 16)
                    | (Math.min(255, ((c >> 8) & 255) + 24) << 8) | Math.min(255, (c & 255) + 24);
        }
    }

    private void press(String key) {
        if (!paying()) return;
        error = "";
        if (key.equals("C")) pin = "";
        else if (key.equals("OK")) {
            if (requiresPin() && pin.length() != 4) { error = "Enter 4-digit PIN"; return; }
            send(PosPackets.PAY, state.amount, requiresPin() ? pin : "");
            pin = "";
        } else if (requiresPin() && pin.length() < 4) pin += key;
    }
    private void send(int type, long amount, String code) {
        error = "";
        com.pixel.pixelbank.net.Network.CHANNEL.sendToServer(new PosPackets.Action(state.pos, type, amount, code, state.revision));
    }
    private void rebuild() { buttons.clear(); children.clear(); setFocused(null); init(); }
    @Override public boolean charTyped(char c, int modifiers) {
        if (state.merchant && !state.paid && state.amount == 0 && ((c >= '0' && c <= '9') || c == '.' || c == ',')) { merchantKey(c == ',' ? "." : String.valueOf(c)); return true; }
        if (paying() && requiresPin() && c >= '0' && c <= '9') { press(String.valueOf(c)); return true; }
        return super.charTyped(c, modifiers);
    }
    @Override public boolean keyPressed(int key, int scan, int modifiers) {
        if (state.merchant && !state.paid && state.amount == 0) {
            if (key == 259) { merchantKey("<"); return true; }
            if (key == 257 || key == 335) { charge(); return true; }
        }
        if (paying()) {
            if (key == 259 && requiresPin()) { if (!pin.isEmpty()) pin = pin.substring(0, pin.length()-1); return true; }
            if (key == 257 || key == 335) { press("OK"); return true; }
        }
        return super.keyPressed(key, scan, modifiers);
    }
    @Override public void removed() { minecraft.keyboardHandler.setSendRepeatsToGui(false); }
    @Override public boolean isPauseScreen() { return false; }

    private void center(MatrixStack ms, String s, int y, int color) {
        font.draw(ms, s, left + (W - font.width(s)) / 2f, top + y, color);
    }
    private void scaledCenter(MatrixStack ms, String s, int y, int color, float scale) {
        scale = Math.min(scale, 116f / Math.max(1, font.width(s)));
        ms.pushPose();
        ms.translate(left + W / 2f, top + y, 0);
        ms.scale(scale, scale, 1);
        font.draw(ms, s, -font.width(s)/2f, 0, color);
        ms.popPose();
    }
    private String fit(String s, int max) {
        if (font.width(s) <= max) return s;
        while (!s.isEmpty() && font.width(s + "...") > max) s = s.substring(0, s.length()-1);
        return s + "...";
    }
    private static void roundedFill(MatrixStack ms, int x, int y, int w, int h, int radius, int color) {
        int r = Math.min(radius, Math.min(w,h)/2);
        for (int row = 0; row < h; row++) {
            int dy = row < r ? r-row-1 : row >= h-r ? row-(h-r) : 0;
            int inset = dy == 0 ? 0 : (int)Math.ceil(r-Math.sqrt(Math.max(0,r*r-dy*dy)));
            fill(ms,x+inset,y+row,x+w-inset,y+row+1,color);
        }
    }
    private void contactless(MatrixStack ms, int cx, int cy) {
        for (int r : new int[]{4,8,12}) {
            for (int dy=-r; dy<=r; dy++) {
                if (Math.abs(dy) > r*0.78) continue;
                int dx=(int)Math.round(Math.sqrt(r*r-dy*dy));
                fill(ms,cx-5+dx,cy+dy,cx-3+dx,cy+dy+1,BLUE);
            }
        }
        roundedFill(ms,cx-8,cy-2,3,4,1,BLUE);
    }
    private void check(MatrixStack ms,int cx,int cy) {
        roundedFill(ms,cx-13,cy-13,26,26,13,0xFFD1FAE5);
        for(int i=0;i<5;i++) fill(ms,cx-7+i,cy+i,cx-5+i,cy+i+2,GREEN);
        for(int i=0;i<10;i++) fill(ms,cx-3+i,cy+4-i,cx-1+i,cy+6-i,GREEN);
    }
    private String statusText() {
        if (!error.isEmpty()) return error;
        if (state.message != null && !state.message.isEmpty()) return state.message;
        if (state.paid) return "Payment approved";
        if (state.merchant) return state.amount > 0 ? "Waiting for payment..." : "Ready for payment";
        if (state.amount <= 0) return "No sale waiting";
        return requiresPin() ? "PIN required" : "Waiting for confirmation";
    }
    @Override public void render(MatrixStack ms,int mouseX,int mouseY,float partial) {
        renderBackground(ms);
        boolean entry = state.merchant && !state.paid && state.amount == 0;
        boolean pinEntry = paying() && requiresPin();
        roundedFill(ms,left+2,top+2,W,H,9,0x66000000);
        roundedFill(ms,left,top,W,H,9,0xFF596471);
        roundedFill(ms,left+1,top+1,W-2,H-2,8,SHELL);
        font.draw(ms,"PixelPOS",left+12,top+9,0xFFFFFFFF);
        String role = state.merchant ? "MERCHANT" : "CUSTOMER";
        font.draw(ms,role,left+W-12-font.width(role),top+9,0xFFA9BACB);
        int panelH = entry || pinEntry ? 75 : 122;
        roundedFill(ms,left+8,top+23,W-16,panelH,5,state.paid?0xFFF0FDF4:PANEL);
        center(ms,fit(state.shop == null ? "PIXELBANK" : state.shop.toUpperCase(Locale.ROOT),124),30,MUTED);
        fill(ms,left+17,top+42,left+W-17,top+43,0xFFDCE3EA);
        if (entry) {
            center(ms,"NEW SALE",48,MUTED);
            scaledCenter(ms,"£"+(typed.isEmpty()?"0.00":typed),60,TEXT,1.65f);
            center(ms,fit(error.isEmpty()?"Enter amount":error,124),85,error.isEmpty()?MUTED:RED);
        } else if (pinEntry) {
            center(ms,fit("PIN / "+Ledger.format(state.amount),124),48,TEXT);
            for(int i=0;i<4;i++) roundedFill(ms,left+45+i*16,top+65,8,8,4,i<pin.length()?BLUE:0xFFCBD5E1);
            center(ms,fit(error.isEmpty()?"Enter 4-digit PIN":error,124),85,error.isEmpty()?MUTED:RED);
        } else if (state.paid) {
            check(ms,left+W/2,top+61);
            center(ms,"PAYMENT APPROVED",79,GREEN);
            scaledCenter(ms,Ledger.format(state.amount),94,TEXT,1.65f);
            center(ms,"Payment complete",126,GREEN);
        } else if (state.amount > 0) {
            center(ms,state.merchant?"Sale total":"Total to pay",48,MUTED);
            scaledCenter(ms,Ledger.format(state.amount),61,TEXT,1.65f);
            if (state.merchant) {
                center(ms,"Awaiting customer",93,TEXT);
                
            } else {
                contactless(ms,left+W/2,98);
                center(ms,"Confirm payment",116,TEXT);
            }
            center(ms,fit(error.isEmpty()?(state.merchant?"Sale pending":"Card payment"):error,124),133,error.isEmpty()?MUTED:RED);
        } else {
            center(ms,"Terminal ready",62,TEXT);
            center(ms,"Waiting for merchant",87,MUTED);
            center(ms,"No active sale",126,MUTED);
        }
        if (!entry && !pinEntry && (state.paid || state.amount == 0)) {
            center(ms,state.paid?"Sale complete":"No payment requested",124,0xFFB8C5D3);
        }
        if (!entry && !pinEntry) {
            roundedFill(ms,left+40,top+214,W-80,5,2,0xFF111315);
            fill(ms,left+45,top+215,left+W-45,top+216,0xFF626A74);
        }
        super.render(ms,mouseX,mouseY,partial);
    }
}
