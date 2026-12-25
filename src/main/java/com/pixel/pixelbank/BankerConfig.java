package com.pixel.pixelbank;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.config.ModConfig;
public final class BankerConfig {
    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.LongValue REPLACEMENT_FEE;
    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        REPLACEMENT_FEE = b.comment("Replacement debit card fee in pence").defineInRange("replacementFee",10000L,0L,100000000L);
        SPEC = b.build();
    }
    public static void register() { ModLoadingContext.get().registerConfig(ModConfig.Type.SERVER,SPEC); }
}
