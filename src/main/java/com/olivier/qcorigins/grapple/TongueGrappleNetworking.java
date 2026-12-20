package com.olivier.qcorigins.grapple;

import com.olivier.qcorigins.QuoicouOrigins;
import com.olivier.qcorigins.entities.ModEntities;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Box;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.List;

public class TongueGrappleNetworking {
    public static final Identifier RELEASE_ID = QuoicouOrigins.id("release_grapples");

    // Pour les coups d'épées dans l'interface quand on est attaché à un autre joueur
    public static final Identifier HAND_HIT_ID = QuoicouOrigins.id("frog_hand_hit");
    private static final Map<UUID, Long> LAST_HAND_HIT = new HashMap<>();
    private static final long HAND_HIT_MIN_TICKS = 5;   // anti-spam

    public static void register() {
        ServerPlayNetworking.registerGlobalReceiver(RELEASE_ID,
            (server, player, handler, buf, responseSender) -> {
                if (buf.readableBytes() < 16) {
                    QuoicouOrigins.LOGGER.warn("[TongueGrappleNetworking.register] Received empty buffer for {}", RELEASE_ID);
                    return;
                }
                UUID tongueOwner = buf.readUuid();
                server.execute(() -> releaseGrapples(player, tongueOwner));
            });
        ServerPlayNetworking.registerGlobalReceiver(HAND_HIT_ID,
            (server, player, handler, buf, responseSender) -> {
                if (buf.readableBytes() < 16) {
                    QuoicouOrigins.LOGGER.warn("[TongueGrappleNetworking.register] Received empty buffer for {}", HAND_HIT_ID);
                    return;
                }
                UUID tongueOwner = buf.readUuid();
                server.execute(() -> onHandHit(player, tongueOwner));
            });
    }

    private static void releaseGrapples(ServerPlayerEntity player, UUID tongueOwner) {
        ServerWorld world = player.getServerWorld();
        Box box = player.getBoundingBox().expand(128);

        List<TongueGrappleEntity> hooks = world.getEntitiesByType(ModEntities.GRAPPLE_HOOK, box,
            hook -> {
                if (!hook.isAlive()
                    || hook.getState() != TongueGrappleEntity.State.STUCK_ENTITY
                    || hook.getAttachedEntity() == null
                    || !hook.getAttachedEntity().getUuid().equals(player.getUuid())) return false;

                Entity owner = hook.getOwner();
                assert owner != null;
                return owner.getUuid().equals(tongueOwner);
            });

        for (TongueGrappleEntity hook : hooks) {
            hook.discard();   // remove() déclenche on_detach_action chez le tireur
        }

        // TODO : Feedback ?
        if (!hooks.isEmpty()) {
           // player.sendMessage(Text.translatable("message.quoicouorigins.grapple.released"), true);
        }
    }

    private static void onHandHit(ServerPlayerEntity player, UUID tongueOwner) {
        ServerWorld world = player.getServerWorld();

        // Grappin accroché au joueur qui frappe les mains
        List<TongueGrappleEntity> hooks = world.getEntitiesByType(ModEntities.GRAPPLE_HOOK,
            player.getBoundingBox().expand(128),
            h -> {
                if (!h.isAlive()
                    || h.getState() != TongueGrappleEntity.State.STUCK_ENTITY
                    || h.getAttachedEntity() == null
                    || !h.getAttachedEntity().getUuid().equals(player.getUuid())) return false;
                Entity owner = h.getOwner();
                assert owner != null;
                return owner.getUuid().equals(tongueOwner);
            });
        if (hooks.isEmpty()) return;

        // Limite de cadence (clé : le joueur qui frappe)
        long now = world.getTime();
        Long last = LAST_HAND_HIT.get(player.getUuid());
        if (last != null && now - last < HAND_HIT_MIN_TICKS) return;
        LAST_HAND_HIT.put(player.getUuid(), now);

        // Les dégâts vont au tireur de chaque grappin
        for (TongueGrappleEntity hook : hooks) {
            if (!(hook.getOwner() instanceof LivingEntity tongueOwnerEntity) || !tongueOwnerEntity.isAlive()) continue;

            tongueOwnerEntity.timeUntilRegen = 0;   // ignore l'invulnérabilité entre deux coups
            tongueOwnerEntity.damage(world.getDamageSources().playerAttack(player), 1.0f);   // 1 PV = un demi-cœur
        }
    }
}