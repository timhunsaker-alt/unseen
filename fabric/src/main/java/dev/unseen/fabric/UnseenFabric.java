package dev.unseen.fabric;

import dev.unseen.Unseen;
import dev.unseen.net.PhotoPayload;
import dev.unseen.net.SnapRequestPayload;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.EntitySleepEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

/** The Fabric entry point: registers the mod and wires Fabric's events to the common handlers in {@link Unseen}. */
public class UnseenFabric implements ModInitializer {
	@Override
	public void onInitialize() {
		Unseen.register();

		// Networking: server asks the client for a photo, client sends the pixels back.
		PayloadTypeRegistry.clientboundPlay().register(SnapRequestPayload.TYPE, SnapRequestPayload.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(PhotoPayload.TYPE, PhotoPayload.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(PhotoPayload.TYPE, (payload, context) -> Unseen.photoReceived(context.player(), payload));

		// World lifecycle: load and save the director's memory.
		ServerLifecycleEvents.SERVER_STARTED.register(Unseen::serverStarted);
		ServerLifecycleEvents.AFTER_SAVE.register((server, flush, force) -> Unseen.serverSaved());
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> Unseen.serverStopping());
		ServerTickEvents.END_SERVER_TICK.register(Unseen::serverTick);

		EntitySleepEvents.START_SLEEPING.register(Unseen::startedSleeping);
		EntitySleepEvents.STOP_SLEEPING.register((entity, sleepingPos) -> Unseen.stoppedSleeping(entity));
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> Unseen.died(entity));
		ServerMessageEvents.CHAT_MESSAGE.register((message, sender, params) -> Unseen.chat(sender, message.signedContent()));

		CommandRegistrationCallback.EVENT.register((dispatcher, buildContext, selection) -> Unseen.registerCommands(dispatcher));
	}
}
