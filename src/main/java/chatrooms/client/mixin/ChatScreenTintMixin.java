package chatrooms.client.mixin;

import chatrooms.client.ChatRoomsClient;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.Options;
import net.minecraft.client.gui.screens.ChatScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The chat input box's fill takes the same tint as the chat lines. */
@Mixin(ChatScreen.class)
public abstract class ChatScreenTintMixin {
	@WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Options;getBackgroundColor(I)I"))
	private int chatrooms$inputTint(Options options, int fallback, Operation<Integer> original) {
		return ChatRoomsClient.tintLine(original.call(options, fallback));
	}
}
