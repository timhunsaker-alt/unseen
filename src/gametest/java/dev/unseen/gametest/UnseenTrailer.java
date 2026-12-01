package dev.unseen.gametest;

import dev.unseen.director.Director;
import dev.unseen.director.PlayerRecord;
import dev.unseen.events.HauntEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.GraphicsPreset;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StandingSignBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * The channel trailer's Unseen films (UNSEEN_ONLY=trailer): a spruce cabin in the snow at night, and the mod's own scares run on it
 * through the director, each under its own rule (it acts only where the player is not looking; the steak in plain view). The camera is
 * the player (a spectator, so the director's own rolls never fire: only the scares asked for here). Each film is a camera move filmed
 * at 60 fps into {@code build/scene-videos/unseen_<shot>.mov}; the log marks each scare's tick ({@code [unseen-trailer] event ...}) for
 * the sound placed in the edit (the knocks, the torches going out). UNSEEN_TRAILER_SHOTS=1,3 films only those shots (the others still
 * run, unfilmed, so the world is the same).
 */
final class UnseenTrailer {
	private static final String SEED = System.getenv().getOrDefault("UNSEEN_TRAILER_SEED", "unseen-trailer");

	private final ClientGameTestContext context;
	private TestServerContext server;
	/** The cabin's south-west floor corner (its floor block's y is gy - 1) and the bed's head (the director's home). */
	private int ox, gy, oz;
	private BlockPos bed, door, furnace;

	UnseenTrailer(ClientGameTestContext context) {
		this.context = context;
	}

	private static void log(String line) {
		System.out.println("[unseen-trailer] " + line);
	}

	private static boolean wanted(int shot) {
		String only = System.getenv("UNSEEN_TRAILER_SHOTS");
		return only == null || only.isBlank() || java.util.Arrays.asList(only.split(",")).contains(Integer.toString(shot));
	}

	void run() {
		context.getInput().resizeWindow(1440, 810);
		context.runOnClient(client -> {
			client.options.renderDistance().set(16);
			client.options.graphicsPreset().set(GraphicsPreset.FANCY);
			client.options.particles().set(ParticleStatus.ALL);
			client.options.cloudStatus().set(CloudStatus.FANCY);
			client.options.fov().set(70);
			client.options.bobView().set(false);
			client.options.chatVisibility().set(net.minecraft.world.entity.player.ChatVisiblity.HIDDEN);
			client.options.inactivityFpsLimit().set(net.minecraft.client.InactivityFpsLimit.MINIMIZED);
		});
		try (TestSingleplayerContext world = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> {
			s.setSeed(SEED);
			s.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE);
		}).create()) {
			server = world.getServer();
			context.waitTicks(40);
			server.runCommand("gamerule advance_time false");
			server.runCommand("gamerule advance_weather false");
			server.runCommand("gamerule spawn_mobs false");
			server.runCommand("gamerule send_command_feedback false");
			server.runCommand("weather clear");
			server.runCommand("difficulty peaceful");
			server.runCommand("gamemode spectator @p");
			context.runOnClient(client -> {
				if (!client.gui.hud.isHidden()) {
					client.gui.hud.toggle();
				}
			});
			BlockPos snow = server.computeOnServer(srv -> {
				var r = srv.overworld().findClosestBiome3d(h -> h.is(ResourceKey.create(Registries.BIOME, Identifier.withDefaultNamespace("snowy_plains"))),
						new BlockPos(0, 64, 0), 6400, 32, 64);
				return r == null ? new BlockPos(0, 64, 0) : r.getFirst();
			});
			log("snowy plains at " + snow.toShortString());
			server.runCommand("tp @p " + snow.getX() + " 160 " + snow.getZ());
			context.waitTicks(100);
			cabin(snow);
			context.waitTicks(40);
			List<String> failed = new ArrayList<>();
			Runnable[] shots = {this::steak, this::knock, this::farScares, this::house, this::sign, this::candle, this::torches, this::wides};
			for (int i = 0; i < shots.length; i++) {
				try {
					shots[i].run();
				} catch (RuntimeException | AssertionError ex) {
					log("shot " + (i + 1) + " failed: " + ex);
					ex.printStackTrace();
					failed.add(Integer.toString(i + 1));
				}
			}
			log("done; failed shots " + failed);
		}
	}

	// ---- the camera ----

	/** Where the camera's eye is and the point it looks at. */
	record Cam(double x, double y, double z, double tx, double ty, double tz) {
		Cam lerp(Cam o, double t) {
			return new Cam(x + (o.x - x) * t, y + (o.y - y) * t, z + (o.z - z) * t, tx + (o.tx - tx) * t, ty + (o.ty - ty) * t, tz + (o.tz - tz) * t);
		}
	}

	private Cam at(double x, double y, double z, double tx, double ty, double tz) {
		return new Cam(ox + x, gy + y, oz + z, ox + tx, gy + ty, oz + tz);
	}

	/** The camera at c: a cut (a teleport, server and client) when {@code snap}, else moved on the client, which the recorder blends
	 * between ticks (a smooth move at 60 fps); the client's spectator sends its place and look to the server each tick. */
	private void put(Cam c, boolean snap) {
		double dx = c.tx - c.x, dy = c.ty - c.y, dz = c.tz - c.z;
		float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
		float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
		double y = c.y - 1.62;
		if (snap) {
			server.runCommand(String.format(Locale.ROOT, "tp @p %.3f %.3f %.3f %.2f %.2f", c.x, y, c.z, yaw, pitch));
		}
		context.runOnClient(client -> {
			var p = client.player;
			if (snap) {
				p.snapTo(c.x, y, c.z, yaw, pitch);
			} else {
				p.setPos(c.x, y, c.z);
				p.setYRot(yaw);
				p.setXRot(pitch);
			}
			p.setYHeadRot(yaw);
			p.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
		});
	}

	private void put(Cam c) {
		put(c, true);
	}

	private void settle(int ticks) {
		context.waitTicks(ticks);
		try {
			context.waitFor(client -> client.levelRenderer.hasRenderedAllSections(), 400);
		} catch (RuntimeException | AssertionError ex) {
			log("sections still compiling: " + ex.getMessage());
		}
	}

	interface Beat {
		/** The camera at tick t of the film; may also run a scare (on the test thread). */
		Cam at(int t);
	}

	/** A film of {@code ticks} ticks, the camera where {@code beat} puts it each tick. Unfilmed if the shot is not wanted. */
	private void film(int n, String name, int ticks, Beat beat) {
		put(beat.at(0));
		settle(60);
		put(beat.at(0));
		context.waitTicks(10);
		Filming film = wanted(n) ? context.computeOnClient(client -> Filming.start(client, String.format("unseen_%02d_%s", n, name))) : null;
		mark = 0;
		try {
			for (int t = 0; t <= ticks; t++) {
				mark = t;
				put(beat.at(t), false);
				context.waitTick();
			}
		} finally {
			if (film != null) {
				film.stop();
			}
		}
		log(String.format("film %02d_%s: %d ticks", n, name, ticks));
	}

	private int mark;

	private static double ease(double s) {
		s = Math.max(0, Math.min(1, s));
		return s * s * (3 - 2 * s);
	}

	// ---- the director ----

	private boolean scare(String id) {
		boolean done = server.computeOnServer(srv -> {
			ServerPlayer player = srv.getPlayerList().getPlayers().get(0);
			PlayerRecord record = Director.get().record(player);
			for (HauntEvent event : Director.get().events()) {
				if (event.id().equals(id)) {
					return Director.get().runEvent(player, record, event, Director.get().now());
				}
			}
			throw new AssertionError("no event " + id);
		});
		log("event " + id + " " + (done ? "happened" : "did not happen") + " at film tick " + mark);
		return done;
	}

	private void setHome() {
		server.computeOnServer(srv -> {
			ServerPlayer player = srv.getPlayerList().getPlayers().get(0);
			PlayerRecord record = Director.get().record(player);
			record.homePos = bed.asLong();
			record.homeDimension = srv.overworld().dimension().identifier().toString();
			record.dreadOverride = 4;
			return null;
		});
	}

	// ---- the cabin ----

	private void cmd(String c) {
		server.runCommand(c);
	}

	private String p(int x, int y, int z) {
		return (ox + x) + " " + (gy + y) + " " + (oz + z);
	}

	private void fill(int x1, int y1, int z1, int x2, int y2, int z2, String block) {
		cmd("fill " + p(x1, y1, z1) + " " + p(x2, y2, z2) + " " + block);
	}

	private void set(int x, int y, int z, String block) {
		cmd("setblock " + p(x, y, z) + " " + block);
	}

	/** A 9 x 7 spruce cabin on levelled snowy ground near {@code near}, its door in the south wall, lanterns lit, snow all round. */
	private void cabin(BlockPos near) {
		int[] g = server.computeOnServer(srv -> {
			ServerLevel level = srv.overworld();
			int x = near.getX(), z = near.getZ();
			return new int[] {x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z};
		});
		ox = g[0];
		gy = g[1];
		oz = g[2];
		log("cabin at " + ox + " " + gy + " " + oz);
		// the yard: level ground 60 round, cleared of trees, snow on it
		server.computeOnServer(srv -> {
			ServerLevel level = srv.overworld();
			BlockPos.MutableBlockPos q = new BlockPos.MutableBlockPos();
			for (int x = -60; x <= 60; x++) {
				for (int z = -60; z <= 60; z++) {
					double d = Math.sqrt(x * x + z * z);
					int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, ox + x, oz + z);
					int target = d < 40 ? gy : (int) Math.round(gy + (top - gy) * Math.min(1, (d - 40) / 20.0));
					for (int y = gy - 6; y < target; y++) {
						BlockState s = level.getBlockState(q.set(ox + x, y, oz + z));
						if (s.isAir() || !s.getFluidState().isEmpty() || s.canBeReplaced()) {
							level.setBlock(q, y == target - 1 ? Blocks.SNOW_BLOCK.defaultBlockState() : Blocks.DIRT.defaultBlockState(), 2);
						}
					}
					if (d < 40) {
						for (int y = gy; y < gy + 30; y++) {
							level.setBlock(q.set(ox + x, y, oz + z), Blocks.AIR.defaultBlockState(), 2);
						}
						level.setBlock(q.set(ox + x, gy - 1, oz + z), Blocks.SNOW_BLOCK.defaultBlockState(), 2);
					}
				}
			}
			return null;
		});
		// floor, walls, corners, roof
		// a hollow box: its bottom face (y -1) the floor, its top face (y 4) the ceiling, the room y 0..3
		fill(0, -1, 0, 8, 4, 6, "minecraft:spruce_planks hollow");
		for (int[] c : new int[][] {{0, 0}, {8, 0}, {0, 6}, {8, 6}}) {
			fill(c[0], 0, c[1], c[0], 4, c[1], "minecraft:spruce_log");
		}
		fill(-1, 5, -1, 9, 5, 7, "minecraft:spruce_slab[type=bottom]");
		fill(0, 6, 1, 8, 6, 5, "minecraft:spruce_slab[type=bottom]");
		fill(0, 7, 2, 8, 7, 4, "minecraft:spruce_slab[type=bottom]");
		fill(0, 5, 0, 8, 5, 6, "minecraft:spruce_planks");
		// windows: two each side wall, two either side of the door
		for (int z : new int[] {2, 4}) {
			fill(0, 1, z, 0, 2, z, "minecraft:glass_pane");
			fill(8, 1, z, 8, 2, z, "minecraft:glass_pane");
		}
		fill(2, 1, 6, 2, 2, 6, "minecraft:glass_pane");
		fill(6, 1, 6, 6, 2, 6, "minecraft:glass_pane");
		fill(3, 1, 0, 5, 2, 0, "minecraft:glass_pane");
		// the door, south wall, closed
		set(4, 0, 6, "minecraft:air");
		set(4, 1, 6, "minecraft:air");
		set(4, 0, 6, "minecraft:spruce_door[facing=north,half=lower,hinge=left,open=false]");
		set(4, 1, 6, "minecraft:spruce_door[facing=north,half=upper,hinge=left,open=false]");
		door = new BlockPos(ox + 4, gy, oz + 6);
		// inside: the bed in the north-west corner (its head to the north wall), a furnace and a chest on the east wall, lanterns hung
		set(1, 0, 1, "minecraft:red_bed[facing=north,part=head]");
		set(1, 0, 2, "minecraft:red_bed[facing=north,part=foot]");
		bed = new BlockPos(ox + 1, gy, oz + 1);
		set(7, 0, 2, "minecraft:furnace[facing=west]");
		furnace = new BlockPos(ox + 7, gy, oz + 2);
		set(7, 0, 3, "minecraft:crafting_table");
		set(7, 0, 4, "minecraft:chest[facing=west]");
		set(4, 0, 1, "minecraft:bookshelf");
		set(5, 0, 1, "minecraft:bookshelf");
		set(2, 3, 3, "minecraft:lantern[hanging=true]");
		set(6, 3, 3, "minecraft:lantern[hanging=true]");
		set(3, 0, 1, "minecraft:spruce_trapdoor[half=top,open=false]");
		set(1, 0, 4, "minecraft:white_carpet");
		set(2, 0, 4, "minecraft:white_carpet");
		set(5, 0, 7, "minecraft:lantern");   // the porch light, east of the door
		// snow layers on the yard (not in the cabin)
		server.computeOnServer(srv -> {
			ServerLevel level = srv.overworld();
			BlockPos.MutableBlockPos q = new BlockPos.MutableBlockPos();
			for (int x = -58; x <= 58; x++) {
				for (int z = -58; z <= 58; z++) {
					if (x >= -1 && x <= 9 && z >= -1 && z <= 7) {
						continue;
					}
					int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, ox + x, oz + z);
					q.set(ox + x, top, oz + z);
					if (level.getBlockState(q).isAir() && level.getBlockState(q.below()).isSolidRender()) {
						level.setBlock(q, Blocks.SNOW.defaultBlockState(), 2);
					}
				}
			}
			return null;
		});
		setHome();
	}

	// ---- the shots ----

	/** 1: the steak. An empty furnace in plain view fills itself and lights, the only scare that happens where you can see it. */
	private void steak() {
		cmd("time set 15500");
		Cam a = at(3.6, 1.62, 2.6, 7.5, 0.5, 2.5), b = at(4.4, 1.55, 2.55, 7.5, 0.5, 2.5);
		film(1, "steak", 260, t -> {
			if (t == 40) {
				scare("steak");
			}
			return a.lerp(b, ease(t / 260.0));
		});
	}

	/** 2: the knock. Inside, facing the bed; three knocks on the door behind; the camera turns to the door: nobody. */
	private void knock() {
		// the knock needs the door 3 to 16 blocks off and out of view: the camera by the bookshelves, facing the bed, the door behind
		Cam bedward = at(5.6, 1.62, 1.9, 1.5, 0.6, 1.5), doorward = at(5.4, 1.62, 2.1, 4.5, 1.0, 6.5);
		film(2, "knock", 300, t -> {
			if (t == 30) {
				scare("knock");
			}
			return bedward.lerp(doorward, ease((t - 140) / 70.0));
		});
	}

	/**
	 * Far from home and looking away (the director's rule): the candle by the bed, the door left open, prints in the snow walking up to the
	 * house, and a sign with something said in chat. Tried a few times each, as the director would on later rolls.
	 */
	private void farScares() {
		cmd("time set 17000");
		server.computeOnServer(srv -> {
			ServerPlayer player = srv.getPlayerList().getPlayers().get(0);
			Director.get().onChat(player, "is someone out there?");
			return null;
		});
		// 70 blocks south of the door, facing south (away)
		put(new Cam(ox + 4.5, gy + 1.62, oz + 76, ox + 4.5, gy + 1.62, oz + 140));
		context.waitTicks(20);
		for (String id : new String[] {"candle", "door", "sign"}) {
			for (int i = 0; i < 6 && !scare(id); i++) {
				context.waitTicks(5);
			}
		}
		// the prints: the director picks toward home or behind the player at random; tried until a trail ends at the house
		for (int i = 0; i < 12; i++) {
			scare("footprints");
			context.waitTicks(5);
			int near = server.computeOnServer(srv -> prints(srv, 14));
			log("prints within 14 of the door: " + near);
			if (near > 0) {
				break;
			}
		}
	}

	private int prints(MinecraftServer srv, int r) {
		ServerLevel level = srv.overworld();
		int n = 0;
		for (BlockPos q : BlockPos.betweenClosed(door.offset(-r, -3, -r), door.offset(r, 3, r))) {
			if (net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(level.getBlockState(q).getBlock()).getNamespace().equals("unseen")) {
				n++;
			}
		}
		return n;
	}

	/** 3: the house at night: the prints up to the open door, the light spilling out. */
	private void house() {
		Cam a = at(4.5, 2.2, 26.0, 4.5, 1.2, 6.0), b = at(4.5, 1.7, 13.0, 4.5, 1.0, 6.0);
		film(3, "house", 360, t -> a.lerp(b, ease(t / 360.0)));
	}

	/** 4: the sign, close: what was said in chat, written on it. */
	private void sign() {
		BlockPos s = server.computeOnServer(srv -> {
			ServerLevel level = srv.overworld();
			for (BlockPos q : BlockPos.betweenClosed(bed.offset(-9, -3, -9), bed.offset(9, 4, 9))) {
				if (level.getBlockState(q).getBlock() instanceof StandingSignBlock) {
					return q.immutable();
				}
			}
			return null;
		});
		if (s == null) {
			throw new IllegalStateException("no sign");
		}
		int rot = server.computeOnServer(srv -> srv.overworld().getBlockState(s).getValue(StandingSignBlock.ROTATION));
		double th = Math.toRadians(rot * 22.5);
		double fx = -Math.sin(th), fz = Math.cos(th);
		double cx = s.getX() + 0.5, cy = s.getY() + 0.75, cz = s.getZ() + 0.5;
		log("sign at " + s.toShortString() + " rotation " + rot);
		Cam a = new Cam(cx + fx * 3.0 + fz * 0.5, cy + 0.5, cz + fz * 3.0 - fx * 0.5, cx, cy, cz);
		Cam b = new Cam(cx + fx * 1.6, cy + 0.1, cz + fz * 1.6, cx, cy, cz);
		film(4, "sign", 240, t -> a.lerp(b, ease(t / 240.0)));
	}

	/** 5: the candle on the floor by the bed, the camera coming in the open door. */
	private void candle() {
		Cam a = at(4.5, 1.62, 8.5, 2.0, 0.3, 2.0), b = at(4.0, 1.5, 4.5, 1.6, 0.2, 2.2);
		film(5, "candle", 260, t -> a.lerp(b, ease(t / 260.0)));
	}

	/**
	 * 6 and 7: a path lit with torches through the snow east of the cabin. 6 the path, lit, from its side. 7 walking it: the torches
	 * behind go out one at a time, the farthest first (heard, not seen: it never acts in view); then the camera turns round.
	 */
	private void torches() {
		// west of the cabin, on the levelled yard: torches from x -8 out to x -32 (every 3), the camera walking on west from x -31
		int px = -8, pz = 3;
		for (int i = 0; i < 9; i++) {
			int x = px - i * 3;
			int z = pz + (i % 2 == 0 ? -2 : 2);
			set(x, 0, z, "minecraft:spruce_fence");
			set(x, 1, z, "minecraft:torch");
		}
		cmd("time set 16000");
		Cam s1 = at(px - 2, 3.0, pz + 12, px - 14, 0.8, pz), s2 = at(px - 10, 2.4, pz + 11, px - 18, 0.8, pz);
		film(6, "path", 200, t -> s1.lerp(s2, ease(t / 200.0)));
		// walking west along the path from its west end on; the torches behind (east)
		double sx = px - 24.5, ex = px - 30.5;
		film(7, "walk", 520, t -> {
			if (t == 20) {
				scare("torchtrail");
			}
			double x = sx + (ex - sx) * ease(t / 380.0);
			double turn = ease((t - 380) / 70.0);   // 0 facing east, 1 facing west
			double yaw = Math.PI * turn;
			double lx = -Math.cos(yaw) * 10, lz = Math.sin(yaw) * 10;   // 0 facing west (-x), 1 facing east
			return new Cam(ox + x, gy + 1.62, oz + pz + 0.5, ox + x + lx, gy + 1.2, oz + pz + 0.5 - lz);
		});
	}

	/** 8-10: wide, slow and quiet, under the idea cards: the cabin under the night sky, in falling snow, and at first light. */
	private void wides() {
		cmd("time set 18000");
		Cam a = at(-20, 5, 26, 4, 2, 3), b = at(-15, 4.5, 29, 4, 2, 3);
		film(8, "night", 300, t -> a.lerp(b, ease(t / 300.0)));
		cmd("weather rain");
		context.waitTicks(100);
		Cam c = at(20, 3, 22, 4, 2, 3), d = at(16, 3, 24, 4, 2, 3);
		film(9, "snowfall", 300, t -> c.lerp(d, ease(t / 300.0)));
		cmd("weather clear");
		cmd("time set 23300");
		context.waitTicks(40);
		Cam e = at(-10, 4, -18, 4, 2, 3), f = at(-4, 4, -21, 4, 2, 3);
		film(10, "dawn", 300, t -> e.lerp(f, ease(t / 300.0)));
	}
}
