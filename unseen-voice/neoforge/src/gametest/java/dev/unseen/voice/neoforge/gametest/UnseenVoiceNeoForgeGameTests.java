package dev.unseen.voice.neoforge.gametest;

import dev.unseen.director.Director;
import dev.unseen.voice.UnseenVoice;
import dev.unseen.voice.UnseenVoicePlugin;
import java.util.function.Consumer;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

/**
 * The voice companion's NeoForge smoke test, next to the real Simple Voice Chat for NeoForge: it loads after Unseen, Simple
 * Voice Chat finds its plugin, its scare is in Unseen's director, its command is registered and its store is open.
 * Run with {@code ./gradlew :voice-neoforge:runGameTestServer}.
 */
@Mod("unseen_voice_gametest")
public class UnseenVoiceNeoForgeGameTests {
	public UnseenVoiceNeoForgeGameTests(IEventBus modBus) {
		modBus.addListener(RegisterEvent.class, event -> event.register(Registries.TEST_FUNCTION,
				helper -> helper.register(id("loads"), (Consumer<GameTestHelper>) UnseenVoiceNeoForgeGameTests::loads)));
		modBus.addListener(RegisterGameTestsEvent.class, event -> {
			Holder<TestEnvironmentDefinition<?>> env = event.registerEnvironment(id("plain"));
			event.registerTest(id("loads"), new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, id("loads")),
					new TestData<>(env, Identifier.withDefaultNamespace("empty"), 100, 1, true)));
		});
	}

	static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("unseen_voice_gametest", path);
	}

	private static void loads(GameTestHelper helper) {
		helper.assertTrue(ModList.get().isLoaded("unseen") && ModList.get().isLoaded("unseen_voice") && ModList.get().isLoaded("voicechat"),
				"unseen, unseen_voice and voicechat should all be loaded");
		helper.assertTrue(UnseenVoicePlugin.loaded(), "Simple Voice Chat did not find the @ForgeVoicechatPlugin");
		helper.assertTrue(Director.get().events().stream().anyMatch(e -> e.id().equals("voice")), "the voice scare is not in the director");
		helper.assertTrue(helper.getLevel().getServer().getCommands().getDispatcher().getRoot().getChild("unseenvoice") != null,
				"/unseenvoice is not registered");
		helper.assertTrue(UnseenVoice.config() != null && UnseenVoice.store() != null, "the voice store did not open when the server started");
		System.out.println("[unseen-test] neoforge voice: loaded with Simple Voice Chat, plugin found, scare and command registered");
		helper.succeed();
	}
}
