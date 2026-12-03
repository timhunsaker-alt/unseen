package dev.unseen.platform;

import java.nio.file.Path;
import java.util.ServiceLoader;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

/**
 * What common code needs from the mod loader it runs on. Each loader's jar provides one, found by {@link ServiceLoader}
 * (META-INF/services/dev.unseen.platform.Platform). Everything else about a loader stays in its entry points.
 */
public interface Platform {
	Platform INSTANCE = ServiceLoader.load(Platform.class, Platform.class.getClassLoader()).findFirst()
			.orElseThrow(() -> new IllegalStateException("no Unseen platform: run the Fabric or NeoForge jar"));

	/** The loader's name, for logs. */
	String loader();

	/** Where config files go. */
	Path configDir();

	/** Whether this player's client has the mod and accepts this payload. */
	boolean canSendToPlayer(ServerPlayer player, CustomPacketPayload.Type<?> type);

	void sendToPlayer(ServerPlayer player, CustomPacketPayload payload);

	/** Client side: whether the server we're connected to accepts this payload. */
	boolean canSendToServer(CustomPacketPayload.Type<?> type);

	/** Client side. */
	void sendToServer(CustomPacketPayload payload);
}
