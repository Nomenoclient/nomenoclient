package ru.cloud.base.discord;

import by.saskkeee.user.UserInfo;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import lombok.Getter;
import lombok.Setter;
import meteordevelopment.discordipc.DiscordIPC;
import meteordevelopment.discordipc.RichPresence;
import ru.cloud.client.modules.impl.misc.DiscordRPCModule;
import ru.cloud.utility.interfaces.IMinecraft;

@Setter
@Getter
public class DiscordRPC implements IMinecraft {

    private static final long APP_ID = 1420407430474502285L;
    private final long startTime = System.currentTimeMillis() / 1000L;
    private boolean running = false;
    private DiscordInfo info = new DiscordInfo("Unknown", "", "");
    private Thread daemonThread;
    private String cachedUsername = null;
    private String cachedUid = null;

    public void init() {
        boolean connected = DiscordIPC.start(APP_ID, () -> {
            running = true;
            startDaemon();
        });
        if (!connected) return;
    }

    private void startDaemon() {
        daemonThread = new Thread(() -> {
            Thread.currentThread().setName("Discord-RPC");
            while (running) {
                try {
                    tryUpdatePresence();
                } catch (Exception e) {
                    System.err.println("[DiscordRPC] Error: " + e.getMessage());
                }
                try {
                    Thread.sleep(3000);
                } catch (InterruptedException e) {
                    break;
                }
            }
        });
        daemonThread.setDaemon(true);
        daemonThread.start();
    }

    private void tryUpdatePresence() {
        if (!DiscordIPC.isConnected()) return;

        boolean inGame = mc.player != null && mc.world != null;

        if (inGame && cachedUsername == null) {
            cachedUsername = mc.player.getName().getString();
            cachedUid = mc.player.getUuidAsString().replace("-", "").substring(0, 8).toUpperCase();
        }

        DiscordRPCModule module = DiscordRPCModule.INSTANCE;

        String line1 = module.getLine1().getValue();
        String line2 = module.getLine2().getValue();

        String details;
        String state;

        if (!line1.isEmpty()) {
            details = line1;
        } else {
            details = "User: " + UserInfo.getUsername() + " | Uid: " + UserInfo.getUID();
        }

        if (!line2.isEmpty()) {
            state = line2;
        } else {
            if (!inGame) {
                state = "In Menu";
            } else {
                if (mc.isInSingleplayer() && mc.getServer() != null && !mc.getServer().isRemote()) {
                    state = "In Singleplayer";
                } else {
                    state = "IP: " + getServerIp();
                }
            }
        }

        String imageUrlValue = module.getImageUrl().getValue();
        String largeImageUrl = (imageUrlValue != null && !imageUrlValue.isBlank())
                ? imageUrlValue
                : "https://s12.gifyu.com/images/bkTA9.gif";

        RichPresenceWithButtons rp = new RichPresenceWithButtons();
        rp.setDetails(details);
        rp.setState(state);
        rp.setStart(startTime);
        rp.setLargeImage(largeImageUrl, "Nomeno Client");
        rp.setSmallImage("https://i.pinimg.com/736x/9e/3c/05/9e3c056a77a058e3c8b3620562259236.jpg", UserInfo.getUsername());

        if (!info.avatarUrl().isEmpty()) {
            rp.setSmallImage(info.avatarUrl(), info.userName());
        }

        rp.addButton("Discord", "https://dsc.gg/cloudsosal");

        DiscordIPC.setActivity(rp);
    }

    private String getServerIp() {
        try {
            var entry = mc.getCurrentServerEntry();
            if (entry != null && entry.address != null && !entry.address.isBlank()) {
                return entry.address.replace(":25565", "");
            }
            if (mc.getNetworkHandler() != null) {
                var info = mc.getNetworkHandler().getServerInfo();
                if (info != null && info.address != null && !info.address.isBlank()) {
                    return info.address.replace(":25565", "");
                }
            }
        } catch (Exception e) {
            System.err.println("[DiscordRPC] getServerIp error: " + e.getMessage());
        }
        return "Неизвестно";
    }

    public void stopRPC() {
        if (!running) return;
        running = false;
        if (daemonThread != null) daemonThread.interrupt();
        DiscordIPC.stop();
    }

    public record DiscordInfo(String userName, String avatarUrl, String userId) {}

    private static class RichPresenceWithButtons extends RichPresence {
        private final java.util.List<JsonObject> buttons = new java.util.ArrayList<>();

        public void addButton(String label, String url) {
            JsonObject btn = new JsonObject();
            btn.addProperty("label", label);
            btn.addProperty("url", url);
            buttons.add(btn);
        }

        @Override
        public JsonObject toJson() {
            JsonObject o = super.toJson();
            if (!buttons.isEmpty()) {
                JsonArray arr = new JsonArray();
                buttons.forEach(arr::add);
                o.add("buttons", arr);
            }
            return o;
        }
    }
}
