package ru.cloud.client.modules.impl.render;

import com.darkmagician6.eventapi.EventTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gl.ShaderProgramKeys;
import net.minecraft.client.render.*;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Items;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import ru.cloud.Zenith;
import ru.cloud.base.events.impl.render.EventRender3D;
import ru.cloud.client.modules.api.Category;
import ru.cloud.client.modules.api.Module;
import ru.cloud.client.modules.api.ModuleAnnotation;
import ru.cloud.client.modules.api.setting.impl.BooleanSetting;
import ru.cloud.client.modules.api.setting.impl.NumberSetting;
import ru.cloud.utility.math.MathUtil;

@ModuleAnnotation(name = "Wings", category = Category.RENDER, description = "Полупрозрачные крылья за спиной")
public final class Wings extends Module {
    public static final Wings INSTANCE = new Wings();

    private static final float DEFAULT_SPREAD = 8.0f;
    private static final int   DEFAULT_ALPHA  = 220;

    private static final WingPoint[] SHAPE = {
            new WingPoint(0.08f,  0.10f,  0.88f),
            new WingPoint(0.28f,  0.34f,  0.78f),
            new WingPoint(0.56f,  0.82f,  0.62f),
            new WingPoint(0.86f,  0.30f,  0.52f),
            new WingPoint(1.14f,  0.46f,  0.40f),
            new WingPoint(1.24f,  0.04f,  0.30f),
            new WingPoint(1.02f, -0.18f,  0.28f),
            new WingPoint(1.18f, -0.64f,  0.22f),
            new WingPoint(0.86f, -0.46f,  0.20f),
            new WingPoint(0.80f, -0.98f,  0.14f),
            new WingPoint(0.54f, -0.74f,  0.16f),
            new WingPoint(0.30f, -1.16f,  0.12f),
            new WingPoint(0.10f, -0.54f,  0.18f)
    };

    private final BooleanSetting self    = new BooleanSetting("На себя",    "Крылья на себе",           true);
    private final BooleanSetting players = new BooleanSetting("На игроков", "Крылья на других игроках", false);
    private final NumberSetting  size    = new NumberSetting("Размер", 1.0f, 0.75f, 1.35f, 0.05f);

    private float   selfBodyYaw;
    private boolean selfBodyYawInitialized;

    private Wings() {}

    @Override
    public void onDisable() {
        super.onDisable();
        selfBodyYawInitialized = false;
    }

    @EventTarget
    public void onRender3D(EventRender3D event) {
        if (mc.player == null || mc.world == null || mc.gameRenderer == null) return;

        MatrixStack stack = event.getMatrix();
        float tickDelta = event.getPartialTicks();
        Vec3d camera = mc.gameRenderer.getCamera().getPos();

        RenderSystem.enableBlend();
        RenderSystem.disableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.setShader(ShaderProgramKeys.POSITION_COLOR);

        if (self.isEnabled()
                && !mc.options.getPerspective().isFirstPerson()
                && mc.player.isAlive()
                && !hasElytra(mc.player)) {
            try { renderWings(stack, mc.player, tickDelta, camera); } catch (Exception ignored) {}
        }

        if (players.isEnabled()) {
            for (PlayerEntity player : mc.world.getPlayers()) {
                if (player == mc.player) continue;
                if (!player.isAlive() || hasElytra(player)) continue;
                try { renderWings(stack, player, tickDelta, camera); } catch (Exception ignored) {}
            }
        }

        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        RenderSystem.blendFuncSeparate(
                GlStateManager.SrcFactor.SRC_ALPHA, GlStateManager.DstFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SrcFactor.ONE,        GlStateManager.DstFactor.ZERO);
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
    }

    // ── helpers ──────────────────────────────────────────────────────────────

    private boolean hasElytra(PlayerEntity p) {
        return p.getEquippedStack(EquipmentSlot.CHEST).isOf(Items.ELYTRA);
    }

    private void renderWings(MatrixStack stack, PlayerEntity player, float tickDelta, Vec3d camera) {
        Vec3d interp = MathUtil.interpolate(player);
        double x = interp.x - camera.x;
        double y = interp.y - camera.y;
        double z = interp.z - camera.z;

        float bodyYaw = resolveBodyYaw(player, tickDelta);
        float move    = MathHelper.clamp(player.limbAnimator.getSpeed(tickDelta), 0f, 1f);

        WingPose pose = resolvePose(player, tickDelta);
        if (pose == null) return;

        float flap      = (float) Math.sin((player.age + tickDelta) * pose.flapSpeed) * pose.flapAmplitude;
        float open      = (DEFAULT_SPREAD + flap + move * pose.motionSpreadBoost) * pose.openMultiplier;
        float wingScale = size.getCurrent() * pose.scaleMultiplier;

        int baseColor = getThemeColor();
        int glowColor = interpolateColor(baseColor, 0xFFFFFFFF, 0.28f);
        int coreColor = interpolateColor(baseColor, 0xFFFFFFFF, 0.55f);

        stack.push();
        stack.translate(x, y, z);
        stack.multiply(net.minecraft.util.math.RotationAxis.POSITIVE_Y.rotationDegrees(180f - bodyYaw));

        if (pose.preTranslateY != 0f || pose.preTranslateZ != 0f)
            stack.translate(0f, pose.preTranslateY, pose.preTranslateZ);
        if (pose.pitchRotation != 0f)
            stack.multiply(net.minecraft.util.math.RotationAxis.POSITIVE_X.rotationDegrees(pose.pitchRotation));
        if (pose.rollRotation != 0f)
            stack.multiply(net.minecraft.util.math.RotationAxis.POSITIVE_Z.rotationDegrees(pose.rollRotation));

        stack.translate(0f, pose.anchorY, pose.anchorZ);
        stack.scale(wingScale, wingScale, wingScale);

        renderWingSide(stack, -1f, open, baseColor, glowColor, coreColor, pose);
        renderWingSide(stack,  1f, open, baseColor, glowColor, coreColor, pose);
        stack.pop();
    }

    private void renderWingSide(MatrixStack stack, float side, float open,
                                int baseColor, int glowColor, int coreColor, WingPose pose) {
        stack.push();
        stack.translate(side * pose.sideOffset, pose.sideYOffset, pose.sideZOffset);
        stack.multiply(net.minecraft.util.math.RotationAxis.POSITIVE_Y.rotationDegrees(side * open));
        stack.multiply(net.minecraft.util.math.RotationAxis.POSITIVE_Z.rotationDegrees(side * pose.sideRoll));
        stack.multiply(net.minecraft.util.math.RotationAxis.POSITIVE_X.rotationDegrees(pose.sidePitch));

        RenderSystem.blendFunc(GlStateManager.SrcFactor.SRC_ALPHA, GlStateManager.DstFactor.ONE);
        drawWingLayer(stack, side, 1.22f, setAlpha(glowColor, (int)(DEFAULT_ALPHA * 0.22f)), setAlpha(glowColor, 0));
        drawWingLayer(stack, side, 0.84f, setAlpha(coreColor, (int)(DEFAULT_ALPHA * 0.26f)), setAlpha(coreColor, 0));

        RenderSystem.blendFunc(GlStateManager.SrcFactor.SRC_ALPHA, GlStateManager.DstFactor.ONE_MINUS_SRC_ALPHA);
        drawWingLayer(stack, side, 1.0f, setAlpha(baseColor, DEFAULT_ALPHA), setAlpha(baseColor, 10));

        RenderSystem.blendFunc(GlStateManager.SrcFactor.SRC_ALPHA, GlStateManager.DstFactor.ONE);
        drawWingOutline(stack, side, 1.0f, setAlpha(baseColor, (int)(DEFAULT_ALPHA * 0.62f)));
        drawWingRibs(stack, side, 0.96f, setAlpha(glowColor, (int)(DEFAULT_ALPHA * 0.20f)));
        stack.pop();
    }

    private void drawWingLayer(MatrixStack stack, float side, float scale, int rootColor, int edgeColor) {
        Matrix4f matrix = stack.peek().getPositionMatrix();
        BufferBuilder buf = Tessellator.getInstance().begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_COLOR);
        for (int i = 0; i < SHAPE.length; i++) {
            WingPoint cur  = SHAPE[i];
            WingPoint next = SHAPE[(i + 1) % SHAPE.length];
            vertex(buf, matrix, 0f, 0f, 0f, rootColor);
            vertex(buf, matrix, side * cur.x  * scale, cur.y  * scale, 0f, applyPointAlpha(edgeColor, cur.alphaMul));
            vertex(buf, matrix, side * next.x * scale, next.y * scale, 0f, applyPointAlpha(edgeColor, next.alphaMul));
        }
        BufferRenderer.drawWithGlobalProgram(buf.end());
    }

    private void drawWingOutline(MatrixStack stack, float side, float scale, int color) {
        Matrix4f matrix = stack.peek().getPositionMatrix();
        RenderSystem.lineWidth(1.35f);
        GL11.glEnable(GL11.GL_LINE_SMOOTH);
        BufferBuilder buf = Tessellator.getInstance().begin(VertexFormat.DrawMode.DEBUG_LINE_STRIP, VertexFormats.POSITION_COLOR);
        for (WingPoint p : SHAPE)
            vertex(buf, matrix, side * p.x * scale, p.y * scale, 0f, color);
        vertex(buf, matrix, side * SHAPE[0].x * scale, SHAPE[0].y * scale, 0f, color);
        BufferRenderer.drawWithGlobalProgram(buf.end());
        GL11.glDisable(GL11.GL_LINE_SMOOTH);
    }

    private void drawWingRibs(MatrixStack stack, float side, float scale, int color) {
        Matrix4f matrix = stack.peek().getPositionMatrix();
        int[] ribs = {2, 4, 7, 9, 11};
        RenderSystem.lineWidth(0.9f);
        BufferBuilder buf = Tessellator.getInstance().begin(VertexFormat.DrawMode.LINES, VertexFormats.POSITION_COLOR);
        for (int idx : ribs) {
            WingPoint p = SHAPE[idx];
            vertex(buf, matrix, 0f, 0f, 0f, setAlpha(color, Math.max(8, (int)(alpha(color) * 0.75f))));
            vertex(buf, matrix, side * p.x * scale, p.y * scale, 0f, applyPointAlpha(color, p.alphaMul));
        }
        BufferRenderer.drawWithGlobalProgram(buf.end());
    }

    // ── color utils ──────────────────────────────────────────────────────────

    private int applyPointAlpha(int color, float mul) {
        return setAlpha(color, Math.max(0, Math.min(255, (int)(alpha(color) * mul))));
    }

    private static int setAlpha(int c, int a) { return (MathHelper.clamp(a, 0, 255) << 24) | (c & 0x00FFFFFF); }
    private static int alpha(int c)  { return (c >> 24) & 0xFF; }
    private static int red(int c)    { return (c >> 16) & 0xFF; }
    private static int green(int c)  { return (c >>  8) & 0xFF; }
    private static int blue(int c)   { return  c        & 0xFF; }

    private void vertex(BufferBuilder buf, Matrix4f m, float x, float y, float z, int color) {
        buf.vertex(m, x, y, z).color(red(color) / 255f, green(color) / 255f, blue(color) / 255f, alpha(color) / 255f);
    }

    private int getThemeColor() {
        return Zenith.getInstance().getThemeManager().getClientColor(0).withAlpha(DEFAULT_ALPHA).getRGB();
    }

    private static int interpolateColor(int c1, int c2, float t) {
        int r = (int)(red(c1)   * (1 - t) + red(c2)   * t);
        int g = (int)(green(c1) * (1 - t) + green(c2) * t);
        int b = (int)(blue(c1)  * (1 - t) + blue(c2)  * t);
        int a = (int)(alpha(c1) * (1 - t) + alpha(c2) * t);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    // ── body yaw smoothing ────────────────────────────────────────────────────

    private float resolveBodyYaw(PlayerEntity player, float tickDelta) {
        float target = MathHelper.lerpAngleDegrees(tickDelta, player.prevBodyYaw, player.bodyYaw);
        if (player != mc.player) return target;
        if (!selfBodyYawInitialized || player.age < 2) {
            selfBodyYaw = target;
            selfBodyYawInitialized = true;
            return selfBodyYaw;
        }
        float delta = MathHelper.wrapDegrees(target - selfBodyYaw);
        delta = MathHelper.clamp(delta, -14f, 14f);
        selfBodyYaw += delta;
        return selfBodyYaw;
    }

    // ── pose resolution ───────────────────────────────────────────────────────

    private WingPose resolvePose(PlayerEntity player, float tickDelta) {
        float pitch = MathHelper.lerp(tickDelta, player.prevPitch, player.getPitch());
        if (player.isGliding()) {
            float fp = MathHelper.clamp(
                    ((float) player.getGlidingTicks() + tickDelta) * ((float) player.getGlidingTicks() + tickDelta) / 100f,
                    0f, 1f);
            return new WingPose(0.34f, 0.46f, 0f, 0f, fp * (-90f - pitch), 0f,
                    0.76f, 0.92f, 0.10f, 0.58f, 0.05f, 0f, 0.06f, -5f, -2f, 0.13f);
        }
        if (player.isTouchingWater()) return null;
        if (player.isSneaking())
            return new WingPose(0f, 0f, 0.96f, 0.10f, 18f, 0f,
                    1f, 1f, 0.18f, 4.5f, 0.06f, 0f, 0.02f, -11f, -4f, 0.12f);
        return new WingPose(0f, 0f, 1.38f, 0.10f, 0f, 0f,
                1f, 1f, 0.18f, 4.5f, 0.06f, 0f, 0.02f, -11f, -4f, 0.12f);
    }

    // ── data classes ──────────────────────────────────────────────────────────

    private record WingPoint(float x, float y, float alphaMul) {}

    private static final class WingPose {
        final float preTranslateY, preTranslateZ, anchorY, anchorZ;
        final float pitchRotation, rollRotation, openMultiplier, scaleMultiplier;
        final float motionSpreadBoost, flapAmplitude;
        final float sideOffset, sideYOffset, sideZOffset, sideRoll, sidePitch, flapSpeed;

        WingPose(float pTY, float pTZ, float aY, float aZ, float pitch, float roll,
                 float openMul, float scaleMul, float motionBoost, float flapAmp,
                 float sOff, float sYOff, float sZOff, float sRoll, float sPitch, float fSpeed) {
            preTranslateY = pTY; preTranslateZ = pTZ; anchorY = aY; anchorZ = aZ;
            pitchRotation = pitch; rollRotation = roll;
            openMultiplier = openMul; scaleMultiplier = scaleMul;
            motionSpreadBoost = motionBoost; flapAmplitude = flapAmp;
            sideOffset = sOff; sideYOffset = sYOff; sideZOffset = sZOff;
            sideRoll = sRoll; sidePitch = sPitch; flapSpeed = fSpeed;
        }
    }
}
