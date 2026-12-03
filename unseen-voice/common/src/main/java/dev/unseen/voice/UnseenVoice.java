package dev.unseen.voice;

import com.mojang.brigadier.CommandDispatcher;
import dev.unseen.Unseen;
import dev.unseen.director.Director;
import dev.unseen.platform.Platform;
import java.nio.file.Path;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;

/**
 * The voice companion. Adds one scare to the Unseen director ("voice"): a sound of the player's
 * own voice, from somewhere behind them, saying something they said, or something they didn't.
 *
 * Everything is opt-in per player and stays on the server (and your own voice server).
 * Loader-neutral: each loader's entry point (UnseenVoiceFabric, UnseenVoiceNeoForge) calls {@link #init()} and wires its
 * events to the handlers below. Simple Voice Chat finds {@link UnseenVoicePlugin} by itself.
 */
public final class UnseenVoice {
	private static VoiceConfig config;
	private static volatile VoiceStore store;
	private static volatile ClipRecorder recorder;
	private static volatile PhraseBank bank;

	private UnseenVoice() {
	}

	public static VoiceConfig config() {
		return config;
	}

	public static VoiceStore store() {
		return store;
	}

	public static ClipRecorder recorder() {
		return recorder;
	}

	public static PhraseBank bank() {
		return bank;
	}

	/** Reads the config and adds the voice scare to the director. Call once, during mod initialization. */
	public static void init() {
		config = VoiceConfig.load(Platform.INSTANCE.configDir().resolve("unseen-voice.json"));
		Director.get().register(new VoiceReplayEvent());
		Unseen.LOGGER.info("...and it is listening.");
	}

	public static void serverStarted(MinecraftServer server) {
		Path root = server.getWorldPath(LevelResource.DATA).resolve("unseen_voice");
		store = new VoiceStore(root);
		recorder = new ClipRecorder(store, config);
		bank = new PhraseBank(store, config);
	}

	public static void serverStopping() {
		ClipRecorder r = recorder;
		PhraseBank b = bank;
		recorder = null;
		bank = null;
		store = null;
		if (r != null) {
			r.close();
		}
		if (b != null) {
			b.close();
		}
	}

	/** Every five minutes: build phrase banks for anyone who has enough recorded speech. */
	public static void serverTick(MinecraftServer server) {
		PhraseBank b = bank;
		if (b != null && server.getTickCount() % (5 * 60 * 20) == 0) {
			b.autoBuild(uuid -> {
				ServerPlayer p = server.getPlayerList().getPlayer(uuid);
				return p == null ? null : p.getName().getString();
			});
		}
	}

	public static void registerCommands(CommandDispatcher<CommandSourceStack> dispatcher) {
		VoiceCommand.register(dispatcher);
	}
}
