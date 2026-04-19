package ru.cloud.utility.mixin.client.render;

import net.minecraft.client.render.BackgroundRenderer;
import net.minecraft.client.render.Camera;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffects;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.cloud.client.modules.impl.render.NoRender;

@Mixin(BackgroundRenderer.class)
public class DarknessMixin {

    @Inject(method = "applyFog", at = @At("HEAD"))
    private static void removeDarkness(Camera camera, BackgroundRenderer.FogType fogType,
                                       Vector4f color, float viewDistance, boolean thickFog,
                                       float tickDelta, CallbackInfoReturnable<?> cir) {
        if (NoRender.INSTANCE.isRemoveDarkness()
                && camera.getFocusedEntity() instanceof LivingEntity entity
                && entity.hasStatusEffect(StatusEffects.DARKNESS)) {
            entity.removeStatusEffect(StatusEffects.DARKNESS);
        }
    }
}
