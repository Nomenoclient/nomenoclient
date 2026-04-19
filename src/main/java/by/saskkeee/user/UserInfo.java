package by.saskkeee.user;

import net.minecraft.client.MinecraftClient;

public class UserInfo {

    public static String getUsername() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc != null && mc.getSession() != null) {
            return mc.getSession().getUsername();
        }
        return "Player";
    }
    public static String getUID() {
        return "asd";
    }
    public static String getRole() {
        return "Разработчик";
    }

}
