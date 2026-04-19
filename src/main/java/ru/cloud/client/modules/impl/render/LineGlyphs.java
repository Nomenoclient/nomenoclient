package ru.cloud.client.modules.impl.render;

import com.darkmagician6.eventapi.EventTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gl.ShaderProgramKeys;
import net.minecraft.client.render.*;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import ru.cloud.Zenith;
import ru.cloud.base.animations.base.Animation;
import ru.cloud.base.animations.base.Easing;
import ru.cloud.base.events.impl.player.EventUpdate;
import ru.cloud.base.events.impl.render.EventRender3D;
import ru.cloud.client.modules.api.Category;
import ru.cloud.client.modules.api.Module;
import ru.cloud.client.modules.api.ModuleAnnotation;
import ru.cloud.client.modules.api.setting.impl.BooleanSetting;
import ru.cloud.client.modules.api.setting.impl.ModeSetting;
import ru.cloud.client.modules.api.setting.impl.NumberSetting;
import ru.cloud.utility.render.display.base.color.ColorUtil;

import java.awt.*;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

/**
 * LineGlyphs — светящиеся ломаные линии в мировом пространстве вокруг игрока.
 * Каждый глиф появляется в поле зрения, ломается под прямыми углами и плавно
 * исчезает. Поддерживает три цветовых режима: тема клиента, радуга, одиночный.
 */
@ModuleAnnotation(name = "LineGlyphs", category = Category.RENDER, description = "Светящиеся глифы вокруг игрока")
public final class LineGlyphs extends Module {
    public static final LineGlyphs INSTANCE = new LineGlyphs();

    private final NumberSetting count     = new NumberSetting("Количество",  70f, 10f, 200f, 5f);
    private final BooleanSetting slow     = new BooleanSetting("Медленно",   false);
    private final ModeSetting    colorMode = new ModeSetting("Цвет", "Тема", "Радуга", "Одиночный");

    private final List<Glyph> glyphs = new ArrayList<>();
    private final Random rand = new Random(93882L);

    private LineGlyphs() {}

    @Override
    public void onEnable() {
        super.onEnable();
        glyphs.clear();
    }

    @Override
    public void onDisable() {
        super.onDisable();
        glyphs.clear();
    }

    // ── Тик: спавн и обновление глифов ───────────────────────────────────────

    @EventTarget
    public void onUpdate(EventUpdate e) {
        if (mc.player == null) return;

        glyphs.removeIf(Glyph::isDead);

        int cap      = (int) count.getCurrent();
        int attempts = 8;
        while (attempts-- > 0 && glyphs.size() < cap) {
            glyphs.add(new Glyph(spawnPos(), rand.nextInt(7, 13)));
        }

        glyphs.forEach(Glyph::tick);
    }

    // ── Рендер ───────────────────────────────────────────────────────────────

    @EventTarget
    public void onRender3D(EventRender3D event) {
        if (mc.player == null || glyphs.isEmpty()) return;
        drawAll(event.getMatrix(), event.getPartialTicks());
    }

    private void drawAll(MatrixStack ms, float pt) {
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SrcFactor.SRC_ALPHA, GlStateManager.DstFactor.ONE);
        RenderSystem.disableCull();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.setShader(ShaderProgramKeys.POSITION_COLOR);

        Vec3d cam = mc.gameRenderer.getCamera().getPos();
        Matrix4f mat = ms.peek().getPositionMatrix();

        int idx = 0;
        for (Glyph g : glyphs) {
            List<Vec3d> pts = g.getPoints(pt);
            if (pts.size() < 2) { idx++; continue; }

            float lineW = calcLineWidth(g, cam);

            // ── основная линия ────────────────────────────────────────────────
            RenderSystem.lineWidth(lineW);
            BufferBuilder buf = Tessellator.getInstance().begin(
                    VertexFormat.DrawMode.DEBUG_LINE_STRIP, VertexFormats.POSITION_COLOR);
            int ci = idx;
            int step = 0;
            for (Vec3d p : pts) {
                float apc = g.alpha() * (0.25f + (float) step / pts.size() / 1.75f);
                Color c = stateColor(ci, apc);
                buf.vertex(mat,
                        (float)(p.x - cam.x),
                        (float)(p.y - cam.y),
                        (float)(p.z - cam.z))
                        .color(c.getRed(), c.getGreen(), c.getBlue(), c.getAlpha());
                ci += 180;
                step++;
            }
            BufferRenderer.drawWithGlobalProgram(buf.end());

            // ── точки-узлы (толще) ────────────────────────────────────────────
            RenderSystem.lineWidth(lineW * 3f);
            BufferBuilder dots = Tessellator.getInstance().begin(
                    VertexFormat.DrawMode.DEBUG_LINES, VertexFormats.POSITION_COLOR);
            ci = idx;
            step = 0;
            for (Vec3d p : pts) {
                float apc = g.alpha() * (0.25f + (float) step / pts.size() / 1.75f);
                Color c = stateColor(ci, apc);
                dots.vertex(mat,
                        (float)(p.x - cam.x),
                        (float)(p.y - cam.y),
                        (float)(p.z - cam.z))
                        .color(c.getRed(), c.getGreen(), c.getBlue(), c.getAlpha());
                ci += 180;
                step++;
            }
            BufferRenderer.drawWithGlobalProgram(dots.end());

            idx++;
        }

        RenderSystem.lineWidth(1f);
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        RenderSystem.defaultBlendFunc();
    }

    // ── Цвет ─────────────────────────────────────────────────────────────────

    private Color stateColor(int index, float alphaPC) {
        Color base = switch (colorMode.get()) {
            case "Радуга" -> {
                float hue = ((System.currentTimeMillis() / 20f + index * 2f) % 360f) / 360f;
                yield Color.getHSBColor(hue, 1f, 1f);
            }
            case "Одиночный" -> {
                int rgb = Zenith.getInstance().getThemeManager().getCurrentTheme().getColor().getRGB();
                yield new Color(rgb);
            }
            default -> { // Тема
                int rgb = Zenith.getInstance().getThemeManager().getClientColor(index % 360).getRGB();
                yield new Color(rgb);
            }
        };
        int a = Math.max(0, Math.min(255, (int)(alphaPC * 255f)));
        return new Color(base.getRed(), base.getGreen(), base.getBlue(), a);
    }

    // ── Ширина линии по дистанции ─────────────────────────────────────────────

    private float calcLineWidth(Glyph g, Vec3d cam) {
        if (g.nodes.isEmpty()) return 1f;
        int[] n0 = g.nodes.get(0);
        Vec3d first = new Vec3d(n0[0], n0[1], n0[2]);
        double dst = cam.distanceTo(first);
        return 1e-4f + 3f * (float) Math.max(0, Math.min(1, 1.0 - dst / 20.0));
    }

    // ── Спавн ────────────────────────────────────────────────────────────────

    private int[] spawnPos() {
        double fov = mc.options.getFov().getValue();
        double yaw = Math.toRadians(rand.nextInt(
                (int)(mc.player.getYaw() - fov * 0.75),
                (int)(mc.player.getYaw() + fov * 0.75)));
        double dst = rand.nextInt(6, 24);
        int dx = (int)(-(Math.sin(yaw) * dst));
        int dy = rand.nextInt(0, 12);
        int dz = (int)(Math.cos(yaw) * dst);
        Vec3d eye = mc.player.getEyePos();
        return new int[]{(int)eye.x + dx, (int)eye.y + dy, (int)eye.z + dz};
    }

    // ── Направления ──────────────────────────────────────────────────────────

    private int[] randXY() {
        return new int[]{rand.nextInt(0, 4) * 90, rand.nextInt(-1, 2) * 90};
    }

    /** Следующее направление: меняем yaw или pitch на 90° */
    private int[] nextDir(int[] prev) {
        int a = prev[0], b = prev[1];
        int nb = b;
        for (int i = 150; i > 0 && Math.abs(nb - b) != 90; i--)
            nb = rand.nextInt(-2, 2) * 90;
        int na = a;
        for (int i = 5; i > 0 && Math.abs(na - a) != 90; i--)
            na = rand.nextInt(0, 4) * 90;
        return new int[]{na, nb};
    }

    /** Шаг в направлении dir на расстояние r */
    private int[] step(int[] pos, int[] dir, int r) {
        double yaw   = Math.toRadians(dir[0]);
        double pitch = Math.toRadians(dir[1]);
        double r1 = r;
        int ry = (int)(Math.sin(pitch) * r1);
        if (pitch != 0) r1 = 0;
        int rx = (int)(-(Math.sin(yaw) * r1));
        int rz = (int)(Math.cos(yaw) * r1);
        return new int[]{pos[0] + rx, pos[1] + ry, pos[2] + rz};
    }

    // ── Глиф ─────────────────────────────────────────────────────────────────

    private class Glyph {
        final List<int[]> nodes = new ArrayList<>();
        private int[] dir;
        private int stepsLeft;
        private int ticksLeft;
        private int lastSet;
        private boolean dying = false;

        /** Анимация появления (0→1) и исчезновения (1→0) */
        private final Animation anim = new Animation(600, 0f, Easing.SINE_OUT);

        Glyph(int[] spawn, int steps) {
            nodes.add(spawn);
            dir = randXY();
            stepsLeft = steps;
            anim.animateTo(1f);
        }

        void tick() {
            anim.update();

            if (stepsLeft == 0) {
                if (!dying) {
                    dying = true;
                    anim.setDuration(400);
                    anim.setEasing(Easing.SINE_IN);
                    anim.animateTo(0f);
                }
                return;
            }

            if (ticksLeft > 0) {
                ticksLeft -= slow.isEnabled() ? 1 : 2;
                if (ticksLeft < 0) ticksLeft = 0;
                return;
            }

            dir = nextDir(dir);
            lastSet = ticksLeft = rand.nextInt(0, 3);
            nodes.add(step(nodes.get(nodes.size() - 1), dir, Math.max(1, ticksLeft)));
            stepsLeft--;
        }

        float alpha() { return anim.getValue(); }

        boolean isDead() {
            return stepsLeft == 0 && dying && anim.getValue() < 0.01f && anim.isDone();
        }

        /** Интерполированные точки для рендера */
        List<Vec3d> getPoints(float pt) {
            List<Vec3d> out = new ArrayList<>();
            for (int i = 0; i < nodes.size(); i++) {
                int[] n = nodes.get(i);
                double x = n[0], y = n[1], z = n[2];
                // плавное движение последнего сегмента
                if (i == nodes.size() - 1 && nodes.size() >= 2) {
                    int[] prev = nodes.get(i - 1);
                    float adv = lastSet > 0
                            ? Math.max(0f, Math.min(1f, 1f - (float) ticksLeft / lastSet))
                            : 1f;
                    x = lerp(prev[0], x, adv);
                    y = lerp(prev[1], y, adv);
                    z = lerp(prev[2], z, adv);
                }
                out.add(new Vec3d(x, y, z));
            }
            return out;
        }

        private double lerp(double a, double b, float t) { return a + (b - a) * t; }
    }
}
