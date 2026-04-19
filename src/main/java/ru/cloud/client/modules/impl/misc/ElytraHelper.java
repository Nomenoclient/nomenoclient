package ru.cloud.client.modules.impl.misc;

import com.darkmagician6.eventapi.EventTarget;
import lombok.AccessLevel;
import lombok.experimental.FieldDefaults;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import ru.cloud.Zenith;
import ru.cloud.base.events.impl.input.EventKey;
import ru.cloud.base.events.impl.player.EventUpdate;
import ru.cloud.base.request.ScriptManager;
import ru.cloud.client.modules.api.Category;
import ru.cloud.client.modules.api.Module;
import ru.cloud.client.modules.api.ModuleAnnotation;
import ru.cloud.client.modules.api.setting.impl.BooleanSetting;
import ru.cloud.client.modules.api.setting.impl.KeySetting;
import ru.cloud.client.modules.impl.movement.ElytraRecast;
import ru.cloud.utility.game.player.MovingUtil;
import ru.cloud.utility.game.player.PlayerIntersectionUtil;
import ru.cloud.utility.game.player.PlayerInventoryUtil;

import java.util.List;
import java.util.Objects;

@FieldDefaults(level = AccessLevel.PRIVATE)
@ModuleAnnotation(name = "ElytraHelper", category = Category.MISC, description = "Помощник для элитр")
public final class ElytraHelper extends Module {

    public static final ElytraHelper INSTANCE = new ElytraHelper();
    private ElytraHelper() {}

    final KeySetting elytraKey    = new KeySetting("Кнопка свапа");
    final KeySetting fireworkKey  = new KeySetting("Кнопка фейерверка");

    final BooleanSetting autoRecast  = new BooleanSetting("Авто взлет", "Автоматически начинает полёт на элитрах", true);
    final BooleanSetting quickLaunch = new BooleanSetting("Быстрый взлет", "Использует фейерверк сразу после взлёта", false,
            autoRecast::isEnabled);
    final BooleanSetting startBoost  = new BooleanSetting("Быстрый старт", "При свапе на элитры — прыгает и кидает фейерверк", false);
    final BooleanSetting ctBypass    = new BooleanSetting("Надевать в кт", "Обходит запрет свапа в кт через SWAP-пакет", false);

    // ScriptTask для отложенных шагов (прыжок → взлёт → фейерверк)
    final ScriptManager.ScriptTask script = new ScriptManager.ScriptTask();

    // Состояние ожидания свапа фейерверка в хотбар
    boolean waitingForFirework = false;
    int     fireworkTargetSlot = -1;
    int     fireworkWaitTicks  = 0;

    @EventTarget
    public void onKey(EventKey e) {
        if (mc.player == null) return;

        // --- Свап нагрудника / элитры ---
        if (e.isKeyDown(elytraKey.getKeyCode())) {
            if (!script.isCompleted()) return;

            if (ctBypass.isEnabled()) {
                swapChestBypass();
            } else {
                Slot slot = findChestSlot();
                if (slot == null) return;

                boolean swappingToElytra = slot.getStack().getItem() == Items.ELYTRA;
                PlayerInventoryUtil.moveItem(slot, 6, true);

                if (startBoost.isEnabled() && swappingToElytra) {
                    Slot rocket = PlayerInventoryUtil.getSlot(Items.FIREWORK_ROCKET);
                    if (rocket != null) {
                        Zenith.getInstance().getScriptManager().addTask(
                                script.schedule(EventUpdate.class, ev -> {
                                    if (mc.player.isOnGround()) mc.player.jump();
                                    return true;
                                }).schedule(EventUpdate.class, ev -> {
                                    return true; // ждём тик
                                }).schedule(EventUpdate.class, ev -> {
                                    return true;
                                }).schedule(EventUpdate.class, ev -> {
                                    if (!mc.player.isGliding()) PlayerIntersectionUtil.startFallFlying();
                                    return true;
                                }).schedule(EventUpdate.class, ev -> {
                                    useFirework();
                                    return true;
                                })
                        );
                    }
                }
            }
        }

        // --- Фейерверк в полёте ---
        if (e.isKeyDown(fireworkKey.getKeyCode()) && mc.player.isGliding()) {
            useFirework();
        }
    }

    @EventTarget
    public void onUpdate(EventUpdate e) {
        if (mc.player == null) return;

        // Ожидание свапа фейерверка в хотбар
        if (waitingForFirework) {
            fireworkWaitTicks++;
            ItemStack stack = mc.player.getInventory().getStack(fireworkTargetSlot);
            if (stack.isOf(Items.FIREWORK_ROCKET)) {
                if (!isFireworkOnCooldown()) {
                    PlayerInventoryUtil.swapAndUse(Items.FIREWORK_ROCKET);
                }
                resetFireworkWait();
            } else if (fireworkWaitTicks > 5) {
                resetFireworkWait();
            }
            return;
        }

        // Авто взлёт
        if (!autoRecast.isEnabled()) return;
        if (!mc.player.getEquippedStack(EquipmentSlot.CHEST).isOf(Items.ELYTRA)) return;
        if (mc.player.isTouchingWater()) return;

        boolean skipRecast = ElytraRecast.INSTANCE.isEnabled()
                && (mc.player.isUsingItem() || !MovingUtil.hasPlayerMovement());

        if (!skipRecast) {
            if (mc.player.isOnGround()) {
                mc.options.jumpKey.setPressed(true);
            } else if (!mc.player.isGliding()) {
                PlayerIntersectionUtil.startFallFlying();
                if (quickLaunch.isEnabled()) {
                    useFirework();
                }
            }
        }
    }

    // ---- helpers ----

    private void useFirework() {
        if (mc.player == null || !mc.player.isGliding()) return;

        if (isFireworkOnCooldown()) {
            notifyCooldown();
            return;
        }

        // Есть в хотбаре — используем сразу
        Slot hotbarSlot = PlayerInventoryUtil.getSlot(
                s -> s.getStack().isOf(Items.FIREWORK_ROCKET) && isHotbarSlot(s)
        );
        if (hotbarSlot != null) {
            PlayerInventoryUtil.swapAndUse(Items.FIREWORK_ROCKET);
            return;
        }

        // Ищем в инвентаре и свапаем в хотбар
        Slot invSlot = PlayerInventoryUtil.getSlot(Items.FIREWORK_ROCKET);
        if (invSlot == null) {
            notify("M", "Фейерверк не найден");
            return;
        }

        // Находим свободный слот хотбара
        int freeHotbar = findFreeHotbarIndex();
        if (freeHotbar == -1) freeHotbar = mc.player.getInventory().selectedSlot;

        PlayerInventoryUtil.moveItem(invSlot, freeHotbar, false, false);
        waitingForFirework = true;
        fireworkTargetSlot = freeHotbar;
        fireworkWaitTicks  = 0;
    }

    /** Свап через SWAP-пакет (обход запрета в кт) */
    private void swapChestBypass() {
        ItemStack chest = mc.player.getEquippedStack(EquipmentSlot.CHEST);
        if (chest.isOf(Items.ELYTRA)) {
            int slot = findItemIndex(Items.NETHERITE_CHESTPLATE, Items.DIAMOND_CHESTPLATE,
                    Items.IRON_CHESTPLATE, Items.CHAINMAIL_CHESTPLATE,
                    Items.GOLDEN_CHESTPLATE, Items.LEATHER_CHESTPLATE);
            if (slot == -1) { notify("M", "Нагрудник не найден"); return; }
            PlayerInventoryUtil.clickSlot(toScreenSlot(slot), 38, SlotActionType.SWAP, false);
        } else {
            int slot = findItemIndex(Items.ELYTRA);
            if (slot == -1) { notify("M", "Элитра не найдена"); return; }
            PlayerInventoryUtil.clickSlot(toScreenSlot(slot), 38, SlotActionType.SWAP, false);
        }
    }

    private Slot findChestSlot() {
        if (Objects.requireNonNull(mc.player).getEquippedStack(EquipmentSlot.CHEST).isOf(Items.ELYTRA)) {
            return PlayerInventoryUtil.getSlot(List.of(
                    Items.NETHERITE_CHESTPLATE, Items.DIAMOND_CHESTPLATE,
                    Items.IRON_CHESTPLATE, Items.CHAINMAIL_CHESTPLATE,
                    Items.GOLDEN_CHESTPLATE, Items.LEATHER_CHESTPLATE
            ));
        }
        return PlayerInventoryUtil.getSlot(Items.ELYTRA);
    }

    private boolean isFireworkOnCooldown() {
        return mc.player.getItemCooldownManager().getCooldownProgress(
                Items.FIREWORK_ROCKET.getDefaultStack(), 0f) > 0;
    }

    private void notifyCooldown() {
        notify("N", "Фейерверк в кд");
    }

    private void notify(String icon, String msg) {
        var theme = Zenith.getInstance().getThemeManager().getCurrentTheme();
        Zenith.getInstance().getNotifyManager().addNotification(icon,
                Text.literal(msg).setStyle(Style.EMPTY.withColor(theme.getWhite().getRGB())));
    }

    private boolean isHotbarSlot(Slot s) {
        // слоты хотбара в screenHandler: индексы 36–44 (для стандартного инвентаря)
        return s.id >= 36 && s.id <= 44;
    }

    private int findFreeHotbarIndex() {
        for (int i = 0; i < 9; i++) {
            if (mc.player.getInventory().getStack(i).isEmpty()) return i;
        }
        return -1;
    }

    /** Ищет первый слот инвентаря (0–35) с одним из предметов, возвращает индекс */
    private int findItemIndex(Item... items) {
        for (Item item : items) {
            for (int i = 0; i < 36; i++) {
                if (mc.player.getInventory().getStack(i).isOf(item)) return i;
            }
        }
        return -1;
    }

    /** Конвертирует индекс инвентаря (0–35) в id слота screenHandler */
    private int toScreenSlot(int invIndex) {
        if (invIndex < 9) return invIndex + 36; // хотбар
        return invIndex;                         // основной инвентарь
    }

    private void resetFireworkWait() {
        waitingForFirework = false;
        fireworkTargetSlot = -1;
        fireworkWaitTicks  = 0;
    }
}
