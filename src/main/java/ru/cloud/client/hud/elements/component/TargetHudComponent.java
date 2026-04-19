package ru.cloud.client.hud.elements.component;

import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import ru.cloud.Zenith;
import ru.cloud.base.animations.base.Animation;
import ru.cloud.base.animations.base.Easing;
import ru.cloud.base.font.Font;
import ru.cloud.base.font.Fonts;
import ru.cloud.base.theme.Theme;
import ru.cloud.client.hud.elements.draggable.DraggableHudElement;
import ru.cloud.client.modules.impl.combat.Aura;
import ru.cloud.client.modules.impl.render.Interface;
import ru.cloud.utility.game.player.PlayerIntersectionUtil;
import ru.cloud.utility.mixin.accessors.DrawContextAccessor;
import ru.cloud.utility.render.display.base.BorderRadius;
import ru.cloud.utility.render.display.base.CustomDrawContext;
import ru.cloud.utility.render.display.base.Gradient;
import ru.cloud.utility.render.display.base.color.ColorRGBA;
import ru.cloud.utility.render.display.shader.DrawUtil;

import java.util.List;

import static java.lang.Math.round;
public class TargetHudComponent extends DraggableHudElement {

    private final Animation healthAnimation = new Animation(200, Easing.LINEAR);
    private final Animation gappleAnimation = new Animation(200, Easing.LINEAR);
    private final Animation toggleAnimation = new Animation(200, Easing.QUAD_IN_OUT);
    private final Animation targetSwitchAnimation = new Animation(150, Easing.SINE_IN_OUT);
    private LivingEntity target;
    private float nursultanHealth = 0f;

    private String lastTargetName = "";

    public TargetHudComponent(String name, float initialX, float initialY, float windowWidth, float windowHeight, float offsetX, float offsetY, Align align) {
        super(name,initialX, initialY,windowWidth,windowHeight,offsetX,offsetY,align);
    }

    @Override
    public void render(CustomDrawContext ctx) {
        this.width=145f;
        this.height=40f;
        Aura aura = Aura.INSTANCE;

        LivingEntity target = (mc.currentScreen instanceof ChatScreen) ? mc.player :aura.getTarget();
        setTarget(target);

        if (toggleAnimation.getValue() == 0 ||this.target ==null) return;

        if (Interface.INSTANCE.isNursultanTargetHud()) {
            renderNursultan(ctx, this.target, toggleAnimation.getValue());
            return;
        }

        renderTargetHud(ctx, this.target, toggleAnimation.getValue());
    }

    private void renderTargetHud(CustomDrawContext ctx, LivingEntity target, float animation) {

        float posX = x, posY = y;
        float width = 145f, height = 40f;
        float headSize = 24f, padding = 5f;
        float fontSize = 7.5f;
        float borderRadius = 4f;

        Theme theme = Zenith.getInstance().getThemeManager().getCurrentTheme();
        ColorRGBA bgLeft = theme.getForegroundLight();
        ColorRGBA bgRight = theme.getForegroundColor();

        ctx.getMatrices().push();
        ctx.getMatrices().translate(posX + width / 2f, posY + height / 2f, 0f);
        ctx.getMatrices().scale(animation, animation, 1f);
        ctx.getMatrices().translate(-(posX + width / 2f), -(posY + height / 2f), 0f);

        DrawUtil.drawBlurHud(ctx.getMatrices(), posX, posY, width, height, 21, BorderRadius.all(borderRadius), ColorRGBA.WHITE);

        ctx.drawRoundedRect(posX, posY, headSize + padding * 2, height, BorderRadius.left(borderRadius, borderRadius), bgLeft);
        ctx.drawRoundedRect(posX + headSize + padding * 2, posY, width - (headSize + padding * 2), height, BorderRadius.right(borderRadius, borderRadius), bgRight);

        float hp = PlayerIntersectionUtil.getHealth(target);
        float maxHp = PlayerIntersectionUtil.getMaxHealth(target);
        // absorption is the "extra" HP above base maxHealth
        float baseMaxHp = target.getMaxHealth();
        float absorption = Math.max(0, maxHp - baseMaxHp);
        float gapple = Math.max(0, hp - baseMaxHp);

        // health bar shows current hp relative to max possible (base + absorption)
        float healthPercent = maxHp > 0 ? hp / maxHp : 0;
        float gapplePercent = maxHp > 0 ? gapple / maxHp : 0;
        float barFullWidth = (width - padding * 2 - headSize-padding*2);

        float animatedHealth = healthAnimation.update(barFullWidth * healthPercent);
        float animatedGapple = gappleAnimation.update(barFullWidth * gapplePercent);

        float headX = posX + padding;
        float headY = posY + (height - headSize) / 2f;

        if (target instanceof PlayerEntity player) {
            DrawUtil.drawPlayerHeadWithRoundedShader(
                    ctx.getMatrices(),
                    ((AbstractClientPlayerEntity) player).getSkinTextures().texture(),
                    headX, headY, headSize,
                    BorderRadius.all(0.5f), ColorRGBA.WHITE
            );
        } else {
            Font qFont = Fonts.MEDIUM.getFont(12);
            ctx.drawText(qFont, "?", headX + (headSize-qFont.width("?")) / 2f,
                    headY + headSize / 2f - qFont.height() / 2f, ColorRGBA.WHITE);
        }

        Font nameFont = Fonts.MEDIUM.getFont(fontSize);
        String name = target.getName().getString();

        float maxNameWidth = width - (headSize + padding * 2 + 20f) - 30f;
        String displayName = name;
        if (nameFont.width(name) > maxNameWidth) {
            while (nameFont.width(displayName + "...") > maxNameWidth && displayName.length() > 0) {
                displayName = displayName.substring(0, displayName.length() - 1);
            }
            displayName += "...";
        }

        ctx.drawText(nameFont, displayName, headX + headSize + padding *2, headY, theme.getWhite());

        String hpText = (int) Math.round(hp) + "hp";
        Font hpFont = Fonts.MEDIUM.getFont(fontSize);
        ctx.drawText(hpFont, hpText, posX + width - padding - hpFont.width(hpText), headY, theme.getColor());

        if (target instanceof PlayerEntity player) {
            drawArmor(ctx, player, headX + headSize + padding *2, headY+fontSize, posX+width-(headX + headSize + padding *2), padding, fontSize);
        }

        float barX = headX  + headSize + padding*2;
        float barY = headY+headSize-2.5f;
        ColorRGBA barBg = bgRight.darker(0.2f);

        ctx.drawRoundedRect(barX, barY, barFullWidth, 2.5f, BorderRadius.all(0.5f), barBg);
        ctx.drawRoundedRect(barX, barY, animatedHealth, 2.5f, BorderRadius.all(0.5f), theme.getColor());
        ctx.drawRoundedBorder(posX, posY, width, height, 0.01f, BorderRadius.all(borderRadius), theme.getForegroundStroke());
        DrawUtil.drawRoundedCorner(ctx.getMatrices(), posX, posY, width, height, 0.01f, 20f, theme.getColor(), BorderRadius.all(borderRadius));

        ctx.getMatrices().pop();

        this.width = width;
        this.height = height;
    }

    private void drawArmor(CustomDrawContext ctx, PlayerEntity player, float posX, float posY, float headSize, float padding, float fontSize) {
        float boxSizeItem = 10;
        float paddingItem = 4;
        float iconX = posX;
        float iconY = posY + 1;

        Font xFont = Fonts.ICONS.getFont(5f);
        List<ItemStack> armor = player.getInventory().armor;
        ItemStack[] items = {
                player.getMainHandStack(),
                player.getOffHandStack(),
                armor.get(3), armor.get(2), armor.get(1), armor.get(0)
        };
        for (ItemStack stack : items) {
            if (!stack.isEmpty()) {
                ctx.getMatrices().push();
                ctx.getMatrices().translate(iconX+(boxSizeItem-9.6)/2,iconY+(boxSizeItem-9.6)/2,0);
                ctx.getMatrices().scale(0.6f, 0.6f, 0.6f);
                ctx.drawItem(stack, 0,0);
                ((DrawContextAccessor) ctx).callDrawItemBar(stack,0,0);
                ((DrawContextAccessor) ctx).callDrawCooldownProgress(stack,0,0);
                ctx.getMatrices().pop();
            } else {
                ctx.drawText(xFont, "M", iconX + (boxSizeItem-xFont.width("X"))/2, iconY + (boxSizeItem-xFont.height())/2, Zenith.getInstance().getThemeManager().getCurrentTheme().getGrayLight());
            }
            iconX += boxSizeItem + paddingItem;
        }
    }

    private void renderNursultan(CustomDrawContext ctx, LivingEntity target, float animation) {
        Theme theme = Zenith.getInstance().getThemeManager().getCurrentTheme();
        Font font = Fonts.MEDIUM.getFont(8f);
        Font fontSmall = Fonts.MEDIUM.getFont(7f);
        ColorRGBA bg = theme.getForegroundColor();
        ColorRGBA accent = theme.getColor();

        float w = 100f, h = 36f;

        ctx.getMatrices().push();
        ctx.getMatrices().translate(x + w / 2f, y + h / 2f, 0f);
        ctx.getMatrices().scale(animation, animation, 1f);
        ctx.getMatrices().translate(-(x + w / 2f), -(y + h / 2f), 0f);

        // Основной блок
        DrawUtil.drawBlurHud(ctx.getMatrices(), x, y, w, h, 21, BorderRadius.all(8), ColorRGBA.WHITE);
        ctx.drawRoundedRect(x, y, w, h, BorderRadius.all(8), bg);

        // HP
        float hp = PlayerIntersectionUtil.getHealth(target);
        float maxHp = target.getMaxHealth();
        float widthHp = 61f;
        nursultanHealth = net.minecraft.util.math.MathHelper.clamp(
                nursultanHealth + (Math.round(hp / maxHp * widthHp) - nursultanHealth) * 0.1f, 2f, widthHp);

        // HP бар фон
        ctx.drawRoundedRect(x + 34, y + 22f, widthHp, 8f, BorderRadius.all(4), theme.getForegroundLight());
        // HP бар — градиент акцентного цвета
        ColorRGBA barDark = accent.darker(0.5f);
        ctx.drawRoundedRect(x + 34, y + 22f, nursultanHealth, 8f, BorderRadius.all(4),
                Gradient.of(barDark, barDark, accent, accent));

        // Имя
        String name = target.getName().getString();
        if (font.width(name) > 60f) {
            while (font.width(name + "...") > 60f && name.length() > 0)
                name = name.substring(0, name.length() - 1);
            name += "...";
        }
        ctx.drawText(font, name, x + 35, y + 6, theme.getWhite());

        // HP текст
        ctx.drawText(fontSmall, "HP: " + (int) Math.round(hp), x + 35.5f, y + 15.5f, theme.getWhite());

        // Аватар
        if (target instanceof AbstractClientPlayerEntity player) {
            DrawUtil.drawPlayerHeadWithRoundedShader(ctx.getMatrices(),
                    player.getSkinTextures().texture(),
                    x + 3, y + 4f, 28, BorderRadius.all(0.5f), ColorRGBA.WHITE);
        }

        ctx.getMatrices().pop();

        this.width = w;
        this.height = h;
    }

    public void setTarget(LivingEntity target) {
        if (target == null) {
            toggleAnimation.update(0);
            if (toggleAnimation.getValue() == 0) {
                this.target = null;
            }
        } else {
            if(target!=this.target) {
                toggleAnimation.update(0);
                if(toggleAnimation.getValue()==0){
                    this.target = target;
                }
            }else {
                toggleAnimation.update(1);
            }
        }
    }
}
