# Unseen

A horror mod for Minecraft Java 26.3, for **Fabric** and **NeoForge**. Something else lives in your world.
You never see it. It never explains itself. You just find things.

## What it does

The "entity" has no body, no model, no AI. It's a **director**: it watches each
player, slowly gets bolder, and waits for moments when nobody is looking.

| Scare (`/unseen trigger <id>`) | When | What you find |
|---|---|---|
| `footprints` | Dread 1+, in snow | A trail walking up to your house and stopping. None leading away. Or a trail that ends 3 blocks behind where you're standing. Prints slowly fill back in with snow. |
| `circle` | Dread 3+, you're indoors at home, in snow | Prints that walk a slow circle around your house on the side you weren't looking. The last one turns to face the building. |
| `windowprints` | Dread 3+, away from home, in snow | Prints that walk up to one of your windows and stop. |
| `torch` | Dread 1+, away from home | One torch in your house is gone. It's in your chest. |
| `torchtrail` | Dread 2+ | Torches you left behind you go out one at a time, the farthest first, each one closer. |
| `door` | Dread 1+, away from home | The door you closed is open. Iron doors too. |
| `knock` | Dread 2+, you're indoors at home | Three slow knocks on your front door. Nobody's there. |
| `creak` | Dread 1+, outside near home | A chest in your house opens, then closes. |
| `footsteps` | Dread 2+ | Steps behind you, in time with yours. They stop when you stop. Sometimes there's one more. |
| `echo` | Dread 2+ | Your own footsteps, half a second late. They stop when you stop. |
| `photo` | Dread 2+, when you sleep | A picture of you asleep, left in a chest near your bed. |
| `journal` | Dread 3+, away from home | An unsigned book in a chest. Small true things about you, like notes. |
| `map` | Dread 4+, away from home | A map of your base with a red X on your bed. You never made it. |
| `sign` | Dread 3+, away from home | A sign near your house with something you said in chat written on it. |
| `deathflower` | Dread 1+, after you die | One flower where you died, once you've walked away. |
| `doorstep` | Dread 2+, away from home | One flower set on your doorstep. |
| `candle` | Dread 3+, away from home | A lit candle on the floor by your bed, in the same room. |
| `tamper` | Dread 2+, away from home | An item frame turned a notch, or a campfire flipped lit/unlit. |
| `sorted` | Dread 2+, away from home | One of your chests, sorted. Nothing missing. |
| `crops` | Dread 2+, away from home | A ripe row of crops harvested and replanted; the harvest is put away in a chest. |
| `light` | Dread 3+, at night, outdoors | A lantern far off in the dark. Gone when you look away and walk toward it. |
| `witness` | Dread 2+, animals nearby | Every animal stops and stares at the same empty spot behind you. A pet may growl or hiss. |
| `bell` | Dread 3+, at night, outdoors | One bell, far away. Roughly once per world. |
| `bedturn` (not random; hooks into waking) | Dread 3+ | You wake up facing the wall, not the room. Use `/unseen trigger bedturn` then sleep. |
| `steak` | Dread 4+, an empty furnace or smoker in plain view, 2.5 to 10 blocks away | A raw steak and a plank of fuel appear in it. It lights and cooks while you watch. What comes out is a **Suspicious Steak** (see below). |
| `heartbeat` | Dread 3+ | Your own heartbeat, soft and low, only you can hear it. It speeds up, then stops. |

### The Suspicious Steak

A grey steak with green spots. It can't be crafted and isn't in the creative menu; the only way to get one is the `steak` scare
(or `/give @s unseen:suspicious_steak` for testing). The raw item that cooks into it is named and looks exactly like raw beef,
and any furnace or smoker will cook it. Eaten, it is a normal steak first (8 hunger), and then one of these happens:

| Outcome | Chance | What you get |
|---|---|---|
| Just a steak | 40% | Nothing more. |
| Nausea | 30% | A steak, then 15 seconds of feeling sick. |
| Full hearts, starving | 30% | Health goes to full, but hunger drops to 1 or 2. |

Nothing it does can kill you. The chances, the nausea length and the hunger range are in `Tuning.java`.

### After the dragon (dread 6)

When the Ender Dragon dies, everyone who was in the fight enters **the quiet**: a full in-game day with nothing at all,
even at maximum dread. Then dread 6 begins: events come more often (a 2 minute wait between them instead of 4, and
shorter cooldowns on each), and these appear:

| Scare | What you find |
|---|---|
| `logbook` | An unsigned book listing what you did, in detail: when, where, what you were doing and for how long (underground, swimming, hurt, asleep, in the Nether, in the End). Written from what it noted about you. |
| `wander` | At night, lit candles appear in your house and drift from room to room, **even while you watch**. As you come near they vanish, and your heartbeat starts. |
| `return` | Once, while you are away: a candle lit by your bed, a door standing open, a flower on the doorstep. |
| `wingbeats` | Far away at night, slow wingbeats pass overhead and fade. No roar. Nothing is there. |
| (photo) | The sleeping photo happens every time, sharper, with a tall shadow in the frame that stands at the edge and gets closer in each new photo. |
| (journal) | The note-taking book turns up more often. |

Testing it without killing the dragon: `/unseen dragon slain` (starts the quiet), `/unseen dragon skipquiet` (ends it), `/unseen dragon clear`,
or just `/unseen dread 6`.

**Dread** (0 to 5) goes up by one for every in-game day you play. At dread 0 nothing
happens at all, so new worlds feel normal. Higher dread means more frequent events.

**The rules that keep it unseen:**
- Nothing happens anywhere the player is looking (a wide 150° cone, walls ignored). The one exception is after the dragon, when wandering candles move in plain view.
- It only acts when you're alone (nobody else within 32 blocks).
- It learns where "home" is by watching where you sleep.
- It never tells you anything on its own. No chat messages, no advancements. (`/unseenlog` only answers when you ask.)
- It never screams. No loud, shrill or sudden sounds: only quiet things, like footsteps, a knock, a far bell, wingbeats, and a soft heartbeat.

## Looking up what it has done

It never tells you anything on its own. But it keeps a written record of every action, per player, in its memory of
them (saved with the world), and anyone can ask to see their own:

| Command | What it shows |
|---|---|
| `/unseenlog` | The last 10 things that happened to you, with the in-game day and time and where you were. |
| `/unseenlog 30` | The last 30 (up to 50). |
| `/unseenlog clear` | Forgets what is written about you. New things are still written down. |
| `/unseenlog player <name> [number]` | (operators) Another player's log. |

Example:

```
What has happened (3 of 41):
Day 3, 23:05  Footprints were pressed into the snow.  (88 70 14)
Day 4, 06:00  You heard your own heartbeat.  (12 80 300, the nether)
Day 4, 13:30  The dragon fell. Everything went quiet.  (0 64 0, the end)
```

It records scares, sleeping photos, waking up facing the wall, the dragon and the quiet, and each time it grows bolder.
Up to 300 entries per player are kept, oldest dropped first. It's also written to the server log (`<player> <- <event>`) for
whoever runs the server. If you'd rather players couldn't read their own, set `PLAYER_CAN_LOOK_UP_LOG` to `false` in
`Tuning.java`; then only operators can. Testing with `/unseen trigger` adds entries too; `/unseenlog clear` wipes them.

## Build and run

You need **JDK 25** (Temurin is fine) and an IDE (IntelliJ IDEA 2025.3+ works best). Gradle itself must run on Java 25
(set `JAVA_HOME` to it).

```bash
./gradlew build                    # all four jars (below)
./gradlew :fabric:runClient        # Minecraft with the mod, on Fabric
./gradlew :neoforge:runClient      # the same on NeoForge
./gradlew :voice-fabric:runClient  # with the voice companion and Simple Voice Chat (also :voice-neoforge:runClient)
```

One codebase makes a jar per loader. The game logic is shared; only each loader's glue differs:

| Jar | Built in | For |
|---|---|---|
| `unseen-fabric-<version>.jar` | `fabric/build/libs/` | Fabric, with Fabric API |
| `unseen-neoforge-<version>.jar` | `neoforge/build/libs/` | NeoForge |
| `unseen-voice-fabric-<version>.jar` | `unseen-voice/fabric/build/libs/` | the voice companion, Fabric |
| `unseen-voice-neoforge-<version>.jar` | `unseen-voice/neoforge/build/libs/` | the voice companion, NeoForge |

The `-sources` jars next to them are for developers only.

## Install (macOS, Windows and Linux, same jar)

The jars are plain Java, so one file per loader works everywhere. Pick the loader you use; the scares are the same on both.
Everyone who joins a world needs the mod, for the same loader as the server (the footprint is a new block).

**Fabric:** `dist/unseen-fabric-0.1.0.jar`

1. Install **Java 25** (Temurin is fine).
2. Install **Fabric Loader** for Minecraft 26.3 with the installer from https://fabricmc.net/use/installer
   (Loader 0.20.1 or newer). Run it, pick 26.3, and let it create the launcher profile.
3. Download **Fabric API for 26.3** (Modrinth: https://modrinth.com/mod/fabric-api).
4. Put `unseen-fabric-0.1.0.jar` and the Fabric API jar in your `mods` folder:
   - macOS: `~/Library/Application Support/minecraft/mods`
   - Linux: `~/.minecraft/mods`
   - Windows: `%APPDATA%\.minecraft\mods`
5. Launch the Fabric profile.

**NeoForge:** `dist/unseen-neoforge-0.1.0.jar`

1. Install **Java 25**.
2. Install **NeoForge** for Minecraft 26.3 (26.3.0.101 or newer) with the installer from https://neoforged.net and let it
   create the launcher profile.
3. Put `unseen-neoforge-0.1.0.jar` in the same `mods` folder. Nothing else is needed.
4. Launch the NeoForge profile.

**Optional voice companion:** `unseen-voice-fabric-0.1.0.jar` or `unseen-voice-neoforge-0.1.0.jar`, on the server only, next to
Simple Voice Chat for the same loader. See [unseen-voice/README.md](unseen-voice/README.md).

**Releases:** each version is also on the repository's GitHub Releases page with all four jars. A release is made by pushing a
tag such as `v0.2.0` (it must match `version` in `gradle.properties`); `.github/workflows/release.yml` builds the jars, runs the
NeoForge smoke tests and publishes them with the list of commits since the previous tag. `.github/workflows/build.yml` builds
every push and pull request.

To refresh `dist/` after changes: `./gradlew build`, then copy the four jars from the table above (not the `-sources` ones) into `dist/`.

## Automated tests

`./gradlew :fabric:runClientGameTest` starts a real world on Fabric (a game window opens for about a minute), builds a scene, runs a scare and checks
the result. The first test builds a snowy field with a leafy canopy and snow lying on top of the leaves, runs the footprints scare, and
checks every print is on the ground and none are in the trees. A second test makes a furnace fill itself, checks it lights and cooks into a Suspicious Steak, and checks each eating outcome and the log entry. A third checks the candle stays inside the bedroom. They save screenshots to `fabric/build/run/clientGameTest/screenshots/`.
The tests are in `fabric/src/gametest/`; add a scene there when a scare misbehaves, so it can't come back.

On NeoForge, headless smoke tests check the loader glue (no window; CI runs them too):

- `./gradlew :neoforge:runGameTestServer`: the block, items and commands are registered; the two network payloads are registered
  the right way round, survive a round trip, and are only sent to clients that have the mod; sleeping, waking, chat and death each
  reach the director; and one real scare (the suspicious steak) fills a furnace, cooks and is logged.
- `./gradlew :voice-neoforge:runGameTestServer`: the voice companion loads next to the real Simple Voice Chat for NeoForge, which
  finds its plugin; its scare and `/unseenvoice` are registered.

They are in `neoforge/src/gametest/` and `unseen-voice/neoforge/src/gametest/`.

## Testing without waiting days

Turn cheats on, then:

```
/unseen dread 5                 skip ahead to max dread (6 is the after-the-dragon level)
/unseen trigger footprints      stand in snow, try it
/unseen trigger footsteps       then walk around
/unseen trigger photo           then go to sleep (needs a chest near the bed)
/unseen trigger torch           needs a home (sleep once) and you 24+ blocks away
/unseen trigger door            same, 20+ blocks away
/unseen trigger <any id above>  tab-complete lists them all; most need a home and distance
/unseen status                  what it knows about you
/unseen dread -1                back to normal escalation
```

The memory for each world is in `saves/<world>/data/unseen_watcher.json`.
Delete it to reset the haunting.

## Where things live

```
common/src/main/java/dev/unseen/          everything the game does, for both loaders
  director/Director.java    the entity: decides when and what
  director/Tuning.java      ALL the numbers (how often, how scary)  <- start here
  director/Senses.java      "can they see this spot?", snow, chests
  events/                   one file per scare
  block/FootprintBlock.java the footprint in the snow
  client/PhotoCamera.java   takes the sleeping photo
  client/Darkroom.java      turns it into a grainy black-and-white map
  platform/Platform.java    the only things common code asks of a loader (config folder, sending packets)
  Unseen.java               the handlers each loader's events are wired to
fabric/                     Fabric's entry points (UnseenFabric, UnseenFabricClient), fabric.mod.json, the client game tests
neoforge/                   NeoForge's entry points (UnseenNeoForge, UnseenNeoForgeClient), neoforge.mods.toml, smoke tests
unseen-voice/common|fabric|neoforge   the voice companion, split the same way
build-logic/                the shared Gradle setup (the same as Wildcatter's)
tools/make_assets.py        draws the footprint shape (edit BOOT to change it)
```

Common code compiles against plain Minecraft, so it can't reach Fabric or NeoForge by accident. When it needs something from
the loader, add it to `Platform` and to both `FabricPlatform` and `NeoForgePlatform`. When it needs a new game event, add a
handler to `Unseen.java` and wire it in both `UnseenFabric` and `UnseenNeoForge`.

## Adding a new scare

1. Make a class in `events/` that implements `HauntEvent`.
2. In `run()`, check conditions, do the thing, return `true` if it happened.
3. Always check `Senses.canSee(player, pos)` before touching anything.
4. Add it to the `events` list in `Director`.

Events that need cleanup later can override `tickPlayer`; use `Director.get().later(ticks, task)`
for anything that should happen a few seconds from now.

Ideas for next ones: your bed's blanket color changed; the music disc in your
jukebox swapped; your name scratched into a sign deep in a cave you've never
been to; a second photo, from the doorway; a note-block tone from somewhere with no note block.

## Notes

- Multiplayer works. Each player has their own haunting. Everyone who joins needs
  the mod installed too (the footprint is a new block).
- The photo makes the screen flicker for about a tenth of a second while it's taken.
  That's the only clue. (It's a feature.)
- Built for Minecraft 26.3 only, on Fabric (Loader 0.20.1, Fabric API 0.165.0) and NeoForge (26.3.0.101). The versions are in
  `gradle.properties`.
- The two loaders behave the same. The small differences in when an event fires: on NeoForge the director learns you went to bed
  one tick after you lie down (NeoForge only asks "may they sleep?"; the next tick checks you did), and the world memory is saved
  with the overworld's save rather than after the whole save.
