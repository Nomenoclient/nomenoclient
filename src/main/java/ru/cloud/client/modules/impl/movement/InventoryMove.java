package ru.cloud.client.modules.impl.movement;

import com.darkmagician6.eventapi.EventTarget;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.play.ClickSlotC2SPacket;
import net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket;
import net.minecraft.network.packet.s2c.play.CloseScreenS2CPacket;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import ru.cloud.base.events.impl.input.EventHotBarScroll;
import ru.cloud.base.events.impl.other.EventClickSlot;
import ru.cloud.base.events.impl.other.EventCloseScreen;
import ru.cloud.base.events.impl.player.EventUpdate;
import ru.cloud.base.events.impl.server.EventPacket;
import ru.cloud.client.modules.api.Category;
import ru.cloud.client.modules.api.Module;
import ru.cloud.client.modules.api.ModuleAnnotation;
import ru.cloud.client.modules.api.setting.impl.BooleanSetting;
import ru.cloud.client.modules.api.setting.impl.ModeSetting;
import ru.cloud.client.modules.api.setting.impl.NumberSetting;
import ru.cloud.utility.game.player.MovingUtil;
import ru.cloud.utility.game.player.PlayerIntersectionUtil;
import ru.cloud.utility.game.player.PlayerInventoryComponent;
import ru.cloud.utility.game.player.PlayerInventoryUtil;
import ru.cloud.utility.game.server.AutoBuyUtil;
import ru.cloud.utility.math.Timer;

import java.util.ArrayList;
import java.util.List;

@ModuleAnnotation(name = "InventoryMove", category = Category.MOVEMENT, description = "Ходьба в инвентаре, блокировка слота, скроллер")
public final class InventoryMove extends Module {
    public static final InventoryMove INSTANCE = new InventoryMove();

    // ── Режим ─────────────────────────────────────────────────────────────────
    private final ModeSetting util = new ModeSetting("Функция", "Gui Walk", "Slot Lock", "Item Scroller");

    // ── Slot Lock ─────────────────────────────────────────────────────────────
    private final BooleanSetting lock1 = new BooleanSetting("Слот 1", false, () -> util.is("Slot Lock"));
    private final BooleanSetting lock2 = new BooleanSetting("Слот 2", false, () -> util.is("Slot Lock"));
    private final BooleanSetting lock3 = new BooleanSetting("Слот 3", false, () -> util.is("Slot Lock"));
    private final BooleanSetting lock4 = new BooleanSetting("Слот 4", false, () -> util.is("Slot Lock"));
    private final BooleanSetting lock5 = new BooleanSetting("Слот 5", false, () -> util.is("Slot Lock"));
    private final BooleanSetting lock6 = new BooleanSetting("Слот 6", false, () -> util.is("Slot Lock"));
    private final BooleanSetting lock7 = new BooleanSetting("Слот 7", false, () -> util.is("Slot Lock"));
    private final BooleanSetting lock8 = new BooleanSetting("Слот 8", false, () -> util.is("Slot Lock"));
    private final BooleanSetting lock9 = new BooleanSetting("Слот 9", false, () -> util.is("Slot Lock"));

    // ── Item Scroller ─────────────────────────────────────────────────────────
    private final NumberSetting scrollDelay = new NumberSetting("Задержка (мс)", 0f, 0f, 150f, 1f, () -> util.is("Item Scroller"));

    // ── состояние ─────────────────────────────────────────────────────────────
    private final List<Packet<?>> packets = new ArrayList<>();
    private final Timer scrollTimer = new Timer();

    private InventoryMove() {}

    @Override
    public void onDisable() {
        packets.clear();
        super.onDisable();
    }

    // ── Gui Walk ──────────────────────────────────────────────────────────────

    @EventTarget
    public void onPacket(EventPacket e) {
        if (!util.is("Gui Walk")) return;
        switch (e.getPacket()) {
            case ClickSlotC2SPacket slot when (!packets.isEmpty() || MovingUtil.hasPlayerMovement())
                    && PlayerInventoryComponent.shouldSkipExecution() -> {
                packets.add(slot);
                e.cancel();
            }
            case CloseScreenS2CPacket screen when screen.getSyncId() == 0 -> e.cancel();
            default -> {}
        }
    }

    @EventTarget
    public void onTick(EventUpdate e) {
        if (!util.is("Gui Walk")) return;
        if (mc.player == null) return;
        if (!PlayerInventoryUtil.isServerScreen()
                && PlayerInventoryComponent.shouldSkipExecution()
                && (!packets.isEmpty() || mc.player.currentScreenHandler.getCursorStack().isEmpty())) {
            PlayerInventoryComponent.updateMoveKeys();
        }
    }

    @EventTarget
    public void onClickSlot(EventClickSlot e) {
        if (!util.is("Gui Walk")) return;
        if (mc.player != null && mc.player.currentScreenHandler.isValid(e.getSlotId())) {
            Slot slot = mc.player.currentScreenHandler.getSlot(e.getSlotId());
            AutoBuyUtil.getKey(slot.getStack());
        }
        SlotActionType actionType = e.getActionType();
        if ((!packets.isEmpty() || MovingUtil.hasPlayerMovement())
                && (e.getButton() == 1
                && !actionType.equals(SlotActionType.SWAP)
                && !actionType.equals(SlotActionType.THROW))) {
            e.setCancelled(true);
        }
    }

    @EventTarget
    public void onCloseScreen(EventCloseScreen e) {
        if (!util.is("Gui Walk")) return;
        if (!packets.isEmpty()) PlayerInventoryComponent.addTask(() -> {
            packets.forEach(PlayerIntersectionUtil::sendPacketWithOutEvent);
            packets.clear();
            PlayerInventoryUtil.updateSlots();
        });
    }

    // ── Slot Lock ─────────────────────────────────────────────────────────────

    @EventTarget
    public void onScrollLock(EventHotBarScroll e) {
        if (!util.is("Slot Lock") || mc.player == null) return;
        int current = mc.player.getInventory().selectedSlot;
        if (isSlotLocked(current)) {
            e.setCancelled(true);
        }
    }

    /** Возвращает true если данный хотбар-слот (0–8) заблокирован */
    public boolean isSlotLocked(int slot) {
        if (!isEnabled() || !util.is("Slot Lock")) return false;
        return switch (slot) {
            case 0 -> lock1.isEnabled();
            case 1 -> lock2.isEnabled();
            case 2 -> lock3.isEnabled();
            case 3 -> lock4.isEnabled();
            case 4 -> lock5.isEnabled();
            case 5 -> lock6.isEnabled();
            case 6 -> lock7.isEnabled();
            case 7 -> lock8.isEnabled();
            case 8 -> lock9.isEnabled();
            default -> false;
        };
    }

    // ── Item Scroller ─────────────────────────────────────────────────────────
    // Скроллер: при прокрутке колёсика пропускает заблокированные слоты
    // (используется совместно со Slot Lock через другой модуль,
    //  либо просто добавляет задержку между переключениями слотов)

    @EventTarget
    public void onScrollDelay(EventHotBarScroll e) {
        if (!util.is("Item Scroller") || mc.player == null) return;
        if (scrollDelay.getCurrent() <= 0) return;
        if (!scrollTimer.finished((long) scrollDelay.getCurrent())) {
            e.setCancelled(true);
            return;
        }
        scrollTimer.reset();
    }
}
