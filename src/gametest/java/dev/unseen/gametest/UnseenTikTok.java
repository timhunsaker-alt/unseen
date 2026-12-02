package dev.unseen.gametest;

import dev.unseen.UnseenBlocks;
import dev.unseen.director.Director;
import dev.unseen.director.PlayerRecord;
import dev.unseen.events.HauntEvent;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.GraphicsPreset;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * The vertical TikTok trailer's films (UNSEEN_ONLY=tiktok, 2026-12-02): found-footage dread on a spruce cabin in the snow at night.
 * The mod's own scares run through its director, each under its own rule (it acts only where the player is not looking, or far from
 * home): the door left open, prints in the snow walking up to the house and none away, prints to a window, three knocks with the door
 * shut, every animal staring at the same empty spot behind you, a map in the chest with a red X on the bed, a candle by the bed, a flower
 * on the doorstep. No creature is ever shown (the mod has none to show). The camera is the player, a spectator, so the director's own
 * random rolls never fire: only the scares asked for here. Each film is a slow, slightly handheld camera move at 60 fps in a portrait
 * window (540 x 960, filmed 1080 x 1920) into {@code build/scene-videos/tiktok_NN_<shot>.mov}; the log marks each scare's film tick
 * ({@code [unseen-tiktok] event ...}) for the sounds placed in the edit (the knocks). UNSEEN_TIKTOK_SHOTS=1,3 films only those shots
 * (the others still run, unfilmed, so the world is the same).
 * <p>
 * The director is asked again until a scare lands where the shot can see it (the prints toward the house until a trail comes in on the
 * door side; as the director would on later nights); the trails it laid on the misses are swept back to snow, so the films show one
 * trail to the house and one to a window, each exactly as the mod laid it.
 */
final class UnseenTikTok {
	private static final String SEED = System.getenv().getOrDefault("UNSEEN_TIKTOK_SEED", "unseen-tiktok");

	private final ClientGameTestContext context;
	private TestServerContext server;
	/** The cabin's south-west floor corner (its floor block's y is gy - 1). */
	private int ox, gy, oz;
	private BlockPos bed, door;
	/** The trail to the house (its end by the house, its start out in the snow) and the one to a window, in world coordinates. */
	private double[] houseEnd, houseStart, windowEnd, windowStart;

	UnseenTikTok(ClientGameTestContext context) {
		this.context = context;
	}

	private static void log(String line) {
		System.out.println("[unseen-tiktok] " + line);
	}

	private static boolean wanted(int shot) {
		String only = System.getenv("UNSEEN_TIKTOK_SHOTS");
		return only == null || only.isBlank() || java.util.Arrays.asList(only.split(",")).contains(Integer.toString(shot));
	}

	void run() {
		context.getInput().resizeWindow(540, 960);   // portrait: films 1080 x 1920
		context.runOnClient(client -> {
			client.options.renderDistance().set(16);
			client.options.graphicsPreset().set(GraphicsPreset.FANCY);
			client.options.particles().set(ParticleStatus.ALL);
			client.options.cloudStatus().set(CloudStatus.FANCY);
			client.options.fov().set(80);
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
			cmd("time set 17800");
			List<String> failed = new ArrayList<>();
			Runnable[] steps = {this::leave, this::knock, this::witness, this::farScares, this::prints, this::topDown, this::door,
					this::map, this::candle, this::doorstep, this::wide};
			for (int i = 0; i < steps.length; i++) {
				try {
					steps[i].run();
				} catch (RuntimeException | AssertionError ex) {
					log("step " + (i + 1) + " failed: " + ex);
					ex.printStackTrace();
					failed.add(Integer.toString(i + 1));
				}
			}
			log("done; failed steps " + failed);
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

	/** The camera at c: a cut (a teleport) when {@code snap}, else moved on the client, which the recorder blends between ticks. */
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

	/** A slight handheld drift (blocks of the eye, and of the point looked at), smooth at 60 fps: two slow sines each way. */
	private static Cam handheld(Cam c, int t, double amount) {
		if (amount <= 0) {
			return c;
		}
		double a = amount;
		double ex = a * (0.6 * Math.sin(t * 0.071) + 0.4 * Math.sin(t * 0.193 + 1.3));
		double ey = a * (0.5 * Math.sin(t * 0.089 + 0.7) + 0.3 * Math.sin(t * 0.231 + 2.1));
		double ez = a * (0.6 * Math.sin(t * 0.063 + 2.4) + 0.4 * Math.sin(t * 0.177));
		double lx = 2.5 * a * (0.6 * Math.sin(t * 0.083 + 0.4) + 0.4 * Math.sin(t * 0.211 + 1.9));
		double ly = 2.5 * a * (0.6 * Math.sin(t * 0.077 + 1.1) + 0.4 * Math.sin(t * 0.247 + 0.3));
		return new Cam(c.x + ex, c.y + ey, c.z + ez, c.tx + ex + lx, c.ty + ey + ly, c.tz + ez + lx * 0.5);
	}

	/** A film of {@code ticks} ticks, the camera where {@code beat} puts it each tick (with a handheld drift). */
	private void film(int n, String name, int ticks, double shake, Beat beat) {
		put(handheld(beat.at(0), 0, shake), true);
		settle(60);
		put(handheld(beat.at(0), 0, shake), true);
		context.waitTicks(10);
		Filming film = wanted(n) ? context.computeOnClient(client -> Filming.start(client, String.format("tiktok_%02d_%s", n, name))) : null;
		mark = 0;
		try {
			for (int t = 0; t <= ticks; t++) {
				mark = t;
				put(handheld(beat.at(t), t, shake), false);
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

	/** Every footprint the mod has pressed within {@code r} blocks (across) of the door. */
	private Set<Long> printsNow(int r) {
		return server.computeOnServer(srv -> {
			ServerLevel level = srv.overworld();
			Set<Long> found = new HashSet<>();
			for (BlockPos q : BlockPos.betweenClosed(door.offset(-r, -4, -r), door.offset(r, 4, r))) {
				if (level.getBlockState(q).is(UnseenBlocks.FOOTPRINT)) {
					found.add(q.asLong());
				}
			}
			return found;
		});
	}

	/** The prints in {@code after} not in {@code before}: one trail the director just laid. */
	private static List<BlockPos> laid(Set<Long> before, Set<Long> after) {
		List<BlockPos> out = new ArrayList<>();
		for (long l : after) {
			if (!before.contains(l)) {
				out.add(BlockPos.of(l));
			}
		}
		return out;
	}

	/** A missed trail swept back to a thin layer of snow, as it was before the print was pressed. */
	private void sweep(List<BlockPos> trail) {
		server.computeOnServer(srv -> {
			ServerLevel level = srv.overworld();
			for (BlockPos q : trail) {
				level.setBlockAndUpdate(q, Blocks.SNOW.defaultBlockState());
			}
			return null;
		});
		log("swept a trail of " + trail.size() + " prints");
	}

	/** {end, start}: the trail's print nearest the point (x, z) and the one farthest from it, at their centres. */
	private static double[][] ends(List<BlockPos> trail, double x, double z) {
		BlockPos near = null, far = null;
		double dn = Double.MAX_VALUE, df = -1;
		for (BlockPos q : trail) {
			double d = Math.hypot(q.getX() + 0.5 - x, q.getZ() + 0.5 - z);
			if (d < dn) {
				dn = d;
				near = q;
			}
			if (d > df) {
				df = d;
				far = q;
			}
		}
		return new double[][] {{near.getX() + 0.5, near.getY(), near.getZ() + 0.5}, {far.getX() + 0.5, far.getY(), far.getZ() + 0.5}};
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

	/** A 9 x 7 spruce cabin on levelled snowy ground near {@code near}, its door in the south wall, lanterns lit, snow all round; a pen of
	 * sheep and cows to the east. */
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
		// the yard: level ground 60 round, cleared of trees within 40, snow on it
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
		// a hollow box: its bottom face (y -1) the floor, its top face (y 4) the ceiling, the room y 0..3
		fill(0, -1, 0, 8, 4, 6, "minecraft:spruce_planks hollow");
		for (int[] c : new int[][] {{0, 0}, {8, 0}, {0, 6}, {8, 6}}) {
			fill(c[0], 0, c[1], c[0], 4, c[1], "minecraft:spruce_log");
		}
		fill(-1, 5, -1, 9, 5, 6, "minecraft:spruce_slab[type=bottom]");   // no eave over the doorstep: the doorstep is open to the sky
		fill(0, 6, 1, 8, 6, 5, "minecraft:spruce_slab[type=bottom]");
		fill(0, 7, 2, 8, 7, 4, "minecraft:spruce_slab[type=bottom]");
		fill(0, 5, 0, 8, 5, 6, "minecraft:spruce_planks");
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
		// inside: the bed in the north-west corner, a furnace, a crafting table and a chest on the east wall, lanterns hung
		// the bed a block off the walls, so every spot "beside the bed" the candle may pick is inside the room
		set(2, 0, 2, "minecraft:red_bed[facing=north,part=head]");
		set(2, 0, 3, "minecraft:red_bed[facing=north,part=foot]");
		bed = new BlockPos(ox + 2, gy, oz + 2);
		set(7, 0, 2, "minecraft:furnace[facing=west]");
		set(7, 0, 3, "minecraft:crafting_table");
		set(7, 0, 4, "minecraft:chest[facing=west]");
		set(4, 0, 1, "minecraft:bookshelf");
		set(5, 0, 1, "minecraft:bookshelf");
		set(2, 3, 3, "minecraft:lantern[hanging=true]");
		set(6, 3, 3, "minecraft:lantern[hanging=true]");
		set(3, 0, 1, "minecraft:spruce_trapdoor[half=top,open=false]");
		set(1, 0, 5, "minecraft:white_carpet");
		set(2, 0, 5, "minecraft:white_carpet");
		set(5, 0, 7, "minecraft:lantern");   // the porch light, east of the door
		set(4, -1, 7, "minecraft:grass_block");   // the doorstep: a patch of ground a flower can stand on
		// a pen to the east: spruce fence round x 22..30, z -2..6, with sheep and cows in it
		fill(22, 0, -2, 30, 0, -2, "minecraft:spruce_fence");
		fill(22, 0, -2, 22, 0, 6, "minecraft:spruce_fence");
		fill(30, 0, -2, 30, 0, 6, "minecraft:spruce_fence");
		fill(23, 0, 6, 29, 0, 6, "minecraft:spruce_fence");
		fill(24, 0, 6, 28, 0, 6, "minecraft:air");   // the gate side left open toward the camera, the animals in view
		set(22, 1, -2, "minecraft:lantern");
		set(30, 1, -2, "minecraft:lantern");
		set(22, 1, 6, "minecraft:lantern");
		// snow layers on the yard (not in the cabin)
		server.computeOnServer(srv -> {
			ServerLevel level = srv.overworld();
			BlockPos.MutableBlockPos q = new BlockPos.MutableBlockPos();
			for (int x = -58; x <= 58; x++) {
				for (int z = -58; z <= 58; z++) {
					// snow right up to the walls (prints can walk to a window), but not the cabin itself nor the doorstep and porch light
					if (x >= 0 && x <= 8 && z >= 0 && z <= 6 || z == 7 && (x == 4 || x == 5)) {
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
		String[][] animals = {{"sheep", "24.5", "1.5"}, {"sheep", "26.5", "3.5"}, {"sheep", "28.5", "1.0"}, {"cow", "25.5", "4.5"},
				{"cow", "28.0", "4.0"}, {"sheep", "27.0", "0.0"}};
		for (String[] a : animals) {
			cmd(String.format(Locale.ROOT, "summon minecraft:%s %.2f %d %.2f", a[0], ox + Double.parseDouble(a[1]), gy, oz + Double.parseDouble(a[2])));
		}
		setHome();
	}

	// ---- the films (in the order the world allows; the edit puts them in its own) ----

	/** 2: leaving at night: the camera backs away from the shut door, the porch light on the snow. */
	private void leave() {
		Cam a = at(4.5, 1.8, 10.5, 4.5, 1.1, 6.0), b = at(4.2, 2.1, 20.0, 4.5, 1.3, 6.0);
		film(2, "leave", 260, 0.035, t -> a.lerp(b, ease(t / 260.0)));
	}

	/** 6: the knock. Inside, facing the bed; three knocks on the shut door behind; the camera turns to the door: nobody. */
	private void knock() {
		// the knock needs the door 3 to 16 blocks off and out of view: the camera by the bookshelves, facing the bed, the door behind
		Cam bedward = at(5.6, 1.62, 1.9, 2.3, 0.5, 1.6), doorward = at(5.4, 1.62, 2.1, 4.5, 1.0, 6.5);
		film(6, "knock", 300, 0.02, t -> {
			if (t == 30) {
				scare("knock");
			}
			return bedward.lerp(doorward, ease((t - 140) / 70.0));
		});
	}

	/** 7: the witness. In the yard, the pen in front; every animal stops and stares at the same empty spot behind the camera; it turns
	 * round to look: snow and the dark. */
	private void witness() {
		Cam front = at(26.0, 2.1, 11.0, 26.0, 0.6, 2.0), back = at(26.0, 2.1, 11.2, 26.0, 1.4, 30.0);
		film(7, "witness", 250, 0.03, t -> {
			if (t == 50) {
				scare("witness");
			}
			Cam c = front.lerp(at(26.0, 1.9, 9.4, 26.0, 0.6, 2.0), ease(t / 150.0));
			if (t <= 160) {
				return c;
			}
			// the turn: the look swung round through the west (the cabin side) to the south
			double s = ease((t - 160) / 55.0);
			double ang = Math.PI * s;   // 0 north, pi south
			double lx = -Math.sin(ang) * 18, lz = -Math.cos(ang) * 18;
			return new Cam(c.x, c.y, c.z, c.x + lx, c.ty + (back.ty - c.ty) * s, c.z + lz);
		});
	}

	/**
	 * Far from home and looking away (the director's rule): the door left open, prints in the snow walking up to the house, prints to a
	 * window, a flower on the doorstep, a candle by the bed and a map in the chest. Each tried until it lands (as the director would on a
	 * later night); a house trail that does not come in on the door side is swept and tried again.
	 */
	private void farScares() {
		// 75 blocks east of the cabin, facing east (away); the director's behind-you prints, if any, fall out there, far off the shots
		put(new Cam(ox + 79.5, gy + 1.62, oz + 3.5, ox + 140, gy + 1.62, oz + 3.5), true);
		context.waitTicks(40);
		for (String id : new String[] {"door", "doorstep", "candle", "map"}) {
			for (int i = 0; i < 8 && !scare(id); i++) {
				context.waitTicks(5);
			}
		}
		for (int i = 0; i < 40 && houseEnd == null; i++) {
			Set<Long> before = printsNow(30);
			scare("footprints");
			context.waitTicks(3);
			List<BlockPos> trail = laid(before, printsNow(30));
			if (trail.isEmpty()) {
				continue;
			}
			double[][] e = ends(trail, ox + 4.5, oz + 3.5);
			boolean doorSide = e[0][2] >= oz + 7 && Math.abs(e[0][0] - (ox + 4.5)) <= 5 && e[1][2] > e[0][2] + 8;
			log(String.format(Locale.ROOT, "house trail of %d prints, end %.1f %.1f, start %.1f %.1f, door side %s", trail.size(),
					e[0][0] - ox, e[0][2] - oz, e[1][0] - ox, e[1][2] - oz, doorSide));
			if (doorSide) {
				houseEnd = e[0];
				houseStart = e[1];
			} else {
				sweep(trail);
			}
		}
		for (int i = 0; i < 20 && windowEnd == null; i++) {
			Set<Long> before = printsNow(30);
			scare("windowprints");
			context.waitTicks(3);
			List<BlockPos> trail = laid(before, printsNow(30));
			if (trail.isEmpty()) {
				continue;
			}
			double[][] e = ends(trail, ox + 4.5, oz + 3.5);
			// a side window (east or west wall), so the shot does not cross the house trail
			boolean side = (e[0][0] <= ox - 0.5 || e[0][0] >= ox + 9.5) && Math.abs(e[1][2] - e[0][2]) < 3;
			log(String.format(Locale.ROOT, "window trail of %d prints, end %.1f %.1f, start %.1f %.1f, side wall %s", trail.size(),
					e[0][0] - ox, e[0][2] - oz, e[1][0] - ox, e[1][2] - oz, side));
			if (side) {
				windowEnd = e[0];
				windowStart = e[1];
			} else {
				sweep(trail);
			}
		}
		if (houseEnd == null) {
			throw new IllegalStateException("no house trail on the door side");
		}
	}

	/** 1 (the cold open): low along the prints toward the open door, moving from the first frame, the light spilling out. */
	private void prints() {
		double ux = houseStart[0] - houseEnd[0], uz = houseStart[2] - houseEnd[2], len = Math.hypot(ux, uz);
		ux /= len;
		uz /= len;
		double ex = houseEnd[0], ez = houseEnd[2], y0 = gy;
		Cam a = new Cam(ex + ux * 17 + uz * 0.8, y0 + 1.15, ez + uz * 17 - ux * 0.8, ox + 4.5, y0 + 1.0, oz + 6.5);
		Cam b = new Cam(ex + ux * 5.5 + uz * 0.6, y0 + 1.45, ez + uz * 5.5 - ux * 0.6, ox + 4.5, y0 + 1.1, oz + 6.0);
		film(1, "prints", 320, 0.04, t -> a.lerp(b, t / 320.0));
	}

	/** 3: from above: the one line of prints coming in from the trees, ending at the house; none going away. */
	private void topDown() {
		double mx = (houseEnd[0] + houseStart[0]) / 2, mz = (houseEnd[2] + houseStart[2]) / 2;
		double ux = houseEnd[0] - houseStart[0], uz = houseEnd[2] - houseStart[2], len = Math.hypot(ux, uz);
		ux /= len;
		uz /= len;
		// looking straight down, the top of the frame toward the house: the trail runs up the portrait frame
		double cx = mx - ux * 1.5, cz = mz - uz * 1.5;
		Cam a = new Cam(cx, gy + 15, cz, cx + ux * 0.05, gy, cz + uz * 0.05);
		Cam b = new Cam(cx + ux * 1.5, gy + 22, cz + uz * 1.5, cx + ux * 1.5 + ux * 0.05, gy, cz + uz * 1.5 + uz * 0.05);
		film(3, "topdown", 280, 0.0, t -> a.lerp(b, ease(t / 280.0)));
	}

	/** 4: the door, open, from the yard: a slow push to the threshold. */
	private void door() {
		Cam a = at(4.6, 1.65, 12.5, 4.5, 1.0, 5.0), b = at(4.5, 1.6, 8.3, 4.5, 1.0, 4.0);
		film(4, "door", 260, 0.03, t -> a.lerp(b, ease(t / 260.0)));
	}

	/** 5: the prints that walk up to a window and stop. Not the door. The window. */
	private void window() {
		if (windowEnd == null) {
			throw new IllegalStateException("no window trail");
		}
		double ux = windowStart[0] - windowEnd[0], uz = windowStart[2] - windowEnd[2], len = Math.hypot(ux, uz);
		ux /= len;
		uz /= len;
		double ex = windowEnd[0], ez = windowEnd[2];
		// the window itself: one block back toward the house from the last print, at pane height
		double wx = ex - ux * 1.0, wz = ez - uz * 1.0;
		Cam a = new Cam(ex + ux * 9 + uz * 2.5, gy + 1.9, ez + uz * 9 - ux * 2.5, wx, gy + 1.0, wz);
		Cam b = new Cam(ex + ux * 4.2 + uz * 1.2, gy + 1.7, ez + uz * 4.2 - ux * 1.2, wx, gy + 1.4, wz);
		film(5, "window", 260, 0.035, t -> a.lerp(b, ease(t / 260.0)));
	}

	/** 8: the map from the chest, laid on the crafting table (an item frame flat on its top): the cabin from above, a red X on the bed. */
	private void map() {
		boolean placed = server.computeOnServer(srv -> {
			ServerLevel level = srv.overworld();
			ItemStack found = ItemStack.EMPTY;
			for (BlockPos q : BlockPos.betweenClosed(bed.offset(-10, -3, -10), bed.offset(12, 3, 12))) {
				BlockEntity be = level.getBlockEntity(q);
				if (be instanceof Container c) {
					for (int i = 0; i < c.getContainerSize() && found.isEmpty(); i++) {
						if (c.getItem(i).is(Items.FILLED_MAP)) {
							found = c.removeItem(i, 1);
						}
					}
				}
			}
			if (found.isEmpty()) {
				return false;
			}
			ItemFrame frame = new ItemFrame(level, new BlockPos(ox + 7, gy + 1, oz + 3), Direction.UP);
			frame.setItem(found, false);
			return level.addFreshEntity(frame);
		});
		log("map laid on the table: " + placed);
		if (!placed) {
			throw new IllegalStateException("no map in the chest");
		}
		// straight down on the map, the top of the frame north: from 1.6 above it to 1.0 (the map fills the frame's width)
		Cam a = at(7.5, 2.65, 3.5, 7.5, 1.0, 3.45), b = at(7.5, 2.05, 3.5, 7.5, 1.0, 3.45);
		film(8, "map", 240, 0.006, t -> a.lerp(b, ease(t / 240.0)));
	}

	/** 9: the candle on the floor by the bed, lit; it was dark when you left. */
	private void candle() {
		BlockPos c = server.computeOnServer(srv -> {
			ServerLevel level = srv.overworld();
			for (BlockPos q : BlockPos.betweenClosed(bed.offset(-3, -1, -3), bed.offset(6, 2, 6))) {
				if (net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(level.getBlockState(q).getBlock()).getPath().endsWith("candle")) {
					return q.immutable();
				}
			}
			return null;
		});
		if (c == null) {
			throw new IllegalStateException("no candle by the bed");
		}
		double cx = c.getX() + 0.5 - ox, cy = c.getY() - gy + 0.25, cz = c.getZ() + 0.5 - oz;
		log(String.format(Locale.ROOT, "candle at %.1f %.1f %.1f", cx, cy, cz));
		// from the room's south-east, low, pushing in on the candle with the bed beside it
		Cam a = at(6.2, 1.6, 5.0, cx, cy, cz), b = at(cx + 1.6, cy + 0.9, cz + 1.4, cx, cy, cz);
		film(9, "candle", 260, 0.03, t -> a.lerp(b, ease(t / 260.0)));
	}

	/** 10: one flower set on the doorstep, low and close. */
	private void doorstep() {
		Cam a = at(6.8, 0.9, 10.5, 4.5, 0.3, 7.5), b = at(5.4, 0.7, 8.9, 4.5, 0.3, 7.5);
		film(10, "doorstep", 240, 0.03, t -> a.lerp(b, ease(t / 240.0)));
	}

	/** 11: wide and slow in falling snow: the cabin alone, the door open, the light on the prints. */
	private void wide() {
		cmd("weather rain");
		context.waitTicks(120);
		Cam a = at(-6, 3.2, 30, 4.5, 1.5, 5), b = at(-3, 2.6, 23, 4.5, 1.5, 5);
		film(11, "wide", 320, 0.02, t -> a.lerp(b, ease(t / 320.0)));
	}
}
