package ru.cloud.client.modules.impl.combat;

import com.darkmagician6.eventapi.EventTarget;
import net.minecraft.block.Blocks;
import net.minecraft.entity.TntEntity;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.vehicle.TntMinecartEntity;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.screen.slot.Slot;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import ru.cloud.base.events.impl.player.EventUpdate;
import ru.cloud.client.modules.api.Category;
import ru.cloud.client.modules.api.Module;
import ru.cloud.client.modules.api.ModuleAnnotation;
import ru.cloud.client.modules.api.setting.impl.BooleanSetting;
import ru.cloud.client.modules.api.setting.impl.ModeSetting;
import ru.cloud.client.modules.api.setting.impl.NumberSetting;
import ru.cloud.utility.game.player.PlayerInventoryComponent;
import ru.cloud.utility.game.player.PlayerInventoryUtil;

import java.util.HashMap;
import java.util.Map;

import static net.minecraft.item.Items.TOTEM_OF_UNDYING;

@ModuleAnnotation(name = "AutoTotem", category = Category.COMBAT, description = "При условиях берёт тотем в руку")
public final class AutoTotem extends Module {
    public static final AutoTotem INSTANCE = new AutoTotem();

    private AutoTotem() {}

    // ── Режим свапа ───────────────────────────────────────────────────────────
    private final ModeSetting mode = new ModeSetting("Режим", "Обычный", "КПВП");

    // ── Триггеры ──────────────────────────────────────────────────────────────
    private final NumberSetting health       = new NumberSetting("Здоровье",      6f,  0f, 36f, 0.5f);
    private final BooleanSetting returnItem  = new BooleanSetting("Возврат предмета", true);
    private final BooleanSetting saveEnch    = new BooleanSetting("Не брать зачарованный", true);

    private final BooleanSetting fallTrigger    = new BooleanSetting("Падение",    true);
    private final NumberSetting  fallHeight     = new NumberSetting("Высота падения", 15f, 5f, 50f, 1f, fallTrigger::isEnabled);

    private final BooleanSetting elytraTrigger  = new BooleanSetting("Элитры",     true);
    private final NumberSetting  elytraHealth   = new NumberSetting("HP на элитрах", 10f, 1f, 36f, 0.5f, elytraTrigger::isEnabled);

    private final BooleanSetting crystalTrigger = new BooleanSetting("Кристаллы",  true);
    private final NumberSetting  crystalDist    = new NumberSetting("Дистанция кристалла", 6f, 1f, 12f, 0.5f, crystalTrigger::isEnabled);

    private final BooleanSetting tntTrigger     = new BooleanSetting("TNT",         false);
    private final NumberSetting  tntDist        = new NumberSetting("Дистанция TNT", 6f, 1f, 25f, 0.5f, tntTrigger::isEnabled);

    private final BooleanSetting minecartTrigger = new BooleanSetting("TNT Minecart", false);
    private final NumberSetting  minecartDist    = new NumberSetting("Дистанция Minecart", 6f, 1f, 15f, 0.5f, minecartTrigger::isEnabled);

    private final BooleanSetting oneshotTrigger = new BooleanSetting("Анти-ваншот", true);
    private final BooleanSetting anchorTrigger  = new BooleanSetting("Якорь",       false);

    // ── состояние ─────────────────────────────────────────────────────────────
    private int     cooldownTicks = 0;
    private Item    previousItem  = null;
    private boolean pendingSwap   = false;

    // падение
    private float   fallStartY  = 0f;
    private boolean wasFalling  = false;

    // отслеживание падения других игроков
    private final Map<Integer, Double> playerLastY      = new HashMap<>();
    private final Map<Integer, Double> playerFallStartY = new HashMap<>();

    // ── lifecycle ─────────────────────────────────────────────────────────────

    @Override
    public void onEnable() {
        super.onEnable();
        if (mc.player != null) fallStartY = (float) mc.player.getY();
        wasFalling = false;
        playerLastY.clear();
        playerFallStartY.clear();
        pendingSwap   = false;
        cooldownTicks = 0;
    }

    @Override
    public void onDisable() {
        playerLastY.clear();
        playerFallStartY.clear();
        pendingSwap   = false;
        cooldownTicks = 0;
        super.onDisable();
    }

    // ── тик ───────────────────────────────────────────────────────────────────

    @EventTarget
    public void onPlayerTick(EventUpdate event) {
        if (mc.player == null || mc.world == null) return;
        if (mc.currentScreen != null) return;

        updateFallTracking();
        updatePlayerFallTracking();

        if (cooldownTicks > 0) { cooldownTicks--; return; }

        if (pendingSwap) {
            Item cur = mc.player.getOffHandStack().isEmpty() ? null : mc.player.getOffHandStack().getItem();
            if (cur == TOTEM_OF_UNDYING || !shouldUseTotem()) pendingSwap = false;
            return;
        }

        final Item current = mc.player.getOffHandStack().isEmpty()
                ? null : mc.player.getOffHandStack().getItem();

        if (mode.is("КПВП")) {
            if (current != TOTEM_OF_UNDYING) {
                Slot slot = findBestTotemSlot();
                if (slot != null) swapToOffhand(slot);
            }
        } else {
            if (shouldUseTotem()) {
                if (current != TOTEM_OF_UNDYING) {
                    Slot slot = findBestTotemSlot();
                    if (slot != null) {
                        previousItem = current;
                        swapToOffhand(slot);
                    }
                }
            } else if (current == TOTEM_OF_UNDYING && previousItem != null
                    && returnItem.isEnabled()
                    && mc.player.getHealth() > health.getCurrent()) {
                Slot slot = PlayerInventoryUtil.getSlot(previousItem);
                if (slot != null) swapToOffhand(slot);
                previousItem = null;
            }
        }
    }

    // ── свап ──────────────────────────────────────────────────────────────────

    private void swapToOffhand(Slot slot) {
        pendingSwap = true;
        PlayerInventoryComponent.addTask(() -> {
            PlayerInventoryUtil.swapHand(slot, Hand.OFF_HAND, false);
            PlayerInventoryUtil.closeScreen(true);
            pendingSwap = false;
        });
        cooldownTicks = 5;
    }

    /** Ищет лучший тотем: сначала без зачарований (если saveEnch включён), потом любой */
    private Slot findBestTotemSlot() {
        if (saveEnch.isEnabled()) {
            Slot s = PlayerInventoryUtil.getSlot(TOTEM_OF_UNDYING,
                    slot -> !slot.getStack().hasEnchantments());
            if (s != null) return s;
        }
        return PlayerInventoryUtil.getSlot(TOTEM_OF_UNDYING);
    }

    // ── триггеры ──────────────────────────────────────────────────────────────

    private boolean shouldUseTotem() {
        if (mc.player == null || mc.world == null) return false;
        float hp = mc.player.getHealth() + mc.player.getAbsorptionAmount();

        if (hp <= health.getCurrent()) return true;

        if (elytraTrigger.isEnabled() && mc.player.isGliding()
                && hp <= elytraHealth.getCurrent()) return true;

        if (fallTrigger.isEnabled()) {
            float fallen = fallStartY - (float) mc.player.getY();
            if (fallen >= fallHeight.getCurrent() && mc.player.getVelocity().y < -0.1) return true;
        }

        if (crystalTrigger.isEnabled()) {
            double dist = crystalDist.getCurrent();
            for (EndCrystalEntity c : mc.world.getEntitiesByClass(
                    EndCrystalEntity.class, mc.player.getBoundingBox().expand(dist), e -> true)) {
                if (mc.player.distanceTo(c) <= dist) return true;
            }
        }

        if (tntTrigger.isEnabled()) {
            double dist = tntDist.getCurrent();
            for (TntEntity t : mc.world.getEntitiesByClass(
                    TntEntity.class, mc.player.getBoundingBox().expand(dist), e -> true)) {
                if (mc.player.distanceTo(t) <= dist) return true;
            }
        }

        if (minecartTrigger.isEnabled()) {
            double dist = minecartDist.getCurrent();
            for (TntMinecartEntity m : mc.world.getEntitiesByClass(
                    TntMinecartEntity.class, mc.player.getBoundingBox().expand(dist), e -> true)) {
                if (mc.player.distanceTo(m) <= dist) return true;
            }
        }

        if (oneshotTrigger.isEnabled() && checkOneshotDanger()) return true;

        if (anchorTrigger.isEnabled()) {
            BlockPos pos = mc.player.getBlockPos();
            for (int x = -6; x <= 6; x++)
                for (int y = -6; y <= 6; y++)
                    for (int z = -6; z <= 6; z++)
                        if (mc.world.getBlockState(pos.add(x, y, z)).getBlock() == Blocks.RESPAWN_ANCHOR)
                            return true;
        }

        return false;
    }

    // ── отслеживание падения ──────────────────────────────────────────────────

    private void updateFallTracking() {
        boolean falling = mc.player.getVelocity().y < -0.1
                && !mc.player.isOnGround()
                && !mc.player.isClimbing()
                && !mc.player.isTouchingWater()
                && !mc.player.isGliding();
        if (falling && !wasFalling) fallStartY = (float) mc.player.getY();
        if (mc.player.isOnGround() || mc.player.isTouchingWater() || mc.player.isClimbing())
            fallStartY = (float) mc.player.getY();
        wasFalling = falling;
    }

    private void updatePlayerFallTracking() {
        for (PlayerEntity player : mc.world.getPlayers()) {
            if (player == mc.player) continue;
            int id = player.getId();
            double curY  = player.getY();
            Double lastY = playerLastY.get(id);
            boolean goingDown = lastY != null && curY < lastY - 0.01;
            boolean grounded  = player.isOnGround() || player.isTouchingWater() || player.isClimbing();
            if (goingDown && !grounded && !player.isGliding()) {
                playerFallStartY.putIfAbsent(id, lastY);
            } else if (grounded) {
                playerFallStartY.remove(id);
            }
            playerLastY.put(id, curY);
        }
        playerLastY.keySet().removeIf(id ->
                mc.world.getPlayers().stream().noneMatch(p -> p.getId() == id));
        playerFallStartY.keySet().removeIf(id ->
                mc.world.getPlayers().stream().noneMatch(p -> p.getId() == id));
    }

    // ── анти-ваншот ───────────────────────────────────────────────────────────

    private boolean checkOneshotDanger() {
        for (PlayerEntity player : mc.world.getPlayers()) {
            if (player == mc.player) continue;
            if (isFallingPlayerDangerous(player)) return true;
            if (isElytraPlayerDangerous(player))  return true;
        }
        return false;
    }

    private boolean isFallingPlayerDangerous(PlayerEntity player) {
        if (player.isGliding()) return false;
        Vec3d myPos = mc.player.getPos();
        double radius = 7, height = 50;
        if (!new net.minecraft.util.math.Box(
                myPos.x - radius, myPos.y, myPos.z - radius,
                myPos.x + radius, myPos.y + height, myPos.z + radius)
                .intersects(player.getBoundingBox())) return false;
        if (player.getY() < mc.player.getY()) return false;
        Double fallStart = playerFallStartY.get(player.getId());
        return fallStart != null && (fallStart - player.getY()) >= 3;
    }

    private boolean isElytraPlayerDangerous(PlayerEntity player) {
        if (!player.isGliding()) return false;
        double dist = mc.player.distanceTo(player);
        if (dist > 20) return false;
        Vec3d vel   = player.getVelocity();
        double speed = vel.length();
        if (speed < 0.8) return false;
        Vec3d toMe = new Vec3d(
                mc.player.getX() - player.getX(),
                mc.player.getY() - player.getY(),
                mc.player.getZ() - player.getZ()).normalize();
        double dot = vel.normalize().dotProduct(toMe);
        if (dot <= 0.25) return false;
        double timeToReach = dist / speed;
        if (timeToReach < 2.5) return true;
        Vec3d predicted = player.getPos().add(vel.multiply(timeToReach));
        return predicted.distanceTo(mc.player.getPos()) < 6;
    }
}
