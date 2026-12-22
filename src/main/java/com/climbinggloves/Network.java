package com.climbinggloves;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

public class Network {
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(ClimbingGloves.ID, "main"), () -> "1", "1"::equals, "1"::equals);

    /** Клиент шлёт это каждый тик, пока игрок висит. */
    public static class Hanging { }

    public static void register() {
        CHANNEL.registerMessage(0, Hanging.class, (msg, buf) -> { }, buf -> new Hanging(), (msg, ctx) -> {
            ctx.get().enqueueWork(() -> {
                ServerPlayer player = ctx.get().getSender();
                if (player == null) return;
                ItemStack stack = player.getMainHandItem();
                if (!(stack.getItem() instanceof GloveItem)) return;
                player.fallDistance = 0;
                int ticks = player.getPersistentData().getInt("climbTicks") + 1;
                if (ticks >= 40) {
                    ticks = 0;
                    stack.hurtAndBreak(1, player, p -> p.broadcastBreakEvent(InteractionHand.MAIN_HAND));
                }
                player.getPersistentData().putInt("climbTicks", ticks);
            });
            ctx.get().setPacketHandled(true);
        });
    }
}
