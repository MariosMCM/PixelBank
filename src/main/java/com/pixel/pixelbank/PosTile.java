package com.pixel.pixelbank;

import net.minecraft.block.BlockState;
import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.nbt.CompoundNBT;
import net.minecraft.tileentity.TileEntity;

import java.util.UUID;

public class PosTile extends TileEntity {
    public UUID owner;
    public String ownerName = "";
    public String revision = UUID.randomUUID().toString();
    public long amount;   // pence waiting to be paid, 0 if none

    public PosTile() {
        super(PixelBank.POS_TILE.get());
    }

    public void setOwner(ServerPlayerEntity player) {
        owner = player.getUUID();
        ownerName = player.getGameProfile().getName();
        BankData data = BankData.get(player.server);
        data.ledger.open(owner, ownerName);
        data.setDirty();
        setChanged();
    }

    @Override
    public void load(BlockState state, CompoundNBT tag) {
        super.load(state, tag);
        if (tag.hasUUID("owner")) owner = tag.getUUID("owner");
        ownerName = tag.getString("ownerName");
        amount = tag.getLong("amount");
        revision = UUID.randomUUID().toString();
    }

    @Override
    public CompoundNBT save(CompoundNBT tag) {
        super.save(tag);
        if (owner != null) tag.putUUID("owner", owner);
        tag.putString("ownerName", ownerName);
        tag.putLong("amount", amount);
        return tag;
    }
}
