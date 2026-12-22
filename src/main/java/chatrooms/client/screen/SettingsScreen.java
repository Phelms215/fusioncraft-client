package chatrooms.client.screen;

import chatrooms.client.ChatRoomsClient;
import chatrooms.client.Config;
import chatrooms.client.Keys;
import chatrooms.protocol.Protocol;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.tabs.MenuTabBar;
import net.minecraft.client.gui.components.tabs.Tab;
import net.minecraft.client.gui.components.tabs.TabManager;
import net.minecraft.client.gui.layouts.Layout;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/**
 * The FusionCraft Client's settings: four sections under vanilla's tab bar, a live preview of the chat and strip, Reset
 * to defaults and Done.
 * Every change applies at once (the preview, the real strip, config/chatrooms.json); Escape keeps what's applied, as
 * Done does. Keys save to options.txt with vanilla's own when the screen closes.
 */
public final class SettingsScreen extends Screen {
	/** Vanilla's two 150-wide columns, 10 apart, as the mockups lay them out. */
	static final int COLUMN = 150;
	static final int ROW = 24;
	/** The content under the preview starts here (GUI y, with the 24-tall tab bar). */
	private static final int CONTENT_TOP = 120;
	private static final int FOOTER = 33;
	private static final Identifier ATOM = Identifier.fromNamespaceAndPath(ChatRoomsClient.ID, "textures/gui/atom.png");
	private static final Identifier LIST_BACKGROUND = Screen.INWORLD_MENU_LIST_BACKGROUND;
	private static final Identifier FOOTER_SEPARATOR = Identifier.withDefaultNamespace("textures/gui/inworld_footer_separator.png");
	private static final int GREY = 0xffa0a0a0;
	/** The section shown when the screen opens again in this session. */
	private static int lastSection;

	private final Screen parent;
	private final TabManager tabManager = new TabManager(w -> addRenderableWidget(w), w -> removeWidget(w));
	private MenuTabBar bar;
	private Config config;
	private TabsList tabsList;
	private ControlsList controlsList;
	/** Controls: the key waiting for a press, or null. */
	KeyMapping capturing;
	private boolean keysChanged;

	public SettingsScreen(Screen parent) {
		super(Component.translatable("chatrooms.settings.title"));
		this.parent = parent;
		this.config = ChatRoomsClient.config();
	}

	/** The gear and the open-settings key: over whatever is open, and back to it on Done. */
	public static void open() {
		Minecraft mc = Minecraft.getInstance();
		mc.gui.setScreen(new SettingsScreen(mc.gui.screen()));
	}

	Config config() {
		return config;
	}

	/** A change from any control: used at once (the strip, the chat, the file) and shown in the preview. */
	void set(Config next) {
		config = next;
		commit();
	}

	/** A slider being dragged: the preview follows it, and the change is used (and saved) once it's let go. */
	void preview(Config next) {
		config = next;
	}

	/** Uses the settings as they stand. A failure is logged and the screen carries on, so a bad save never crashes it. */
	void commit() {
		if (config == ChatRoomsClient.config()) {
			return;
		}
		try {
			ChatRoomsClient.apply(config);
		} catch (RuntimeException e) {
			ChatRoomsClient.LOGGER.warn("FusionCraft Client: a setting couldn't be applied ({})", e.toString());
		}
	}

	void keyChanged() {
		keysChanged = true;
		KeyMapping.resetMapping();
		if (controlsList != null) {
			controlsList.refresh();
		}
	}

	@Override
	protected void init() {
		Section tabs = new Section(tabsSection());
		Section look = new Section(lookSection());
		Section hiding = new Section(hidingSection());
		Section controls = new Section(controlsSection());
		bar = MenuTabBar.builder(tabManager, width)
				.addTab(Component.translatable("chatrooms.settings.section.tabs"), tabs)
				.addTab(Component.translatable("chatrooms.settings.section.look"), look)
				.addTab(Component.translatable("chatrooms.settings.section.hiding"), hiding)
				.addTab(Component.translatable("chatrooms.settings.section.controls"), controls)
				.build();
		addRenderableWidget(bar);
		addRenderableWidget(Button.builder(Component.translatable("chatrooms.settings.reset"), b -> resetAll())
				.tooltip(Tooltip.create(Component.translatable("chatrooms.settings.reset.help")))
				.bounds(width / 2 - 155, height - 26, COLUMN, 20).build());
		addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose())
				.bounds(width / 2 + 5, height - 26, COLUMN, 20).build());
		bar.arrangeElements(width);
		bar.selectTab(Math.clamp(lastSection, 0, 3), false);
	}

	/** Every setting back to how it started, keys included; the 0.2.x file settings the screen doesn't show stay. */
	private void resetAll() {
		set(Config.DEFAULTS.toBuilder().enabled(config.enabled()).sendHello(config.sendHello()).history(config.history())
				.build());
		for (KeyMapping key : Keys.all()) {
			key.setKey(key.getDefaultKey());
		}
		keyChanged();
		lastSection = sectionIndex();
		rebuildWidgets();
	}

	private int sectionIndex() {
		Tab current = tabManager.getCurrentTab();
		return current == null ? 0 : Math.max(0, bar.getTabs().indexOf(current));
	}

	void showSection(int index) {
		showSection(index, true);
	}

	void showSection(int index, boolean sound) {
		bar.selectTab(index, sound);
	}

	/** The section the next settings screen opens on. */
	static void showOnOpen(int index) {
		lastSection = index;
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(parent);
	}

	@Override
	public void removed() {
		commit();
		lastSection = sectionIndex();
		if (keysChanged) {
			minecraft.options.save();
			keysChanged = false;
		}
	}

	// ---------------------------------------------------------------- Controls' key capture, as vanilla's Key Binds

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (capturing != null) {
			if (event.isEscape()) {
				capturing.setKey(InputConstants.UNKNOWN);
			} else {
				InputConstants.Key key = InputConstants.getKey(event);
				if (key.equals(InputConstants.UNKNOWN)) {
					return true;
				}
				capturing.setKey(key);
			}
			capturing = null;
			keyChanged();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (capturing != null) {
			capturing.setKey(InputConstants.Type.MOUSE.getOrCreate(event.button()));
			capturing = null;
			keyChanged();
			return true;
		}
		return super.mouseClicked(event, doubleClick);
	}

	// ---------------------------------------------------------------- drawing

	@Override
	protected void extractMenuBackground(GuiGraphicsExtractor g) {
		g.blit(GuiPipeline.TEXTURED, CreateWorldScreen.TAB_HEADER_BACKGROUND, 0, 0, 0.0F, 0.0F, width, 24, 16, 16);
		extractMenuBackground(g, 0, 24, width, height - 24);
		g.blit(GuiPipeline.TEXTURED, LIST_BACKGROUND, 0, 26, 0.0F, 0.0F, width, height - FOOTER - 26, 32, 32);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g) {
		super.extractRenderState(g);
		g.blit(GuiPipeline.TEXTURED, FOOTER_SEPARATOR, 0, height - FOOTER, 0.0F, 0.0F, width, 2, 32, 2);
		// The title and version sit either side of the tab bar, and give way to it on a narrow screen (a big GUI scale).
		int barLeft = bar.getRectangle().left();
		int barRight = bar.getRectangle().right();
		g.blit(GuiPipeline.TEXTURED, ATOM, 5, 5, 0.0F, 0.0F, 14, 14, 28, 28, 28, 28);
		if (23 + font.width(title) + 4 <= barLeft) {
			g.text(font, title, 23, 8, 0xffffffff);
		}
		String version = FabricLoader.getInstance().getModContainer(ChatRoomsClient.ID)
				.map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("");
		if (width - 6 - font.width(version) - 4 >= barRight) {
			g.text(font, version, width - 6 - font.width(version), 8, GREY);
		}
		int previewLeft = Math.max(6, width / 2 - 210);
		Preview.draw(g, font, config, previewLeft, 32, Math.min(width - 6, width / 2 + 210), 101);
		g.text(font, Component.translatable("chatrooms.settings.preview"), previewLeft, 104, 0xff9a9a9a);
		if (tabManager.getCurrentTab() != null && sectionIndex() == 0) {
			int l = width / 2 - 155;
			g.text(font, Component.translatable("chatrooms.settings.show"), l, 116, 0xffc8c8c8);
			g.text(font, Component.translatable("chatrooms.settings.color"), l + 310 - 20 - 54 - 6, 116, 0xffc8c8c8);
		}
	}

	// ---------------------------------------------------------------- the sections

	/** One section's widgets, made at each init (a resize rebuilds the screen) and shown while its tab is open. */
	private static final class Section implements Tab {
		private final List<AbstractWidget> widgets;
		private final LinearLayout empty = LinearLayout.vertical();

		Section(List<AbstractWidget> widgets) {
			this.widgets = widgets;
		}

		@Override
		public void visitChildren(Consumer<AbstractWidget> visitor) {
			widgets.forEach(visitor);
		}

		@Override
		public void doLayout(ScreenRectangle rectangle) {
		}

		@Override
		public Layout getLayout() {
			return empty;
		}
	}

	private int left() {
		return width / 2 - 155;
	}

	/** Tabs: the "Show" and "Color" heads are drawn at y 116, the rows from 128 (the mockup's numbers). */
	private List<AbstractWidget> tabsSection() {
		int top = 126;
		tabsList = new TabsList(this, minecraft, left(), top, 310, height - 36 - top);
		return List.of(tabsList);
	}

	private List<AbstractWidget> controlsSection() {
		int top = 116;
		controlsList = new ControlsList(this, minecraft, left(), top, 310, height - 36 - top);
		return List.of(controlsList);
	}

	/**
	 * Look and Hiding: their buttons in rows that scroll when the window is too short (OptionRows), from y 120 to above
	 * the footer. The widgets are placed by the list; the 0, 0 they're made at doesn't matter.
	 */
	private OptionRows optionRows() {
		int top = CONTENT_TOP - 2;
		return new OptionRows(minecraft, left(), top, height - 36 - top);
	}

	private List<AbstractWidget> lookSection() {
		return List.of(optionRows()
				.row(cycle(0, 0, "tab_style", Config.TabStyle.values(), config.tabStyle(), v -> v.key,
						v -> set(config.toBuilder().tabStyle(v).build())),
						cycle(0, 0, "tint", Config.Tint.values(), config.tint(), v -> v.key,
								v -> set(config.toBuilder().tint(v).build())))
				.row(cycle(0, 0, "layout", Config.Layout.values(), config.layout(), v -> v.key,
						v -> set(config.toBuilder().layout(v).build())),
						cycle(0, 0, "gap", new Integer[] {2, 0}, config.gap(), v -> v == 0 ? "joined" : "apart",
								v -> set(config.toBuilder().gap(v).build())))
				.row(onOff(0, 0, "tag_bar", config.tagBar(), v -> set(config.toBuilder().tagBar(v).build())),
						cycle(0, 0, "unread", Config.Unread.values(), config.unread(), v -> v.key,
								v -> set(config.toBuilder().unread(v).build())))
				.row(Button.builder(Component.translatable("chatrooms.settings.tab_colors"), b -> showSection(0))
						.tooltip(Tooltip.create(Component.translatable("chatrooms.settings.tab_colors.help")))
						.bounds(0, 0, COLUMN, 20).build()));
	}

	private List<AbstractWidget> hidingSection() {
		return List.of(optionRows()
				.row(cycle(0, 0, 310, "hiding", Config.Hiding.values(), config.hiding(), v -> v.key,
						v -> set(config.toBuilder().hiding(v).build())))
				.row(new Slider(0, 0, "auto_hide_seconds", Config.MIN_AUTO_HIDE, Config.MAX_AUTO_HIDE, 1,
						config.autoHideSeconds(), v -> preview(config.toBuilder().autoHideSeconds(v).build()), this::commit),
						onOff(0, 0, "mouse_over", config.mouseOver(), v -> set(config.toBuilder().mouseOver(v).build())))
				.row(onOff(0, 0, "corner_badges", config.cornerBadges(),
						v -> set(config.toBuilder().cornerBadges(v).build())),
						new Slider(0, 0, "corner_opacity", Config.MIN_CORNER_OPACITY, Config.MAX_CORNER_OPACITY, 5,
								config.cornerOpacity(), v -> preview(config.toBuilder().cornerOpacity(v).build()), this::commit))
				.row(onOff(0, 0, "enabled", config.enabled(), v -> set(config.toBuilder().enabled(v).build())),
						historySlider(0, 0))
				.row(cycle(0, 0, "hide_hotbar_in_chat", new Boolean[] {false, true}, config.hideHotbarInChat(),
						v -> v ? "hide" : "show", v -> set(config.toBuilder().hideHotbarInChat(v).build())),
						filterButton(0, 0))
				.row(mentionsButton(0, 0, true), mentionsButton(0, 0, false)));
	}

	/** The Chat filter button on screen, and which of the server's sayings it last showed (Said.times). */
	private CycleButton<Boolean> filter;
	private int filterShown = -1;

	/**
	 * The server's own chat filter: it shows what the server last said, and changing it runs the server's
	 * "/chat filter on|off" for the player, never a filter of the client's own. The server answers with its new state.
	 * Greyed, saying why, for an account that can't change it (a child account) and on a server that doesn't offer it.
	 */
	private CycleButton<Boolean> filterButton(int x, int y) {
		filter = onOff(x, y, "chat_filter", true, on -> {
			if (ChatRoomsClient.FILTER.get().map(Protocol.Filter::mayChange).orElse(false) && minecraft.getConnection() != null) {
				minecraft.getConnection().sendCommand("chat filter " + (on ? "on" : "off"));
			}
		});
		filterShown = ChatRoomsClient.FILTER.times();
		showFilter(filter, ChatRoomsClient.FILTER.get(), ChatRoomsClient.speaksThisSession);
		return filter;
	}

	/** {@code speaks}: the chat tabs were on at the game's start, so a server can offer its filter (switching takes a restart). */
	static void showFilter(CycleButton<Boolean> b, Optional<Protocol.Filter> f, boolean speaks) {
		b.setValue(f.map(Protocol.Filter::on).orElse(true)); // resets the tooltip to the help line, so it comes first
		b.active = f.map(Protocol.Filter::mayChange).orElse(false);
		if (!b.active) {
			b.setTooltip(Tooltip.create(Component.translatable(f.isPresent() ? "chatrooms.settings.chat_filter.locked"
					: speaks ? "chatrooms.settings.chat_filter.unavailable" : "chatrooms.settings.chat_filter.tabs_off")));
		}
	}

	/** The two mention buttons on screen, and which of the server's sayings they last showed (Said.times). */
	private CycleButton<Boolean> pings;
	private CycleButton<Boolean> highlight;
	private int mentionsShown = -1;

	/**
	 * The player's mention settings: whether "@YourName" in game chat pings their Discord,
	 * and whether a mention highlights their name in game, with a sound. Like the Chat filter, each shows what the server
	 * last said, and changing it runs the server's "/mentions discord on|off" or "/mentions game on|off" for the player;
	 * the server answers with both again. Greyed, saying why, until a server has said them.
	 */
	private CycleButton<Boolean> mentionsButton(int x, int y, boolean discord) {
		CycleButton<Boolean> b = onOff(x, y, discord ? "mention_pings" : "mention_highlight", true, on -> {
			if (ChatRoomsClient.MENTIONS.get().map(Protocol.Mentions::mayChange).orElse(false) && minecraft.getConnection() != null) {
				minecraft.getConnection().sendCommand(MentionToggles.command(discord, on));
			}
		});
		if (discord) {
			pings = b;
		} else {
			highlight = b;
		}
		mentionsShown = ChatRoomsClient.MENTIONS.times();
		showMentions(b, discord, ChatRoomsClient.MENTIONS.get(), ChatRoomsClient.speaksThisSession);
		return b;
	}

	static void showMentions(CycleButton<Boolean> b, boolean discord, Optional<Protocol.Mentions> m, boolean speaks) {
		MentionToggles.View v = MentionToggles.view(m, discord, speaks);
		b.setValue(v.value()); // resets the tooltip to the help line, so it comes first
		b.active = v.active();
		if (!v.active()) {
			b.setTooltip(Tooltip.create(Component.translatable(v.reason())));
		}
	}

	/**
	 * The server's answer to a change, or a filter or mentions message while the screen is open, shows at once. Every
	 * saying redraws, a repeat included: a refused change is answered with the same settings, and the toggle the player
	 * clicked has to go back to them.
	 */
	@Override
	public void tick() {
		super.tick();
		if (filter != null && ChatRoomsClient.FILTER.times() != filterShown) {
			filterShown = ChatRoomsClient.FILTER.times();
			showFilter(filter, ChatRoomsClient.FILTER.get(), ChatRoomsClient.speaksThisSession);
		}
		if (pings != null && highlight != null && ChatRoomsClient.MENTIONS.times() != mentionsShown) {
			mentionsShown = ChatRoomsClient.MENTIONS.times();
			showMentions(pings, true, ChatRoomsClient.MENTIONS.get(), ChatRoomsClient.speaksThisSession);
			showMentions(highlight, false, ChatRoomsClient.MENTIONS.get(), ChatRoomsClient.speaksThisSession);
		}
	}

	/**
	 * Chat history. More Chat History, when it's installed (our modpack has it, from Fabulously Optimized's set), fixes
	 * the history itself after the client does, so the slider would do nothing: it's greyed and says so instead.
	 */
	private AbstractWidget historySlider(int x, int y) {
		Slider s = new Slider(x, y, "history", Config.MIN_HISTORY, Config.MAX_HISTORY, 50, config.history(),
				v -> preview(config.toBuilder().history(v).build()), this::commit);
		if (FabricLoader.getInstance().isModLoaded(MORE_CHAT_HISTORY)) {
			s.setByMod();
		}
		return s;
	}

	/** More Chat History's mod id (its fabric.mod.json). */
	static final String MORE_CHAT_HISTORY = "morechathistory";

	private <V> CycleButton<V> cycle(int x, int y, String name, V[] values, V initial, Function<V, String> key,
			Consumer<V> changed) {
		return cycle(x, y, COLUMN, name, values, initial, key, changed);
	}

	/** "Name: Value", cycling through the values, with the setting's help line as its tooltip. */
	private <V> CycleButton<V> cycle(int x, int y, int w, String name, V[] values, V initial, Function<V, String> key,
			Consumer<V> changed) {
		Tooltip help = Tooltip.create(Component.translatable("chatrooms.settings." + name + ".help"));
		return CycleButton.<V>builder(v -> Component.translatable("chatrooms.settings." + name + "." + key.apply(v)), () -> initial)
				.withValues(values)
				.withTooltip(v -> help)
				.create(x, y, w, 20, Component.translatable("chatrooms.settings." + name), (b, v) -> changed.accept(v));
	}

	private CycleButton<Boolean> onOff(int x, int y, String name, boolean initial, Consumer<Boolean> changed) {
		Tooltip help = Tooltip.create(Component.translatable("chatrooms.settings." + name + ".help"));
		return CycleButton.onOffBuilder(initial)
				.withTooltip(v -> help)
				.create(x, y, COLUMN, 20, Component.translatable("chatrooms.settings." + name), (b, v) -> changed.accept(v));
	}

	/**
	 * A whole-number slider: "Fade after: 8 s", "Corner opacity: 100%". Dragging shows each value in the preview; it's
	 * used and saved when the mouse lets go, or at once for an arrow key.
	 */
	private static final class Slider extends AbstractSliderButton {
		private final String name;
		private final int min;
		private final int max;
		private final int step;
		private final Consumer<Integer> changed;
		private final Runnable done;
		private int current;

		Slider(int x, int y, String name, int min, int max, int step, int initial, Consumer<Integer> changed, Runnable done) {
			super(x, y, COLUMN, 20, Component.empty(), TabRows.position(initial, min, max));
			this.name = name;
			this.min = min;
			this.max = max;
			this.step = step;
			this.changed = changed;
			this.done = done;
			this.current = initial;
			setTooltip(Tooltip.create(Component.translatable("chatrooms.settings." + name + ".help")));
			updateMessage();
		}

		private int whole() {
			return TabRows.step(value, min, max, step);
		}

		private boolean setByMod;

		/** Another mod decides this setting: greyed, saying so, and never applied. */
		void setByMod() {
			setByMod = true;
			active = false;
			setTooltip(Tooltip.create(Component.translatable("chatrooms.settings." + name + ".mod.help")));
			updateMessage();
		}

		@Override
		protected void updateMessage() {
			setMessage(setByMod ? Component.translatable("chatrooms.settings." + name + ".mod")
					: Component.translatable("chatrooms.settings." + name, whole()));
		}

		@Override
		protected void applyValue() {
			int v = whole();
			if (v != current) {
				current = v;
				changed.accept(v);
			}
		}

		@Override
		public void onRelease(MouseButtonEvent event) {
			super.onRelease(event);
			done.run();
		}

		@Override
		public boolean keyPressed(KeyEvent event) {
			boolean used = super.keyPressed(event);
			done.run();
			return used;
		}
	}
}
