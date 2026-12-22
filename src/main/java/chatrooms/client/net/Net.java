package chatrooms.client.net;

import chatrooms.client.ChatRoomsClient;
import chatrooms.protocol.Protocol;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * The protocol's six channels on Fabric (docs/PROTOCOL.md section 1): play only, raw bodies, parsed by Protocol inside
 * the receivers, so a bad payload is ignored, never a disconnect. Hello goes out each time the client enters play.
 */
public final class Net {
	private Net() {
	}

	public static final CustomPacketPayload.Type<Raw> HELLO = Raw.type(Protocol.HELLO);
	public static final CustomPacketPayload.Type<Raw> SELECT = Raw.type(Protocol.SELECT);
	public static final CustomPacketPayload.Type<Raw> ROOMS = Raw.type(Protocol.ROOMS);
	public static final CustomPacketPayload.Type<Raw> TAG = Raw.type(Protocol.TAG);
	public static final CustomPacketPayload.Type<Raw> FILTER = Raw.type(Protocol.FILTER);
	public static final CustomPacketPayload.Type<Raw> MENTIONS = Raw.type(Protocol.MENTIONS);

	/**
	 * The channels and receivers, and hello on each play JOIN. Only for a client that speaks the protocol (config: off,
	 * or no hello, registers none of this, so no channel is announced and chat stays vanilla).
	 */
	public static void register() {
		PayloadTypeRegistry.serverboundPlay().register(HELLO, Raw.codec(HELLO, Protocol.HELLO_LIMIT));
		PayloadTypeRegistry.serverboundPlay().register(SELECT, Raw.codec(SELECT, Protocol.SELECT_LIMIT));
		PayloadTypeRegistry.clientboundPlay().register(ROOMS, Raw.codec(ROOMS, Protocol.ROOMS_LIMIT));
		PayloadTypeRegistry.clientboundPlay().register(TAG, Raw.codec(TAG, Protocol.TAG_LIMIT));
		PayloadTypeRegistry.clientboundPlay().register(FILTER, Raw.codec(FILTER, Protocol.FILTER_LIMIT));
		PayloadTypeRegistry.clientboundPlay().register(MENTIONS, Raw.codec(MENTIONS, Protocol.MENTIONS_LIMIT));
		ClientPlayNetworking.registerGlobalReceiver(ROOMS, (p, ctx) -> Protocol.acceptRooms(p.body(), Protocol.CLIENT_HELLO).ifPresentOrElse(r -> {
			ChatRoomsClient.STATE.rooms(r);
			if (ChatRoomsClient.selftest()) { // a room list is the player's own business: never in an ordinary log
				ChatRoomsClient.LOGGER.info("CHATROOMS rooms v{}: {}; send {}", r.version(), r.rooms().stream().map(Protocol.Room::id).toList(),
						r.sendRoom().isEmpty() ? "(none)" : r.sendRoom());
			}
			ChatRoomsClient.roomsArrived();
		}, () -> ChatRoomsClient.LOGGER.info("CHATROOMS ignored an invalid rooms payload ({} bytes)", p.body().length)));
		ClientPlayNetworking.registerGlobalReceiver(TAG, (p, ctx) -> Protocol.decodeTag(p.body()).ifPresentOrElse(
				t -> ChatRoomsClient.STATE.tag(t.rooms()),
				() -> ChatRoomsClient.LOGGER.info("CHATROOMS ignored an invalid tag payload ({} bytes)", p.body().length)));
		ClientPlayNetworking.registerGlobalReceiver(FILTER, (p, ctx) -> Protocol.decodeFilter(p.body()).ifPresentOrElse(
				ChatRoomsClient.FILTER::said,
				() -> ChatRoomsClient.LOGGER.info("CHATROOMS ignored an invalid filter payload ({} bytes)", p.body().length)));
		ClientPlayNetworking.registerGlobalReceiver(MENTIONS, (p, ctx) -> Protocol.decodeMentions(p.body()).ifPresentOrElse(
				ChatRoomsClient.MENTIONS::said,
				() -> ChatRoomsClient.LOGGER.info("CHATROOMS ignored an invalid mentions payload ({} bytes)", p.body().length)));
		ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
			// Room state belongs to the session (section 4): a switch keeps the active tab; only a waiting tag goes.
			ChatRoomsClient.STATE.take();
			// The filter's and the mention settings' state is each server's: until this one says (after the hello), there's
			// none to change.
			ChatRoomsClient.FILTER.forget();
			ChatRoomsClient.MENTIONS.forget();
			if (ChatRoomsClient.selftest()) {
				ChatRoomsClient.LOGGER.info("CHATROOMS play JOIN: hello v{}", Protocol.VERSION);
			}
			ClientPlayNetworking.send(new Raw(HELLO, Protocol.encodeHello(Protocol.CLIENT_HELLO)));
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
			if (ChatRoomsClient.selftest()) {
				ChatRoomsClient.LOGGER.info("CHATROOMS play DISCONNECT");
			}
			// Fabric can fire DISCONNECT on Netty's thread (Connection.channelInactive), and RoomState is client-thread
			// only, so the reset goes to the client thread, where ROOMS, TAG and JOIN already run.
			client.execute(() -> {
				ChatRoomsClient.STATE.reset();
				ChatRoomsClient.RECIPIENTS.reset();
				ChatRoomsClient.FILTER.forget();
				ChatRoomsClient.MENTIONS.forget();
			});
		});
	}

	/** select for a sendable tab (section 2): the server answers with rooms. */
	public static void select(String id) {
		// Not gated on Fabric's channel registry: a server that sent rooms speaks the protocol, proxy or not.
		ClientPlayNetworking.send(new Raw(SELECT, Protocol.encodeSelect(id)));
	}
}
