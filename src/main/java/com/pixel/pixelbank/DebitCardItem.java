package com.pixel.pixelbank;

import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.CompoundNBT;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.StringTextComponent;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;

import java.util.List;
import java.util.UUID;

public class DebitCardItem extends Item {
    public DebitCardItem(Properties properties) {
        super(properties);
    }

    public static ItemStack create(UUID account, String serial, String holder, String iban) {
        ItemStack stack = new ItemStack(PixelBank.DEBIT_CARD.get());
        CompoundNBT tag = stack.getOrCreateTag();
        tag.putUUID("account", account);
        tag.putString("serial", serial);
        tag.putString("holder", holder);
        tag.putString("last4", iban.substring(iban.length() - 4));
        return stack;
    }

    /** A card taken from the creative tab has no account and does nothing. */
    public static boolean isBound(ItemStack stack) {
        return stack.getItem() instanceof DebitCardItem && stack.hasTag() && stack.getTag().hasUUID("account");
    }

    @Override
    public void appendHoverText(ItemStack stack, World world, List<ITextComponent> lines, ITooltipFlag flag) {
        if (!isBound(stack)) {
            lines.add(new StringTextComponent("Get a card from a banker").withStyle(TextFormatting.GRAY));
            return;
        }
        lines.add(new StringTextComponent(stack.getTag().getString("holder")).withStyle(TextFormatting.WHITE));
        lines.add(new StringTextComponent("**** " + stack.getTag().getString("last4")).withStyle(TextFormatting.GRAY));
    }
}
