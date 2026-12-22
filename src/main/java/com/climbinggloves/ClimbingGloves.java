package com.climbinggloves;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.ArrayList;
import java.util.List;

@Mod(ClimbingGloves.ID)
public class ClimbingGloves {
    public static final String ID = "climbinggloves";
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, ID);
    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, ID);
    public static final List<RegistryObject<Item>> GLOVES = new ArrayList<>();

    static {
        for (GloveType type : GloveType.values()) {
            GLOVES.add(ITEMS.register(type.id, () -> new GloveItem(type)));
        }
        TABS.register("main", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.climbinggloves"))
                .icon(() -> new ItemStack(GLOVES.get(0).get()))
                .displayItems((params, out) -> GLOVES.forEach(g -> out.accept(g.get())))
                .build());
    }

    public ClimbingGloves() {
        var bus = FMLJavaModLoadingContext.get().getModEventBus();
        ITEMS.register(bus);
        TABS.register(bus);
        Network.register();
    }
}
