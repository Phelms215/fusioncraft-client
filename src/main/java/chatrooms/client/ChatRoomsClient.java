package chatrooms.client;

import chatrooms.client.mixin.ChatComponentAccessor;
import chatrooms.client.net.Net;
import chatrooms.protocol.Protocol;
import com.google.common.collect.MapMaker;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * FusionCraft Client (its mod id stays chatrooms, from its first releases as Chat Rooms): its first feature, tabs on the vanilla chat for servers that speak
 * the chat rooms protocol (docs/PROTOCOL.md).
 * <ul>
 * <li>Pairing: Fabric's message API hands GAME the Component vanilla then adds, and GAME_CANCELED
 * one it drops, so the pending tag is taken there and kept against that object in a weak identity map.</li>
 * <li>The display filter (ChatComponentMixin) asks {@link #visible}; the history keeps every line.</li>
 * <li>A strip of tabs above the chat input (All first, then each room not hidden by default, and "+N" to show those),
 * with unread badges, and "to: &lt;room&gt;" where the server routes typing; next and previous tab keys, unbound by
 * default.</li>
 * <li>config/chatrooms.json: off, or no hello, leaves chat vanilla; history size; badges.</li>
 * </ul>
 * Without a rooms message there's no strip and nothing changes.
 */
public final class ChatRoomsClient implements ClientModInitializer {
	public static final String ID = "chatrooms";
	public static final Logger LOGGER = LoggerFactory.getLogger(ID);
	public static final RoomState STATE = new RoomState();
	private static Config config = Config.DEFAULTS;
	/** Each tagged line's rooms, by the line's Component object (weak keys compare by identity). Client thread only. */
	private static final Map<Component, List<String>> TAGS = new MapMaker().weakKeys().makeMap();
	/** A debug self-test (-Dchatrooms.selftest=true): after a "SELFTEST GO" line, it logs what each tab shows. */
	private static final boolean SELFTEST = Boolean.getBoolean("chatrooms.selftest");
	private static int selftestAt = -1;
	private static KeyMapping nextTab;
	private static KeyMapping previousTab;

	@Override
	public void onInitializeClient() {
		config = Config.load(FabricLoader.getInstance().getConfigDir().resolve("chatrooms.json"));
		if (!config.speaks()) {
			// Nothing registered, so no channel is announced and a rooms message from anywhere is never read.
			LOGGER.info("FusionCraft Client: chat rooms are off, or send no hello (config/chatrooms.json); chat stays vanilla");
			return;
		}
		Net.register();
		ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
			if (!overlay) {
				taken(message, STATE.take());
			}
		});
		ClientReceiveMessageEvents.GAME_CANCELED.register((message, overlay) -> {
			if (!overlay) {
				STATE.take();
			}
		});
		nextTab = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.chatrooms.next_tab", InputConstants.UNKNOWN.getValue(),
				KeyMapping.Category.MULTIPLAYER));
		previousTab = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.chatrooms.previous_tab", InputConstants.UNKNOWN.getValue(),
				KeyMapping.Category.MULTIPLAYER));
		ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
			if (screen instanceof ChatScreen chat && STATE.rooms().isPresent()) {
				tabStrip(chat, height);
				ScreenKeyboardEvents.allowKeyPress(chat).register((s, key) -> {
					int step = nextTab.matches(key) ? 1 : previousTab.matches(key) ? -1 : 0;
					if (step == 0) {
						return true;
					}
					pick(STATE.next(step));
					return false;
				});
				ScreenEvents.afterExtract(chat).register((s, graphics) -> sendHint(s.height).ifPresent(hint ->
						graphics.text(client.font, hint, s.width - client.font.width(hint) - 4, s.height - 29, 0xFFAAAAAA)));
			}
		});
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			while (nextTab.consumeClick()) {
				pick(STATE.next(1));
			}
			while (previousTab.consumeClick()) {
				pick(STATE.next(-1));
			}
			selftestTick(mc);
		});
		LOGGER.info("FusionCraft Client loaded; chat stays vanilla until a server speaks the chat rooms protocol");
	}

	/** Vanilla's chat history, in messages and in display lines. */
	public static final int VANILLA_HISTORY = 100;

	/** The history the chat keeps, for ChatComponentMixin: the config's (100 to 1000), or vanilla's when off. */
	public static int history() {
		return config.speaks() ? config.history() : VANILLA_HISTORY;
	}

	/** Whether the debug self-test is on: it alone logs room lists and play events. */
	public static boolean selftest() {
		return SELFTEST;
	}

	private static void taken(Component line, List<String> tag) {
		if (tag != null) {
			TAGS.put(line, tag); // counted only if vanilla keeps the line (added)
		}
		if (SELFTEST) {
			LOGGER.info("CHATROOMS line '{}' -> {}", line.getString(), tag == null ? "untagged" : tag);
			if (line.getString().equals("SELFTEST GO")) {
				selftestAt = 0;
			}
		}
	}

	/**
	 * A line vanilla has put in the chat's history (ChatComponentMixin): only now does a tagged one count as unread, since
	 * Fabric's GAME hook runs before vanilla drops a line (a blocked sender), and a dropped line never shows.
	 */
	public static void added(Component line) {
		List<String> tag = TAGS.get(line);
		if (tag != null) {
			STATE.counted(tag);
		}
	}

	/** Whether the active tab shows this line (docs/PROTOCOL.md section 3). */
	public static boolean visible(Component line) {
		return STATE.shows(TAGS.get(line));
	}

	/** A tab picked: the display is rebuilt from the history; a sendable room also tells the server (select). */
	public static void pick(String id) {
		if (!STATE.select(id)) {
			return;
		}
		if (SELFTEST) {
			LOGGER.info("CHATROOMS picked tab '{}'", id.isEmpty() ? "All" : id);
		}
		Minecraft mc = Minecraft.getInstance();
		mc.gui.hud.getChat().rescaleChat();
		STATE.rooms().flatMap(r -> r.rooms().stream().filter(room -> room.id().equals(id) && room.sendable()).findFirst())
				.ifPresent(room -> Net.select(room.id()));
		if (mc.gui.screen() instanceof ChatScreen chat) {
			chat.resize(chat.width, chat.height); // rebuilds the strip; ChatScreen keeps what's typed
		}
	}

	/** A rooms message arrived: the display follows the new list, and an open chat gets its strip. */
	public static void roomsArrived() {
		Minecraft mc = Minecraft.getInstance();
		mc.gui.hud.getChat().rescaleChat();
		if (mc.gui.screen() instanceof ChatScreen chat) {
			chat.resize(chat.width, chat.height);
		}
	}

	// ---------------------------------------------------------------- the tab strip

	private static String label(String id) {
		if (id.isEmpty()) {
			return "All";
		}
		return STATE.rooms().flatMap(r -> r.rooms().stream().filter(room -> room.id().equals(id)).findFirst())
				.map(room -> Protocol.displayLabel(room.label())).orElse(id);
	}

	private static void tabStrip(ChatScreen chat, int height) {
		Minecraft mc = Minecraft.getInstance();
		int x = 2;
		for (String id : STATE.tabs()) {
			String badge = config.badges() ? RoomState.badge(STATE.unread(id)) : "";
			String text = (id.equals(STATE.active()) ? "> " : "") + label(id) + (badge.isEmpty() ? "" : " (" + badge + ")");
			int w = mc.font.width(text) + 10;
			Screens.getWidgets(chat).add(new Button.Plain(x, height - 32, w, 14, Component.literal(text), b -> pick(id), s -> s.get()) {
				@Override
				public boolean shouldTakeFocusAfterInteraction() {
					return false;
				}
			});
			x += w + 2;
		}
		int hidden = STATE.hidden();
		if (hidden > 0) {
			// Rooms hidden by default start collapsed (docs/PROTOCOL.md section 2, Flags): "+N" shows them, "-" hides them.
			String text = STATE.expanded() ? "-" : "+" + hidden;
			Screens.getWidgets(chat).add(new Button.Plain(x, height - 32, mc.font.width(text) + 10, 14, Component.literal(text),
					b -> toggleHidden(), s -> s.get()) {
				@Override
				public boolean shouldTakeFocusAfterInteraction() {
					return false;
				}
			});
		}
	}

	/** The strip's expand button: shows or hides the rooms hidden by default, then rebuilds the strip. */
	private static void toggleHidden() {
		Minecraft mc = Minecraft.getInstance();
		if (STATE.expand(!STATE.expanded())) {
			mc.gui.hud.getChat().rescaleChat(); // collapsed off a hidden room: back to All
		}
		if (mc.gui.screen() instanceof ChatScreen chat) {
			chat.resize(chat.width, chat.height);
		}
	}

	/** "to: Network": where the server sends what's typed (the send room), if it routes typing at all. */
	private static Optional<String> sendHint(int height) {
		return STATE.rooms().map(Protocol.Rooms::sendRoom).filter(s -> !s.isEmpty()).map(s -> "to: " + label(s));
	}

	// ---------------------------------------------------------------- the self-test (-Dchatrooms.selftest=true)

	private static final String[] SELFTEST_TABS = {"", "network", "world.test", "events"};
	/** Ticks the chat stays open on All, with its badges, for a screenshot. */
	private static final int SELFTEST_HOLD = 80;

	/**
	 * After "SELFTEST GO": the chat opens on All (badges and the hint showing) for a few seconds; then one tab a tick,
	 * logging what each shows; then the chat open on This World.
	 */
	private static void selftestTick(Minecraft mc) {
		if (selftestAt < 0 || mc.player == null) {
			return;
		}
		int tabAt = selftestAt - SELFTEST_HOLD;
		if (selftestAt == 0) {
			pick("");
			mc.gui.setScreen(new ChatScreen("", false));
			LOGGER.info("CHATROOMS SELFTEST chat open on All; unread network {}, world.test {}; hint {}", STATE.unread("network"),
					STATE.unread("world.test"), sendHint(0).orElse("none"));
		} else if (tabAt >= 0 && tabAt < SELFTEST_TABS.length) {
			String tab = SELFTEST_TABS[tabAt];
			pick(tab);
			ChatComponent chat = mc.gui.hud.getChat();
			Set<String> shown = new LinkedHashSet<>();
			for (GuiMessage.Line line : ((ChatComponentAccessor) chat).chatrooms$trimmed()) {
				shown.add(line.parent().content().getString());
			}
			LOGGER.info("CHATROOMS SELFTEST tab '{}' shows {} lines of {} kept: {}", tab.isEmpty() ? "All" : tab, shown.size(),
					((ChatComponentAccessor) chat).chatrooms$all().size(), shown);
		} else if (tabAt == SELFTEST_TABS.length) {
			pick("world.test");
			LOGGER.info("CHATROOMS SELFTEST chat open on This World");
		} else if (tabAt > SELFTEST_TABS.length) {
			selftestAt = -2;
			return;
		}
		selftestAt++;
	}
}
