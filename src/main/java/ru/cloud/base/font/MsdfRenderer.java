package ru.cloud.base.font;

import com.mojang.blaze3d.systems.RenderSystem;
import lombok.experimental.UtilityClass;
import net.minecraft.client.gl.Defines;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.gl.ShaderProgramKey;
import net.minecraft.client.render.*;
import net.minecraft.text.Text;
import org.joml.Matrix4f;
import ru.cloud.utility.render.display.base.Gradient;
import ru.cloud.utility.render.display.base.color.ColorRGBA;

import java.util.List;

@UtilityClass
public class MsdfRenderer {

    public final ShaderProgramKey MSDF_FONT_SHADER_KEY = new ShaderProgramKey(
            ResourceProvider.getShaderIdentifier("msdf_font/data"),
            VertexFormats.POSITION_TEXTURE_COLOR,
            Defines.EMPTY
    );

    /**
     * Устанавливает шейдер и его юниформы.
     * Возвращает null если шейдер не загружен (например после F3+T перезагрузки ресурспаков).
     */
    private ShaderProgram setupShader(MsdfFont font, float thickness, float smoothness,
                                      boolean enableFadeout, float fadeoutStart, float fadeoutEnd,
                                      float maxWidth, float x) {
        RenderSystem.setShaderTexture(0, font.getTextureId());
        ShaderProgram shader = RenderSystem.setShader(MSDF_FONT_SHADER_KEY);
        if (shader == null) return null;
        shader.getUniform("Range").set(font.getAtlas().range());
        shader.getUniform("Thickness").set(thickness);
        shader.getUniform("Smoothness").set(smoothness);
        shader.getUniform("EnableFadeout").set(enableFadeout ? 1 : 0);
        shader.getUniform("FadeoutStart").set(fadeoutStart);
        shader.getUniform("FadeoutEnd").set(fadeoutEnd);
        shader.getUniform("MaxWidth").set(maxWidth);
        shader.getUniform("TextPosX").set(x);
        return shader;
    }

    // ── String + int color ────────────────────────────────────────────────────

    public void renderText(MsdfFont font, String text, float size, int color,
                           Matrix4f matrix, float x, float y, float z) {
        renderText(font, text, size, color, matrix, x, y, z, false, 0.0f, 1.0f, 0.0F);
    }

    public void renderText(MsdfFont font, String text, float size, int color,
                           Matrix4f matrix, float x, float y, float z,
                           boolean enableFadeout, float fadeoutStart, float fadeoutEnd) {
        float maxWidth = font.getWidth(text, size) * 2.0F;
        renderText(font, text, size, color, matrix, x, y, z, enableFadeout, fadeoutStart, fadeoutEnd, maxWidth);
    }

    public void renderText(MsdfFont font, String text, float size, int color,
                           Matrix4f matrix, float x, float y, float z,
                           boolean enableFadeout, float fadeoutStart, float fadeoutEnd, float maxWidth) {
        float thickness = 0.05f;
        float smoothness = 0.5f;
        float spacing = 0;

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();

        ShaderProgram shader = setupShader(font, thickness, smoothness, enableFadeout, fadeoutStart, fadeoutEnd, maxWidth, x);
        if (shader == null) {
            RenderSystem.enableCull();
            RenderSystem.disableBlend();
            return;
        }

        BufferBuilder builder = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_TEXTURE_COLOR);
        font.applyGlyphs(matrix, builder, text, size, thickness * 0.5f * size, spacing,
                x - 0.75F, y + (size * 0.7F), z, color);

        BuiltBuffer builtBuffer = builder.endNullable();
        if (builtBuffer != null) BufferRenderer.drawWithGlobalProgram(builtBuffer);

        RenderSystem.setShaderTexture(0, 0);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    // ── Text (formatted) ─────────────────────────────────────────────────────

    public void renderText(MsdfFont font, Text text, float size,
                           Matrix4f matrix, float x, float y, float z) {
        renderText(font, text, size, matrix, x, y, z, false, 0.0f, 1.0f, 0.0F);
    }

    public void renderText(MsdfFont font, Text text, float size,
                           Matrix4f matrix, float x, float y, float z,
                           boolean enableFadeout, float fadeoutStart, float fadeoutEnd) {
        float maxWidth = font.getTextWidth(text, size) * 2.0F;
        renderText(font, text, size, matrix, x, y, z, enableFadeout, fadeoutStart, fadeoutEnd, maxWidth);
    }

    public void renderText(MsdfFont font, Text text, float size,
                           Matrix4f matrix, float x, float y, float z,
                           boolean enableFadeout, float fadeoutStart, float fadeoutEnd, float maxWidth) {
        float thickness = 0.05f;
        float smoothness = 0.5f;
        float spacing = 0;
        List<FormattedTextProcessor.TextSegment> segments = FormattedTextProcessor.processText(text, ColorRGBA.WHITE.getRGB());

        float currentX = x;

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();

        ShaderProgram shader = setupShader(font, thickness, smoothness, enableFadeout, fadeoutStart, fadeoutEnd, maxWidth, x);
        if (shader == null) {
            RenderSystem.enableCull();
            RenderSystem.disableBlend();
            return;
        }

        BufferBuilder builder = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_TEXTURE_COLOR);

        for (FormattedTextProcessor.TextSegment segment : segments) {
            font.applyGlyphs(matrix, builder, segment.text(), size, thickness * 0.5f * size, spacing - 0.3F,
                    currentX - 0.75F, y + (size * 0.7F), z, segment.color());
            currentX += font.getWidth(segment.text(), size);
        }

        BuiltBuffer builtBuffer = builder.endNullable();
        if (builtBuffer != null) BufferRenderer.drawWithGlobalProgram(builtBuffer);

        RenderSystem.setShaderTexture(0, 0);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    // ── String + Gradient color ───────────────────────────────────────────────

    public void renderText(MsdfFont font, String text, float size, Gradient color,
                           Matrix4f matrix, float x, float y, float z) {
        renderText(font, text, size, color, matrix, x, y, z, false, 0.0f, 1.0f, 0.0F);
    }

    public void renderText(MsdfFont font, String text, float size, Gradient color,
                           Matrix4f matrix, float x, float y, float z,
                           boolean enableFadeout, float fadeoutStart, float fadeoutEnd) {
        float maxWidth = font.getWidth(text, size) * 2.0F;
        renderText(font, text, size, color, matrix, x, y, z, enableFadeout, fadeoutStart, fadeoutEnd, maxWidth);
    }

    public void renderText(MsdfFont font, String text, float size, Gradient color,
                           Matrix4f matrix, float x, float y, float z,
                           boolean enableFadeout, float fadeoutStart, float fadeoutEnd, float maxWidth) {
        text = text.replace("і", "i").replace("І", "I");
        float thickness = 0.05f;
        float smoothness = 0.5f;
        float spacing = 0;

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();

        ShaderProgram shader = setupShader(font, thickness, smoothness, enableFadeout, fadeoutStart, fadeoutEnd, maxWidth, x);
        if (shader == null) {
            RenderSystem.enableCull();
            RenderSystem.disableBlend();
            return;
        }

        BufferBuilder builder = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_TEXTURE_COLOR);
        font.applyGlyphs(matrix, builder, text, size, thickness * 0.5f * size, spacing,
                x - 0.75F, y + (size * 0.7F), z, color);

        BuiltBuffer builtBuffer = builder.endNullable();
        if (builtBuffer != null) BufferRenderer.drawWithGlobalProgram(builtBuffer);

        RenderSystem.setShaderTexture(0, 0);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }
}
