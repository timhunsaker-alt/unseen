package dev.unseen.neoforge.client;

import dev.unseen.client.TitleBackground;
import dev.unseen.client.UnseenClient;
import dev.unseen.net.SnapRequestPayload;
import net.minecraft.client.Minecraft;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;
import net.neoforged.neoforge.common.NeoForge;

/** The NeoForge client side: wires NeoForge's client events to {@link UnseenClient}. */
public final class UnseenNeoForgeClient {
	private UnseenNeoForgeClient() {
	}

	public static void init(IEventBus modBus) {
		modBus.addListener(RegisterClientPayloadHandlersEvent.class, event -> event.register(SnapRequestPayload.TYPE,
				(payload, context) -> context.enqueueWork(() -> UnseenClient.snapRequested(payload))));
		NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> UnseenClient.tick(Minecraft.getInstance()));
		NeoForge.EVENT_BUS.addListener(ScreenEvent.Render.Background.class, event -> TitleBackground.draw(event.getScreen(), event.getGuiGraphics()));
	}
}
