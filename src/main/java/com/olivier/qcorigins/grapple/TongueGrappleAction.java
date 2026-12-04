package com.olivier.qcorigins.grapple;

import com.olivier.qcorigins.QuoicouOrigins;
import com.olivier.qcorigins.entities.ModEntities;
import com.olivier.qcorigins.grapple.TongueGrappleEntity;
import io.github.apace100.apoli.component.PowerHolderComponent;
import io.github.apace100.apoli.data.ApoliDataTypes;
import io.github.apace100.apoli.power.CooldownPower;
import io.github.apace100.apoli.power.factory.action.ActionFactory;
import io.github.apace100.calio.data.SerializableData;
import io.github.apace100.calio.data.SerializableDataTypes;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.network.packet.s2c.play.PlaySoundS2CPacket;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Box;
import org.jetbrains.annotations.NotNull;

import java.rmi.registry.Registry;
import java.util.List;

public class TongueGrappleAction {

    public static ActionFactory<Entity> createFactory() {
        return new ActionFactory<>(
            QuoicouOrigins.id("grapple"),
            new SerializableData()
                .add("pull_speed", SerializableDataTypes.FLOAT, 0.4F)
                .add("max_length", SerializableDataTypes.FLOAT, 32.0F)
                .add("on_detach_action", ApoliDataTypes.ENTITY_ACTION, null)
                .add("cooldown_power", SerializableDataTypes.IDENTIFIER, null)
                .add("detach_condition", ApoliDataTypes.ENTITY_CONDITION, null)
                .add("block_detach_condition", ApoliDataTypes.BLOCK_CONDITION, null)
                .add("entity_detach_condition", ApoliDataTypes.ENTITY_CONDITION, null)
                .add("bientity_detach_condition", ApoliDataTypes.BIENTITY_CONDITION, null)
                .add("attach_condition", ApoliDataTypes.ENTITY_CONDITION, null)
                .add("block_attach_condition", ApoliDataTypes.BLOCK_CONDITION, null)
                .add("entity_attach_condition", ApoliDataTypes.ENTITY_CONDITION, null)
                .add("bientity_attach_condition", ApoliDataTypes.BIENTITY_CONDITION, null)
                .add("tongue_shoot_sound", SerializableDataTypes.IDENTIFIER, new Identifier("minecraft", "entity.frog.tongue"))
                .add("tongue_shoot_volume", SerializableDataTypes.FLOAT, 1.0f)
                .add("tongue_shoot_pitch", SerializableDataTypes.FLOAT, 1.0f)
                .add("tongue_size_scale", SerializableDataTypes.FLOAT, 1.0f),
            TongueGrappleAction::execute
        );
    }

    private static void execute(SerializableData.Instance data, @NotNull Entity entity) {
        if (!(entity.getWorld() instanceof ServerWorld world)) return;
        if (!(entity instanceof LivingEntity owner)) return;

        // Détachement du grappin précédant s'il en existe un
        TongueGrappleEntity existing = findHook(world, owner, data.getFloat("max_length"));
        if (existing != null) {
            existing.discard();
            return;
        }

        // Est-ce que le joueur peut tirer un nouveau grappin ?
        Identifier cdId = data.get("cooldown_power");
        if (cdId != null) {
            for (CooldownPower cd : PowerHolderComponent.getPowers(owner, CooldownPower.class)) {
                if (cd.getType().getIdentifier().equals(cdId)) {
                    // TODO : Ajouter un feedback pour prévenir de l'impossiblité de tirer tant que le cooldown n'est pas écoulé
                    if (!cd.canUse()) {
                        if (owner instanceof PlayerEntity player) {
                            // player.sendMessage(Text.translatable("message.quoicouorigins.grapple.cooldown"), true);
                        }
                        return;
                    }
                }
            }
        }

        TongueGrappleEntity hook = new TongueGrappleEntity(world, owner,
            data.getFloat("pull_speed"), data.getFloat("max_length"));
        hook.setOnDetach(data.get("on_detach_action"));
        hook.setDetachConditions(
            data.get("detach_condition"),
            data.get("block_detach_condition"),
            data.get("entity_detach_condition"),
            data.get("bientity_detach_condition")
        );
        hook.setAttachConditions(
            data.get("attach_condition"),
            data.get("block_attach_condition"),
            data.get("entity_attach_condition"),
            data.get("bientity_attach_condition")
        );
        hook.setSizeScale(data.getFloat("tongue_size_scale"));
        world.spawnEntity(hook);

        Identifier soundId = data.getId("tongue_shoot_sound");
        if (soundId == null) {
            QuoicouOrigins.LOGGER.warn("[TongueGrappleAction] Parameter tongue_shoot_sound is null");
            return;
        }

        RegistryEntry<SoundEvent> tongueShootSound = RegistryEntry.of(SoundEvent.of(soundId));
        float volume = data.getFloat("tongue_shoot_volume");
        float pitch = data.getFloat("tongue_shoot_pitch");
        PlaySoundS2CPacket packet = new PlaySoundS2CPacket(
            tongueShootSound, SoundCategory.PLAYERS,
            owner.getX(), owner.getEyeY(), owner.getZ(),
            volume, pitch, world.getRandom().nextLong());

        // Envoyé à tous les joueurs dans un rayon de 16 blocs (tireur compris)
        world.getServer().getPlayerManager().sendToAround(
            null, owner.getX(), owner.getEyeY(), owner.getZ(),
            16.0, world.getRegistryKey(), packet);
    }

    private static TongueGrappleEntity findHook(ServerWorld world, LivingEntity owner, float range) {
        Box box = owner.getBoundingBox().expand(range + 16);
        List<TongueGrappleEntity> hooks = world.getEntitiesByType(ModEntities.GRAPPLE_HOOK, box,
            h -> h.isAlive()
                && h.getOwner() != null
                && h.getOwner().getUuid().equals(owner.getUuid()));
        return hooks.isEmpty() ? null : hooks.get(0);
    }
}