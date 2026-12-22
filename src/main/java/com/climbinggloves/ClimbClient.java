package com.climbinggloves;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = ClimbingGloves.ID, value = Dist.CLIENT)
public class ClimbClient {
    static final class Hand {
        Vec3 anchor;
        float stamina = 100;
        boolean locked;   // нужно отпустить кнопку, чтобы схватиться снова
        String label = "";
        float multiplier = 1;
        BlockHitResult hit;
    }

    static final Hand LEFT = new Hand(), RIGHT = new Hand();
    private static float forward, strafe;
    private static boolean jump;

    static GloveType glove() {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null || p.isSpectator() || p.getAbilities().flying) return null;
        return p.getMainHandItem().getItem() instanceof GloveItem g ? g.type : null;
    }

    static boolean hanging() {
        return LEFT.anchor != null || RIGHT.anchor != null;
    }

    @SubscribeEvent
    public static void onClick(InputEvent.InteractionKeyMappingTriggered e) {
        if (glove() != null && (e.isAttack() || e.isUseItem())) {
            e.setSwingHand(false);
            e.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onInput(MovementInputUpdateEvent e) {
        Input in = e.getInput();
        forward = in.forwardImpulse;
        strafe = in.leftImpulse;
        jump = in.jumping;
        if (hanging()) {
            in.forwardImpulse = 0;
            in.leftImpulse = 0;
            in.jumping = false;
            in.shiftKeyDown = false;
        }
    }

    @SubscribeEvent
    public static void onTick(TickEvent.PlayerTickEvent e) {
        Minecraft mc = Minecraft.getInstance();
        if (e.phase != TickEvent.Phase.START || e.player != mc.player) return;
        LocalPlayer player = mc.player;
        GloveType glove = glove();
        if (glove == null || !player.isAlive()) {
            LEFT.anchor = RIGHT.anchor = null;
            recover(LEFT, player);
            recover(RIGHT, player);
            return;
        }

        boolean both = LEFT.anchor != null && RIGHT.anchor != null;
        updateHand(LEFT, mc.options.keyAttack.isDown(), player, glove, both);
        updateHand(RIGHT, mc.options.keyUse.isDown(), player, glove, both);
        if (!hanging()) return;

        if (jump) { // прыжок-толчок
            Vec3 look = player.getLookAngle();
            player.setDeltaMovement(look.x * 0.45, 0.55, look.z * 0.45);
            release(LEFT);
            release(RIGHT);
            jump = false;
            return;
        }

        Vec3 right = Vec3.directionFromRotation(0, player.getYRot() + 90);
        Vec3 move = right.scale(-strafe * 0.12).add(0, forward * 0.12, 0);
        // подтягиваясь, прижимаемся в сторону взгляда, чтобы перелезть край
        if (forward > 0) {
            Vec3 ahead = Vec3.directionFromRotation(0, player.getYRot());
            move = move.add(ahead.scale(0.04));
        }

        double wind = Conditions.wind(player.level(), player.blockPosition());
        if (wind > 0) {
            double t = player.level().getGameTime() * 0.05;
            double gust = Math.max(0, Math.sin(t * 0.7));
            move = move.add(Math.cos(t * 0.13) * wind * gust, 0, Math.sin(t * 0.13) * wind * gust);
        }

        // рука не растягивается дальше 2.4 блока от зацепа
        for (Hand h : new Hand[]{LEFT, RIGHT}) {
            if (h.anchor == null) continue;
            Vec3 eye = player.getEyePosition();
            Vec3 next = eye.add(move);
            double dist = next.distanceTo(h.anchor);
            if (dist > 2.4 && dist > eye.distanceTo(h.anchor)) {
                Vec3 out = next.subtract(h.anchor).normalize();
                move = move.subtract(out.scale(Math.max(0, move.dot(out))));
            }
        }

        player.setDeltaMovement(move);
        player.fallDistance = 0;
        Network.CHANNEL.sendToServer(new Network.Hanging());
    }

    private static void updateHand(Hand h, boolean pressed, LocalPlayer player, GloveType glove, boolean both) {
        if (!pressed) {
            h.anchor = null;
            h.locked = false;
            recover(h, player);
            return;
        }
        if (h.anchor == null) {
            recover(h, player);
            if (h.locked || h.stamina < 10) return;
            HitResult result = player.pick(3.0, 1.0f, false);
            if (result instanceof BlockHitResult hit && result.getType() == HitResult.Type.BLOCK
                    && !player.level().getBlockState(hit.getBlockPos())
                    .getCollisionShape(player.level(), hit.getBlockPos()).isEmpty()) {
                h.anchor = hit.getLocation();
                h.hit = hit;
                player.playSound(player.level().getBlockState(hit.getBlockPos()).getSoundType().getStepSound(), 0.8f, 1.0f);
            }
            return;
        }
        // блок сломали или он осыпался
        if (player.level().getBlockState(h.hit.getBlockPos()).isAir()) {
            release(h);
            return;
        }
        Conditions.Result c = Conditions.check(player.level(), h.hit, glove);
        h.label = c.label();
        h.multiplier = c.multiplier();
        if (!player.isCreative()) {
            float drain = 0.45f * glove.drain * c.multiplier() * (both ? 1f : 1.8f);
            if (player.onGround()) drain = 0;
            h.stamina -= drain;
            if (h.stamina <= 0) {
                h.stamina = 0;
                release(h);
            }
        }
    }

    private static void release(Hand h) {
        h.anchor = null;
        h.locked = true;
    }

    private static void recover(Hand h, LocalPlayer player) {
        h.stamina = Math.min(100, h.stamina + (player.onGround() ? 3f : 0.6f));
    }

    static void drawHud(GuiGraphics g, int width, int height) {
        if (glove() == null) return;
        bar(g, LEFT, width / 2 - 70, height / 2 + 30);
        bar(g, RIGHT, width / 2 + 20, height / 2 + 30);
    }

    private static void bar(GuiGraphics g, Hand h, int x, int y) {
        int color = h.stamina > 50 ? 0xFF55DD55 : h.stamina > 20 ? 0xFFEECC33 : 0xFFEE3333;
        g.fill(x - 1, y - 1, x + 51, y + 5, 0x90000000);
        g.fill(x, y, x + (int) (h.stamina / 2), y + 4, color);
        if (h.anchor != null && !h.label.isEmpty()) {
            g.drawString(Minecraft.getInstance().font,
                    Component.translatable("climbinggloves.condition." + h.label), x, y + 8, 0xFFFFFF);
        }
    }
}
