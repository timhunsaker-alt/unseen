package dev.unseen.neoforge;

import dev.unseen.Unseen;
import dev.unseen.director.Director;
import dev.unseen.net.PhotoPayload;
import dev.unseen.net.SnapRequestPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.ServerChatEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.CanPlayerSleepEvent;
import net.neoforged.neoforge.event.entity.player.PlayerWakeUpEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

/**
 * The NeoForge entry point: registers the mod while NeoForge has the registries open, and wires NeoForge's events to the
 * common handlers in {@link Unseen}, matching what the Fabric entry point (UnseenFabric) listens to.
 */
@Mod(Unseen.MOD_ID)
public class UnseenNeoForge {
	private static boolean registered;

	public UnseenNeoForge(IEventBus modBus) {
		modBus.addListener(RegisterEvent.class, event -> {
			if (!registered) {   // the first registry event: every registry is open while they fire
				registered = true;
				Unseen.register();
			}
		});

		// Networking: server asks the client for a photo, client sends the pixels back. Optional, as on Fabric: a player
		// without the mod on their client is never asked (the director checks canSendToPlayer first).
		modBus.addListener(RegisterPayloadHandlersEvent.class, event -> {
			var registrar = event.registrar("1").optional();
			registrar.playToClient(SnapRequestPayload.TYPE, SnapRequestPayload.CODEC);
			registrar.playToServer(PhotoPayload.TYPE, PhotoPayload.CODEC,
					(payload, context) -> context.enqueueWork(() -> Unseen.photoReceived((ServerPlayer) context.player(), payload)));
		});

		// World lifecycle: load and save the director's memory.
		NeoForge.EVENT_BUS.addListener(ServerStartedEvent.class, event -> Unseen.serverStarted(event.getServer()));
		NeoForge.EVENT_BUS.addListener(LevelEvent.Save.class, event -> {
			// fired once per dimension; the memory is saved with the overworld, once per save, as Fabric's AFTER_SAVE does
			if (event.getLevel() instanceof ServerLevel level && level == level.getServer().overworld()) {
				Unseen.serverSaved();
			}
		});
		NeoForge.EVENT_BUS.addListener(ServerStoppingEvent.class, event -> Unseen.serverStopping());
		NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, event -> Unseen.serverTick(event.getServer()));

		// Sleeping: NeoForge has no "started sleeping" event, only "may they sleep?" (Fabric's START_SLEEPING fires once they are
		// in bed). With no problem left once every other mod has had its say, check on the director's next tick that they really
		// lay down in that bed, then tell it.
		NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, CanPlayerSleepEvent.class, event -> {
			if (event.getProblem() == null) {
				ServerPlayer player = event.getEntity();
				BlockPos bed = event.getPos().immutable();
				Director.get().later(0, () -> {
					if (player.isSleeping() && player.getSleepingPos().map(bed::equals).orElse(false)) {
						Unseen.startedSleeping(player, bed);
					}
				});
			}
		});
		NeoForge.EVENT_BUS.addListener(PlayerWakeUpEvent.class, event -> Unseen.stoppedSleeping(event.getEntity()));
		// Deaths and chat: last, and only if no other mod cancelled them (Fabric's AFTER_DEATH and CHAT_MESSAGE fire after the fact).
		NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, LivingDeathEvent.class, event -> Unseen.died(event.getEntity()));
		NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, ServerChatEvent.class, event -> Unseen.chat(event.getPlayer(), event.getRawText()));

		NeoForge.EVENT_BUS.addListener(RegisterCommandsEvent.class, event -> Unseen.registerCommands(event.getDispatcher()));

		if (FMLEnvironment.getDist() == Dist.CLIENT) {
			dev.unseen.neoforge.client.UnseenNeoForgeClient.init(modBus);
		}
	}
}
