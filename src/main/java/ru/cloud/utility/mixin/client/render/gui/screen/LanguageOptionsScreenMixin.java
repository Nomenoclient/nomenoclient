package ru.cloud.utility.mixin.client.render.gui.screen;

import net.minecraft.client.resource.language.LanguageDefinition;
import net.minecraft.client.resource.language.LanguageManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;

/**
 * Оставляет в списке языков только Русский, Украинский и Английский (США).
 */
@Mixin(LanguageManager.class)
public class LanguageOptionsScreenMixin {

    private static final Set<String> ALLOWED = Set.of("ru_ru", "uk_ua", "en_us");

    @Inject(method = "getAllLanguages", at = @At("RETURN"), cancellable = true)
    private void filterLanguages(CallbackInfoReturnable<SortedMap<String, LanguageDefinition>> cir) {
        SortedMap<String, LanguageDefinition> original = cir.getReturnValue();
        SortedMap<String, LanguageDefinition> filtered = new TreeMap<>();
        original.forEach((code, def) -> {
            if (ALLOWED.contains(code.toLowerCase())) {
                filtered.put(code, def);
            }
        });
        cir.setReturnValue(filtered);
    }
}
