package chatrooms.client;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;

/**
 * /to &lt;name&gt;: Private's typing goes to name from now on, and the Private tab opens. It's a client command, so it never
 * reaches the server. The name must be someone else online (the tab list, network-wide on FusionCraft); a name a whisper
 * can't go to is answered as not online. With no Private tab (a server without rooms), it says so and changes nothing.
 */
public final class ToCommand {
	private ToCommand() {
	}

	/** What /to does with what was typed. */
	public enum Kind {
		USAGE, SELF, OFFLINE, OK
	}

	/** The outcome, and the name to show or pick (as the tab list spells it, when it's someone online). */
	public record Outcome(Kind kind, String name) {
	}

	/**
	 * The decision, free of the game: blank is usage; yourself (any case) can't be written to; anyone not among the
	 * others online, or not a name a whisper can go to, isn't online; else it's them, as the tab list spells them.
	 */
	public static Outcome resolve(String typed, String self, Collection<String> online) {
		String n = typed == null ? "" : typed.strip();
		if (n.isEmpty()) {
			return new Outcome(Kind.USAGE, "");
		}
		if (n.equalsIgnoreCase(self)) {
			return new Outcome(Kind.SELF, n);
		}
		if (!Recipients.validName(n)) {
			return new Outcome(Kind.OFFLINE, n);
		}
		return Recipients.others(online, self).stream().filter(o -> o.equalsIgnoreCase(n)).findFirst()
				.map(o -> new Outcome(Kind.OK, o)).orElse(new Outcome(Kind.OFFLINE, n));
	}

	/** Registers /to (once, at start, with the other keys and commands). */
	public static void register() {
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, context) -> dispatcher.register(
				ClientCommands.literal("to")
						.executes(ToCommand::usage)
						.then(ClientCommands.argument("name", StringArgumentType.word())
								.suggests((ctx, builder) -> {
									String typed = builder.getRemaining().toLowerCase(Locale.ROOT);
									for (String o : Recipients.others(online(), self())) {
										if (o.toLowerCase(Locale.ROOT).startsWith(typed)) {
											builder.suggest(o);
										}
									}
									return builder.buildFuture();
								})
								.executes(ctx -> to(ctx, StringArgumentType.getString(ctx, "name"))))));
	}

	private static int usage(CommandContext<FabricClientCommandSource> ctx) {
		ctx.getSource().sendError(Component.translatable("chatrooms.to.usage"));
		return 0;
	}

	private static int to(CommandContext<FabricClientCommandSource> ctx, String typed) {
		Outcome o = resolve(typed, self(), online());
		FabricClientCommandSource source = ctx.getSource();
		switch (o.kind()) {
			case USAGE -> {
				return usage(ctx);
			}
			case SELF -> {
				source.sendError(Component.translatable("chatrooms.to.self"));
				return 0;
			}
			case OFFLINE -> {
				source.sendError(Component.translatable("chatrooms.to.offline", o.name()));
				return 0;
			}
			default -> {
			}
		}
		Optional<String> privateRoom = privateRoom();
		if (privateRoom.isEmpty()) {
			source.sendError(Component.translatable("chatrooms.to.no_private"));
			return 0;
		}
		if (!ChatRoomsClient.RECIPIENTS.pick(o.name())) {
			source.sendError(Component.translatable("chatrooms.to.offline", o.name()));
			return 0;
		}
		ChatRoomsClient.pick(privateRoom.get());
		ChatRoomsClient.recipientChanged();
		source.sendFeedback(Component.translatable("chatrooms.to.now", o.name()));
		return 1;
	}

	/** The server's Private room, the one a whisper is typed in, if it lists one. */
	static Optional<String> privateRoom() {
		return ChatRoomsClient.STATE.rooms().flatMap(r -> r.rooms().stream()
				.filter(room -> room.sendable() && room.knownKind().equals("private")).findFirst())
				.map(room -> room.id());
	}

	/** Whether typing goes to Private now: the open tab is a private room. */
	static boolean typingToPrivate() {
		RoomState s = ChatRoomsClient.STATE;
		return s.typingRoom(s.active()).flatMap(id -> s.rooms().flatMap(r -> r.rooms().stream()
				.filter(room -> room.id().equals(id)).findFirst())).map(room -> room.knownKind().equals("private")).orElse(false);
	}

	private static String self() {
		Minecraft mc = Minecraft.getInstance();
		return mc.player != null ? mc.player.getGameProfile().name() : mc.getUser().getName();
	}

	private static List<String> online() {
		List<String> names = new ArrayList<>();
		ClientPacketListener connection = Minecraft.getInstance().getConnection();
		if (connection != null) {
			for (PlayerInfo p : connection.getOnlinePlayers()) {
				names.add(p.getProfile().name());
			}
		}
		return names;
	}
}
