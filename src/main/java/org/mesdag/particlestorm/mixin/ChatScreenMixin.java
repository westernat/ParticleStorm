package org.mesdag.particlestorm.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import org.mesdag.particlestorm.editor.EditorScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ChatScreen.class)
public abstract class ChatScreenMixin {
    @ModifyReturnValue(method = "handleChatInput", at = @At(value = "RETURN", ordinal = 1))
    private boolean preventClosingTheScreenIfEditorScreenHasBeenOpened(boolean original) {
        if (original && Minecraft.getInstance().screen instanceof EditorScreen) {
            return false;
        }
        return original;
    }
}
