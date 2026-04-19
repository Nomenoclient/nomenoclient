package ru.cloud.client.modules.impl.misc;

import com.darkmagician6.eventapi.EventTarget;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.thrown.PotionEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.consume.UseAction;
import net.minecraft.network.packet.s2c.play.EntityStatusS2CPacket;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.Box;
import ru.cloud.base.events.impl.player.EventUpdate;
import ru.cloud.base.events.impl.server.EventPacket;
import ru.cloud.client.modules.api.Category;
import ru.cloud.client.modules.api.Module;
import ru.cloud.client.modules.api.ModuleAnnotation;
import ru.cloud.client.modules.api.setting.impl.BooleanSetting;

import java.util.*;

@ModuleAnnotation(name = "UseTracker", category = Category.MISC, description = "Трекает тотемы, зелья и еду игроков")
public final class UseTracker extends Module {
    public static final UseTracker INSTANCE = new UseTracker();

    private final BooleanSetting trackTotem   = new BooleanSetting("Снос тотема",       true);
    private final BooleanSetting trackPotions = new BooleanSetting("Полученные зелья",  true);
    private final BooleanSetting trackConsume = new BooleanSetting("Съеденный предмет", true);

    // ── состояние ─────────────────────────────────────────────────────────────

    private static class PotionData {
        ItemStack stack;
        double lastX, lastY, lastZ;
        PotionData(ItemStack stack, double x, double y, double z) {
            this.stack = stack; this.lastX = x; this.lastY = y; this.lastZ = z;
        }
    }

    private final Map<Integer, PotionData> trackedPotions = new HashMap<>();
    private final Map<UUID, ItemStack>     activeUseItem  = new HashMap<>();
    private final Map<UUID, Integer>       useStartTick   = new HashMap<>();

    private UseTracker() {}

    @Override
    public void onDisable() {
        trackedPotions.clear();
        activeUseItem.clear();
        useStartTick.clear();
        super.onDisable();
    }

    // ── Тик ───────────────────────────────────────────────────────────────────

    @EventTarget
    public void onUpdate(EventUpdate event) {
        if (mc.player == null || mc.world == null) return;

        // ── Съеденный предмет ─────────────────────────────────────────────────
        if (trackConsume.isEnabled()) {
            for (PlayerEntity player : mc.world.getPlayers()) {
                if (player.getUuid().equals(mc.player.getUuid())) continue;
                UUID id = player.getUuid();

                if (player.isUsingItem()) {
                    if (!activeUseItem.containsKey(id)) {
                        activeUseItem.put(id, player.getActiveItem().copy());
                        useStartTick.put(id, player.age);
                    }
                } else {
                    ItemStack used      = activeUseItem.remove(id);
                    Integer  startTick  = useStartTick.remove(id);
                    if (used == null || used.isEmpty() || startTick == null) continue;
                    if (player.age - startTick < 31) continue;

                    UseAction action = used.getUseAction();
                    String verb = switch (action) {
                        case DRINK -> "выпил";
                        case EAT   -> "съел";
                        default    -> null;
                    };
                    if (verb == null) continue;

                    send(Text.empty()
                            .append(Text.literal(player.getName().getString()).formatted(Formatting.WHITE))
                            .append(Text.literal(" " + verb + " ").formatted(Formatting.GRAY))
                            .append(Text.literal(used.getName().getString()).formatted(Formatting.AQUA)));
                }
            }
        }

        // ── Полученные зелья ──────────────────────────────────────────────────
        if (trackPotions.isEnabled()) {
            Set<Integer> current = new HashSet<>();            for (var entity : mc.world.getEntities()) {
                if (!(entity instanceof PotionEntity potion)) continue;
                int eid = potion.getId();
                current.add(eid);

                if (!trackedPotions.containsKey(eid)) {
                    trackedPotions.put(eid, new PotionData(
                            potion.getStack().copy(),
                            potion.getX(), potion.getY(), potion.getZ()));
                } else {
                    PotionData d = trackedPotions.get(eid);
                    d.lastX = potion.getX(); d.lastY = potion.getY(); d.lastZ = potion.getZ();
                }
            }

            // зелья которые исчезли с этого тика — попали в кого-то
            Set<Integer> removed = new HashSet<>(trackedPotions.keySet());
            removed.removeAll(current);

            for (int eid : removed) {
                PotionData data = trackedPotions.remove(eid);
                if (data == null) continue;

                Box hitBox = new Box(
                        data.lastX - 4, data.lastY - 2, data.lastZ - 4,
                        data.lastX + 4, data.lastY + 2, data.lastZ + 4);

                for (LivingEntity hit : mc.world.getEntitiesByClass(
                        LivingEntity.class, hitBox, e -> true)) {
                    if (!(hit instanceof PlayerEntity player)) continue;

                    double dx   = player.getX() - data.lastX;
                    double dz   = player.getZ() - data.lastZ;
                    double dist = Math.sqrt(dx * dx + dz * dz);
                    if (dist > 4.0) continue;

                    double hitChance = Math.max(0, 1.0 - dist / 4.0) * 100.0;
                    Formatting hitColor = hitChance >= 65 ? Formatting.GREEN
                                       : hitChance >= 35 ? Formatting.YELLOW
                                       : Formatting.RED;

                    send(Text.empty()
                            .append(Text.literal(player.getName().getString()).formatted(Formatting.WHITE))
                            .append(Text.literal(" получил ").formatted(Formatting.GRAY))
                            .append(data.stack.getName())
                            .append(Text.literal(" (").formatted(Formatting.GRAY))
                            .append(Text.literal(String.format("%.0f%%", hitChance)).formatted(hitColor))
                            .append(Text.literal(")").formatted(Formatting.GRAY)));
                }
            }
        }
    }

    // ── Пакет (снос тотема) ───────────────────────────────────────────────────

    @EventTarget
    public void onPacket(EventPacket event) {
        if (mc.world == null || mc.player == null) return;
        if (!trackTotem.isEnabled()) return;
        if (!event.isReceive()) return;
        if (!(event.getPacket() instanceof EntityStatusS2CPacket pkt)) return;
        if (pkt.getStatus() != 35) return; // 35 = totem pop

        var entity = pkt.getEntity(mc.world);
        if (!(entity instanceof PlayerEntity player)) return;
        if (player.getUuid().equals(mc.player.getUuid())) return;

        ItemStack offhand = player.getOffHandStack();
        ItemStack mainhand = player.getMainHandStack();
        ItemStack totemStack = offhand.isOf(Items.TOTEM_OF_UNDYING) ? offhand
                             : mainhand.isOf(Items.TOTEM_OF_UNDYING) ? mainhand
                             : offhand;

        Text totemName = totemStack.isEmpty()
                ? Text.literal("Тотем бессмертия")
                : totemStack.getName();

        send(Text.empty()
                .append(Text.literal(player.getName().getString()).formatted(Formatting.WHITE))
                .append(Text.literal(" потерял ").formatted(Formatting.GRAY))
                .append(totemName).formatted(Formatting.GOLD));
    }

    // ── утилита ───────────────────────────────────────────────────────────────

    private void send(MutableText content) {
        if (mc.player == null) return;
        MutableText msg = Text.empty()
                .append(Text.literal("[UseTracker] ").formatted(Formatting.LIGHT_PURPLE))
                .append(content);
        mc.player.sendMessage(msg, false);
    }
}
