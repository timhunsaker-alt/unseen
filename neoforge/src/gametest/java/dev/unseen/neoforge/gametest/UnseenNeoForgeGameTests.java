package dev.unseen.neoforge.gametest;

import com.mojang.authlib.GameProfile;
import dev.unseen.Unseen;
import dev.unseen.UnseenItems;
import dev.unseen.director.Director;
import dev.unseen.director.PlayerRecord;
import dev.unseen.events.HauntEvent;
import dev.unseen.net.PhotoPayload;
import dev.unseen.net.SnapRequestPayload;
import dev.unseen.platform.Platform;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.network.Connection;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.attribute.BedRule;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.event.ServerChatEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.network.registration.NetworkRegistry;
import net.neoforged.neoforge.registries.RegisterEvent;

/**
 * The NeoForge smoke tests: the mod loads and registers its block, items and commands; its two payloads are registered
 * the right way round and survive a round trip; each event the loader glue forwards (sleeping, waking, chat, death) reaches
 * the director; and one real scare (the suspicious steak) runs and cooks. The scares themselves are covered by the Fabric
 * client game test. Run with {@code ./gradlew :neoforge:runGameTestServer}.
 */
@Mod("unseen_gametest")
public class UnseenNeoForgeGameTests {
	public UnseenNeoForgeGameTests(IEventBus modBus) {
		modBus.addListener(RegisterEvent.class, event -> event.register(Registries.TEST_FUNCTION, helper -> {
			helper.register(id("wiring"), (Consumer<GameTestHelper>) UnseenNeoForgeGameTests::wiring);
			helper.register(id("steak"), (Consumer<GameTestHelper>) UnseenNeoForgeGameTests::steak);
		}));
		modBus.addListener(RegisterGameTestsEvent.class, event -> {
			// each in a batch of its own, far apart: the scare only runs when the player is alone
			for (String name : new String[] {"wiring", "steak"}) {
				Holder<TestEnvironmentDefinition<?>> env = event.registerEnvironment(id("env_" + name));
				event.registerTest(id(name), new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, id(name)),
						new TestData<>(env, net.minecraft.world.level.Level.OVERWORLD, Identifier.withDefaultNamespace("empty"), 600, 1, true,
								net.minecraft.world.level.block.Rotation.NONE, false, 1, 1, false, 48)));
			}
		});
	}

	static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("unseen_gametest", path);
	}

	/** Registration, commands, networking, and each forwarded event. */
	private static void wiring(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		MinecraftServer server = level.getServer();
		helper.assertTrue("NeoForge".equals(Platform.INSTANCE.loader()), "the platform should be NeoForge's, not " + Platform.INSTANCE.loader());

		// Registers
		helper.assertTrue(BuiltInRegistries.BLOCK.containsKey(Unseen.id("footprint")), "unseen:footprint is not registered");
		helper.assertTrue(BuiltInRegistries.ITEM.containsKey(Unseen.id("suspicious_steak")), "unseen:suspicious_steak is not registered");
		helper.assertTrue(BuiltInRegistries.ITEM.containsKey(Unseen.id("raw_suspicious_steak")), "unseen:raw_suspicious_steak is not registered");
		var root = server.getCommands().getDispatcher().getRoot();
		helper.assertTrue(root.getChild("unseen") != null, "/unseen is not registered");
		helper.assertTrue(root.getChild("unseenlog") != null, "/unseenlog is not registered");
		helper.assertTrue(Director.get().events().size() >= 20, "the director has only " + Director.get().events().size() + " scares");

		// Networking: the snap request goes to the client, the photo to the server, and the photo survives the trip
		helper.assertTrue(NetworkRegistry.getCodec(SnapRequestPayload.TYPE.id(), ConnectionProtocol.PLAY, PacketFlow.CLIENTBOUND) != null,
				"unseen:snap is not registered client-bound");
		@SuppressWarnings("unchecked")
		StreamCodec<FriendlyByteBuf, CustomPacketPayload> photoCodec = (StreamCodec<FriendlyByteBuf, CustomPacketPayload>)
				NetworkRegistry.getCodec(PhotoPayload.TYPE.id(), ConnectionProtocol.PLAY, PacketFlow.SERVERBOUND);
		helper.assertTrue(photoCodec != null, "unseen:photo is not registered server-bound");
		byte[] pixels = new byte[PhotoPayload.SIZE];
		for (int i = 0; i < pixels.length; i++) {
			pixels[i] = (byte) (i * 31);
		}
		FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
		photoCodec.encode(buf, new PhotoPayload(42L, pixels));
		PhotoPayload back = (PhotoPayload) photoCodec.decode(buf);
		helper.assertTrue(back.nonce() == 42L && java.util.Arrays.equals(back.pixels(), pixels), "the photo changed on its way through the codec");

		// A player without the mod is never sent a snap request; a player with it is
		ServerPlayer vanilla = mockPlayer(helper, false);
		ServerPlayer player = mockPlayer(helper, true);
		helper.assertTrue(!Platform.INSTANCE.canSendToPlayer(vanilla, SnapRequestPayload.TYPE), "a client without the mod should not get unseen:snap");
		helper.assertTrue(Platform.INSTANCE.canSendToPlayer(player, SnapRequestPayload.TYPE), "a client with the mod should get unseen:snap");
		server.getPlayerList().remove(vanilla);

		PlayerRecord record = Director.get().record(player);
		helper.assertTrue(record != null, "the director has not started (no ServerStartedEvent?)");

		// Chat: it reads what you say
		NeoForge.EVENT_BUS.post(new ServerChatEvent(player, "is anyone there", Component.literal("is anyone there")));
		helper.assertTrue(!record.chat.isEmpty() && record.chat.getLast().equals("is anyone there"), "chat did not reach the director: " + record.chat);

		// Death: it remembers where you died
		player.teleportTo(helper.absolutePos(new BlockPos(2, 1, 2)).getX() + 0.5, helper.absolutePos(BlockPos.ZERO).getY() + 1, helper.absolutePos(new BlockPos(2, 1, 2)).getZ() + 0.5);
		NeoForge.EVENT_BUS.post(new LivingDeathEvent(player, level.damageSources().generic()));
		helper.assertTrue(record.deathPos == player.blockPosition().asLong(), "the death did not reach the director");

		// Sleeping: it learns where home is. Then waking: a forced bed turn is used up.
		BlockPos foot = helper.absolutePos(new BlockPos(0, 1, 3));
		BlockPos head = foot.relative(Direction.SOUTH);
		level.setBlockAndUpdate(foot.below(), Blocks.STONE.defaultBlockState());
		level.setBlockAndUpdate(head.below(), Blocks.STONE.defaultBlockState());
		BlockState footState = Blocks.BED.red().defaultBlockState().setValue(BedBlock.FACING, Direction.SOUTH).setValue(BedBlock.PART, BedPart.FOOT);
		level.setBlockAndUpdate(foot, footState);
		level.setBlockAndUpdate(head, footState.setValue(BedBlock.PART, BedPart.HEAD));
		player.teleportTo(foot.getX() + 0.5, foot.getY(), foot.getZ() - 1.5);
		int sleptBefore = record.timesSlept;
		BlockState headState = level.getBlockState(head);
		var result = player.startSleepInBed((BedBlock) headState.getBlock(), headState,
				new BedRule(BedRule.Rule.ALWAYS, BedRule.Rule.ALWAYS, false, false, Optional.empty()), head);
		helper.assertTrue(result.right().isPresent(), "the mock player could not lie down: " + result.left());
		helper.runAfterDelay(3, () -> {
			helper.assertTrue(record.timesSlept == sleptBefore + 1 && record.homePos == head.asLong(),
					"going to bed did not reach the director (slept " + record.timesSlept + ", home " + BlockPos.of(record.homePos) + ")");
			record.forceBedTurnNextWake = true;
			player.stopSleepInBed(false, true);
			helper.assertTrue(!record.forceBedTurnNextWake, "waking up did not reach the director");
			helper.runAfterDelay(5, () -> {
				server.getPlayerList().remove(player);
				System.out.println("[unseen-test] neoforge wiring: registered, commands, payloads, chat, death, sleep and wake all reach the director");
				helper.succeed();
			});
		});
	}

	/** One real scare: an empty furnace in plain view fills itself, lights, and cooks a Suspicious Steak. */
	private static void steak(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		BlockPos origin = helper.absolutePos(BlockPos.ZERO);
		for (int x = -3; x <= 3; x++) {
			for (int z = -3; z <= 9; z++) {
				level.setBlockAndUpdate(origin.offset(x, 0, z), Blocks.STONE.defaultBlockState());
				for (int y = 1; y <= 4; y++) {
					level.setBlockAndUpdate(origin.offset(x, y, z), Blocks.AIR.defaultBlockState());
				}
			}
		}
		BlockPos furnacePos = origin.offset(0, 1, 6);
		level.setBlockAndUpdate(furnacePos, Blocks.FURNACE.defaultBlockState().setValue(AbstractFurnaceBlock.FACING, Direction.NORTH));

		ServerPlayer player = mockPlayer(helper, true);
		player.teleportTo(origin.getX() + 0.5, origin.getY() + 1, origin.getZ() + 0.5);
		player.setYRot(0.0F);   // facing south, at the furnace six blocks away
		player.setYHeadRot(0.0F);
		player.setXRot(10.0F);

		PlayerRecord record = Director.get().record(player);
		HauntEvent steak = Director.get().events().stream().filter(e -> e.id().equals("steak")).findFirst()
				.orElseThrow(() -> helper.assertionException(Component.literal("no steak event registered")));
		boolean happened = Director.get().runEvent(player, record, steak, Director.get().now());
		helper.assertTrue(happened, "the steak event did not run (an empty furnace is in plain view)");

		helper.runAfterDelay(40, () -> helper.assertTrue(level.getBlockState(furnacePos).getValue(AbstractFurnaceBlock.LIT), "the furnace should be lit and cooking"));
		helper.runAfterDelay(240, () -> {
			ItemStack output = ((AbstractFurnaceBlockEntity) level.getBlockEntity(furnacePos)).getItem(2);
			helper.assertTrue(output.is(UnseenItems.SUSPICIOUS_STEAK) && output.getCount() == 1, "the furnace should have made one Suspicious Steak, not " + output);
			long logged = record.history.stream().filter(e -> e.id.equals("steak")).count();
			helper.assertTrue(logged >= 1, "the steak scare is not in the player's log");
			level.getServer().getPlayerList().remove(player);
			System.out.println("[unseen-test] neoforge steak: filled, lit, cooked into a Suspicious Steak, logged");
			helper.succeed();
		});
	}

	/**
	 * A player in the level, as {@link GameTestHelper#makeMockServerPlayerInLevel()} makes one. With {@code modded}, its
	 * connection acts as a NeoForge client with every payload of this game, as a client with the mod installed would.
	 */
	private static ServerPlayer mockPlayer(GameTestHelper helper, boolean modded) {
		CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), modded ? "unseen-modded" : "unseen-vanilla"), false);
		ServerPlayer player = new ServerPlayer(helper.getLevel().getServer(), helper.getLevel(), cookie.gameProfile(), cookie.clientInformation()) {
			@Override
			public GameType gameMode() {
				return GameType.CREATIVE;
			}
		};
		Connection connection = new Connection(PacketFlow.SERVERBOUND);
		new EmbeddedChannel(connection);
		if (modded) {
			NetworkRegistry.configureMockConnection(connection);
		}
		helper.getLevel().getServer().getPlayerList().placeNewPlayer(connection, player, cookie);
		return player;
	}
}
