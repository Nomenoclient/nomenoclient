package ru.cloud.client.modules.impl.misc;

import com.darkmagician6.eventapi.EventTarget;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.PlayerInteractItemC2SPacket;
import net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import ru.cloud.Zenith;
import ru.cloud.base.events.impl.input.EventKey;
import ru.cloud.base.events.impl.player.EventUpdate;
import ru.cloud.client.modules.api.Category;
import ru.cloud.client.modules.api.Module;
import ru.cloud.client.modules.api.ModuleAnnotation;
import ru.cloud.client.modules.api.setting.impl.BooleanSetting;
import ru.cloud.client.modules.api.setting.impl.KeySetting;
import ru.cloud.utility.game.player.PlayerIntersectionUtil;
import ru.cloud.utility.game.player.PlayerInventoryUtil;

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalDouble;

/**
 * FTHelper — быстрое использование способностей FunTime/CopyTime по биндам.
 *
 * Способности:
 *   Трапка       — Netherite Scrap
 *   Дезориентация — Ender Eye
 *   Явная пыль   — Sugar
 *   Пласт        — Dried Kelp
 *   Заморозка    — Snowball
 *
 * Логика:
 *   1. Ищем предмет по отображаемому имени (toLowerCase().contains(keyword)).
 *   2. Если в хотбаре — свапаем слот и кидаем UseItem пакет.
 *   3. Если только в инвентаре — делаем pickItem (swap с текущим слотом), кидаем UseItem,
 *      затем на следующем тике возвращаем слот обратно.
 *   4. Кулдаун отслеживается через ванильный ItemCooldownManager.
 */
@ModuleAnnotation(name = "FTHelper", category = Category.MISC, description = "Помощник для FunTime/CopyTime способностей")
public final class FTHelper extends Module {
    public static final FTHelper INSTANCE = new FTHelper();

    // ── настройки ────────────────────────────────────────────────────────────

    private final BooleanSetting bindMode = new BooleanSetting("Использование по бинду", true);

    private final KeySetting disorientationKey = new KeySetting("Дезориентация", -1, () -> bindMode.isEnabled());
    private final KeySetting trapKey           = new KeySetting("Трапка",         -1, () -> bindMode.isEnabled());
    private final KeySetting sugarKey          = new KeySetting("Явная пыль",     -1, () -> bindMode.isEnabled());
    private final KeySetting plastKey          = new KeySetting("Пласт",          -1, () -> bindMode.isEnabled());
    private final KeySetting freezeKey         = new KeySetting("Заморозка",      -1, () -> bindMode.isEnabled());

    // ── список способностей ───────────────────────────────────────────────────

    private final List<Ability> abilities = new ArrayList<>();

    // ── состояние отложенного возврата слота ──────────────────────────────────

    /** Хотбар-слот куда был свапнут предмет из инвентаря (для возврата) */
    private int pendingRestoreInvSlot  = -1; // инвентарный слот (9–35) куда вернуть
    private int pendingRestoreHotSlot  = -1; // хотбар-слот (0–8) откуда забрать
    /** Задержка между использованиями (мс) */
    private long lastUseTime = 0L;
    private static final long USE_DELAY_MS = 150L;

    private FTHelper() {}

    @Override
    public void onEnable() {
        super.onEnable();
        abilities.clear();
        abilities.add(new Ability("трапка",        Items.NETHERITE_SCRAP,  trapKey,           "Трапка не найдена!",         "Заюзал трапку!",         true));
        abilities.add(new Ability("дезориентация", Items.ENDER_EYE,        disorientationKey, "Дезориентация не найдена!",  "Заюзал дезориентацию!", false));
        abilities.add(new Ability("явная пыль",    Items.SUGAR,            sugarKey,          "Явная пыль не найдена!",     "Заюзал явную пыль!",     true));
        abilities.add(new Ability("пласт",         Items.DRIED_KELP,       plastKey,          "Пласт не найден!",           "Заюзал пласт!",          true));
        abilities.add(new Ability("заморозка",     Items.SNOWBALL,         freezeKey,         "Заморозка не найдена!",      "Заюзал заморозку!",      true));
    }

    @Override
    public void onDisable() {
        abilities.forEach(Ability::reset);
        pendingRestoreInvSlot = -1;
        pendingRestoreHotSlot = -1;
        lastUseTime = 0L;
        super.onDisable();
    }

    // ── события ───────────────────────────────────────────────────────────────

    @EventTarget
    public void onKey(EventKey e) {
        if (!bindMode.isEnabled() || mc.player == null || mc.currentScreen != null) return;
        if (e.getAction() != 1) return;

        for (Ability ability : abilities) {
            if (ability.keySetting.getKeyCode() != -1 && e.is(ability.keySetting.getKeyCode())) {
                ability.queueUse();
            }
        }
    }

    @EventTarget
    public void onUpdate(EventUpdate e) {
        if (mc.player == null) return;

        // Возврат предмета из хотбара обратно в инвентарь (следующий тик после использования)
        if (pendingRestoreInvSlot != -1) {
            restoreSlot();
            return;
        }

        if (!bindMode.isEnabled()) return;

        for (Ability ability : abilities) {
            if (ability.consumeQueuedUse()) {
                triggerAbility(ability);
                break;
            }
        }
    }

    // ── логика использования ──────────────────────────────────────────────────

    private void triggerAbility(Ability ability) {
        if (mc.player == null) return;
        if (System.currentTimeMillis() - lastUseTime < USE_DELAY_MS) return;

        // Проверяем кулдаун через ItemCooldownManager
        if (mc.player.getItemCooldownManager().getCooldownProgress(ability.item.getDefaultStack(), 0f) > 0f) {
            notify("N", ability.name + " в кд");
            return;
        }

        // Ищем сначала в хотбаре (слоты 0–8), потом в инвентаре (9–35)
        int hbSlot  = findSlotByName(ability.keyword, 0, 9);
        int invSlot = findSlotByName(ability.keyword, 9, 36);

        if (hbSlot == -1 && invSlot == -1) {
            notify("M", ability.notFoundMsg);
            return;
        }

        notify("!", ability.successMsg);
        lastUseTime = System.currentTimeMillis();

        if (hbSlot != -1) {
            useFromHotbar(hbSlot, ability.restoreSlot);
        } else {
            useFromInventory(invSlot, ability.restoreSlot);
        }
    }

    /** Использование предмета прямо из хотбара */
    private void useFromHotbar(int hotbarSlot, boolean restore) {
        int prev = mc.player.getInventory().selectedSlot;
        mc.player.networkHandler.sendPacket(new UpdateSelectedSlotC2SPacket(hotbarSlot));
        mc.player.getInventory().selectedSlot = hotbarSlot;
        PlayerIntersectionUtil.sendSequencedPacket(seq ->
                new PlayerInteractItemC2SPacket(Hand.MAIN_HAND, seq,
                        mc.player.getYaw(), mc.player.getPitch()));
        mc.player.swingHand(Hand.MAIN_HAND);
        // Возвращаем предыдущий слот сразу
        if (restore && prev != hotbarSlot) {
            mc.player.networkHandler.sendPacket(new UpdateSelectedSlotC2SPacket(prev));
            mc.player.getInventory().selectedSlot = prev;
        }
    }

    /**
     * Использование предмета из инвентаря (слоты 9–35).
     * SWAP action: инвентарный слот ↔ хотбар-слот → используем → на следующем тике свапаем обратно.
     */
    private void useFromInventory(int invSlot, boolean restore) {
        int hotbar = mc.player.getInventory().selectedSlot;

        // SWAP: кладём предмет из инвентаря в текущий хотбар-слот
        PlayerInventoryUtil.clickSlot(invSlot, hotbar, net.minecraft.screen.slot.SlotActionType.SWAP, false);

        // Используем
        PlayerIntersectionUtil.sendSequencedPacket(seq ->
                new PlayerInteractItemC2SPacket(Hand.MAIN_HAND, seq,
                        mc.player.getYaw(), mc.player.getPitch()));
        mc.player.swingHand(Hand.MAIN_HAND);

        if (restore) {
            // Запоминаем оба слота для возврата на следующем тике
            pendingRestoreInvSlot = invSlot;
            pendingRestoreHotSlot = hotbar;
        }
    }

    /** Возврат предмета из хотбара обратно в инвентарь */
    private void restoreSlot() {
        if (mc.player == null) {
            pendingRestoreInvSlot = -1;
            pendingRestoreHotSlot = -1;
            return;
        }
        // SWAP обратно: хотбар-слот ↔ инвентарный слот (используем сохранённый hotbar-слот)
        PlayerInventoryUtil.clickSlot(pendingRestoreInvSlot, pendingRestoreHotSlot,
                net.minecraft.screen.slot.SlotActionType.SWAP, false);
        PlayerInventoryUtil.closeScreen(true);

        pendingRestoreInvSlot = -1;
        pendingRestoreHotSlot = -1;
    }

    // ── поиск предмета по имени ───────────────────────────────────────────────

    /**
     * Ищет предмет в инвентаре по отображаемому имени (contains keyword).
     * @param keyword  ключевое слово (нижний регистр)
     * @param from     начальный слот инвентаря (включительно)
     * @param to       конечный слот инвентаря (исключительно)
     * @return индекс слота или -1
     */
    private int findSlotByName(String keyword, int from, int to) {
        for (int i = from; i < to; i++) {
            ItemStack stack = mc.player.getInventory().getStack(i);
            if (stack.isEmpty()) continue;
            String name = stack.getName().getString().toLowerCase();
            if (name.contains(keyword)) return i;
        }
        return -1;
    }

    // ── HUD данные ────────────────────────────────────────────────────────────

    /**
     * Возвращает состояния способностей для HUD-элемента.
     * Вызывается из рендер-потока.
     */
    public List<HudAbilityState> getHudData(float partialTicks) {
        if (!bindMode.isEnabled() || mc.player == null) {
            abilities.forEach(Ability::resetCooldown);
            return List.of();
        }

        List<HudAbilityState> states = new ArrayList<>();
        for (Ability ability : abilities) {
            int keyCode = ability.keySetting.getKeyCode();
            if (keyCode == -1) {
                ability.resetCooldown();
                continue;
            }
            String keyName = resolveKeyName(keyCode);
            double ratio = mc.player.getItemCooldownManager().getCooldownProgress(
                    ability.item.getDefaultStack(), partialTicks);
            OptionalDouble cooldown = ability.updateCooldown(ratio);
            Double seconds = cooldown.isPresent() ? cooldown.getAsDouble() : null;
            states.add(new HudAbilityState(ability.iconStack.copy(), keyName, seconds));
        }
        return states;
    }

    // ── утилиты ───────────────────────────────────────────────────────────────

    private void notify(String icon, String msg) {
        var theme = Zenith.getInstance().getThemeManager().getCurrentTheme();
        Zenith.getInstance().getNotifyManager().addNotification(icon,
                Text.literal(msg).setStyle(Style.EMPTY.withColor(theme.getWhite().getRGB())));
    }

    private static String resolveKeyName(int keyCode) {
        // GLFW mouse buttons: GLFW_MOUSE_BUTTON_1 = 0, но в KeySetting мышь хранится как отрицательные
        if (keyCode == -100) return "Mouse1";
        if (keyCode == -99)  return "Mouse2";
        if (keyCode == -98)  return "Mouse3";
        if (keyCode < 0)     return "Mouse" + Math.max(1, keyCode + 101);
        // Для клавиш — используем GLFW имя
        String name = org.lwjgl.glfw.GLFW.glfwGetKeyName(keyCode, 0);
        if (name != null && !name.isEmpty()) return name.toUpperCase();
        return "Key" + keyCode;
    }

    // ── вложенные классы ──────────────────────────────────────────────────────

    public static class HudAbilityState {
        private final ItemStack itemStack;
        private final String    keyName;
        private final Double    cooldownSeconds;

        public HudAbilityState(ItemStack itemStack, String keyName, Double cooldownSeconds) {
            this.itemStack       = itemStack;
            this.keyName         = keyName;
            this.cooldownSeconds = cooldownSeconds;
        }

        public ItemStack getItemStack()    { return itemStack; }
        public String    getKeyName()      { return keyName; }
        public boolean   hasCooldown()     { return cooldownSeconds != null && cooldownSeconds > 0; }
        public double    getCooldownSeconds() { return cooldownSeconds != null ? cooldownSeconds : 0.0; }
    }

    private static class Ability {
        final String     name;
        final String     keyword;
        final Item       item;
        final KeySetting keySetting;
        final String     notFoundMsg;
        final String     successMsg;
        final boolean    restoreSlot;
        final ItemStack  iconStack;

        private boolean queuedUse;
        private final CooldownWatch cooldownWatch = new CooldownWatch();

        Ability(String keyword, Item item, KeySetting keySetting,
                String notFoundMsg, String successMsg, boolean restoreSlot) {
            this.name        = keyword;
            this.keyword     = keyword;
            this.item        = item;
            this.keySetting  = keySetting;
            this.notFoundMsg = notFoundMsg;
            this.successMsg  = successMsg;
            this.restoreSlot = restoreSlot;
            this.iconStack   = new ItemStack(item);
        }

        void queueUse()  { queuedUse = true; }

        boolean consumeQueuedUse() {
            if (!queuedUse) return false;
            queuedUse = false;
            return true;
        }

        void reset() {
            queuedUse = false;
            cooldownWatch.reset();
        }

        OptionalDouble updateCooldown(double ratio) { return cooldownWatch.update(ratio); }
        void resetCooldown() { cooldownWatch.reset(); }
    }

    /**
     * Отслеживает оставшееся время кулдауна по убывающему ratio (1→0).
     * Вычисляет полную длительность кулдауна по первому изменению ratio,
     * затем считает оставшееся время через System.currentTimeMillis().
     */
    private static class CooldownWatch {
        private boolean active;
        private long    startTimeMs;
        private Double  totalDurationMs;

        OptionalDouble update(double ratio) {
            long now = System.currentTimeMillis();

            if (ratio <= 0) {
                reset();
                return OptionalDouble.empty();
            }

            if (!active) {
                active      = true;
                startTimeMs = now;
                totalDurationMs = null;
                return OptionalDouble.empty();
            }

            if (totalDurationMs == null && ratio < 0.98d) {
                double elapsed     = now - startTimeMs;
                double denominator = 1.0d - ratio;
                if (denominator > 0 && elapsed > 0) {
                    totalDurationMs = elapsed / denominator;
                }
            }

            if (totalDurationMs == null) return OptionalDouble.empty();

            double elapsed   = now - startTimeMs;
            double remaining = Math.max(0.0d, totalDurationMs - elapsed);

            if (remaining <= 0.0d) {
                reset();
                return OptionalDouble.empty();
            }

            return OptionalDouble.of(remaining / 1000.0d);
        }

        void reset() {
            active          = false;
            totalDurationMs = null;
        }
    }
}
