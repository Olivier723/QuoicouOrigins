package com.olivier.qcorigins.client;

import com.olivier.qcorigins.entities.ModEntities;
import com.olivier.qcorigins.grapple.TongueGrappleEntity;
import com.olivier.qcorigins.grapple.TongueGrappleNetworking;
import com.olivier.qcorigins.screens.ModScreens;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.HandledScreens;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
import net.minecraft.util.math.Box;

public class QuoicouOriginsClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		// This entrypoint is suitable for setting up client-specific logic, such as rendering.
		HandledScreens.register(ModScreens.PICKPOCKET, PickpocketScreen::new);
		EntityRendererRegistry.register(ModEntities.GRAPPLE_HOOK, TongueGrappleRenderer::new);

		ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
			if (!(screen instanceof InventoryScreen)) return;

			int left = (scaledWidth - 176) / 2;
			int top = (scaledHeight - 166) / 2;

			ButtonWidget button = ButtonWidget.builder(
					Text.translatable("gui.quoicouorigins.release_grapples"),
					b -> ClientPlayNetworking.send(TongueGrappleNetworking.RELEASE_ID, PacketByteBufs.empty()))
				.dimensions(left + 100, top + 4, 70, 14)
				.build();
			button.visible = false;
			Screens.getButtons(screen).add(button);

			// Visible seulement si un grappin est accroché au joueur
			ScreenEvents.afterTick(screen).register(s -> button.visible = isHooked(client));
		});
	}

	private static boolean isHooked(MinecraftClient client) {
		if (client.player == null || client.world == null) return false;
		Box box = client.player.getBoundingBox().expand(128);
		return !client.world.getEntitiesByType(ModEntities.GRAPPLE_HOOK, box,
			h -> h.isAlive()
				&& h.getState() == TongueGrappleEntity.State.STUCK_ENTITY
				&& h.getAttachedEntity() == client.player).isEmpty();
	}
}