package dev.unseen;

import com.mojang.brigadier.CommandDispatcher;
import dev.unseen.director.Director;
import dev.unseen.net.PhotoPayload;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The mod, loader-neutral. Each loader's entry point (UnseenFabric, UnseenNeoForge) calls {@link #register()} while the
 * registries are open and wires its own events to the handlers below, so the director sees the same things on both.
 *
 * The "entity" in this mod has no model and no AI. It's a director that
 * watches the player and decides when to do something small and wrong.
 */
public final class Unseen {
	public static final String MOD_ID = "unseen";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	private Unseen() {
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}

	/** The block and the items. Call once, while the loader has the registries open. */
	public static void register() {
		UnseenBlocks.register();
		UnseenItems.register();
		LOGGER.info("...");
	}

	public static void registerCommands(CommandDispatcher<CommandSourceStack> dispatcher) {
		UnseenCommand.register(dispatcher);
		UnseenLogCommand.register(dispatcher);
	}

	// ---------------------------------------------------------------- the events each loader forwards

	/** World lifecycle: load the director's memory. */
	public static void serverStarted(MinecraftServer server) {
		Director.get().start(server);
	}

	/** The world was saved (autosave, /save-all): save the director's memory with it. */
	public static void serverSaved() {
		Director.get().save();
	}

	public static void serverStopping() {
		Director.get().stop();
	}

	public static void serverTick(MinecraftServer server) {
		Director.get().tick(server);
	}

	public static void startedSleeping(Entity entity, BlockPos bed) {
		if (entity instanceof ServerPlayer player) {
			Director.get().onStartSleeping(player, bed);
		}
	}

	public static void stoppedSleeping(Entity entity) {
		if (entity instanceof ServerPlayer player) {
			Director.get().onWake(player);
		}
	}

	public static void died(Entity entity) {
		if (entity instanceof ServerPlayer player) {
			Director.get().onDeath(player);
		} else if (entity instanceof EnderDragon) {
			Director.get().onDragonDeath(entity);
		}
	}

	public static void chat(ServerPlayer sender, String text) {
		Director.get().onChat(sender, text);
	}

	/** Networking: the server asked the client for a photo; this is the client's answer. Runs on the server thread. */
	public static void photoReceived(ServerPlayer player, PhotoPayload payload) {
		Director.get().onPhotoReceived(player, payload);
	}
}
