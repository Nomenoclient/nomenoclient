package ru.cloud.client.modules.impl.movement;

import com.darkmagician6.eventapi.EventTarget;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import ru.cloud.base.events.impl.player.EventSlowWalking;
import ru.cloud.base.events.impl.player.EventUpdate;
import ru.cloud.client.modules.api.Category;
import ru.cloud.client.modules.api.Module;
import ru.cloud.client.modules.api.ModuleAnnotation;
import ru.cloud.client.modules.api.setting.impl.BooleanSetting;
import ru.cloud.client.modules.api.setting.impl.ModeSetting;

@ModuleAnnotation(name = "NoSlow", category = Category.MOVEMENT, description = "Убирает замедление")
public final class NoSlow extends Module {
    public static final NoSlow INSTANCE = new NoSlow();
    private NoSlow() {}

    private final ModeSetting mode = new ModeSetting("Режим");
    private final ModeSetting.Value modeGrim     = new ModeSetting.Value(mode, "Грим").select();
    private final ModeSetting.Value modeGrimTick = new ModeSetting.Value(mode, "Грим тики");

    private final BooleanSetting noGepl = new BooleanSetting("Не работать на геплы и чарки", false);

    private int ticks = 0;

    @Override
    public void onDisable() {
        super.onDisable();
        ticks = 0;
    }

    @EventTarget
    public void onUpdate(EventUpdate event) {
        if (mc.player == null) return;

        if (modeGrim.isSelected()) {
            handleGrimLast();
        }

        if (mc.player.getActiveHand() == Hand.MAIN_HAND || mc.player.getActiveHand() == Hand.OFF_HAND) {
            ticks++;
        } else {
            ticks = 0;
        }
    }

    @EventTarget
    public void onNoslow(EventSlowWalking e) {
        if (mc.player == null || !mc.player.isUsingItem()) return;

        var activeStack = mc.player.getActiveItem();

        if (modeGrimTick.isSelected()) {
            if (noGepl.isEnabled() && (activeStack.getItem() == Items.GOLDEN_APPLE
                    || activeStack.getItem() == Items.ENCHANTED_GOLDEN_APPLE)) return;
            if (ticks > 1f && mc.player.getItemUseTime() > 1) {
                e.setCancelled(true);
                ticks = 0;
            }
        } else if (modeGrim.isSelected()) {
            if (noGepl.isEnabled() && (activeStack.getItem() == Items.GOLDEN_APPLE
                    || activeStack.getItem() == Items.ENCHANTED_GOLDEN_APPLE)) return;
            if (handleGrimLastNoslow()) {
                e.setCancelled(true);
            }
        }
    }

    private boolean handleGrimLastNoslow() {
        if (mc.player == null) return false;
        if (mc.player.getActiveHand() == Hand.OFF_HAND) return false;
        int useTime = mc.player.getItemUseTime();
        return useTime >= 4;
    }

    private void handleGrimLast() {
        if (mc.player == null || mc.getNetworkHandler() == null) return;
        if (mc.player.getItemUseTime() == 4) {
            mc.getNetworkHandler().sendPacket(new PlayerActionC2SPacket(
                    PlayerActionC2SPacket.Action.DROP_ALL_ITEMS,
                    BlockPos.ORIGIN,
                    mc.player.getHorizontalFacing()
            ));
        }
    }
}
