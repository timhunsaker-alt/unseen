package dev.unseen.fabric.client;

import dev.unseen.client.TitleBackground;
import dev.unseen.client.UnseenClient;
import dev.unseen.net.SnapRequestPayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.gui.screens.TitleScreen;

/** The Fabric client entry point: wires Fabric's client events to {@link UnseenClient}. */
public class UnseenFabricClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		ClientPlayNetworking.registerGlobalReceiver(SnapRequestPayload.TYPE, (payload, context) -> UnseenClient.snapRequested(payload));
		ClientTickEvents.END_CLIENT_TICK.register(UnseenClient::tick);
		ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
			if (screen instanceof TitleScreen) {
				ScreenEvents.afterBackground(screen).register((s, graphics, mouseX, mouseY, delta) -> TitleBackground.draw(s, graphics));
			}
		});
	}
}
