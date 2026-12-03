package dev.unseen.voice.neoforge;

import dev.unseen.voice.UnseenVoice;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * The voice companion's NeoForge entry point: wires NeoForge's events to {@link UnseenVoice}. NeoForge mod ids can't hold
 * a hyphen, so on NeoForge the id is {@code unseen_voice} (on Fabric it stays {@code unseen-voice}). Simple Voice Chat finds
 * the plugin by its {@code @ForgeVoicechatPlugin} annotation.
 */
@Mod(UnseenVoiceNeoForge.MOD_ID)
public class UnseenVoiceNeoForge {
	public static final String MOD_ID = "unseen_voice";

	public UnseenVoiceNeoForge() {
		UnseenVoice.init();
		NeoForge.EVENT_BUS.addListener(ServerStartedEvent.class, event -> UnseenVoice.serverStarted(event.getServer()));
		NeoForge.EVENT_BUS.addListener(ServerStoppingEvent.class, event -> UnseenVoice.serverStopping());
		NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, event -> UnseenVoice.serverTick(event.getServer()));
		NeoForge.EVENT_BUS.addListener(RegisterCommandsEvent.class, event -> UnseenVoice.registerCommands(event.getDispatcher()));
	}
}
