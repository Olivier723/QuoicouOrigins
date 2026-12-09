package com.olivier.qcorigins.client;

import com.olivier.qcorigins.QuoicouOrigins;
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
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.gui.widget.TexturedButtonWidget;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Box;

public class QuoicouOriginsClient implements ClientModInitializer {


	@Override
	public void onInitializeClient() {
		// This entrypoint is suitable for setting up client-specific logic, such as rendering.
		HandledScreens.register(ModScreens.PICKPOCKET, PickpocketScreen::new);
		EntityRendererRegistry.register(ModEntities.GRAPPLE_HOOK, TongueGrappleRenderer::new);
		FrogHandsOverlay.register();
	}

}