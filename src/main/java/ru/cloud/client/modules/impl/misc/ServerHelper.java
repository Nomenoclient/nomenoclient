package ru.cloud.client.modules.impl.misc;

import com.darkmagician6.eventapi.EventTarget;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.gui.screen.ingame.GenericContainerScreen;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.passive.MerchantEntity;
import net.minecraft.entity.player.ItemCooldownManager;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.s2c.play.*;
import net.minecraft.screen.slot.Slot;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import org.apache.commons.lang3.StringUtils;
import ru.cloud.base.events.impl.input.EventSetScreen;
import ru.cloud.base.events.impl.player.EventUpdate;
import ru.cloud.base.events.impl.render.EventRender2D;
import ru.cloud.base.events.impl.render.EventRender3D;
import ru.cloud.base.events.impl.server.EventChatReceive;
import ru.cloud.base.events.impl.server.EventPacket;
import ru.cloud.base.font.Fonts;
import ru.cloud.client.modules.api.Category;
import ru.cloud.client.modules.api.Module;
import ru.cloud.client.modules.api.ModuleAnnotation;
import ru.cloud.client.modules.api.setting.impl.BooleanSetting;
import ru.cloud.client.modules.api.setting.impl.KeySetting;
import ru.cloud.client.modules.api.setting.impl.ModeSetting;
import ru.cloud.client.modules.api.setting.impl.MultiBooleanSetting;
import ru.cloud.utility.game.player.PlayerIntersectionUtil;
import ru.cloud.utility.game.player.PlayerInventoryUtil;
import ru.cloud.utility.game.player.rotation.RotationUtil;
import ru.cloud.utility.math.MathUtil;
import ru.cloud.utility.math.ProjectionUtil;
import ru.cloud.utility.math.Timer;
import ru.cloud.utility.render.display.base.BorderRadius;
import ru.cloud.utility.render.display.base.color.ColorRGBA;
import ru.cloud.utility.render.display.base.color.ColorUtil;
import ru.cloud.utility.render.level.Render3DUtil;

import java.util.*;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

@ModuleAnnotation(name = "ServerHelper", category = Category.MISC, description = "Помощник для серверов")
public final class ServerHelper extends Module {

    public static final ServerHelper INSTANCE = new ServerHelper();

    // ─── Settings ────────────────────────────────────────────────────────────────

    private final ModeSetting mode = new ModeSetting("Тип сервера", "ReallyWorld", "HolyWorld", "FunTime");

    private final MultiBooleanSetting functions = new MultiBooleanSetting("Функции",
            new MultiBooleanSetting.Value("Хоткеи", true),
            new MultiBooleanSetting.Value("Таймеры", false)
    );

    private final BooleanSetting autoLootSetting = new BooleanSetting("Авто лут",
            "Кража лута с ботов на ивенте", true,
            () -> mode.is("HolyWorld"));

    private final BooleanSetting autoShulkerSetting = new BooleanSetting("Авто шалкер",
            "Автоматически кладет лут в шалкер", true,
            () -> mode.is("HolyWorld"));

    private final BooleanSetting autoRepairSetting = new BooleanSetting("Авто ремонт",
            "Авто ремонтирует броню пузырем опыта при низкой прочности", true,
            () -> mode.is("HolyWorld"));

    private final BooleanSetting legitSetting = new BooleanSetting("Легит",
            "Легитное использование предметов (без свапа)", true,
            () -> functions.isEnable("Хоткеи"));

    private final BooleanSetting autoPointSetting = new BooleanSetting("Авто поинт",
            "Отображает информацию об ивентах", true,
            () -> mode.is("FunTime"));

    // ─── Key bindings — FunTime ──────────────────────────────────────────────────

    private final KeySetting keyDisorientation = new KeySetting("Дезориентация", -1,
            () -> functions.isEnable("Хоткеи") && mode.is("FunTime"));
    private final KeySetting keyTrap = new KeySetting("Трапка", -1,
            () -> functions.isEnable("Хоткеи") && mode.is("FunTime"));
    private final KeySetting keySugar = new KeySetting("Явная пыль", -1,
            () -> functions.isEnable("Хоткеи") && mode.is("FunTime"));
    private final KeySetting keyFireSwirl = new KeySetting("Огненный смерч", -1,
            () -> functions.isEnable("Хоткеи") && mode.is("FunTime"));
    private final KeySetting keyPlast = new KeySetting("Пласт", -1,
            () -> functions.isEnable("Хоткеи") && mode.is("FunTime"));
    private final KeySetting keyBojAura = new KeySetting("Божья аура", -1,
            () -> functions.isEnable("Хоткеи") && mode.is("FunTime"));
    private final KeySetting keySnow = new KeySetting("Снежок заморозка", -1,
            () -> functions.isEnable("Хоткеи") && (mode.is("FunTime") || mode.is("HolyWorld")));

    // ─── Key bindings — HolyWorld ────────────────────────────────────────────────

    private final KeySetting keyDTrap = new KeySetting("Взрывная трапка", -1,
            () -> functions.isEnable("Хоткеи") && mode.is("HolyWorld"));
    private final KeySetting keyTrapHoly = new KeySetting("Обычная трапка", -1,
            () -> functions.isEnable("Хоткеи") && mode.is("HolyWorld"));
    private final KeySetting keyStan = new KeySetting("Стан", -1,
            () -> functions.isEnable("Хоткеи") && mode.is("HolyWorld"));
    private final KeySetting keyDItem = new KeySetting("Взрывная штучка", -1,
            () -> functions.isEnable("Хоткеи") && mode.is("HolyWorld"));
    private final KeySetting keyTikva = new KeySetting("Светильник Джека", -1,
            () -> functions.isEnable("Хоткеи") && mode.is("HolyWorld"));
    private final KeySetting keyExp = new KeySetting("Пузырь опыта", -1,
            () -> functions.isEnable("Хоткеи") && mode.is("HolyWorld"));
    private final KeySetting keyShulker1 = new KeySetting("Рюкзак 1 уровня", -1,
            () -> functions.isEnable("Хоткеи") && mode.is("HolyWorld"));
    private final KeySetting keyShulker2 = new KeySetting("Рюкзак 2 уровня", -1,
            () -> functions.isEnable("Хоткеи") && mode.is("HolyWorld"));
    private final KeySetting keyShulker3 = new KeySetting("Рюкзак 3 уровня", -1,
            () -> functions.isEnable("Хоткеи") && mode.is("HolyWorld"));
    private final KeySetting keyShulker4 = new KeySetting("Рюкзак 4 уровня", -1,
            () -> functions.isEnable("Хоткеи") && mode.is("HolyWorld"));

    // ─── Key bindings — ReallyWorld ──────────────────────────────────────────────

    private final KeySetting keyAntiFlight = new KeySetting("Анти полет", -1,
            () -> functions.isEnable("Хоткеи") && mode.is("ReallyWorld"));
    private final KeySetting keyExpScroll = new KeySetting("Свиток опыта", -1,
            () -> functions.isEnable("Хоткеи") && mode.is("ReallyWorld"));

    // ─── Key bindings — зелья (всегда скрыты в GUI, управляются вручную) ─────────

    private final KeySetting keyOtriga = new KeySetting("Зелье отрыжки", -1, () -> false);
    private final KeySetting keySerka = new KeySetting("Зелье серной кислоты", -1, () -> false);
    private final KeySetting keyVspihka = new KeySetting("Зелье вспышки", -1, () -> false);
    private final KeySetting keyMochaFlesha = new KeySetting("Зелье мочи Флеша", -1, () -> false);
    private final KeySetting keyPobedilka = new KeySetting("Зелье победителя", -1, () -> false);
    private final KeySetting keyAgent = new KeySetting("Зелье агента", -1, () -> false);
    private final KeySetting keyMedik = new KeySetting("Зелье медика", -1, () -> false);
    private final KeySetting keyKiller = new KeySetting("Зелье киллера", -1, () -> false);

    // ─── Inner types ─────────────────────────────────────────────────────────────

    private static class ServerEvent {
        final String name, lvl, owner;
        final Vec3d center;
        final int duration, delay;
        final long createdAt;

        ServerEvent(String name, String lvl, String owner, Vec3d center, int duration, int delay) {
            this.name = name; this.lvl = lvl; this.owner = owner;
            this.center = center; this.duration = duration; this.delay = delay;
            this.createdAt = System.currentTimeMillis();
        }
    }

    /** Таймер расходника (трапка/пласт) с позицией в мире */
    private static class ConsumableTimer {
        final long expireAt;
        final Vec3d pos;
        final String name;

        ConsumableTimer(long expireAt, Vec3d pos, String name) {
            this.expireAt = expireAt; this.pos = pos; this.name = name;
        }
    }

    private static class ItemInfo {
        final String searchName;
        final Item item;
        final String displayName;
        final KeySetting key;
        final float distance;

        ItemInfo(String searchName, Item item, String displayName, KeySetting key, float distance) {
            this.searchName = searchName; this.item = item;
            this.displayName = displayName; this.key = key; this.distance = distance;
        }
    }

    // ─── State ───────────────────────────────────────────────────────────────────

    private final List<ItemInfo> itemInfos = new ArrayList<>();
    private final List<ServerEvent> serverEvents = new ArrayList<>();
    private final List<ConsumableTimer> consumableTimers = new ArrayList<>();
    private final Map<String, Boolean> lastKeyStates = new HashMap<>();
    private final Map<Integer, Item> stacks = new HashMap<>();

    private final Timer itemsWatch = new Timer();
    private final Timer shulkerWatch = new Timer();
    private final Timer repairWatch = new Timer();

    private boolean shulkerScriptPending = false;

    private final ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(1);

    private ServerHelper() {}

    // ─── Lifecycle ───────────────────────────────────────────────────────────────

    @Override
    public void onEnable() {
        super.onEnable();
        stacks.clear();
        lastKeyStates.replaceAll((k, v) -> false);
        shulkerScriptPending = false;
        initItemInfos();
    }

    @Override
    public void onDisable() {
        super.onDisable();
        lastKeyStates.replaceAll((k, v) -> false);
    }

    private void initItemInfos() {
        itemInfos.clear();
        // FunTime
        itemInfos.add(new ItemInfo("дезориентация", Items.ENDER_EYE,         "Дезориентация",    keyDisorientation, 10));
        itemInfos.add(new ItemInfo("явная",          Items.SUGAR,             "Явная пыль",       keySugar,          10));
        itemInfos.add(new ItemInfo("божья аура",     Items.PHANTOM_MEMBRANE,  "Божья аура",       keyBojAura,         0));
        itemInfos.add(new ItemInfo("снежок",         Items.SNOWBALL,          "Снежок заморозка", keySnow,            0));
        itemInfos.add(new ItemInfo("пласт",          Items.DRIED_KELP,        "Пласт",            keyPlast,           0));
        itemInfos.add(new ItemInfo("трапка",         Items.NETHERITE_SCRAP,   "Трапка",           keyTrap,            0));
        itemInfos.add(new ItemInfo("огненный смерч", Items.FIRE_CHARGE,       "Огненный смерч",   keyFireSwirl,      10));
        // HolyWorld
        itemInfos.add(new ItemInfo("взрывная трапка",Items.PRISMARINE_SHARD,  "Взрывная трапка",  keyDTrap,           5));
        itemInfos.add(new ItemInfo("трапка",         Items.POPPED_CHORUS_FRUIT,"Обычная трапка",  keyTrapHoly,        0));
        itemInfos.add(new ItemInfo("стан",           Items.NETHER_STAR,       "Стан",             keyStan,           30));
        itemInfos.add(new ItemInfo("взрывная штучка",Items.FIRE_CHARGE,       "Взрывная штучка",  keyDItem,           5));
        itemInfos.add(new ItemInfo("светильник",     Items.JACK_O_LANTERN,    "Светильник Джека", keyTikva,           0));
        itemInfos.add(new ItemInfo("пузырь опыта",   Items.EXPERIENCE_BOTTLE, "Пузырь опыта",     keyExp,             0));
        itemInfos.add(new ItemInfo("рюкзак (i)",     Items.PINK_SHULKER_BOX,  "Рюкзак 1 уровня",  keyShulker1,        0));
        itemInfos.add(new ItemInfo("рюкзак (ii)",    Items.BLUE_SHULKER_BOX,  "Рюкзак 2 уровня",  keyShulker2,        0));
        itemInfos.add(new ItemInfo("рюкзак (iii)",   Items.RED_SHULKER_BOX,   "Рюкзак 3 уровня",  keyShulker3,        0));
        itemInfos.add(new ItemInfo("рюкзак (iv)",    Items.PINK_SHULKER_BOX,  "Рюкзак 4 уровня",  keyShulker4,        0));
        // ReallyWorld
        itemInfos.add(new ItemInfo("анти полет",     Items.FIREWORK_STAR,     "Анти полет",       keyAntiFlight,      0));
        itemInfos.add(new ItemInfo("свиток опыта",   Items.FLOWER_BANNER_PATTERN,"Свиток опыта",  keyExpScroll,       0));
        // Зелья
        itemInfos.add(new ItemInfo("отрыжки",        Items.SPLASH_POTION,     "Зелье отрыжки",    keyOtriga,          0));
        itemInfos.add(new ItemInfo("серная",         Items.SPLASH_POTION,     "Зелье серной кислоты", keySerka,       0));
        itemInfos.add(new ItemInfo("вспышка",        Items.SPLASH_POTION,     "Зелье вспышки",    keyVspihka,         0));
        itemInfos.add(new ItemInfo("моча флеша",     Items.SPLASH_POTION,     "Зелье мочи Флеша", keyMochaFlesha,     0));
        itemInfos.add(new ItemInfo("победителя",     Items.SPLASH_POTION,     "Зелье победителя", keyPobedilka,       0));
        itemInfos.add(new ItemInfo("агента",         Items.SPLASH_POTION,     "Зелье агента",     keyAgent,           0));
        itemInfos.add(new ItemInfo("медика",         Items.SPLASH_POTION,     "Зелье медика",     keyMedik,           0));
        itemInfos.add(new ItemInfo("киллера",        Items.SPLASH_POTION,     "Зелье киллера",    keyKiller,          0));
        itemInfos.forEach(info -> lastKeyStates.put(info.displayName, false));
    }

    // ─── Helpers ─────────────────────────────────────────────────────────────────

    private void addEvent(String name, String lvl, String owner, Vec3d center, int duration, int delay) {
        serverEvents.removeIf(e -> e.name.equals(name));
        serverEvents.add(new ServerEvent(name, lvl, owner, center, duration, delay));
    }

    private void addConsumable(Vec3d pos, String name, long durationMs) {
        consumableTimers.removeIf(t -> t.pos.equals(pos));
        consumableTimers.add(new ConsumableTimer(System.currentTimeMillis() + durationMs, pos, name));
    }

    private double blockDist(BlockPos a, BlockPos b) {
        double dx = a.getX() - b.getX(), dy = a.getY() - b.getY(), dz = a.getZ() - b.getZ();
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    private List<BlockPos> getCube(BlockPos center, int xzRadius, int yRadius) {
        List<BlockPos> list = new ArrayList<>();
        for (int x = -xzRadius; x <= xzRadius; x++)
            for (int y = -yRadius; y <= yRadius; y++)
                for (int z = -xzRadius; z <= xzRadius; z++)
                    list.add(center.add(x, y, z));
        return list;
    }

    // ─── Packet handler ──────────────────────────────────────────────────────────

    @EventTarget
    public void onPacket(EventPacket e) {
        if (PlayerIntersectionUtil.nullCheck() || !e.isReceive()) return;

        // Авто-шалкер: отслеживаем подобранные предметы
        if (e.getPacket() instanceof ItemPickupAnimationS2CPacket item
                && autoShulkerSetting.isEnabled() && autoShulkerSetting.isVisible()
                && item.getCollectorEntityId() == mc.player.getId()
                && mc.world.getEntityById(item.getEntityId()) instanceof ItemEntity entity) {
            ItemStack stack = entity.getStack();
            if (stack.get(DataComponentTypes.CONTAINER) == null) {
                stacks.put(-((int) MathUtil.getRandom(1, 999999999)), stack.getItem());
                shulkerWatch.reset();
            }
        }

        if (e.getPacket() instanceof ScreenHandlerSlotUpdateS2CPacket slot && slot.getSyncId() == 0) {
            Item item = slot.getStack().getItem();
            stacks.entrySet().stream()
                    .filter(entry -> entry.getKey() < 0 && entry.getValue().equals(item))
                    .findFirst()
                    .ifPresent(entry -> {
                        stacks.put(slot.getSlot() + 18, item);
                        stacks.remove(entry.getKey());
                    });
        }

        if (e.getPacket() instanceof OpenScreenS2CPacket openScreen
                && openScreen.getName().getString().contains("Рюкзак")
                && !stacks.isEmpty()) {
            shulkerScriptPending = true;
        }

        // Таймеры расходников (FunTime) — логика из AssistantModule
        if (!functions.isEnable("Таймеры") || !mode.is("FunTime")) return;

        if (e.getPacket() instanceof PlaySoundS2CPacket soundPacket) {
            String soundId = soundPacket.getSound().getIdAsString();

            // Звук поршня = трапка, 15 секунд
            if (soundId.equals("minecraft:block.piston.contract")) {
                Vec3d pos = Vec3d.ofCenter(new BlockPos(
                        (int) soundPacket.getX(), (int) soundPacket.getY(), (int) soundPacket.getZ()));
                addConsumable(pos, "Трапка", 15_000);
            }

            // Звук наковальни = пласт или трапка, определяем по кобблстоуну рядом
            if (soundId.equals("minecraft:block.anvil.place")) {
                BlockPos soundPos = new BlockPos(
                        (int) soundPacket.getX(), (int) soundPacket.getY(), (int) soundPacket.getZ());
                long detectDelay = 250;
                scheduler.schedule(() -> {
                    if (mc.world == null) return;
                    getCube(soundPos, 4, 4).stream()
                            .filter(pos -> blockDist(soundPos, pos) > 2
                                    && mc.world.getBlockState(pos).getBlock() == Blocks.COBBLESTONE)
                            .min(Comparator.comparingDouble(pos -> blockDist(soundPos, pos)))
                            .ifPresent(pos -> {
                                // Если рядом уже есть наковальня — это не то
                                if (getCube(pos, 1, 1).stream()
                                        .anyMatch(p -> mc.world.getBlockState(p).getBlock() == Blocks.ANVIL)) return;

                                long solidCount = getCube(pos, 1, 1).stream()
                                        .filter(p -> {
                                            BlockState s = mc.world.getBlockState(p);
                                            return !s.isAir() && s.isSolidBlock(mc.world, p);
                                        }).count();

                                if (solidCount == 18 || solidCount == 15 || solidCount == 5) {
                                    long durationMs = (solidCount == 18 || solidCount == 15) ? 20_000 : 15_000;
                                    String timerName = (solidCount == 18 || solidCount == 15) ? "Пласт" : "Трапка";
                                    double yOffset = solidCount == 5 ? -1.5 : 0;
                                    Vec3d timerPos = Vec3d.ofCenter(pos).add(0, yOffset, 0);
                                    addConsumable(timerPos, timerName, durationMs - detectDelay);
                                }
                            });
                }, detectDelay, TimeUnit.MILLISECONDS);
            }
        }
    }

    // ─── Chat handler ────────────────────────────────────────────────────────────

    @EventTarget
    public void onChat(EventChatReceive e) {
        if (PlayerIntersectionUtil.nullCheck()) return;
        String message = e.getMessage().getString();
        String contentString = e.getMessage().toString();

        if (autoPointSetting.isEnabled() && autoPointSetting.isVisible()) {
            String name = StringUtils.substringBetween(message, "||| [", "] ");
            if (name != null) {
                String position = StringUtils.substringBetween(contentString, "value='/gps ", "'");
                String lvl = StringUtils.substringBetween(message, "Уровень лута: ", "\n ║");
                String owner = StringUtils.substringBetween(message, "Призван игроком: ", "\n ║");
                if (position != null) {
                    String[] pose = position.split(" ");
                    Vec3d center = BlockPos.ofFloored(
                            Integer.parseInt(pose[0]), Integer.parseInt(pose[1]), Integer.parseInt(pose[2])
                    ).toCenterPos();
                    switch (name) {
                        case "Мистический сундук"                          -> addEvent(name, lvl, owner, center, 300, 0);
                        case "Вулкан"                                      -> addEvent(name, lvl, owner, center, 300, 120);
                        case "Метеоритный дождь", "Маяк убийца", "Мистический Алтарь"
                                                                           -> addEvent(name, lvl, owner, center, 360, 0);
                        case "Загадочный маяк"                             -> addEvent(name, lvl, owner, center, 60, 180);
                    }
                } else {
                    switch (name) {
                        case "Сундук смерти" -> addEvent(name, lvl, owner,
                                BlockPos.ofFloored(-155, 64, 205).toCenterPos(), 300, 0);
                        case "Адская резня"  -> addEvent(name, lvl, owner,
                                BlockPos.ofFloored(48, 87, 73).toCenterPos(), 180, 120);
                    }
                }
            }
        }

        if (message.contains("▶ Повторно активировать Пузырь опыта возможно через")) {
            String sub = StringUtils.substringBetween(message, "через ", " секунд");
            if (sub != null && !sub.isEmpty()) {
                try {
                    int duration = Integer.parseInt(sub.trim()) * 20;
                    mc.player.getItemCooldownManager().set(Items.EXPERIENCE_BOTTLE.getDefaultStack(), duration);
                } catch (NumberFormatException ignored) {}
            }
        }
    }

    // ─── SetScreen handler ───────────────────────────────────────────────────────

    @EventTarget
    public void onSetScreen(EventSetScreen e) {
        if (e.getScreen() instanceof GenericContainerScreen screen
                && screen.getTitle().getString().contains("Рюкзак")
                && shulkerScriptPending) {
            e.setScreen(null);
        }
    }

    // ─── Update handler ──────────────────────────────────────────────────────────

    @EventTarget
    public void onUpdate(EventUpdate e) {
        if (PlayerIntersectionUtil.nullCheck()) return;

        long now = System.currentTimeMillis();
        serverEvents.removeIf(ev -> now - ev.createdAt > (ev.duration + ev.delay) * 1000L);
        consumableTimers.removeIf(t -> now > t.expireAt);

        // Авто-ремонт (HolyWorld)
        if (autoRepairSetting.isEnabled() && autoRepairSetting.isVisible() && repairWatch.finished(3000)) {
            boolean needRepair = false;
            for (int i = 36; i <= 39; i++) {
                ItemStack armor = mc.player.getInventory().getStack(i);
                if (!armor.isEmpty() && armor.getMaxDamage() > 0) {
                    float durability = 1f - (float) armor.getDamage() / armor.getMaxDamage();
                    if (durability < 0.2f) { needRepair = true; break; }
                }
            }
            if (needRepair) { repairWatch.reset(); PlayerInventoryUtil.swapAndUse(Items.EXPERIENCE_BOTTLE); }
        }

        // Авто-шалкер (HolyWorld)
        if (autoShulkerSetting.isEnabled() && autoShulkerSetting.isVisible()
                && shulkerScriptPending && shulkerWatch.finished(500) && mc.currentScreen == null) {
            shulkerScriptPending = false;
            Map<Integer, Item> toMove = new HashMap<>(stacks);
            stacks.clear();
            toMove.forEach((slotId, item) -> {
                if (slotId > 0) {
                    Slot slot = PlayerInventoryUtil.getSlot(s -> s.id == slotId && s.getStack().getItem().equals(item));
                    if (slot != null) PlayerInventoryUtil.moveItem(slot, mc.player.getInventory().selectedSlot, true);
                }
            });
        }

        // Авто-лут с ботов (HolyWorld)
        if (autoLootSetting.isEnabled() && autoLootSetting.isVisible() && itemsWatch.finished(200)) {
            itemsWatch.reset();
            mc.world.getEntities().forEach(entity -> {
                if (entity instanceof MerchantEntity merchant && merchant.isDead()
                        && merchant.distanceTo(mc.player) < 5f) {
                    mc.world.getEntities().forEach(e2 -> {
                        if (e2 instanceof ItemEntity itemEntity && itemEntity.distanceTo(mc.player) < 5f)
                            mc.interactionManager.attackEntity(mc.player, itemEntity);
                    });
                }
            });
        }

        // Хоткеи
        if (!functions.isEnable("Хоткеи") || mc.currentScreen != null) return;
        for (ItemInfo info : itemInfos) {
            if (info.key.getKeyCode() == -1 || !info.key.isVisible()) continue;
            boolean pressed = PlayerIntersectionUtil.isKey(info.key);
            boolean wasPressed = lastKeyStates.getOrDefault(info.displayName, false);
            lastKeyStates.put(info.displayName, pressed);
            if (!pressed || wasPressed) continue;

            if (info.distance > 0) {
                mc.world.getPlayers().stream()
                        .filter(p -> p != mc.player && p.distanceTo(mc.player) <= info.distance)
                        .min(Comparator.comparingDouble(p -> p.distanceTo(mc.player)))
                        .ifPresentOrElse(
                                target -> PlayerInventoryUtil.swapAndUse(info.item,
                                        RotationUtil.calculateAngle(target.getEyePos())),
                                () -> PlayerInventoryUtil.swapAndUse(info.item)
                        );
            } else {
                PlayerInventoryUtil.swapAndUse(info.item);
            }
        }
    }

    // ─── Render 3D ───────────────────────────────────────────────────────────────

    @EventTarget
    public void onRender3D(EventRender3D e) {
        if (PlayerIntersectionUtil.nullCheck()) return;
        if (!autoPointSetting.isEnabled() || !autoPointSetting.isVisible()) return;

        long now = System.currentTimeMillis();
        for (ServerEvent ev : serverEvents) {
            long elapsed = (now - ev.createdAt) / 1000L;
            if (elapsed < ev.delay) continue;
            long remaining = ev.duration + ev.delay - elapsed;
            if (remaining <= 0) continue;

            int color = remaining < 30  ? ColorUtil.makeColor(255, 80, 80, 180)
                      : remaining < 90  ? ColorUtil.makeColor(255, 200, 50, 180)
                      :                   ColorUtil.makeColor(80, 200, 255, 180);

            Box box = new Box(ev.center.subtract(1, 0, 1), ev.center.add(1, 2, 1));
            Render3DUtil.drawBox(box, color, 1.5f);
            Render3DUtil.drawLine(mc.player.getEyePos(), ev.center.add(0, 1, 0), color, 1f, false);
        }
    }

    // ─── Render 2D ───────────────────────────────────────────────────────────────

    @EventTarget
    public void onRender2D(EventRender2D e) {
        if (PlayerIntersectionUtil.nullCheck()) return;

        float screenW = mc.getWindow().getScaledWidth();
        float screenH = mc.getWindow().getScaledHeight();
        long now = System.currentTimeMillis();

        // Таймеры расходников в мире (FunTime) — позиции трапок/пластов
        if (functions.isEnable("Таймеры") && mode.is("FunTime")) {
            for (ConsumableTimer timer : consumableTimers) {
                if (!ProjectionUtil.canSee(timer.pos)) continue;
                Vec3d screen = ProjectionUtil.worldSpaceToScreenSpace(timer.pos);
                if (screen.z <= 0 || screen.z >= 1) continue;

                double remaining = (timer.expireAt - now) / 1000.0;
                if (remaining <= 0) continue;
                String timeStr = MathUtil.round(remaining, 0.1) + "с";
                String text = timer.name + ": " + timeStr;

                float tw = Fonts.MEDIUM.getWidth(text, 7f);
                float gap = 3f;
                float rx = (float) screen.x - tw / 2f - gap;
                float ry = (float) screen.y - 7f;

                e.getContext().drawRoundedRect(rx, ry, tw + gap * 2f, 13f,
                        BorderRadius.all(3), new ColorRGBA(0, 0, 0, 160));
                e.getContext().drawText(Fonts.MEDIUM.getFont(7f), text,
                        rx + gap, ry + 3f, new ColorRGBA(255, 255, 255, 255));
            }
        }

        // Авто поинт (FunTime) — список ивентов слева
        if (autoPointSetting.isEnabled() && autoPointSetting.isVisible()) {
            float y = 10f;
            for (ServerEvent ev : serverEvents) {
                long elapsed = (now - ev.createdAt) / 1000L;
                long remaining = ev.duration + ev.delay - elapsed;
                if (remaining <= 0) continue;

                boolean active = elapsed >= ev.delay;
                String status = active ? "Активен" : "Через " + (ev.delay - elapsed) + "с";
                String line1 = ev.name + (ev.lvl != null ? " [" + ev.lvl + "]" : "");
                String line2 = status + " | " + remaining + "с";
                String line3 = ev.owner != null ? "Призван: " + ev.owner : null;

                float maxW = Math.max(Fonts.SEMIBOLD.getWidth(line1, 7.5f), Fonts.MEDIUM.getWidth(line2, 7f));
                if (line3 != null) maxW = Math.max(maxW, Fonts.MEDIUM.getWidth(line3, 7f));
                maxW += 12f;
                float blockH = line3 != null ? 38f : 28f;

                int bgColor = active ? ColorUtil.makeColor(20, 20, 20, 180) : ColorUtil.makeColor(40, 30, 10, 180);
                e.getContext().drawRoundedRect(8f, y, maxW, blockH, BorderRadius.all(5), new ColorRGBA(bgColor));
                e.getContext().drawText(Fonts.SEMIBOLD.getFont(7.5f), line1, 14f, y + 4f,
                        new ColorRGBA(255, 255, 255, 255));
                e.getContext().drawText(Fonts.MEDIUM.getFont(7f), line2, 14f, y + 15f,
                        new ColorRGBA(active ? 100 : 255, active ? 220 : 180, active ? 100 : 50, 255));
                if (line3 != null)
                    e.getContext().drawText(Fonts.MEDIUM.getFont(7f), line3, 14f, y + 26f,
                            new ColorRGBA(180, 180, 180, 255));

                // Дистанция на экране
                if (ProjectionUtil.canSee(ev.center)) {
                    Vec3d screen = ProjectionUtil.worldSpaceToScreenSpace(ev.center.add(0, 1, 0));
                    if (screen.z > 0 && screen.z < 1) {
                        String dist = (int) mc.player.getPos().distanceTo(ev.center) + "м";
                        float dw = Fonts.MEDIUM.getWidth(dist, 6.5f) + 6f;
                        float sx = (float) screen.x, sy = (float) screen.y;
                        e.getContext().drawRoundedRect(sx - dw / 2f, sy - 8f, dw, 12f,
                                BorderRadius.all(3), new ColorRGBA(0, 0, 0, 160));
                        e.getContext().drawText(Fonts.MEDIUM.getFont(6.5f), dist,
                                sx - dw / 2f + 3f, sy - 6f, new ColorRGBA(255, 255, 255, 255));
                    }
                }

                y += blockH + 4f;
            }
        }
    }
}
