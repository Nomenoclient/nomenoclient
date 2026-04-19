package ru.cloud.utility.game.player;


import lombok.experimental.UtilityClass;
import net.minecraft.client.gui.screen.ingame.AbstractCommandBlockScreen;
import net.minecraft.client.gui.screen.ingame.AnvilScreen;
import net.minecraft.client.gui.screen.ingame.SignEditScreen;
import net.minecraft.client.gui.screen.ingame.StructureBlockScreen;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import ru.cloud.Zenith;
import ru.cloud.base.events.impl.player.EventUpdate;
import ru.cloud.base.request.ScriptManager;
import ru.cloud.utility.interfaces.IMinecraft;

import java.util.List;

@UtilityClass
public class PlayerInventoryComponent implements IMinecraft {
    public final List<KeyBinding> moveKeys = List.of(mc.options.forwardKey, mc.options.backKey, mc.options.leftKey, mc.options.rightKey, mc.options.jumpKey);
    public boolean canMove = true;


    public void addTask(Runnable task) {
        if (MovingUtil.hasPlayerMovement()) {
            // Создаём НОВЫЙ ScriptTask для каждого вызова — не переиспользуем статический
            ScriptManager.ScriptTask newScript = new ScriptManager.ScriptTask();

            switch (Zenith.getInstance().getServerHandler().getServer()) {
                case "FunTime", "HolyWorld" -> {
                    newScript.schedule(EventUpdate.class, eventUpdate -> {
                        PlayerInventoryComponent.disableMoveKeys();
                        return true;
                    });
                    newScript.schedule(EventUpdate.class, eventUpdate -> {
                        task.run();
                        enableMoveKeys();
                        return true;
                    });
                    Zenith.getInstance().getScriptManager().addTask(newScript);
                    return;
                }
                case "ReallyWorld" -> {
                    if (mc.player != null && mc.player.isOnGround()) {
                        newScript.schedule(EventUpdate.class, eventUpdate -> {
                            PlayerInventoryComponent.disableMoveKeys();
                            return true;
                        });
                        newScript.schedule(EventUpdate.class, eventUpdate -> {
                            PlayerInventoryComponent.disableMoveKeys();
                            return true;
                        });
                        newScript.schedule(EventUpdate.class, eventUpdate -> {
                            task.run();
                            return true;
                        });
                        newScript.schedule(EventUpdate.class, eventUpdate -> {
                            enableMoveKeys();
                            return true;
                        });
                        Zenith.getInstance().getScriptManager().addTask(newScript);
                        return;
                    }
                }
                case "CopyTime" -> {
                    newScript.schedule(EventUpdate.class, eventUpdate -> {
                        PlayerInventoryComponent.disableMoveKeys();
                        return true;
                    });
                    newScript.schedule(EventUpdate.class, eventUpdate -> {
                        task.run();
                        return true;
                    });
                    newScript.schedule(EventUpdate.class, eventUpdate -> {
                        enableMoveKeys();
                        return true;
                    });
                    Zenith.getInstance().getScriptManager().addTask(newScript);
                    return;
                }
            }
        }
        task.run();
    }

    public void disableMoveKeys() {
        canMove = false;
        unPressMoveKeys();
    }

    public void enableMoveKeys() {
        PlayerInventoryUtil.closeScreen(true);
        canMove = true;
        updateMoveKeys();
    }

    public void unPressMoveKeys() {
        moveKeys.forEach(keyBinding -> keyBinding.setPressed(false));
    }

    public void updateMoveKeys() {
        moveKeys.forEach(keyBinding -> keyBinding.setPressed(InputUtil.isKeyPressed(mc.getWindow().getHandle(), keyBinding.getDefaultKey().getCode())));
    }

    public boolean shouldSkipExecution() {
        if (mc.currentScreen == null) return false;
        
        if (PlayerIntersectionUtil.isChat(mc.currentScreen)) return false;
        if (mc.currentScreen instanceof SignEditScreen) return false;
        if (mc.currentScreen instanceof AnvilScreen) return false;
        if (mc.currentScreen instanceof AbstractCommandBlockScreen) return false;
        if (mc.currentScreen instanceof StructureBlockScreen) return false;
        // if (mc.currentScreen instanceof MenuScreen) return false;
        
        if (mc.player != null && mc.player.currentScreenHandler != null) {
            int slotCount = mc.player.currentScreenHandler.slots.size();
            return slotCount >= 27;
        }
        
        return false;
    }
}
