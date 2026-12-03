package dev.unseen.voice.fabric;

import dev.unseen.voice.UnseenVoice;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;

/** The voice companion's Fabric entry point: wires Fabric's events to {@link UnseenVoice}. */
public class UnseenVoiceFabric implements ModInitializer {
	@Override
	public void onInitialize() {
		UnseenVoice.init();
		ServerLifecycleEvents.SERVER_STARTED.register(UnseenVoice::serverStarted);
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> UnseenVoice.serverStopping());
		ServerTickEvents.END_SERVER_TICK.register(UnseenVoice::serverTick);
		CommandRegistrationCallback.EVENT.register((dispatcher, buildContext, selection) -> UnseenVoice.registerCommands(dispatcher));
	}
}
