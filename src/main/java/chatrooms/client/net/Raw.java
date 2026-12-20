package chatrooms.client.net;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * A chat rooms payload as its raw body. The codec only copies bytes (at most the channel's limit plus one, so an
 * oversized body is seen as such), and never throws: parsing is Protocol's, later and guarded (docs/PROTOCOL.md section 6).
 */
public record Raw(Type<Raw> type, byte[] body) implements CustomPacketPayload {
	public static Type<Raw> type(String id) {
		return new Type<>(Identifier.parse(id));
	}

	public static StreamCodec<FriendlyByteBuf, Raw> codec(Type<Raw> type, int limit) {
		return StreamCodec.ofMember((p, buf) -> buf.writeBytes(p.body()), buf -> {
			byte[] b = new byte[Math.min(buf.readableBytes(), limit + 1)];
			buf.readBytes(b);
			buf.skipBytes(buf.readableBytes());
			return new Raw(type, b);
		});
	}
}
