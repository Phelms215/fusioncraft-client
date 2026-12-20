package chatrooms.client.mixin;

import chatrooms.client.ChatRoomsClient;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.client.gui.components.ChatComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The tabs filter the display side only (design section 3; never vanilla's message filter, which drops a line for good).
 * addMessageToDisplayQueue builds the visible lines from a message, both when it arrives and when refreshTrimmedMessages
 * rebuilds them on a tab switch; a line the active tab hides isn't added there, and stays in the history.
 * Unread counts only lines that reach the history (addMessageToQueue), so a line vanilla drops is never counted.
 * History: config/chatrooms.json's (400 by default) instead of vanilla's 100, for messages and display lines alike.
 */
@Mixin(ChatComponent.class)
public abstract class ChatComponentMixin {
	@Inject(method = "addMessageToDisplayQueue(Lnet/minecraft/client/multiplayer/chat/GuiMessage;)V", at = @At("HEAD"), cancellable = true)
	private void chatrooms$tabFilter(GuiMessage message, CallbackInfo ci) {
		if (!ChatRoomsClient.visible(message.content())) {
			ci.cancel();
		}
	}

	@Inject(method = "addMessageToQueue(Lnet/minecraft/client/multiplayer/chat/GuiMessage;)V", at = @At("HEAD"))
	private void chatrooms$unread(GuiMessage message, CallbackInfo ci) {
		ChatRoomsClient.added(message.content()); // a new line kept in the history: never a rebuild, never a dropped line
	}

	@ModifyConstant(method = "addMessageToDisplayQueue(Lnet/minecraft/client/multiplayer/chat/GuiMessage;)V", constant = @Constant(intValue = 100))
	private int chatrooms$displayLines(int vanilla) {
		return ChatRoomsClient.history();
	}

	@ModifyConstant(method = "addMessageToQueue(Lnet/minecraft/client/multiplayer/chat/GuiMessage;)V", constant = @Constant(intValue = 100))
	private int chatrooms$history(int vanilla) {
		return ChatRoomsClient.history();
	}
}
