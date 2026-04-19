package ru.cloud.utility.mixin.client;

import net.minecraft.client.util.NarratorManager;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Полностью отключает диктор Minecraft (NarratorManager).
 */
@Mixin(NarratorManager.class)
public class NarratorManagerMixin {

    @Inject(method = "narrate(Ljava/lang/String;)V", at = @At("HEAD"), cancellable = true)
    private void cancelNarrateString(String text, CallbackInfo ci) {
        ci.cancel();
    }

    @Inject(method = "narrate(Lnet/minecraft/text/Text;)V", at = @At("HEAD"), cancellable = true)
    private void cancelNarrateText(Text text, CallbackInfo ci) {
        ci.cancel();
    }

    @Inject(method = "narrateChatMessage", at = @At("HEAD"), cancellable = true)
    private void cancelChatMessage(Text text, CallbackInfo ci) {
        ci.cancel();
    }

    @Inject(method = "narrateSystemMessage", at = @At("HEAD"), cancellable = true)
    private void cancelSystemMessage(Text text, CallbackInfo ci) {
        ci.cancel();
    }
}
