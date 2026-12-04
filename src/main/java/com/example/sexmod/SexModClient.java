package com.example.sexmod;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.GameOptions;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.glfw.GLFW;

import java.util.UUID;

/**
 * R        — включить/выключить мод.
 * ПКМ по игроку (пока мод включён) — выбрать его целью.
 * ПКМ по тому же игроку ещё раз — снять цель.
 */
public class SexModClient implements ClientModInitializer {
    private static final double CLOSE_DIST = 1.0;

    private static KeyBinding toggleKey;
    private static boolean enabled = false;
    private static UUID targetId = null;
    private static boolean keysHeld = false;
    private static int tickCounter = 0;

    @Override
    public void onInitializeClient() {
        toggleKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.sexmod.toggle",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_R,
                KeyBinding.Category.create(Identifier.of("sexmod", "main"))
        ));

        ClientTickEvents.END_CLIENT_TICK.register(this::onTick);

        // ПКМ по игроку -> выбрать цель
        UseEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
            if (!(player instanceof ClientPlayerEntity me)) return ActionResult.PASS;
            if (!enabled || hand != Hand.MAIN_HAND) return ActionResult.PASS;
            if (!(entity instanceof PlayerEntity other) || other == me) return ActionResult.PASS;

            if (other.getUuid().equals(targetId)) {
                targetId = null;
                me.sendMessage(Text.literal("Sex Mod: цель снята"), true);
                releaseKeys(MinecraftClient.getInstance());
            } else {
                targetId = other.getUuid();
                me.sendMessage(Text.literal("Sex Mod: цель — " + other.getName().getString()), true);
            }
            return ActionResult.SUCCESS; // не даём обычному ПКМ-взаимодействию сработать
        });
    }

    private void onTick(MinecraftClient client) {
        while (toggleKey.wasPressed()) {
            enabled = !enabled;
            targetId = null;
            if (client.player != null) {
                client.player.sendMessage(Text.literal(enabled
                        ? "Sex Mod: ON — нажми ПКМ по игроку"
                        : "Sex Mod: OFF"), true);
            }
            if (!enabled) releaseKeys(client);
        }

        ClientPlayerEntity me = client.player;
        if (!enabled || me == null || client.world == null) return;

        if (targetId == null) {
            releaseKeys(client);
            return;
        }

        PlayerEntity target = client.world.getPlayerByUuid(targetId);
        if (target == null || target.isSpectator() || !target.isAlive()) {
            // цель пропала (вышла / далеко / умерла) — ждём нового выбора
            targetId = null;
            releaseKeys(client);
            me.sendMessage(Text.literal("Sex Mod: цель потеряна, выбери нового (ПКМ)"), true);
            return;
        }

        GameOptions o = client.options;

        // повернуться к цели
        double dx = target.getX() - me.getX();
        double dz = target.getZ() - me.getZ();
        float yaw = (float) (MathHelper.atan2(dz, dx) * 180.0 / Math.PI) - 90.0f;
        me.setYaw(yaw);
        me.setHeadYaw(yaw);

        double horizDist = Math.sqrt(dx * dx + dz * dz);
        tickCounter++;
        keysHeld = true;

        if (horizDist > CLOSE_DIST) {
            // идём к цели быстро, без шифта (бежим, если далеко)
            o.forwardKey.setPressed(true);
            o.sneakKey.setPressed(false);
            o.sprintKey.setPressed(horizDist > 3.0);
        } else {
            // подошли вплотную — стоим и спамим шифт
            o.forwardKey.setPressed(false);
            o.sprintKey.setPressed(false);
            o.sneakKey.setPressed(tickCounter % 2 == 0);
        }

        // перепрыгнуть препятствие
        o.jumpKey.setPressed(me.horizontalCollision && me.isOnGround());
    }

    private static void releaseKeys(MinecraftClient client) {
        if (!keysHeld) return;
        keysHeld = false;
        GameOptions o = client.options;
        o.forwardKey.setPressed(false);
        o.sprintKey.setPressed(false);
        o.sneakKey.setPressed(false);
        o.jumpKey.setPressed(false);
    }
}
