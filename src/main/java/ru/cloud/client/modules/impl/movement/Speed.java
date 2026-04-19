package ru.cloud.client.modules.impl.movement;

import com.darkmagician6.eventapi.EventTarget;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.vehicle.BoatEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import ru.cloud.base.events.impl.player.EventUpdate;
import ru.cloud.client.modules.api.Category;
import ru.cloud.client.modules.api.Module;
import ru.cloud.client.modules.api.ModuleAnnotation;
import ru.cloud.client.modules.api.setting.impl.BooleanSetting;
import ru.cloud.client.modules.api.setting.impl.ModeSetting;
import ru.cloud.client.modules.api.setting.impl.NumberSetting;
import ru.cloud.utility.game.player.MovingUtil;

@ModuleAnnotation(name = "Speed", category = Category.MOVEMENT, description = "Увеличивает скорость игрока")
public final class Speed extends Module {

    public static final Speed INSTANCE = new Speed();

    private Speed() {}

    private final ModeSetting mode = new ModeSetting("Режимы");
    private final ModeSetting.Value entityMode = new ModeSetting.Value(mode, "Ентити").select();
    private final ModeSetting.Value vanillaMode = new ModeSetting.Value(mode, "Vanilla");

    private final NumberSetting speed = new NumberSetting("Скорость", 8.0f, 1.0f, 20.0f, 0.1f);
    private final NumberSetting range = new NumberSetting("Дальность", 3.0f, 0.5f, 10.0f, 0.1f);
    private final NumberSetting expand = new NumberSetting("Расширение", 0.5f, 0.1f, 2.0f, 0.1f);

    private final BooleanSetting onlyPlayers = new BooleanSetting("Только игроки", true);
    private final BooleanSetting requireMoving = new BooleanSetting("Требуется движение", true);

    public double getSpeedFactor() {
        return speed.getCurrent() * 0.01;
    }

    @EventTarget
    public void onUpdate(EventUpdate e) {
        if (mc.player == null || mc.world == null) return;

        if (vanillaMode.isSelected()) {
            if (Strafe.INSTANCE.isEnabled()) return; // Strafe сам учитывает Speed
            if (requireMoving.isEnabled() && !MovingUtil.hasPlayerMovement()) return;
            Vec3d vel = mc.player.getVelocity();
            double hLen = Math.sqrt(vel.x * vel.x + vel.z * vel.z);
            if (hLen > 0) {
                double factor = speed.getCurrent() * 0.01 + 1.0;
                mc.player.setVelocity(vel.x / hLen * hLen * factor, vel.y, vel.z / hLen * hLen * factor);
            }
            return;
        }

        int collisions = 0;
        Box expandedBox = mc.player.getBoundingBox().expand((float) expand.getCurrent());

        for (Entity ent : mc.world.getEntities()) {
            if (ent == mc.player) continue;
            if (onlyPlayers.isEnabled() && !(ent instanceof PlayerEntity)) continue;
            if ((ent instanceof LivingEntity) || (ent instanceof BoatEntity)) {
                if (expandedBox.intersects(ent.getBoundingBox())) {
                    collisions++;
                }
            }
        }

        double finalSpeed = speed.getCurrent() * 0.01 * collisions;
        if (finalSpeed <= 0.0) return;

        if (entityMode.isSelected()) {
            if (collisions <= 0) return;
            if (requireMoving.isEnabled() && !MovingUtil.hasPlayerMovement()) return;

            Entity nearest = null;
            double bestSq = Double.MAX_VALUE;
            double maxRangeSq = range.getCurrent() * range.getCurrent();

            for (Entity ent : mc.world.getEntities()) {
                if (ent == mc.player) continue;
                if (onlyPlayers.isEnabled() && !(ent instanceof PlayerEntity)) continue;
                if (!(ent instanceof LivingEntity) && !(ent instanceof BoatEntity)) continue;

                double dx = ent.getX() - mc.player.getX();
                double dz = ent.getZ() - mc.player.getZ();
                double sq = dx * dx + dz * dz;

                if (sq <= maxRangeSq && sq < bestSq) {
                    bestSq = sq;
                    nearest = ent;
                }
            }

            if (nearest != null) {
                double[] dir = getDirectionToPoint(mc.player.getPos(), nearest.getPos(), finalSpeed);
                mc.player.addVelocity(dir[0], 0.0, dir[1]);
            }
        }
    }

    private double[] getDirectionToPoint(Vec3d from, Vec3d to, double spd) {
        double dx = to.x - from.x;
        double dz = to.z - from.z;
        double len = Math.sqrt(dx * dx + dz * dz);
        if (len == 0) return new double[]{0.0, 0.0};
        return new double[]{dx / len * spd, dz / len * spd};
    }
}
