package com.olivier.qcorigins.power;

import com.olivier.qcorigins.QuoicouOrigins;
import com.olivier.qcorigins.grapple.TongueGrappleEntity;
import io.github.apace100.apoli.data.ApoliDataTypes;
import io.github.apace100.apoli.power.*;
import io.github.apace100.apoli.power.factory.PowerFactory;
import io.github.apace100.apoli.util.HudRender;
import io.github.apace100.calio.data.SerializableData;
import io.github.apace100.calio.data.SerializableDataTypes;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;

import net.minecraft.util.Identifier;

import java.util.UUID;

public class TongueGrapplePower extends CooldownPower implements Active {
    private final float pullSpeed;
    private final float maxLength;
    private Key key;

    private final Identifier tongueSound;
    private final float tongueSoundVolume;
    private final float tongueSoundPitch;

    private UUID hookId;

    public TongueGrapplePower(PowerType<?> type, LivingEntity entity, int cooldown,
                              HudRender hudRender, float pullSpeed, float maxLength,
                              Identifier tongueSound, float tongueSoundVolume,
                              float tongueSoundPitch) {
        super(type, entity, cooldown, hudRender);
        this.pullSpeed = pullSpeed;
        this.maxLength = maxLength;
        this.tongueSound = tongueSound;
        this.tongueSoundVolume = tongueSoundVolume;
        this.tongueSoundPitch = tongueSoundPitch;
    }

    @Override
    public void onUse() {
        if (!(entity.getWorld() instanceof ServerWorld world)) return;
        long now = world.getTime();

        TongueGrappleEntity current = findHook(world);

        if (current != null) {
            current.discard();
            hookId = null;
            use();
            return;
        }

        if (!canUse()) {
            if (entity instanceof PlayerEntity player) {
                int seconds = (int) ((getRemainingTicks() - now) / 20) + 1;
                //player.sendMessage(Text.translatable("message.quoicouorigins.grapple.cooldown", seconds), true);
            }
            return;
        }

        TongueGrappleEntity hook = new TongueGrappleEntity(world, entity, pullSpeed, maxLength);
        world.spawnEntity(hook);
        hookId = hook.getUuid();

        world.playSound(null, entity.getX(), entity.getEyeY(), entity.getZ(),
            SoundEvent.of(this.tongueSound), SoundCategory.PLAYERS, tongueSoundVolume, tongueSoundPitch);

    }

    private TongueGrappleEntity findHook(ServerWorld world) {
        if (hookId == null) return null;
        Entity hook = world.getEntity(hookId);
        if (hook instanceof TongueGrappleEntity && hook.isAlive()){
            return (TongueGrappleEntity) hook;
        }
        return null;
    }

    @Override
    public void onRemoved() {
        if (entity.getWorld() instanceof ServerWorld world) {
            TongueGrappleEntity hook = findHook(world);
            if (hook != null) hook.discard();
        }
        hookId = null;
    }

    @Override
    public Key getKey() { return key; }

    @Override
    public void setKey(Key key) { this.key = key; }

    public static PowerFactory<?> createFactory() {
        return new PowerFactory<>(
            QuoicouOrigins.id("grapple"),
            new SerializableData()
                .add("cooldown", SerializableDataTypes.INT, 40)
                .add("speed", SerializableDataTypes.FLOAT, 0.4F)
                .add("max_length", SerializableDataTypes.FLOAT, 32.0F)
                .add("key", ApoliDataTypes.BACKWARDS_COMPATIBLE_KEY, new Active.Key())
                .add("hud_render", ApoliDataTypes.HUD_RENDER, HudRender.DONT_RENDER)
                .add("grapple_sound", SerializableDataTypes.IDENTIFIER, new Identifier("minecraft", "entity.frog.tongue"))
                .add("grapple_sound_volume", SerializableDataTypes.FLOAT, 1.0F)
                .add("grapple_sound_pitch", SerializableDataTypes.FLOAT, 0.8F),
            data -> (type, entity) -> {
                TongueGrapplePower power = new TongueGrapplePower(type, entity,
                    data.getInt("cooldown"),
                    data.get("hud_render"),
                    data.getFloat("speed"),
                    data.getFloat("max_length"),
                    data.getId("grapple_sound"),
                    data.getFloat("grapple_sound_volume"),
                    data.getFloat("grapple_sound_pitch"));
                power.setKey(data.get("key"));
                return power;
            }
        ).allowCondition();
    }
}
