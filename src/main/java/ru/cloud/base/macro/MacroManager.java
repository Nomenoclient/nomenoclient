package ru.cloud.base.macro;

import com.darkmagician6.eventapi.EventManager;
import com.darkmagician6.eventapi.EventTarget;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import lombok.Getter;
import org.lwjgl.glfw.GLFW;
import ru.cloud.Zenith;
import ru.cloud.base.events.impl.input.EventKey;
import ru.cloud.utility.interfaces.IMinecraft;

import java.io.*;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.List;

public class MacroManager implements IMinecraft {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Type LIST_TYPE = new TypeToken<List<Macro>>() {}.getType();

    @Getter
    private final List<Macro> macros = new ArrayList<>();

    private final File file;

    public MacroManager() {
        this.file = new File(Zenith.DIRECTORY, "macros.json");
        load();
        EventManager.register(this);
    }

    // ─── CRUD ────────────────────────────────────────────────────────────────────

    public void addMacro(String name, int keyCode, String message) {
        // Заменяем если уже есть с таким именем
        macros.removeIf(m -> m.getName().equalsIgnoreCase(name));
        macros.add(new Macro(name, keyCode, message));
        save();
    }

    public boolean removeMacro(String name) {
        boolean removed = macros.removeIf(m -> m.getName().equalsIgnoreCase(name));
        if (removed) save();
        return removed;
    }

    public Macro getMacro(String name) {
        return macros.stream()
                .filter(m -> m.getName().equalsIgnoreCase(name))
                .findFirst()
                .orElse(null);
    }

    // ─── Key handler ─────────────────────────────────────────────────────────────

    @EventTarget
    public void onKey(EventKey event) {
        if (mc.player == null || mc.currentScreen != null) return;
        if (event.getAction() != GLFW.GLFW_PRESS) return;

        for (Macro macro : macros) {
            if (macro.getKeyCode() == event.getKeyCode()
                    && macro.getKeyCode() != GLFW.GLFW_KEY_UNKNOWN
                    && macro.getKeyCode() != -1) {
                execute(macro);
            }
        }
    }

    private void execute(Macro macro) {
        String msg = macro.getMessage();
        if (msg == null || msg.isBlank()) return;

        if (msg.startsWith("/")) {
            mc.player.networkHandler.sendChatCommand(msg.substring(1));
        } else {
            mc.player.networkHandler.sendChatMessage(msg);
        }
    }

    // ─── Persistence ─────────────────────────────────────────────────────────────

    public void save() {
        try {
            if (!file.getParentFile().exists()) file.getParentFile().mkdirs();
            try (FileWriter writer = new FileWriter(file)) {
                GSON.toJson(macros, writer);
            }
        } catch (Exception ignored) {}
    }

    public void load() {
        if (!file.exists()) return;
        try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
            List<Macro> loaded = GSON.fromJson(reader, LIST_TYPE);
            if (loaded != null) {
                macros.clear();
                macros.addAll(loaded);
            }
        } catch (Exception ignored) {}
    }
}
