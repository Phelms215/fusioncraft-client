package chatrooms.client.mixin;

import chatrooms.client.ChatRoomsClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * The chat's tint: both of the chat's drawing paths (open and closed) fill each line's background in black, and mark a
 * tagged line with a bar at its left. The open tab washes the black fills with its colour, and the bars take its colour
 * (ChatRoomsClient.tintLine and tagBar; All, or tint off, leaves vanilla's). The scrollbar's fills aren't black, so
 * they're untouched.
 */
@Mixin(targets = {"net.minecraft.client.gui.components.ChatComponent$DrawingBackgroundGraphicsAccess",
		"net.minecraft.client.gui.components.ChatComponent$DrawingFocusedGraphicsAccess"})
public abstract class ChatLineTintMixin {
	@ModifyVariable(method = "fill", at = @At("HEAD"), argsOnly = true, ordinal = 4)
	private int chatrooms$tint(int color) {
		return ChatRoomsClient.tintLine(color);
	}

	@ModifyVariable(method = "handleTag", at = @At("STORE"), ordinal = 4)
	private int chatrooms$tagBar(int indicatorColor) {
		return ChatRoomsClient.tagBar(indicatorColor);
	}
}
