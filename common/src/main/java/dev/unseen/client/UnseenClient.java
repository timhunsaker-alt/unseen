package dev.unseen.client;

import dev.unseen.net.SnapRequestPayload;
import net.minecraft.client.Minecraft;

/** The client side, loader-neutral. Each loader's client entry point wires its events here. */
public final class UnseenClient {
	private UnseenClient() {
	}

	/** The server asked for a photo of the player asleep. */
	public static void snapRequested(SnapRequestPayload payload) {
		PhotoCamera.request(payload.nonce(), payload.detail(), payload.shadow());
	}

	/** End of every client tick. */
	public static void tick(Minecraft client) {
		PhotoCamera.tick(client);
	}
}
