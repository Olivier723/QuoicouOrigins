package com.olivier.qcorigins.grapple;

import com.olivier.qcorigins.QuoicouOrigins;
import com.olivier.qcorigins.entities.ModEntities;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Box;

import java.util.List;

public class TongueGrappleNetworking {
    public static final Identifier RELEASE_ID = QuoicouOrigins.id("release_grapples");

    public static void register() {
        ServerPlayNetworking.registerGlobalReceiver(RELEASE_ID,
            (server, player, handler, buf, responseSender) ->
                server.execute(() -> releaseGrapples(player)));
    }

    private static void releaseGrapples(ServerPlayerEntity player) {
        ServerWorld world = player.getServerWorld();
        Box box = player.getBoundingBox().expand(128);

        List<TongueGrappleEntity> hooks = world.getEntitiesByType(ModEntities.GRAPPLE_HOOK, box,
            h -> h.isAlive()
                && h.getState() == TongueGrappleEntity.State.STUCK_ENTITY
                && h.getAttachedEntity() != null
                && h.getAttachedEntity().getUuid().equals(player.getUuid()));

        for (TongueGrappleEntity hook : hooks) {
            hook.discard();   // remove() déclenche on_detach_action chez le tireur
        }

        // TODO : Feedback ?
        if (!hooks.isEmpty()) {
           // player.sendMessage(Text.translatable("message.quoicouorigins.grapple.released"), true);
        }
    }
}