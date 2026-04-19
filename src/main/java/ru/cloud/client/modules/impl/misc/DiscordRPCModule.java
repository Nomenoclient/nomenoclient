package ru.cloud.client.modules.impl.misc;

import lombok.Getter;
import ru.cloud.Zenith;
import ru.cloud.client.modules.api.Category;
import ru.cloud.client.modules.api.Module;
import ru.cloud.client.modules.api.ModuleAnnotation;
import ru.cloud.client.modules.api.setting.impl.StringSetting;

@ModuleAnnotation(name = "DiscordRPC", category = Category.MISC, description = "Показывает статус в Discord")
public final class DiscordRPCModule extends Module {
    public static final DiscordRPCModule INSTANCE = new DiscordRPCModule();

    @Getter
    public final StringSetting imageUrl = new StringSetting("Image URL", "Ссылка на гифку или картинку", "https://s12.gifyu.com/images/bkTA9.gif", 256);

    @Getter
    public final StringSetting line1 = new StringSetting("Line 1", "Первая строка статуса", "", 128);

    @Getter
    public final StringSetting line2 = new StringSetting("Line 2", "Вторая строка статуса", "", 128);

    private DiscordRPCModule() {}

    @Override
    public void onEnable() {
        super.onEnable();
        Zenith.getInstance().getDiscordRPC().init();
    }

    @Override
    public void onDisable() {
        super.onDisable();
        Zenith.getInstance().getDiscordRPC().stopRPC();
    }
}
