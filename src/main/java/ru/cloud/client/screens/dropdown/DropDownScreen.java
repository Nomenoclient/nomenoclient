package ru.cloud.client.screens.dropdown;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;
import ru.cloud.Zenith;
import ru.cloud.base.animations.base.Animation;
import ru.cloud.base.animations.base.Easing;
import ru.cloud.base.font.Font;
import ru.cloud.base.font.Fonts;
import ru.cloud.base.theme.Theme;
import ru.cloud.client.modules.api.Category;
import ru.cloud.client.modules.impl.render.Menu;
import ru.cloud.client.screens.menu.settings.api.MenuPopupSetting;
import ru.cloud.utility.game.other.MouseButton;
import ru.cloud.utility.interfaces.IMinecraft;
import ru.cloud.utility.math.MathUtil;
import ru.cloud.utility.render.display.base.BorderRadius;
import ru.cloud.utility.render.display.base.CustomDrawContext;
import ru.cloud.utility.render.display.base.UIContext;
import ru.cloud.utility.render.display.base.color.ColorRGBA;
import ru.cloud.utility.render.display.shader.DrawUtil;

import net.minecraft.client.gui.screen.Screen;

import java.io.*;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class DropDownScreen extends Screen implements IMinecraft {

    private final List<CategoryPanel> panels = new ArrayList<>();
    private final Animation openAnimation = new Animation(250, 0f, Easing.CUBIC_OUT);
    public boolean needToClose = false;
    public static boolean searching = false;
    public static String searchText = "";
    private boolean showThemePicker = false;

    // drag-and-swap
    private CategoryPanel draggedPanel = null;
    private float dragOffsetX, dragOffsetY;
    private float dragCurrentX, dragCurrentY;
    private float[] slotX; // фиксированные X-позиции слотов
    private float slotY;
    private float panelWidth = 110;
    private float panelSpacing = 4;

    // редактор темы
    private ThemeScreen themeScreen = null;

    // анимация расширения поиска
    private final Animation searchExpandAnim = new Animation(200, 0f, Easing.CUBIC_OUT);

    // zoom (Ctrl + scroll)
    private float guiScale = 1.0f;
    private static final float SCALE_MIN = 0.5f;
    private static final float SCALE_MAX = 2.0f;
    private static final float SCALE_STEP = 0.1f;

    // popup color picker
    private final Set<MenuPopupSetting> popupSettings = new HashSet<>();

    public void addPopupSetting(MenuPopupSetting popup) {
        popupSettings.add(popup);
    }

    // получаем фон с учётом темы
    private ColorRGBA getSearchBg(Theme theme, float alpha) {
        return theme.getForegroundColor().withAlpha((int) (220 * alpha));
    }

    public DropDownScreen() {
        super(Text.of("Dropdown"));
    }

    // ── сохранение/загрузка порядка ──────────────────────────────────────────

    private static final File ORDER_FILE = new File(
            new File(Zenith.DIRECTORY, "configs"), "dropdown_order.txt");

    private void saveOrder() {
        try {
            ORDER_FILE.getParentFile().mkdirs();
            try (PrintWriter pw = new PrintWriter(new FileWriter(ORDER_FILE))) {
                for (CategoryPanel p : panels) {
                    pw.println(p.getCategory().name());
                }
            }
        } catch (Exception ignored) {}
    }

    private List<Category> loadOrder() {
        List<Category> order = new ArrayList<>();
        if (!ORDER_FILE.exists()) return order;
        try (BufferedReader br = new BufferedReader(new FileReader(ORDER_FILE))) {
            String line;
            while ((line = br.readLine()) != null) {
                try { order.add(Category.valueOf(line.trim())); } catch (Exception ignored) {}
            }
        } catch (Exception ignored) {}
        return order;
    }

    @Override
    protected void init() {
        super.init();
        needToClose = false;
        searching = false;
        searchText = "";
        guiScale = 1.0f;
        popupSettings.clear();
        openAnimation.reset();
        initPanels();
    }

    public void reinitPanels() {
        initPanels();
    }

    private void initPanels() {
        panels.clear();
        float panelHeight = 280;

        // собираем категории с учётом сохранённого порядка
        List<Category> savedOrder = loadOrder();
        List<Category> allCategories = new ArrayList<>();
        for (Category c : Category.values()) {
            if (c != Category.THEMES) allCategories.add(c);
        }
        List<Category> ordered = new ArrayList<>();
        for (Category c : savedOrder) {
            if (allCategories.contains(c)) ordered.add(c);
        }
        for (Category c : allCategories) {
            if (!ordered.contains(c)) ordered.add(c);
        }

        int categoryCount = ordered.size();
        float totalWidth = categoryCount * panelWidth + (categoryCount - 1) * panelSpacing;
        float startX = (width - totalWidth) / 2f;
        slotY = (height - panelHeight) / 2f;

        slotX = new float[categoryCount];
        for (int i = 0; i < categoryCount; i++) {
            slotX[i] = startX + i * (panelWidth + panelSpacing);
            CategoryPanel panel = new CategoryPanel(ordered.get(i), slotX[i], slotY, panelWidth);
            panel.setPosition(slotX[i], slotY);
            panel.setScreen(this);
            panels.add(panel);
        }
    }

    /** Переводит экранные координаты мыши в масштабированное пространство GUI. */
    private double toScaledX(double screenX) {
        return (screenX - width / 2.0) / guiScale + width / 2.0;
    }

    private double toScaledY(double screenY) {
        return (screenY - height / 2.0) / guiScale + height / 2.0;
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        openAnimation.update(!needToClose ? 1f : 0f);

        if (openAnimation.getValue() <= 0.01f && needToClose) {
            mc.setScreen(null);
            return;
        }

        CustomDrawContext ctx = CustomDrawContext.of(context);
        Theme theme = Zenith.getInstance().getThemeManager().getCurrentTheme();
        float alpha = openAnimation.getValue();

        // координаты мыши в масштабированном пространстве
        int scaledMouseX = (int) toScaledX(mouseX);
        int scaledMouseY = (int) toScaledY(mouseY);

        // ── зум: всё содержимое панелей ──────────────────────────────────────
        float cx = width / 2f;
        float cy = height / 2f;
        ctx.getMatrices().push();
        ctx.getMatrices().translate(cx, cy, 0);
        ctx.getMatrices().scale(guiScale, guiScale, 1);
        ctx.getMatrices().translate(-cx, -cy, 0);

        // обновляем позицию перетаскиваемой панели (в масштабированных координатах)
        if (draggedPanel != null) {
            dragCurrentX = scaledMouseX - dragOffsetX;
            dragCurrentY = scaledMouseY - dragOffsetY;
            draggedPanel.setPosition(dragCurrentX, dragCurrentY);

            int targetSlot = findTargetSlot(dragCurrentX);
            int draggedSlot = panels.indexOf(draggedPanel);
            if (targetSlot != -1 && targetSlot != draggedSlot) {
                DrawUtil.drawRoundedBorder(ctx.getMatrices(),
                        slotX[targetSlot], slotY, panelWidth, draggedPanel.getPanelHeight(),
                        1.5f, BorderRadius.all(6),
                        theme.getColor().withAlpha((int) (120 * alpha)));
            }
        }

        for (CategoryPanel panel : panels) {
            if (panel == draggedPanel) continue;
            panel.render(ctx, scaledMouseX, scaledMouseY, alpha, theme);
        }
        if (draggedPanel != null) {
            draggedPanel.render(ctx, scaledMouseX, scaledMouseY, alpha * 0.85f, theme);
        }

        ctx.getMatrices().pop();
        // ── конец зума ───────────────────────────────────────────────────────

        // tooltip — позиция следует за реальным курсором, но текст в обычном масштабе
        for (CategoryPanel panel : panels) {
            String desc = panel.hoveredModuleDescription;
            if (desc != null && !desc.isEmpty()) {
                renderTooltip(ctx, desc, mouseX, mouseY, alpha, theme);
                break;
            }
        }

        // кнопки поиска и темы — фиксированы, не масштабируются, чуть выше
        float themeButtonSize = 22;
        float searchY = height - 70;

        searchExpandAnim.update(searching ? 1f : 0f);
        float expandProgress = searchExpandAnim.getValue();
        float searchExpandedWidth = 150f;
        float searchCurrentWidth = themeButtonSize + (searchExpandedWidth - themeButtonSize) * expandProgress;

        float gap = 6;
        float groupWidth = searchCurrentWidth + gap + themeButtonSize;
        float groupX = width / 2f - groupWidth / 2f;
        float searchX = groupX;
        float themeButtonX = groupX + searchCurrentWidth + gap;
        float themeButtonY = searchY;

        DrawUtil.drawRoundedRect(ctx.getMatrices(), searchX, searchY, searchCurrentWidth, themeButtonSize,
                BorderRadius.all(4), getSearchBg(theme, alpha));

        Font iconFont = Fonts.ICONS.getFont(10);
        ColorRGBA searchIconColor = searching
                ? theme.getColor().mulAlpha(alpha)
                : new ColorRGBA(180, 180, 180, (int) (200 * alpha));

        if (expandProgress < 0.5f) {
            ctx.drawText(iconFont, "V",
                    searchX + (searchCurrentWidth - iconFont.width("V")) / 2,
                    searchY + (themeButtonSize - iconFont.height()) / 2,
                    searchIconColor);
        } else {
            float iconX = searchX + 5;
            ctx.drawText(iconFont, "V", iconX,
                    searchY + (themeButtonSize - iconFont.height()) / 2,
                    searchIconColor);

            float textAreaX = searchX + 5 + iconFont.width("V") + 4;
            float textAreaW = searchCurrentWidth - iconFont.width("V") - 13;
            String searchDisplay = searchText + (searching && System.currentTimeMillis() % 1000 > 500 ? "|" : "");
            if (searchDisplay.isEmpty()) searchDisplay = searching ? "|" : "";

            ctx.enableScissor((int) textAreaX, (int) searchY, (int) (textAreaX + textAreaW), (int) (searchY + themeButtonSize));
            Font textFont = Fonts.MEDIUM.getFont(8);
            float textY = searchY + (themeButtonSize - textFont.height()) / 2;
            ctx.drawText(textFont, searchDisplay, textAreaX, textY,
                    new ColorRGBA(220, 220, 220, (int) (255 * alpha * Math.min(1f, (expandProgress - 0.5f) * 2f))));
            ctx.disableScissor();
        }

        DrawUtil.drawRoundedRect(ctx.getMatrices(), themeButtonX, themeButtonY, themeButtonSize, themeButtonSize,
                BorderRadius.all(4), getSearchBg(theme, alpha));
        ctx.drawText(iconFont, "F",
                themeButtonX + (themeButtonSize - iconFont.width("F")) / 2,
                themeButtonY + (themeButtonSize - iconFont.height()) / 2,
                theme.getColor().mulAlpha(alpha));

        // popup'ы — без зума
        UIContext uiCtx = UIContext.of(context, mouseX, mouseY, delta);
        List<MenuPopupSetting> toRemove = new ArrayList<>();
        for (MenuPopupSetting popup : popupSettings) {
            popup.render(uiCtx, mouseX, mouseY, alpha, theme);
            if (popup.getAnimationScale().getValue() <= 0.01f) toRemove.add(popup);
        }
        popupSettings.removeAll(toRemove);
    }

    /** Рисует иконку лупы: кольцо + ручка вправо-вниз */
    private void drawSearchIcon(CustomDrawContext ctx, float cx, float cy, float r, float thickness, ColorRGBA color) {
        // кольцо
        float d = r * 2;
        DrawUtil.drawRoundedBorder(ctx.getMatrices(),
                cx - r, cy - r, d, d,
                thickness, BorderRadius.all(r), color);
        // ручка — из правого-нижнего края кольца, под 45° вправо-вниз
        float handleLen = 5f;
        float cos45 = 0.7071f;
        float edgeX = cx + cos45 * r;
        float edgeY = cy + cos45 * r;
        float endX  = cx + cos45 * (r + handleLen);
        float endY  = cy + cos45 * (r + handleLen);
        // рисуем как повёрнутый прямоугольник
        ctx.getMatrices().push();
        ctx.getMatrices().translate(edgeX, edgeY, 0);
        ctx.getMatrices().multiply(net.minecraft.util.math.RotationAxis.POSITIVE_Z.rotationDegrees(45));
        DrawUtil.drawRoundedRect(ctx.getMatrices(),
                -thickness / 2f, 0, thickness, handleLen,
                BorderRadius.all(thickness / 2f), color);
        ctx.getMatrices().pop();
    }

    /** Возвращает индекс слота, центр которого ближайший к centerX перетаскиваемой панели. */
    private int findTargetSlot(float panelLeft) {
        if (slotX == null) return -1;
        float centerX = panelLeft + panelWidth / 2f;
        int best = -1;
        float bestDist = Float.MAX_VALUE;
        for (int i = 0; i < slotX.length; i++) {
            float slotCenter = slotX[i] + panelWidth / 2f;
            float dist = Math.abs(centerX - slotCenter);
            if (dist < bestDist) {
                bestDist = dist;
                best = i;
            }
        }
        return best;
    }

    private void renderTooltip(CustomDrawContext ctx, String text, int mouseX, int mouseY, float alpha, Theme theme) {
        float padding = 6;
        float fontSize = 7f;
        float maxTooltipWidth = Math.min(200f, width * 0.4f);
        float maxTextWidth = maxTooltipWidth - padding * 2;

        List<String> lines = wrapText(text, Fonts.MEDIUM.getFont(fontSize), maxTextWidth);

        float lineHeight = fontSize + 3f;
        // берём реальную ширину самой длинной строки + запас 2px на субпиксели
        float tw = 0;
        for (String line : lines) tw = Math.max(tw, Fonts.MEDIUM.getFont(fontSize).width(line));
        tw = tw + padding * 2 + 2f;
        float th = lines.size() * lineHeight + padding * 2 - 3f;

        float tx = mouseX + 10;
        float ty = mouseY - th - 4;

        if (tx + tw > width - 4) tx = mouseX - tw - 4;
        if (tx < 4) tx = 4;
        if (ty < 4) ty = mouseY + 14;
        if (ty + th > height - 4) ty = height - th - 4;

        DrawUtil.drawRoundedRect(ctx.getMatrices(), tx, ty, tw, th,
                BorderRadius.all(4), theme.getForegroundColor().withAlpha((int) (220 * alpha)));
        DrawUtil.drawRoundedBorder(ctx.getMatrices(), tx, ty, tw, th,
                1, BorderRadius.all(4), theme.getColor().withAlpha((int) (120 * alpha)));

        for (int i = 0; i < lines.size(); i++) {
            ctx.drawText(Fonts.MEDIUM.getFont(fontSize), lines.get(i),
                    tx + padding, ty + padding + i * lineHeight,
                    new ColorRGBA(200, 200, 200, (int) (255 * alpha)));
        }
    }

    private List<String> wrapText(String text, Font font, float maxWidth) {
        List<String> result = new ArrayList<>();
        String[] words = text.split(" ");
        StringBuilder current = new StringBuilder();
        for (String word : words) {
            // если одно слово само по себе шире maxWidth — всё равно добавляем как отдельную строку
            String test = current.isEmpty() ? word : current + " " + word;
            if (font.width(test) <= maxWidth) {
                current = new StringBuilder(test);
            } else {
                if (!current.isEmpty()) result.add(current.toString());
                current = new StringBuilder(word);
            }
        }
        if (!current.isEmpty()) result.add(current.toString());
        if (result.isEmpty()) result.add(text);
        return result;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        // popup'ы — без зума
        if (!popupSettings.isEmpty()) {
            MouseButton mb = MouseButton.fromButtonIndex(button);
            for (MenuPopupSetting popup : popupSettings) {
                if (popup.getBounds().contains(mouseX, mouseY)) {
                    popup.onMouseClicked(mouseX, mouseY, mb);
                    return true;
                } else {
                    popup.getAnimationScale().update(0);
                }
            }
        }

        // кнопки поиска/темы — не масштабируются, используем оригинальные координаты
        float themeButtonSize = 22;
        float searchY = height - 70;
        float expandProgress = searchExpandAnim.getValue();
        float searchExpandedWidth = 150f;
        float searchCurrentWidth = themeButtonSize + (searchExpandedWidth - themeButtonSize) * expandProgress;
        float gap = 6;
        float groupWidth = searchCurrentWidth + gap + themeButtonSize;
        float groupX = width / 2f - groupWidth / 2f;
        float searchX = groupX;
        float themeButtonX = groupX + searchCurrentWidth + gap;
        float themeButtonY = searchY;

        if (MathUtil.isHovered(mouseX, mouseY, themeButtonX, themeButtonY, themeButtonSize, themeButtonSize)) {
            themeScreen = new ThemeScreen(this);
            mc.setScreen(themeScreen);
            return true;
        }

        if (MathUtil.isHovered(mouseX, mouseY, searchX, searchY, searchCurrentWidth, themeButtonSize)) {
            searching = !searching;
            if (!searching) searchText = "";
            return true;
        }

        // панели — используем масштабированные координаты
        double sx = toScaledX(mouseX);
        double sy = toScaledY(mouseY);

        if (button == 0) {
            for (CategoryPanel panel : panels) {
                if (panel.isHeaderHovered(sx, sy)) {
                    draggedPanel = panel;
                    dragOffsetX = (float) sx - panel.getX();
                    dragOffsetY = (float) sy - panel.getY();
                    return true;
                }
            }
        }

        // Если ожидается бинд мышиной кнопки — применяем её (кнопки 2+ = не LMB/RMB)
        // LMB(0) и RMB(1) пропускаем — они используются для навигации в GUI
        if (button >= 2) {
            for (CategoryPanel panel : panels) {
                if (panel.tryBindMouse(button)) return true;
            }
        }

        for (CategoryPanel panel : panels) {
            if (panel.mouseClicked(sx, sy, button)) {
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        double sx = toScaledX(mouseX);
        double sy = toScaledY(mouseY);

        if (draggedPanel != null) {
            int draggedIdx = panels.indexOf(draggedPanel);
            int targetIdx = findTargetSlot(draggedPanel.getX());

            if (targetIdx != -1 && targetIdx != draggedIdx) {
                CategoryPanel other = panels.get(targetIdx);
                panels.set(draggedIdx, other);
                panels.set(targetIdx, draggedPanel);
                other.animateToSlot(slotX[draggedIdx], slotY);
            }
            int newIdx = panels.indexOf(draggedPanel);
            draggedPanel.animateToSlot(slotX[newIdx], slotY);
            draggedPanel = null;
            saveOrder();
        }

        for (CategoryPanel panel : panels) {
            panel.mouseReleased(sx, sy, button);
        }

        MouseButton mb = MouseButton.fromButtonIndex(button);
        for (MenuPopupSetting popup : popupSettings) {
            popup.onMouseReleased(mouseX, mouseY, mb);
        }

        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        // Ctrl + scroll = zoom
        long window = mc.getWindow().getHandle();
        boolean ctrlDown = GLFW.glfwGetKey(window, GLFW.GLFW_KEY_LEFT_CONTROL) == GLFW.GLFW_PRESS
                || GLFW.glfwGetKey(window, GLFW.GLFW_KEY_RIGHT_CONTROL) == GLFW.GLFW_PRESS;
        if (ctrlDown) {
            guiScale = net.minecraft.util.math.MathHelper.clamp(
                    guiScale + (float) verticalAmount * SCALE_STEP,
                    SCALE_MIN, SCALE_MAX);
            return true;
        }
        if (!popupSettings.isEmpty()) {
            for (MenuPopupSetting popup : popupSettings) {
                if (popup.getBounds().contains(mouseX, mouseY)) {
                    popup.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
                    return true;
                }
            }
        }
        double sx = toScaledX(mouseX);
        double sy = toScaledY(mouseY);
        for (CategoryPanel panel : panels) {
            if (panel.mouseScrolled(sx, sy, verticalAmount)) {
                return true;
            }
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        // popup'ы перехватывают ввод первыми
        for (MenuPopupSetting popup : popupSettings) {
            if (popup.keyPressed(keyCode, scanCode, modifiers)) return true;
        }

        // panels перехватывают ввод первыми (для focusedStringSetting)
        for (CategoryPanel panel : panels) {
            if (panel.keyPressed(keyCode, scanCode, modifiers)) {
                return true;
            }
        }

        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            if (!popupSettings.isEmpty()) {
                popupSettings.forEach(p -> p.getAnimationScale().update(0));
                return true;
            }
            if (searching) {
                searching = false;
                searchText = "";
                return true;
            }
            needToClose = true;
            Menu.INSTANCE.setToggled(false);
            return true;
        }

        if (searching && keyCode == GLFW.GLFW_KEY_BACKSPACE && !searchText.isEmpty()) {
            searchText = searchText.substring(0, searchText.length() - 1);
            return true;
        }

        if (keyCode == GLFW.GLFW_KEY_ENTER && searching) {
            searching = false;
            return true;
        }

        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char chr, int modifiers) {
        for (MenuPopupSetting popup : popupSettings) {
            if (popup.charTyped(chr, modifiers)) return true;
        }
        for (CategoryPanel panel : panels) {
            if (panel.charTyped(chr)) return true;
        }
        if (searching && searchText.length() < 13) {
            searchText += chr;
            return true;
        }
        return super.charTyped(chr, modifiers);
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }
}
