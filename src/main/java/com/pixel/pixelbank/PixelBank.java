package com.pixel.pixelbank;

import com.pixel.pixelbank.net.Network;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroup;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntityType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.RegistryObject;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.LinkedHashMap;
import java.util.Map;

@Mod(PixelBank.MODID)
public class PixelBank {
    public static final String MODID = "pixelbank";

    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, MODID);
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, MODID);

    private static final DeferredRegister<TileEntityType<?>> TILES =
            DeferredRegister.create(ForgeRegistries.TILE_ENTITIES, MODID);

    public static final ItemGroup TAB = new ItemGroup(MODID) {
        @Override
        public ItemStack makeIcon() {
            return new ItemStack(ATM_ITEM.get());
        }
    };

    public static final RegistryObject<Block> ATM = BLOCKS.register("atm",
            () -> new AtmBlock(AbstractBlock.Properties.of(Material.METAL).strength(3.5F)));
    public static final RegistryObject<Item> ATM_ITEM = ITEMS.register("atm",
            () -> new BlockItem(ATM.get(), new Item.Properties().tab(TAB)));

    public static final RegistryObject<Block> BANKER = BLOCKS.register("banker_terminal", () -> new BankerBlock(AbstractBlock.Properties.of(Material.METAL).strength(3.5F)));
    public static final RegistryObject<Item> BANKER_ITEM = ITEMS.register("banker_terminal", () -> new BlockItem(BANKER.get(), new Item.Properties().tab(TAB)));

    public static final RegistryObject<Item> DEBIT_CARD = ITEMS.register("debit_card",
            () -> new DebitCardItem(new Item.Properties().stacksTo(1).tab(TAB)));

    public static final RegistryObject<Block> POS = BLOCKS.register("pos",
            () -> new PosBlock(AbstractBlock.Properties.of(Material.METAL).strength(2.0F).noOcclusion()));
    public static final RegistryObject<Item> POS_ITEM = ITEMS.register("pos",
            () -> new BlockItem(POS.get(), new Item.Properties().tab(TAB)));
    public static final RegistryObject<TileEntityType<PosTile>> POS_TILE = TILES.register("pos",
            () -> TileEntityType.Builder.of(PosTile::new, POS.get()).build(null));

    /** Value in pence to cash item. */
    public static final Map<Long, RegistryObject<Item>> CASH = new LinkedHashMap<>();

    static {
        for (int pounds : new int[]{1, 5, 10, 20, 50}) {
            CASH.put(pounds * 100L, ITEMS.register("cash_" + pounds,
                    () -> new Item(new Item.Properties().tab(TAB))));
        }
    }

    public PixelBank() {
        IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
        BLOCKS.register(bus);
        ITEMS.register(bus);
        TILES.register(bus);
        BankerConfig.register();
        Network.register();
    }
}
