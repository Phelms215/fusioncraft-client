package chatrooms.client.mixin;

import java.util.List;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.client.gui.components.ChatComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The lines the chat shows now (newest first) and everything it keeps: the spike's self-test reads them. */
@Mixin(ChatComponent.class)
public interface ChatComponentAccessor {
	@Accessor("trimmedMessages")
	List<GuiMessage.Line> chatrooms$trimmed();

	@Accessor("allMessages")
	List<GuiMessage> chatrooms$all();
}
