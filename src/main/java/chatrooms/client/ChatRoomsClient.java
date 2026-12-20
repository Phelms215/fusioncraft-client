package chatrooms.client;

import chatrooms.client.mixin.ChatComponentAccessor;
import chatrooms.client.net.Net;
import chatrooms.protocol.Protocol;
import com.google.common.collect.MapMaker;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.ChatVisiblity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * FusionCraft Client (its mod id stays chatrooms, from its first releases as Chat Rooms): its first feature, tabs on the vanilla chat for servers that speak
 * the chat rooms protocol (docs/PROTOCOL.md).
 * <ul>
 * <li>Pairing: Fabric's message API hands GAME the Component vanilla then adds, and GAME_CANCELED
 * one it drops, so the pending tag is taken there and kept against that object in a weak identity map.</li>
 * <li>The display filter (ChatComponentMixin) asks {@link #visible}; the history keeps every line.</li>
 * <li>A strip of tabs above the chat input, drawn by {@link Strip} to the approved design: All first, then each room
 * that isn't hidden, and "+N" to list the hidden ones; unread badges; "to: &lt;room&gt;" where the server routes
 * typing; next and previous tab keys, unbound by default.</li>
 * <li>config/chatrooms.json ({@link Config}): off, or no hello, leaves chat vanilla; history size; badges; the look.</li>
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
	private static java.nio.file.Path configFile;
	/** The settings screen's opener, set by the screen package; the gear and the settings key call it. */
	public static Runnable settingsOpener;
	/** The HUD strip's toggle (hiding "toggle"): flipped by the toggle key. */
	private static boolean hudStripOn = true;
	/** Client ticks, and the last activity (a line kept, a tab picked, a new room list): auto-hide counts from it. */
	private static long ticks;
	private static long lastActivity;
	/** Mouse-over: whether the strip is expanded (the mouse is on it), and a rebuild the next tick should do. */
	private static boolean stripExpanded;
	private static boolean rebuildStrip;
	/** A count changed while chat is open: the next tick draws the strip's badges again (refreshStrip). */
	private static boolean refreshBadges;
	/** The open chat screen's strip widgets (tabs, arrows, "+N", the gear, "+N"'s list), so a refresh can replace them. */
	private static final List<AbstractWidget> STRIP_WIDGETS = new ArrayList<>();

	@Override
	public void onInitializeClient() {
		configFile = FabricLoader.getInstance().getConfigDir().resolve("chatrooms.json");
		config = Config.load(configFile);
		STATE.visibility(config.hiddenRooms(), config.shownRooms());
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
		Keys.register();
		ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
			if (screen instanceof ChatScreen chat && STATE.rooms().isPresent()) {
				tabStrip(chat, width, height);
				ScreenMouseEvents.allowMouseScroll(chat).register((sc, mx, my, h, v) -> scrollStrip(chat, my, v));
				ScreenEvents.remove(chat).register(sc -> {
					moreOpen = false;
					stripExpanded = false;
					STRIP_WIDGETS.clear();
				});
				ScreenKeyboardEvents.allowKeyPress(chat).register((s, key) -> Keys.chatKey(key));
				ScreenEvents.afterExtract(chat).register((s, graphics) -> {
					sendHint(graphics, s.width, s.height);
					mouseOver(s, graphics.mouseX(), graphics.mouseY());
				});
			}
		});
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			ticks++;
			Keys.tick(mc);
			if (rebuildStrip) {
				rebuildStrip = false;
				refreshBadges = false;
				if (mc.gui.screen() instanceof ChatScreen chat) {
					chat.resize(chat.width, chat.height);
				}
			} else if (refreshBadges) {
				refreshBadges = false;
				if (mc.gui.screen() instanceof ChatScreen chat && STATE.rooms().isPresent()) {
					refreshStrip(chat);
				}
			}
			selftestTick(mc);
		});
		HudElementRegistry.attachElementAfter(VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath(ID, "corner_strip"),
				ChatRoomsClient::cornerStrip);
		wrapHotbar();
		LOGGER.info("FusionCraft Client loaded; chat stays vanilla until a server speaks the chat rooms protocol");
	}

	/** The settings now in use. */
	public static Config config() {
		return config;
	}

	/**
	 * The settings screen's change: used at once, saved to config/chatrooms.json (a failure is logged, and the change
	 * still applies for this session), and the chat and strip redrawn. Client thread only.
	 */
	public static void apply(Config next) {
		config = next;
		if (configFile != null) {
			try {
				next.save(configFile);
			} catch (java.io.IOException e) {
				LOGGER.warn("config/chatrooms.json: can't save ({}); the change applies until the game closes", e.getMessage());
			}
		}
		STATE.visibility(next.hiddenRooms(), next.shownRooms());
		Minecraft mc = Minecraft.getInstance();
		mc.gui.hud.getChat().rescaleChat();
		if (mc.gui.screen() instanceof ChatScreen chat) {
			chat.resize(chat.width, chat.height);
		}
	}

	/**
	 * A chat fill (ChatLineTintMixin, ChatScreenTintMixin): a black one, under a room's tab, washed with the room's colour
	 * by the tint setting. All, tint off, or chat rooms off leaves vanilla's.
	 */
	public static int tintLine(int argb) {
		if ((argb & 0xffffff) != 0 || !config.speaks() || STATE.active().isEmpty() || config.tint() == Config.Tint.OFF) {
			return argb;
		}
		return Colours.tinted(argb, colour(STATE.active()), config.tint().fraction);
	}

	/** A tagged line's bar: the open room's colour, at vanilla's alpha; All, or the setting off, leaves vanilla's grey. */
	public static int tagBar(int argb) {
		if (!config.tagBar() || !config.speaks() || STATE.active().isEmpty()) {
			return argb;
		}
		return argb & 0xff000000 | colour(STATE.active());
	}

	/** The gear, or the settings key: opens the settings screen when there is one. */
	public static void openSettings() {
		if (settingsOpener != null) {
			settingsOpener.run();
		}
	}

	/** The toggle key (hiding "toggle"): shows or hides the strip on the HUD. */
	public static void toggleStrip() {
		hudStripOn = !hudStripOn;
	}

	public static boolean hudStripOn() {
		return hudStripOn;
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
		if (tag != null && STATE.counted(tag)) {
			refreshBadges = true; // drawn at the next tick's end, once however many lines a tick brings
		}
		lastActivity = ticks;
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
		lastActivity = ticks;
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
		lastActivity = ticks;
		Minecraft mc = Minecraft.getInstance();
		mc.gui.hud.getChat().rescaleChat();
		if (mc.gui.screen() instanceof ChatScreen chat) {
			chat.resize(chat.width, chat.height);
		}
	}

	// ---------------------------------------------------------------- the tab strip (Strip draws it to the approved design)

	/** Whether "+N"'s list of hidden rooms is open, and how far the strip is scrolled when it doesn't fit. */
	private static boolean moreOpen;
	/** How many tabs the strip is scrolled off on the left, when it doesn't fit (the wheel and the arrows move it). */
	private static int stripOffset;
	/** The open tab the strip's view was last pulled to: a newly picked one pulls it again. */
	private static String scrolledFor;

	private static String label(String id) {
		if (id.isEmpty()) {
			return "All";
		}
		return STATE.rooms().flatMap(r -> r.rooms().stream().filter(room -> room.id().equals(id)).findFirst())
				.map(room -> Protocol.displayLabel(room.label())).filter(l -> !l.isBlank()).orElse(id); // all format codes: its id
	}

	/** A room's colour as the settings give it; All has its own. */
	private static int colour(String id) {
		if (id.isEmpty()) {
			return config.colours().getOrDefault("all", Colours.PALETTE.get("all"));
		}
		String kind = STATE.rooms().flatMap(r -> r.rooms().stream().filter(room -> room.id().equals(id)).findFirst())
				.map(Protocol.Room::knownKind).orElse("other");
		return config.colourOf(id, kind);
	}

	private static Strip.Tab tab(String id) {
		return new Strip.Tab(id, label(id), colour(id), STATE.unread(id));
	}

	/** The game's GUI behind Strip's Canvas: its fills and its font, with an optional clip on the right. */
	private static Strip.Canvas canvas(GuiGraphicsExtractor g) {
		Minecraft mc = Minecraft.getInstance();
		return new Strip.Canvas() {
			@Override
			public void fill(int x1, int y1, int x2, int y2, int argb) {
				g.fill(x1, y1, x2, y2, argb);
			}

			@Override
			public void text(String text, int x, int y, int rgb, boolean shadow) {
				g.text(mc.font, text, x, y, 0xff000000 | rgb, shadow);
			}

			@Override
			public int width(String text) {
				return mc.font.width(text);
			}
		};
	}

	/** One piece of the strip: a room's tab, "+N", the gear, or a row of "+N"'s list. Clipped to the strip's room. */
	private static final class TabWidget extends AbstractWidget {
		private final Strip.Placed placed;
		private final int clipRight;
		private final java.util.function.BiConsumer<Strip.Canvas, Boolean> paint;
		private final Runnable click;

		TabWidget(Strip.Placed placed, int y, int clipRight, String narration, java.util.function.BiConsumer<Strip.Canvas, Boolean> paint,
				Runnable click) {
			super(placed.x(), y, placed.w(), config.layout().height, Component.literal(narration));
			this.placed = placed;
			this.clipRight = clipRight;
			this.paint = paint;
			this.click = click;
		}

		@Override
		protected void extractWidgetRenderState(GuiGraphicsExtractor g) {
			boolean clip = placed.x() + placed.w() > clipRight;
			if (clip) {
				g.enableScissor(0, getY(), clipRight, getY() + getHeight());
			}
			paint.accept(canvas(g), isHovered());
			if (clip) {
				g.disableScissor();
			}
		}

		@Override
		public void onClick(MouseButtonEvent event, boolean doubleClick) {
			click.run();
		}

		@Override
		public boolean shouldTakeFocusAfterInteraction() {
			return false;
		}

		@Override
		protected void updateWidgetNarration(NarrationElementOutput output) {
			defaultButtonNarrationText(output);
		}
	}

	/**
	 * Where the strip must end: before the "to:" hint on the right, and, when the hotbar shows while chat is open, before
	 * the hotbar's left end (centre - 93), since 26.4 draws the hotbar over the chat screen.
	 */
	private static int stripRoom(int width) {
		Minecraft mc = Minecraft.getInstance();
		int hint = sendRoom().filter(r -> config.sendHint()).map(r -> mc.font.width("to: ") + mc.font.width(label(r)) + 8).orElse(0);
		int room = Math.max(40, width - hint - 2);
		return config.hideHotbarInChat() ? room : Math.max(40, Math.min(room, width / 2 - 93));
	}

	/**
	 * New unread counts while chat is open: only the strip's own widgets are built again. The chat screen isn't
	 * initialised again (as a resize would), so what's typed, the cursor and the selection stay as they are.
	 */
	private static void refreshStrip(ChatScreen chat) {
		Screens.getWidgets(chat).removeAll(STRIP_WIDGETS);
		tabStrip(chat, chat.width, chat.height);
	}

	/** One of the strip's widgets onto the chat screen, remembered for refreshStrip. */
	private static void addStrip(ChatScreen chat, AbstractWidget widget) {
		Screens.getWidgets(chat).add(widget);
		STRIP_WIDGETS.add(widget);
	}

	private static void tabStrip(ChatScreen chat, int width, int height) {
		STRIP_WIDGETS.clear(); // an init's widgets are new, and a refresh has just taken the old ones off
		Minecraft mc = Minecraft.getInstance();
		List<String> ids = STATE.tabs();
		List<Strip.Tab> tabs = ids.stream().map(ChatRoomsClient::tab).toList();
		List<Integer> widths = tabs.stream().map(t -> Strip.tabWidth(t, t.id().equals(STATE.active()), config, mc.font::width)).toList();
		int hidden = STATE.hidden();
		int moreW = hidden > 0 ? Strip.moreWidth(hidden, config, mc.font::width) : 0;
		boolean gear = settingsOpener != null; // the gear shows once the settings screen exists
		int room = stripRoom(width);
		// The wheel and arrows scroll anywhere the strip overflows; a newly picked tab pulls the view to itself.
		boolean openChanged = !STATE.active().equals(scrolledFor);
		int open = Math.max(0, ids.indexOf(STATE.active()));
		Strip.Fit fit = Strip.fit(widths, moreW, gear, config, room, stripOffset, openChanged ? open : -1);
		stripOffset = fit.offset();
		scrolledFor = STATE.active();
		int y = Strip.top(height, config);
		if (config.mouseOver() && !stripExpanded && !moreOpen) {
			// Mouse-over, the mouse away: the slim strip, one widget that expands the strip when the mouse comes onto it.
			Strip.Tab openT = tab(STATE.active());
			List<Strip.Tab> others = ids.stream().filter(id -> !id.equals(STATE.active())).map(ChatRoomsClient::tab).toList();
			int slimW = mc.font.width(openT.label()) + config.layout().padding + 4 + 13 * others.size();
			Strip.Placed whole = new Strip.Placed(2, Math.min(slimW, room - 2), true, true, false);
			addStrip(chat, new TabWidget(whole, y, room, openT.label(),
					(g, hover) -> {
						Strip.paintSlim(g, y, openT, others, config);
						if (hover) {
							expandStrip();
						}
					}, ChatRoomsClient::expandStrip));
			return;
		}
		for (int k = 0; k < fit.shown().size(); k++) {
			Strip.Placed p = fit.tabs().get(k);
			Strip.Tab t = tabs.get(fit.shown().get(k));
			boolean isOpen = t.id().equals(STATE.active());
			addStrip(chat, new TabWidget(p, y, room, t.label(),
					(g, hover) -> Strip.paintTab(g, p, y, t, isOpen, hover, config), () -> pick(t.id())));
		}
		if (fit.left() != null) {
			Strip.Placed l = fit.left();
			Strip.Placed r = fit.right();
			boolean leftLive = fit.leftLive();
			boolean rightLive = fit.rightLive();
			addStrip(chat, new TabWidget(l, y, width, "Scroll tabs left",
					(g, hover) -> Strip.paintArrow(g, l, y, "<", leftLive, config), () -> scrollTabs(-1)));
			addStrip(chat, new TabWidget(r, y, width, "Scroll tabs right",
					(g, hover) -> Strip.paintArrow(g, r, y, ">", rightLive, config), () -> scrollTabs(1)));
		}
		if (fit.more() != null) {
			Strip.Placed p = fit.more();
			addStrip(chat, new TabWidget(p, y, width, "+" + hidden,
					(g, hover) -> Strip.paintMore(g, p, y, hidden, config), ChatRoomsClient::toggleMore));
		}
		if (fit.gear() != null) {
			Strip.Placed p = fit.gear();
			addStrip(chat, new TabWidget(p, y, width, "Settings",
					(g, hover) -> Strip.paintGear(g, p, y, config), ChatRoomsClient::openSettings));
		}
		if (moreOpen && hidden > 0) {
			moreList(chat, y);
		}
	}

	/** The arrows and the wheel: one tab each way, the view staying where the player puts it until a tab is picked. */
	private static void scrollTabs(int direction) {
		stripOffset = Math.max(0, stripOffset + direction); // fit() clamps the top end
		if (Minecraft.getInstance().gui.screen() instanceof ChatScreen chat) {
			chat.resize(chat.width, chat.height);
		}
	}

	private static void expandStrip() {
		if (!stripExpanded) {
			stripExpanded = true;
			rebuildStrip = true;
		}
	}

	/** Mouse-over: the mouse leaving the strip's row (and "+N"'s list) puts the slim strip back. */
	private static void mouseOver(net.minecraft.client.gui.screens.Screen s, int mouseX, int mouseY) {
		if (!config.mouseOver() || !stripExpanded || moreOpen) {
			return;
		}
		int y = Strip.top(s.height, config);
		if (mouseY < y - 2 || mouseY >= y + config.layout().height + 2) {
			stripExpanded = false;
			rebuildStrip = true;
		}
	}

	/**
	 * The HUD corner strip with chat closed (hiding always, auto-hide or toggle): the open tab and unread pills left of
	 * the hotbar, faded by the hiding rule and the corner opacity. Not with chat open (the full strip is there), not
	 * with chat hidden in the game's options, and not before a server sends rooms.
	 */
	private static void cornerStrip(GuiGraphicsExtractor g) {
		Minecraft mc = Minecraft.getInstance();
		if (!config.speaks() || STATE.rooms().isEmpty() || mc.gui.screen() instanceof ChatScreen
				|| mc.options.chatVisibility().get() == ChatVisiblity.HIDDEN) {
			return;
		}
		double alpha = Strip.hudAlpha(config, hudStripOn, ticks - lastActivity) * config.cornerOpacity() / 100.0;
		if (alpha <= 0) {
			return;
		}
		List<Strip.Tab> unread = STATE.rooms().get().rooms().stream().map(Protocol.Room::id)
				.filter(id -> !id.equals(STATE.active()) && STATE.unread(id) > 0).map(ChatRoomsClient::tab).toList();
		Strip.paintHud(Strip.faded(canvas(g), alpha), g.guiHeight(), g.guiWidth() / 2 - 120, tab(STATE.active()), unread, config);
	}

	/**
	 * "+N"'s list: the hidden rooms, one row each above the strip from its left edge, picking one shows it while it's
	 * open. From the left, since 26.4 draws the HUD's hearts and hotbar over the chat screen near the middle.
	 */
	private static void moreList(ChatScreen chat, int stripY) {
		Minecraft mc = Minecraft.getInstance();
		List<Strip.Tab> rows = STATE.more().stream().map(r -> tab(r.id())).toList();
		int w = rows.stream().mapToInt(t -> Strip.tabWidth(t, false, config, mc.font::width)).max().orElse(0);
		for (int k = 0; k < rows.size(); k++) {
			Strip.Tab t = rows.get(k);
			int[] at = Strip.listRow(k, stripY, w, config);
			int rowY = at[1];
			Strip.Placed p = new Strip.Placed(at[0], w, true, true, false);
			addStrip(chat, new TabWidget(p, rowY, chat.width, t.label(),
					(g, hover) -> Strip.paintTab(g, p, rowY, t, false, hover, config), () -> {
						moreOpen = false;
						pick(t.id());
					}));
		}
	}

	private static void toggleMore() {
		moreOpen = !moreOpen;
		if (Minecraft.getInstance().gui.screen() instanceof ChatScreen chat) {
			chat.resize(chat.width, chat.height);
		}
	}

	/** The wheel over the strip's row scrolls it a tab per notch when it doesn't fit. */
	private static boolean scrollStrip(ChatScreen chat, double mouseY, double amount) {
		int y = Strip.top(chat.height, config);
		if (mouseY < y || mouseY >= y + config.layout().height || amount == 0) {
			return true;
		}
		scrollTabs(amount > 0 ? -1 : 1);
		return false;
	}

	/** While a chat screen is open and the setting says so, the hotbar and the bars above it aren't drawn. */
	public static boolean hidingHotbar() {
		return config.speaks() && config.hideHotbarInChat() && STATE.rooms().isPresent()
				&& Minecraft.getInstance().gui.screen() instanceof ChatScreen;
	}

	/** The HUD elements "hide the hotbar while chat is open" covers: the hotbar, its item name and the bars above it. */
	private static final List<Identifier> HOTBAR_ELEMENTS = List.of(VanillaHudElements.HOTBAR, VanillaHudElements.HELD_ITEM_TOOLTIP,
			VanillaHudElements.HEALTH_BAR, VanillaHudElements.ARMOR_BAR, VanillaHudElements.FOOD_BAR, VanillaHudElements.AIR_BAR,
			VanillaHudElements.MOUNT_HEALTH, VanillaHudElements.INFO_BAR, VanillaHudElements.INFO_BAR_FOREGROUND,
			VanillaHudElements.EXPERIENCE_LEVEL);

	private static void wrapHotbar() {
		for (Identifier id : HOTBAR_ELEMENTS) {
			HudElementRegistry.replaceElement(id, old -> new net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement() {
				@Override
				public void update(net.minecraft.client.DeltaTracker delta) {
					old.update(delta);
				}

				@Override
				public void extractRenderState(GuiGraphicsExtractor g) {
					if (!hidingHotbar()) {
						old.extractRenderState(g);
					}
				}
			});
		}
	}

	private static Optional<String> sendRoom() {
		return STATE.rooms().map(Protocol.Rooms::sendRoom).filter(s -> !s.isEmpty());
	}

	/** "to: Network": where the server sends what's typed, "to: " in grey and the room in its colour. */
	private static void sendHint(GuiGraphicsExtractor g, int width, int height) {
		Minecraft mc = Minecraft.getInstance();
		sendRoom().filter(r -> config.sendHint()).ifPresent(r -> {
			String name = label(r);
			int x = width - mc.font.width("to: ") - mc.font.width(name) - 4;
			int y = Strip.top(height, config) + (config.layout() == Config.Layout.STANDARD ? 3 : 1);
			g.text(mc.font, "to: ", x, y, 0xffaaaaaa, true);
			g.text(mc.font, name, x + mc.font.width("to: "), y, 0xff000000 | colour(r), true);
		});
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
					STATE.unread("world.test"), sendRoom().map(r -> "to: " + label(r)).orElse("none"));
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
